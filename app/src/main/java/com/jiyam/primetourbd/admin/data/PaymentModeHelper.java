package com.jiyam.primetourbd.admin.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.firestore.ListenerRegistration;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * payment_mode: "manual" → admin sees deposit/topup pending and pays from admin.
 * payment_mode: "auto"   → pending hidden; SMS Reader auto-approves.
 */
public final class PaymentModeHelper {
    private static final String PREF = "ptb_payment_mode";
    private static final String KEY = "mode";
    private static volatile String cachedMode = "manual";
    private static ListenerRegistration reg;
    private static final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();

    private PaymentModeHelper() {}

    public static void startListening(Context ctx) {
        if (reg != null) return;
        Context app = ctx.getApplicationContext();
        // seed cache from prefs
        cachedMode = app.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "manual");
        reg = FirebaseHelper.getAppSettingsDocumentRef()
                .addSnapshotListener((snap, e) -> {
                    if (snap != null && snap.exists()) {
                        String m = snap.getString("payment_mode");
                        if (m == null) m = snap.getString("paymentMode");
                        if (m == null && Boolean.TRUE.equals(snap.getBoolean("auto_payment"))) m = "auto";
                        if (m == null && Boolean.TRUE.equals(snap.getBoolean("autoPayment"))) m = "auto";
                        if (m == null || m.trim().isEmpty()) m = "manual";
                        String next = m.trim().toLowerCase();
                        boolean changed = !next.equalsIgnoreCase(cachedMode);
                        cachedMode = next;
                        app.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                                .edit().putString(KEY, cachedMode).apply();
                        if (changed) {
                            for (Runnable r : listeners) {
                                try { r.run(); } catch (Exception ignored) {}
                            }
                        }
                    }
                });
    }

    /** Called when Payment screen saves mode — refresh deposit lists immediately. */
    public static void setModeLocal(Context ctx, String mode) {
        if (mode == null || mode.trim().isEmpty()) return;
        String next = mode.trim().toLowerCase();
        boolean changed = !next.equalsIgnoreCase(cachedMode);
        cachedMode = next;
        if (ctx != null) {
            ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .edit().putString(KEY, cachedMode).apply();
        }
        if (changed) {
            for (Runnable r : listeners) {
                try { r.run(); } catch (Exception ignored) {}
            }
        }
    }

    public static void addListener(Runnable r) {
        if (r != null && !listeners.contains(r)) listeners.add(r);
    }

    public static void removeListener(Runnable r) {
        listeners.remove(r);
    }

    public static boolean isAuto(Context ctx) {
        if (cachedMode != null && !cachedMode.isEmpty()) {
            return "auto".equalsIgnoreCase(cachedMode);
        }
        if (ctx != null) {
            String m = ctx.getApplicationContext()
                    .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getString(KEY, "manual");
            return "auto".equalsIgnoreCase(m);
        }
        return false;
    }

    public static boolean isManual(Context ctx) {
        return !isAuto(ctx);
    }

    public static String modeLabel(Context ctx) {
        return isAuto(ctx) ? "Auto Payment (SMS)" : "Manual Payment";
    }
}
