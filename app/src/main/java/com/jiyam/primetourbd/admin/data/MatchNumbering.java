package com.jiyam.primetourbd.admin.data;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Permanent match serial (#1, #2, ...). A match gets its number ONCE (field "matchNo"),
 * from the counter document counters/matches. Numbers are never reused and never recalculated,
 * so a match can not move to another serial and no two matches share a serial.
 */
public final class MatchNumbering {
    public interface Done { void onDone(boolean ok, String message); }

    private static boolean backfillRan = false;

    private MatchNumbering() {}

    private static DocumentReference counterRef() {
        return FirebaseHelper.getFirestore().collection("counters").document("matches");
    }

    /**
     * Creates a new match document in Firestore and gives it the next serial in the same transaction.
     * Never leaves the admin hanging: if the numbering transaction fails (rules not published yet,
     * weak network ...) or takes longer than 6 seconds, the match is saved directly to Firestore
     * (the serial is then filled in later by backfillOnce()).
     */
    public static void createWithNumber(DocumentReference newRef, Map<String, Object> data, Done done) {
        final FirebaseFirestore fs = FirebaseHelper.getFirestore();
        final java.util.concurrent.atomic.AtomicBoolean finished = new java.util.concurrent.atomic.AtomicBoolean(false);
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

        final Runnable fallback = () -> {
            if (!finished.compareAndSet(false, true)) return;
            backfillRan = false; // let the next dashboard open number it
            newRef.set(new HashMap<>(data))
                    .addOnSuccessListener(v -> done.onDone(true, ""))
                    .addOnFailureListener(e -> done.onDone(false, e.getMessage()));
        };
        main.postDelayed(fallback, 6000);

        fs.runTransaction(tx -> {
            DocumentSnapshot c = tx.get(counterRef());
            Long last = c.exists() ? c.getLong("last") : null;
            long next = (last == null ? 0L : last) + 1L;
            tx.set(counterRef(), singleton("last", next));
            Map<String, Object> m = new HashMap<>(data);
            m.put("matchNo", next);
            m.put("matchNumber", "#" + next);
            tx.set(newRef, m);
            return next;
        }).addOnSuccessListener(n -> {
            if (!finished.compareAndSet(false, true)) return;
            main.removeCallbacks(fallback);
            done.onDone(true, "#" + n);
        }).addOnFailureListener(e -> {
            main.removeCallbacks(fallback);
            fallback.run();
        });
    }

    /** One-time (per app run) fix: gives every old match without a serial its permanent number. */
    public static void backfillOnce() {
        if (backfillRan) return;
        backfillRan = true;
        final FirebaseFirestore fs = FirebaseHelper.getFirestore();
        fs.collection("matches").get().addOnSuccessListener(snap -> {
            final List<DocumentSnapshot> missing = new ArrayList<>();
            long maxNo = 0;
            for (DocumentSnapshot d : snap.getDocuments()) {
                Long n = d.getLong("matchNo");
                if (n == null || n <= 0) missing.add(d);
                else if (n > maxNo) maxNo = n;
            }
            if (missing.isEmpty()) return;
            Collections.sort(missing, (a, b) -> {
                Long ca = a.getLong("createdAt"), cb = b.getLong("createdAt");
                long x = ca == null ? 0 : ca, y = cb == null ? 0 : cb;
                int c = Long.compare(x, y);
                return c != 0 ? c : a.getId().compareTo(b.getId());
            });
            final long floor = maxNo;
            fs.runTransaction(tx -> {
                DocumentSnapshot c = tx.get(counterRef());
                Long last = c.exists() ? c.getLong("last") : null;
                long next = Math.max(last == null ? 0L : last, floor);
                for (DocumentSnapshot d : missing) {
                    next++;
                    Map<String, Object> u = new HashMap<>();
                    u.put("matchNo", next);
                    u.put("matchNumber", "#" + next);
                    tx.update(d.getReference(), u);
                }
                tx.set(counterRef(), singleton("last", next));
                return null;
            }).addOnFailureListener(e -> backfillRan = false);
        }).addOnFailureListener(e -> backfillRan = false);
    }

    private static Map<String, Object> singleton(String k, Object v) {
        Map<String, Object> m = new HashMap<>();
        m.put(k, v);
        return m;
    }
}
