package com.jiyam.primetourbd.admin.data;

import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * FCM HTTP v1 push sender (Legacy API not required).
 *
 * Firestore: app_config / fcm
 *   projectId   (string)  e.g. prime-tour-bd
 *   clientEmail (string)  service account email
 *   privateKey  (string)  full private_key from JSON (with -----BEGIN...-----)
 */
public final class FcmPushHelper {

    private static final String TAG = "FcmPushHelper";
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onDone(boolean ok, String message);
    }

    private FcmPushHelper() {}


    /** Push to all admin devices (topic ptb_admins + each admins/{uid}.fcmToken). */
    public static void sendToAdmins(String title, String body, Callback cb) {
        FirebaseFirestore.getInstance()
                .collection("app_config").document("fcm")
                .get()
                .addOnSuccessListener(snap -> {
                    final String projectId = str(snap, "projectId", "project_id");
                    final String clientEmail = str(snap, "clientEmail", "client_email");
                    final String privateKeyPem = str(snap, "privateKey", "private_key");
                    if (isEmpty(projectId) || isEmpty(clientEmail) || isEmpty(privateKeyPem)) {
                        done(cb, false, "app_config/fcm missing credentials");
                        return;
                    }
                    FirebaseFirestore.getInstance().collection("admins").get()
                            .addOnSuccessListener(qs -> {
                                List<String> tokens = new ArrayList<>();
                                if (qs != null) {
                                    for (QueryDocumentSnapshot doc : qs) {
                                        String st = doc.getString("status");
                                        if (st != null && !"active".equalsIgnoreCase(st)) continue;
                                        String tok = doc.getString("fcmToken");
                                        if (tok == null) tok = doc.getString("fcm_token");
                                        if (tok != null && !tok.isEmpty()) tokens.add(tok);
                                    }
                                }
                                EXEC.execute(() -> {
                                    try {
                                        String access = getAccessToken(clientEmail, privateKeyPem);
                                        // ONE message per device: distinct tokens, or the topic when there are none
                                        boolean topicOk = false;
                                        if (tokens.isEmpty()) {
                                            topicOk = sendV1(projectId, access,
                                                    topicMessageFor("ptb_admins", title, body));
                                        }
                                        int sent = 0;
                                        for (String token : new java.util.LinkedHashSet<>(tokens)) {
                                            if (sendV1(projectId, access, tokenMessage(title, body, token))) {
                                                sent++;
                                            }
                                        }
                                        final int n = sent;
                                        final boolean ok = topicOk || n > 0;
                                        done(cb, ok, ok ? ("Admin push ok topic=" + topicOk + " tokens=" + n)
                                                : "Admin push failed");
                                    } catch (Exception e) {
                                        Log.e(TAG, "sendToAdmins", e);
                                        done(cb, false, e.getMessage());
                                    }
                                });
                            })
                            .addOnFailureListener(e -> done(cb, false, e.getMessage()));
                })
                .addOnFailureListener(e -> done(cb, false, e.getMessage()));
    }

    private static JSONObject topicMessageFor(String topic, String title, String body) throws Exception {
        JSONObject message = new JSONObject();
        message.put("topic", topic);
        putNotifAndData(message, title, body);
        JSONObject root = new JSONObject();
        root.put("message", message);
        return root;
    }

    public static void sendPush(String title, String body, String targetUserId, Callback cb) {
        sendPush(title, body, targetUserId, null, cb);
    }

    /** notifId (the Firestore notification id) lets the user app drop any duplicate of the same push. */
    public static void sendPush(String title, String body, String targetUserId, String notifId, Callback cb) {
        FirebaseFirestore.getInstance()
                .collection("app_config").document("fcm")
                .get()
                .addOnSuccessListener(snap -> {
                    final String projectId = str(snap, "projectId", "project_id");
                    final String clientEmail = str(snap, "clientEmail", "client_email");
                    final String privateKeyPem = str(snap, "privateKey", "private_key");

                    if (isEmpty(projectId) || isEmpty(clientEmail) || isEmpty(privateKeyPem)) {
                        done(cb, false,
                                "Firestore app_config/fcm এ projectId, clientEmail, privateKey সেট করুন (Service Account JSON)।");
                        return;
                    }

                    if (targetUserId == null || targetUserId.isEmpty() || "all".equalsIgnoreCase(targetUserId)) {
                        // ONE message to the "all_users" topic: every device receives exactly one push
                        // (before, topic + every saved token were both sent, so users got 2-3 copies)
                        EXEC.execute(() -> {
                            try {
                                String access = getAccessToken(clientEmail, privateKeyPem);
                                boolean topicOk = sendV1(projectId, access, topicMessage(title, body, notifId));
                                done(cb, topicOk, topicOk ? "Push sent to all users" : "FCM topic send failed");
                            } catch (Exception e) {
                                Log.e(TAG, "send all failed", e);
                                done(cb, false, e.getMessage());
                            }
                        });
                    } else {
                        FirebaseFirestore.getInstance().collection("users").document(targetUserId)
                                .get()
                                .addOnSuccessListener(userSnap -> {
                                    String token = userSnap.getString("fcmToken");
                                    if (token == null) token = userSnap.getString("fcm_token");
                                    if (isEmpty(token)) {
                                        done(cb, false, "User has no fcmToken (open user app while logged in).");
                                        return;
                                    }
                                    final String t = token;
                                    EXEC.execute(() -> {
                                        try {
                                            String access = getAccessToken(clientEmail, privateKeyPem);
                                            boolean ok = sendV1(projectId, access, tokenMessage(title, body, t, notifId));
                                            done(cb, ok, ok ? "Push sent (V1)" : "FCM V1 send failed");
                                        } catch (Exception e) {
                                            Log.e(TAG, "send one failed", e);
                                            done(cb, false, e.getMessage());
                                        }
                                    });
                                })
                                .addOnFailureListener(e -> done(cb, false, e.getMessage()));
                    }
                })
                .addOnFailureListener(e -> done(cb, false, "Cannot load app_config/fcm: " + e.getMessage()));
    }

    /**
     * Push ONLY to the given users (e.g. players who joined a match). One message per distinct device
     * token, and one in-app notification (category "Matches") per user.
     */
    public static void sendToUsers(String title, String body, java.util.Collection<String> userIds,
                                   String matchId, Callback cb) {
        if (userIds == null || userIds.isEmpty()) {
            done(cb, false, "No joined players");
            return;
        }
        final List<String> uids = new ArrayList<>(new java.util.LinkedHashSet<>(userIds));
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("app_config").document("fcm").get().addOnSuccessListener(snap -> {
            final String projectId = str(snap, "projectId", "project_id");
            final String clientEmail = str(snap, "clientEmail", "client_email");
            final String privateKeyPem = str(snap, "privateKey", "private_key");
            if (isEmpty(projectId) || isEmpty(clientEmail) || isEmpty(privateKeyPem)) {
                done(cb, false, "app_config/fcm missing credentials");
                return;
            }
            final java.util.Set<String> tokens = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());
            final java.util.concurrent.atomic.AtomicInteger left = new java.util.concurrent.atomic.AtomicInteger(uids.size());
            final long now = System.currentTimeMillis();
            for (String uid : uids) {
                // in-app notification for this player only
                java.util.Map<String, Object> n = new java.util.HashMap<>();
                com.google.firebase.firestore.DocumentReference nref = db.collection("notifications").document();
                n.put("id", nref.getId());
                n.put("title", title);
                n.put("body", body);
                n.put("message", body);
                n.put("category", "Matches");
                n.put("audience", "user");
                n.put("targetUserId", uid);
                n.put("targetType", "specific");
                n.put("matchId", matchId);
                n.put("createdAt", now);
                n.put("timestamp", now);
                n.put("time", new java.util.Date().toString());
                nref.set(n);

                db.collection("users").document(uid).get().addOnCompleteListener(t -> {
                    if (t.isSuccessful() && t.getResult() != null) {
                        String tok = t.getResult().getString("fcmToken");
                        if (tok == null) tok = t.getResult().getString("fcm_token");
                        if (tok != null && !tok.isEmpty()) tokens.add(tok);
                    }
                    if (left.decrementAndGet() == 0) {
                        EXEC.execute(() -> {
                            try {
                                String access = getAccessToken(clientEmail, privateKeyPem);
                                int sent = 0;
                                for (String token : tokens) {
                                    JSONObject m = tokenMessage(title, body, token, "match_" + matchId + "_" + now);
                                    m.getJSONObject("message").getJSONObject("data").put("matchId", matchId);
                                    if (sendV1(projectId, access, m)) sent++;
                                }
                                final int s = sent;
                                done(cb, s > 0, "Push sent to " + s + " player device(s)");
                            } catch (Exception e) {
                                Log.e(TAG, "sendToUsers", e);
                                done(cb, false, e.getMessage());
                            }
                        });
                    }
                });
            }
        }).addOnFailureListener(e -> done(cb, false, e.getMessage()));
    }

    private static void done(Callback cb, boolean ok, String msg) {
        if (cb == null) return;
        MAIN.post(() -> cb.onDone(ok, msg != null ? msg : ""));
    }

    private static String str(DocumentSnapshot snap, String a, String b) {
        if (snap == null || !snap.exists()) return null;
        String v = snap.getString(a);
        if (v == null) v = snap.getString(b);
        return v != null ? v.trim() : null;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static JSONObject tokenMessage(String title, String body, String token) throws Exception {
        return tokenMessage(title, body, token, null);
    }

    private static JSONObject tokenMessage(String title, String body, String token, String notifId) throws Exception {
        JSONObject message = new JSONObject();
        message.put("token", token);
        putNotifAndData(message, title, body, notifId);
        JSONObject root = new JSONObject();
        root.put("message", message);
        return root;
    }

    private static JSONObject topicMessage(String title, String body, String notifId) throws Exception {
        JSONObject message = new JSONObject();
        message.put("topic", "all_users");
        putNotifAndData(message, title, body, notifId);
        JSONObject root = new JSONObject();
        root.put("message", message);
        return root;
    }

    private static void putNotifAndData(JSONObject message, String title, String body) throws Exception {
        putNotifAndData(message, title, body, null);
    }

    private static void putNotifAndData(JSONObject message, String title, String body, String notifId) throws Exception {
        JSONObject notification = new JSONObject();
        notification.put("title", title);
        notification.put("body", body);
        message.put("notification", notification);
        JSONObject data = new JSONObject();
        data.put("title", title);
        data.put("body", body);
        data.put("message", body);
        if (notifId != null && !notifId.isEmpty()) data.put("notificationId", notifId);
        message.put("data", data);
        // Heads-up / lock-screen style like Telegram
        JSONObject androidNotif = new JSONObject();
        androidNotif.put("channel_id", "prime_tour_bd_notifications");
        androidNotif.put("sound", "default");
        androidNotif.put("default_vibrate_timings", true);
        androidNotif.put("notification_priority", "PRIORITY_MAX");
        androidNotif.put("visibility", "PUBLIC");
        JSONObject android = new JSONObject();
        android.put("priority", "HIGH");
        android.put("notification", androidNotif);
        message.put("android", android);
    }

    private static boolean sendV1(String projectId, String accessToken, JSONObject payload) {
        HttpURLConnection conn = null;
        try {
            String urlStr = "https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send";
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(20000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Authorization", "Bearer " + accessToken);

            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            OutputStream os = conn.getOutputStream();
            os.write(bytes);
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                    StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            Log.d(TAG, "FCM V1 " + code + ": " + sb);
            return code >= 200 && code < 300;
        } catch (Exception e) {
            Log.e(TAG, "V1 post failed", e);
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Service-account JWT → OAuth access token */
    private static String getAccessToken(String clientEmail, String privateKeyPem) throws Exception {
        long now = System.currentTimeMillis() / 1000L;
        JSONObject header = new JSONObject();
        header.put("alg", "RS256");
        header.put("typ", "JWT");

        JSONObject claim = new JSONObject();
        claim.put("iss", clientEmail);
        claim.put("scope", SCOPE);
        claim.put("aud", TOKEN_URL);
        claim.put("iat", now);
        claim.put("exp", now + 3600);

        String h = b64Url(header.toString().getBytes(StandardCharsets.UTF_8));
        String c = b64Url(claim.toString().getBytes(StandardCharsets.UTF_8));
        String signingInput = h + "." + c;

        PrivateKey key = parsePrivateKey(privateKeyPem);
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(key);
        sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
        String signature = b64Url(sig.sign());
        String jwt = signingInput + "." + signature;

        // Exchange JWT for access token
        HttpURLConnection conn = (HttpURLConnection) new URL(TOKEN_URL).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        String form = "grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=" + jwt;
        byte[] formBytes = form.getBytes(StandardCharsets.UTF_8);
        conn.getOutputStream().write(formBytes);
        conn.getOutputStream().flush();

        int code = conn.getResponseCode();
        BufferedReader br = new BufferedReader(new InputStreamReader(
                code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();

        if (code < 200 || code >= 300) {
            throw new Exception("OAuth token error " + code + ": " + sb);
        }
        JSONObject json = new JSONObject(sb.toString());
        return json.getString("access_token");
    }

        private static PrivateKey parsePrivateKey(String pem) throws Exception {
        if (pem == null) throw new Exception("privateKey is null");
        String cleaned = pem.trim();
        // strip surrounding quotes if pasted with them
        if (cleaned.length() >= 2 && cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        // JSON style literal \n -> real newline
        cleaned = cleaned.replace("\\n", "\n").replace("\\r", "\n");
        cleaned = cleaned
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                .replace("-----END RSA PRIVATE KEY-----", "");
        // keep only base64 characters
        StringBuilder sb = new StringBuilder(cleaned.length());
        for (int i = 0; i < cleaned.length(); i++) {
            char ch = cleaned.charAt(i);
            if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')
                    || (ch >= '0' && ch <= '9') || ch == '+' || ch == '/' || ch == '=') {
                sb.append(ch);
            }
        }
        String b64 = sb.toString();
        if (b64.length() < 100) {
            throw new Exception("privateKey too short — paste FULL key from JSON (BEGIN to END)");
        }
        byte[] decoded;
        try {
            decoded = Base64.decode(b64, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            throw new Exception("bad base-64 — Firestore privateKey আবার JSON থেকে পেস্ট করুন");
        }
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
        return KeyFactory.getInstance("RSA").generatePrivate(spec);
    }

private static String b64Url(byte[] data) {
        return Base64.encodeToString(data, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }
}
