package com.jiyam.primetourbd.admin.ui.matches;

import androidx.annotation.NonNull;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One place for every match refund (single player or whole match, full or partial %).
 *
 * Refund amount = what the player REALLY paid for this match (joins.feePaid, summed over slots;
 * falls back to the match entry fee for old records) x percent / 100.
 * Money goes to the user's depositBalance (+ balance) and a "Match Refund" transaction is logged,
 * so it shows in the user's wallet history.
 */
public final class MatchRefundHelper {

    private MatchRefundHelper() {}

    public static final int[] DEFAULT_PERCENTS = {20, 40, 60, 50};

    public interface PercentsCallback { void onLoaded(int[] percents); }
    public interface PaidCallback { void onCollected(Map<String, Double> paidByUser, String error); }
    public interface Result { void onDone(int users, double total, String error); }
    public interface Done { void onDone(String error); }

    // ---------------------------------------------------------------- percents (App Settings)

    /** Reads refund_percent_1..4 from app_settings/config (defaults 20, 40, 60, 50). */
    public static void loadPercents(@NonNull PercentsCallback cb) {
        FirebaseHelper.getAppSettingsDocumentRef().get().addOnCompleteListener(t -> {
            int[] p = DEFAULT_PERCENTS.clone();
            try {
                if (t.isSuccessful() && t.getResult() != null) {
                    DocumentSnapshot s = t.getResult();
                    for (int i = 0; i < 4; i++) {
                        Object v = s.get("refund_percent_" + (i + 1));
                        if (v instanceof Number) {
                            int n = ((Number) v).intValue();
                            if (n > 0 && n <= 100) p[i] = n;
                        }
                    }
                }
            } catch (Exception ignored) { }
            cb.onLoaded(p);
        });
    }

    // ---------------------------------------------------------------- what did players pay?

    /**
     * userId -> total amount paid for this match. [onlyUid] null = every player.
     * Uses joins.feePaid; if a record has no feePaid the match entry fee is used.
     */
    public static void collectPaid(String matchId, double fallbackFee, String onlyUid, @NonNull PaidCallback cb) {
        FirebaseFirestore fs = FirebaseHelper.getFirestore();
        fs.collection("joins").whereEqualTo("matchId", matchId).get().addOnCompleteListener(t -> {
            if (!t.isSuccessful() || t.getResult() == null) {
                cb.onCollected(null, t.getException() != null ? t.getException().getMessage() : "Could not read joins");
                return;
            }
            Map<String, Double> paid = new LinkedHashMap<>();
            for (DocumentSnapshot d : t.getResult().getDocuments()) {
                String uid = d.getString("userId");
                if (uid == null || uid.isEmpty()) uid = d.getString("joinedBy");
                if (uid == null || uid.isEmpty()) continue;
                if (onlyUid != null && !onlyUid.equals(uid)) continue;
                Double fp = null;
                Object raw = d.get("feePaid");
                if (raw instanceof Number) fp = ((Number) raw).doubleValue();
                double amt = fp != null ? fp : fallbackFee;
                Double prev = paid.get(uid);
                paid.put(uid, (prev == null ? 0 : prev) + amt);
            }
            if (!paid.isEmpty() || fallbackFee <= 0) {
                cb.onCollected(paid, null);
                return;
            }
            // Fallback: participants collection (old matches without joins docs)
            FirebaseHelper.getMatchParticipantsFirestoreRef(matchId).get().addOnCompleteListener(t2 -> {
                Map<String, Double> p2 = new LinkedHashMap<>();
                if (t2.isSuccessful() && t2.getResult() != null) {
                    for (DocumentSnapshot d : t2.getResult().getDocuments()) {
                        String uid = d.getString("userId");
                        if (uid == null || uid.isEmpty()) uid = d.getString("uid");
                        if (uid == null || uid.isEmpty()) continue;
                        if (onlyUid != null && !onlyUid.equals(uid)) continue;
                        Double prev = p2.get(uid);
                        p2.put(uid, (prev == null ? 0 : prev) + fallbackFee);
                    }
                }
                cb.onCollected(p2, null);
            });
        });
    }

    public static double sum(Map<String, Double> m) {
        double s = 0;
        if (m != null) for (Double v : m.values()) if (v != null) s += v;
        return s;
    }

    public static double portion(double amount, int percent) {
        return Math.round(amount * percent) / 100.0;
    }

