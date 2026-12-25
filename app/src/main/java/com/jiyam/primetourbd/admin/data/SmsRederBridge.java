package com.jiyam.primetourbd.admin.data;

import android.content.Context;
import android.util.Log;

import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

/**
 * Bridge for external SMS Reader app (com.gameclubzone.smsreder).
 * That app writes parsed SMS to Realtime DB path: XNXANIKPAY/{txid}
 * fields: type (B/N/R), agent, amount, txid
 *
 * When payment_mode=auto, we listen here and approve matching pending
 * deposit / topupOrders in Firestore (admin request list not used).
 */
public final class SmsRederBridge {
    private static final String TAG = "SmsRederBridge";
    private static final String RTDB_PATH = "XNXANIKPAY";

    private static ChildEventListener childListener;
    private static DatabaseReference ref;

    private SmsRederBridge() {}

    public static void start(Context ctx) {
        PaymentModeHelper.startListening(ctx);
        if (!PaymentModeHelper.isAuto(ctx)) {
            stop();
            Log.d(TAG, "Manual mode — SMS Reader bridge off");
            return;
        }
        if (childListener != null) return;

        try {
            ref = FirebaseDatabase.getInstance().getReference(RTDB_PATH);
            childListener = new ChildEventListener() {
                @Override
                public void onChildAdded(DataSnapshot snapshot, String previousChildName) {
                    handlePaymentNode(snapshot);
                }

                @Override
                public void onChildChanged(DataSnapshot snapshot, String previousChildName) {
                    handlePaymentNode(snapshot);
                }

                @Override
                public void onChildRemoved(DataSnapshot snapshot) {}

                @Override
                public void onChildMoved(DataSnapshot snapshot, String previousChildName) {}

                @Override
                public void onCancelled(DatabaseError error) {
                    Log.e(TAG, "RTDB cancelled: " + error.getMessage());
                }
            };
            ref.addChildEventListener(childListener);
            Log.i(TAG, "Listening SMS Reader path " + RTDB_PATH);
        } catch (Exception e) {
            Log.e(TAG, "start failed", e);
        }
    }

    public static void stop() {
        try {
            if (ref != null && childListener != null) {
                ref.removeEventListener(childListener);
            }
        } catch (Exception ignored) {}
        childListener = null;
        ref = null;
    }

    private static void handlePaymentNode(DataSnapshot snapshot) {
        if (snapshot == null || !snapshot.exists()) return;
        // Already processed by admin bridge?
        if (Boolean.TRUE.equals(snapshot.child("processed").getValue(Boolean.class))) return;

        String txid = str(snapshot.child("txid").getValue());
        if (txid.isEmpty()) txid = snapshot.getKey() != null ? snapshot.getKey() : "";
        String amountStr = str(snapshot.child("amount").getValue());
        String agent = str(snapshot.child("agent").getValue());
        String type = str(snapshot.child("type").getValue());

        double amount;
        try {
            amount = Double.parseDouble(amountStr.replace(",", "").trim());
        } catch (Exception e) {
            return;
        }
        if (amount <= 0 || txid.isEmpty()) return;

        Log.d(TAG, "SMS payment txid=" + txid + " amount=" + amount + " type=" + type + " agent=" + agent);

        final String finalTxid = txid;
        final double finalAmount = amount;
        final String finalAgent = agent;

        // Auto mode: no admin deposit request — credit user by SMS sender phone (agent)
        // Fallback: match any old pending deposit/topup if exists
        creditByAgentPhone(finalAgent, finalAmount, finalTxid, snapshot.getRef(), () -> {
            FirebaseHelper.getDepositsFirestoreRef()
                    .whereEqualTo("status", "pending")
                    .get()
                    .addOnSuccessListener(snap -> {
                        DocumentSnapshot match = findMatch(snap.getDocuments(), finalAmount, finalTxid);
                        if (match != null) {
                            approveDeposit(match, finalAmount, finalTxid, snapshot.getRef());
                        } else {
                            FirebaseHelper.getFirestore().collection("topupOrders")
                                    .whereEqualTo("status", "pending")
                                    .get()
                                    .addOnSuccessListener(top -> {
                                        DocumentSnapshot t = findMatch(top.getDocuments(), finalAmount, finalTxid);
                                        if (t != null) {
                                            approveTopup(t, finalAmount, finalTxid, snapshot.getRef());
                                        }
                                    });
                        }
                    });
        });
    }

