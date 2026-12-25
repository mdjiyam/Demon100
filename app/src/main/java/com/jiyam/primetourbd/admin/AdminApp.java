package com.jiyam.primetourbd.admin;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Map;

public class AdminApp extends Application {
    public static final String ADMIN_TOPIC = "ptb_admins";
    public static final String CHANNEL_ID = "ptb_admin_alerts";
    private static final String TAG = "AdminApp";

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            FirebaseDatabase.getInstance().setPersistenceEnabled(true);
        } catch (Exception ignored) {}
        createChannel();
        subscribeAdminTopic();
        FirebaseAuth.getInstance().addAuthStateListener(auth -> {
            if (auth.getCurrentUser() != null) {
                saveAdminFcmToken();
            }
        });
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Admin Alerts",
                    NotificationManager.IMPORTANCE_HIGH
            );
            ch.setDescription("Withdraw / Top-up / Deposit requests");
            ch.enableVibration(true);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    public static void subscribeAdminTopic() {
        FirebaseMessaging.getInstance().subscribeToTopic(ADMIN_TOPIC)
                .addOnSuccessListener(v -> Log.d(TAG, "Subscribed " + ADMIN_TOPIC))
                .addOnFailureListener(e -> Log.w(TAG, "Topic subscribe failed: " + e.getMessage()));
    }

    public static void saveAdminFcmToken() {
        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> {
                    if (token == null || token.isEmpty()) return;
                    String uid = FirebaseAuth.getInstance().getUid();
                    if (uid == null) return;
                    Map<String, Object> data = new HashMap<>();
                    data.put("fcmToken", token);
                    data.put("fcm_token", token);
                    data.put("fcmUpdatedAt", System.currentTimeMillis());
                    FirebaseFirestore.getInstance().collection("admins").document(uid)
                            .update(data)
                            .addOnSuccessListener(v -> Log.d(TAG, "Admin fcmToken saved"))
                            .addOnFailureListener(e -> Log.w(TAG, "Save token: " + e.getMessage()));
                });
    }
}