    public static String money(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.005) return String.format(Locale.US, "%.0f", v);
        return String.format(Locale.US, "%.2f", v);
    }

    // ---------------------------------------------------------------- paying the refund

    /** Credits percent% of every player's paid amount and logs a transaction for each. */
    public static void issueRefunds(String matchId, String matchTitle, Map<String, Double> paid,
                                    int percent, @NonNull Result cb) {
        FirebaseFirestore fs = FirebaseHelper.getFirestore();
        // read the match first (it may be deleted right after the refund) so history can show its mode/title
        final com.google.android.gms.tasks.Task<com.google.firebase.firestore.DocumentSnapshot> matchTask =
                FirebaseHelper.getMatchesFirestoreRef().document(matchId).get();
        // in-game names used when joining (joins are deleted right after a refund+delete)
        final com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> joinsTask =
                fs.collection("joins").whereEqualTo("matchId", matchId).get();
        List<WriteBatch> batches = new ArrayList<>();
        WriteBatch cur = fs.batch();
        int ops = 0, users = 0;
        double total = 0;
        long now = System.currentTimeMillis();
        String dateStr = new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
                .format(new java.util.Date(now));

        for (Map.Entry<String, Double> e : paid.entrySet()) {
            double amt = portion(e.getValue() == null ? 0 : e.getValue(), percent);
            if (amt <= 0) continue;
            DocumentReference userRef = FirebaseHelper.getUsersFirestoreRef().document(e.getKey());
            Map<String, Object> u = new HashMap<>();
            u.put("depositBalance", FieldValue.increment(amt));
            u.put("balance", FieldValue.increment(amt));
            cur.set(userRef, u, SetOptions.merge());

            DocumentReference txRef = FirebaseHelper.getTransactionsFirestoreRef().document();
            Map<String, Object> tx = new HashMap<>();
            tx.put("id", txRef.getId());
            tx.put("userId", e.getKey());
            tx.put("type", "Match Refund");
            tx.put("amount", amt);
            tx.put("status", "Success");
            tx.put("method", "Admin Refund");
            tx.put("note", "Refund " + percent + "% - " + (matchTitle == null ? matchId : matchTitle));
            tx.put("matchId", matchId);
            tx.put("date", dateStr);
            tx.put("createdAt", now);
            cur.set(txRef, tx);

            ops += 2;
            users++;
            total += amt;
            if (ops >= 400) {
                batches.add(cur);
                cur = fs.batch();
                ops = 0;
            }
        }
        if (ops > 0) batches.add(cur);
        if (batches.isEmpty()) {
            cb.onDone(0, 0, null);
            return;
        }
        final int fUsers = users;
        final double fTotal = total;
        commitSequential(batches, 0, err -> {
            if (err != null) { cb.onDone(fUsers, fTotal, err); return; }
            com.google.android.gms.tasks.Tasks.whenAllComplete(matchTask, joinsTask).addOnCompleteListener(tt -> {
                com.google.firebase.firestore.DocumentSnapshot md = matchTask.isSuccessful() ? matchTask.getResult() : null;
                Map<String, String> igns = new HashMap<>();
                if (joinsTask.isSuccessful() && joinsTask.getResult() != null) {
                    for (DocumentSnapshot jd : joinsTask.getResult().getDocuments()) {
                        String u = jd.getString("userId");
                        if (u == null || u.isEmpty()) u = jd.getString("joinedBy");
                        String ig = jd.getString("ign");
                        if (u == null || ig == null || ig.trim().isEmpty()) continue;
                        String prev = igns.get(u);
                        igns.put(u, prev == null ? ig.trim() : prev + ", " + ig.trim());
                    }
                }
                for (Map.Entry<String, Double> e : paid.entrySet()) {
                    double paidAmt = e.getValue() == null ? 0 : e.getValue();
                    double amt = portion(paidAmt, percent);
                    if (amt > 0) {
                        com.jiyam.primetourbd.admin.data.AdminLog.refund(matchId, matchTitle, md, e.getKey(), paidAmt, amt, percent, igns.get(e.getKey()));
                    }
                }
                cb.onDone(fUsers, fTotal, null);
            });
        });
    }

    private static void commitSequential(List<WriteBatch> batches, int i, Done done) {
        if (i >= batches.size()) {
            done.onDone(null);
            return;
        }
        batches.get(i).commit().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) {
                done.onDone(t.getException() != null ? t.getException().getMessage() : "Refund failed");
                return;
            }
            commitSequential(batches, i + 1, done);
        });
    }

    // ---------------------------------------------------------------- cleanup for a whole match

    /** Deletes every joins + participants doc of the match (the match doc itself is deleted by the caller). */
    public static void deleteMatchData(String matchId, @NonNull Done done) {
        FirebaseFirestore fs = FirebaseHelper.getFirestore();
        fs.collection("joins").whereEqualTo("matchId", matchId).get().addOnCompleteListener(t -> {
            List<DocumentReference> refs = new ArrayList<>();
            if (t.isSuccessful() && t.getResult() != null) {
                for (DocumentSnapshot d : t.getResult().getDocuments()) refs.add(d.getReference());
            }
            FirebaseHelper.getMatchParticipantsFirestoreRef(matchId).get().addOnCompleteListener(t2 -> {
                if (t2.isSuccessful() && t2.getResult() != null) {
                    for (DocumentSnapshot d : t2.getResult().getDocuments()) refs.add(d.getReference());
                }
                List<WriteBatch> batches = new ArrayList<>();
                WriteBatch cur = fs.batch();
                int ops = 0;
                for (DocumentReference r : refs) {
                    cur.delete(r);
                    if (++ops >= 400) {
                        batches.add(cur);
                        cur = fs.batch();
                        ops = 0;
                    }
                }
                if (ops > 0) batches.add(cur);
                commitSequential(batches, 0, done);
            });
        });
    }
}