    /** Credit depositBalance of user whose phone matches SMS agent number. */
    private static void creditByAgentPhone(String agent, double amount, String trx,
                                           DatabaseReference rtdbNode, Runnable onNoUser) {
        if (agent == null || agent.trim().isEmpty()) {
            if (onNoUser != null) onNoUser.run();
            return;
        }
        String digits = agent.replaceAll("[^0-9]", "");
        // BD normalize: 01XXXXXXXXX
        if (digits.startsWith("880") && digits.length() >= 13) {
            digits = "0" + digits.substring(3);
        }
        final String phone = digits;
        final String phone88 = phone.startsWith("0") ? "88" + phone : phone;

        FirebaseHelper.getUsersFirestoreRef()
                .get()
                .addOnSuccessListener(users -> {
                    DocumentSnapshot found = null;
                    for (DocumentSnapshot u : users.getDocuments()) {
                        String p = u.getString("phone");
                        if (p == null) p = u.getString("mobile");
                        if (p == null) p = u.getString("number");
                        if (p == null) continue;
                        String pd = p.replaceAll("[^0-9]", "");
                        if (pd.startsWith("880") && pd.length() >= 13) pd = "0" + pd.substring(3);
                        if (pd.equals(phone) || pd.equals(phone88) || phone.endsWith(pd) || pd.endsWith(phone.length() >= 10 ? phone.substring(phone.length() - 10) : phone)) {
                            found = u;
                            break;
                        }
                    }
                    if (found == null) {
                        Log.d(TAG, "No user for agent phone " + agent);
                        if (onNoUser != null) onNoUser.run();
                        return;
                    }
                    final String userId = found.getId();
                    // Prevent double credit same trx
                    FirebaseHelper.getFirestore().collection("auto_sms_credits").document(trx)
                            .get()
                            .addOnSuccessListener(ex -> {
                                if (ex.exists()) {
                                    Log.d(TAG, "Trx already credited " + trx);
                                    markProcessed(rtdbNode);
                                    return;
                                }
                                FirebaseHelper.getFirestore().runTransaction(transaction -> {
                                    DocumentSnapshot u = transaction.get(
                                            FirebaseHelper.getUsersFirestoreRef().document(userId));
                                    double bal = 0;
                                    if (u.exists()) {
                                        Double d = u.getDouble("depositBalance");
                                        if (d == null) d = u.getDouble("deposit_balance");
                                        if (d != null) bal = d;
                                    }
                                    Map<String, Object> up = new HashMap<>();
                                    up.put("depositBalance", bal + amount);
                                    up.put("deposit_balance", bal + amount);
                                    transaction.set(FirebaseHelper.getUsersFirestoreRef().document(userId),
                                            up, SetOptions.merge());
                                    Map<String, Object> log = new HashMap<>();
                                    log.put("userId", userId);
                                    log.put("amount", amount);
                                    log.put("trx", trx);
                                    log.put("agent", agent);
                                    log.put("at", System.currentTimeMillis());
                                    transaction.set(
                                            FirebaseHelper.getFirestore().collection("auto_sms_credits").document(trx),
                                            log, SetOptions.merge());
                                    return null;
                                }).addOnSuccessListener(x -> {
                                    Log.i(TAG, "SMS auto credit " + amount + " -> " + userId + " trx=" + trx);
                                    markProcessed(rtdbNode);
                                }).addOnFailureListener(e -> Log.e(TAG, "credit fail", e));
                            });
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "users query", e);
                    if (onNoUser != null) onNoUser.run();
                });
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static DocumentSnapshot findMatch(java.util.List<? extends DocumentSnapshot> docs,
                                             double amount, String trx) {
        DocumentSnapshot amountOnly = null;
        for (DocumentSnapshot d : docs) {
            if (d == null || !d.exists()) continue;
            Double a = d.getDouble("amount");
            if (a == null && d.get("amount") instanceof Number) {
                a = ((Number) d.get("amount")).doubleValue();
            }
            if (a == null) continue;
            if (Math.abs(a - amount) > 0.51) continue;

            String reqTrx = d.getString("transactionId");
            if (reqTrx == null) reqTrx = d.getString("trxId");
            if (reqTrx == null) reqTrx = d.getString("trx");
            if (reqTrx == null) reqTrx = d.getString("txid");
            if (reqTrx != null && !reqTrx.isEmpty() && trx.equalsIgnoreCase(reqTrx.trim())) {
                return d;
            }
            if (amountOnly == null) amountOnly = d;
        }
        return amountOnly;
    }

    private static void approveDeposit(DocumentSnapshot dep, double amount, String trx,
                                       DatabaseReference rtdbNode) {
        String uid = dep.getString("userId");
        if (uid == null) uid = dep.getString("uid");
        if (uid == null || uid.isEmpty()) return;

        Map<String, Object> depUpdates = new HashMap<>();
        depUpdates.put("status", "approved");
        depUpdates.put("approvedAt", System.currentTimeMillis());
        depUpdates.put("autoApproved", true);
        depUpdates.put("paymentMode", "auto");
        depUpdates.put("smsTrxId", trx);
        depUpdates.put("source", "sms_reader");

        final String userId = uid;
        dep.getReference().set(depUpdates, SetOptions.merge())
                .addOnSuccessListener(a -> {
                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        DocumentSnapshot u = transaction.get(
                                FirebaseHelper.getUsersFirestoreRef().document(userId));
                        double bal = 0;
                        if (u.exists()) {
                            Double d = u.getDouble("depositBalance");
                            if (d == null) d = u.getDouble("deposit_balance");
                            if (d != null) bal = d;
                        }
                        Map<String, Object> up = new HashMap<>();
                        up.put("depositBalance", bal + amount);
                        up.put("deposit_balance", bal + amount);
                        transaction.set(FirebaseHelper.getUsersFirestoreRef().document(userId),
                                up, SetOptions.merge());
                        return null;
                    }).addOnSuccessListener(x -> {
                        Log.i(TAG, "Deposit auto via SMS Reader " + amount + " uid=" + userId);
                        markProcessed(rtdbNode);
                    });
                });
    }

    private static void approveTopup(DocumentSnapshot top, double amount, String trx,
                                     DatabaseReference rtdbNode) {
        String uid = top.getString("userId");
        if (uid == null) uid = top.getString("uid");
        if (uid == null || uid.isEmpty()) return;

        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "approved");
        updates.put("approvedAt", System.currentTimeMillis());
        updates.put("autoApproved", true);
        updates.put("paymentMode", "auto");
        updates.put("smsTrxId", trx);
        updates.put("source", "sms_reader");

        final String userId = uid;
        top.getReference().set(updates, SetOptions.merge())
                .addOnSuccessListener(a -> {
                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        DocumentSnapshot u = transaction.get(
                                FirebaseHelper.getUsersFirestoreRef().document(userId));
                        double bal = 0;
                        if (u.exists()) {
                            Double d = u.getDouble("topupBalance");
                            if (d == null) d = u.getDouble("topup_balance");
                            if (d != null) bal = d;
                        }
                        Map<String, Object> up = new HashMap<>();
                        up.put("topupBalance", bal + amount);
                        up.put("topup_balance", bal + amount);
                        transaction.set(FirebaseHelper.getUsersFirestoreRef().document(userId),
                                up, SetOptions.merge());
                        return null;
                    }).addOnSuccessListener(x -> {
                        Log.i(TAG, "Topup auto via SMS Reader " + amount + " uid=" + userId);
                        markProcessed(rtdbNode);
                    });
                });
    }

    private static void markProcessed(DatabaseReference rtdbNode) {
        if (rtdbNode == null) return;
        try {
            Map<String, Object> m = new HashMap<>();
            m.put("processed", true);
            m.put("processedAt", System.currentTimeMillis());
            rtdbNode.updateChildren(m);
        } catch (Exception e) {
            Log.e(TAG, "mark processed", e);
        }
    }
}
