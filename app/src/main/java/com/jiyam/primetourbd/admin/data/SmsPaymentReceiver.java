package com.jiyam.primetourbd.admin.data;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.telephony.SmsMessage;
import android.util.Log;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto Payment: when payment_mode=auto, read merchant SMS (bKash/Nagad/Rocket)
 * and approve matching pending deposit / top-up (no admin request UI needed).
 */
public class SmsPaymentReceiver extends BroadcastReceiver {

    private static final String TAG = "SmsPayment";

    // Common BD wallet SMS amount patterns
    private static final Pattern AMOUNT_PATTERNS = Pattern.compile(
            "(?:Tk\\.?|BDT|৳)\\s*([0-9]+(?:\\.[0-9]+)?)|([0-9]+(?:\\.[0-9]+)?)\\s*(?:Tk\\.?|BDT|৳)|(?:amount|received|cash\\s*in)[^0-9]{0,12}([0-9]+(?:\\.[0-9]+)?)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TRX_PATTERNS = Pattern.compile(
            "(?:TrxID|TxnID|Transaction\\s*ID|TxId|TRX)[:\\s#]*([A-Za-z0-9]+)",
            Pattern.CASE_INSENSITIVE
    );

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) return;

        // Only in Auto Payment mode
        PaymentModeHelper.startListening(context);
        if (!PaymentModeHelper.isAuto(context)) {
            Log.d(TAG, "Manual mode — ignore SMS");
            return;
        }

        Bundle bundle = intent.getExtras();
        if (bundle == null) return;

        Object[] pdus = (Object[]) bundle.get("pdus");
        if (pdus == null || pdus.length == 0) return;

        StringBuilder body = new StringBuilder();
        String format = bundle.getString("format");
        for (Object pdu : pdus) {
            SmsMessage msg;
            try {
                if (format != null) {
                    msg = SmsMessage.createFromPdu((byte[]) pdu, format);
                } else {
                    msg = SmsMessage.createFromPdu((byte[]) pdu);
                }
            } catch (Exception e) {
                continue;
            }
            if (msg != null && msg.getMessageBody() != null) {
                body.append(msg.getMessageBody()).append('\n');
            }
        }
        String text = body.toString();
        if (text.isEmpty()) return;

        String lower = text.toLowerCase(Locale.US);
        boolean walletSms = lower.contains("bkash") || lower.contains("bKash".toLowerCase())
                || lower.contains("nagad") || lower.contains("rocket")
                || lower.contains("cash in") || lower.contains("received");
        if (!walletSms) {
            Log.d(TAG, "Not a wallet SMS");
            return;
        }

        Double amount = extractAmount(text);
        String trx = extractTrx(text);
        Log.d(TAG, "Parsed amount=" + amount + " trx=" + trx);

        if (amount == null || amount <= 0) return;

        tryAutoApprove(context, amount, trx, text);
    }

    private static Double extractAmount(String text) {
        Matcher m = AMOUNT_PATTERNS.matcher(text);
        if (m.find()) {
            for (int i = 1; i <= m.groupCount(); i++) {
                if (m.group(i) != null) {
                    try {
                        return Double.parseDouble(m.group(i));
                    } catch (Exception ignored) {}
                }
            }
        }
        return null;
    }

    private static String extractTrx(String text) {
        Matcher m = TRX_PATTERNS.matcher(text);
        if (m.find()) return m.group(1);
        return null;
    }

    private void tryAutoApprove(Context context, double amount, String trx, String smsBody) {
        // Deposits first, then topups
        FirebaseHelper.getDepositsFirestoreRef()
                .whereEqualTo("status", "pending")
                .get()
                .addOnSuccessListener(snap -> {
                    DocumentSnapshot match = findMatch(snap.getDocuments(), amount, trx);
                    if (match != null) {
                        approveDeposit(match, amount, trx, smsBody);
                    } else {
                        FirebaseHelper.getFirestore().collection("topupOrders")
                                .whereEqualTo("status", "pending")
                                .get()
                                .addOnSuccessListener(topSnap -> {
                                    DocumentSnapshot t = findMatch(topSnap.getDocuments(), amount, trx);
                                    if (t != null) approveTopup(t, amount, trx, smsBody);
                                })
                                .addOnFailureListener(e -> Log.e(TAG, "topup query", e));
                    }
                })
                .addOnFailureListener(e -> Log.e(TAG, "deposit query", e));
    }

    private DocumentSnapshot findMatch(java.util.List<? extends DocumentSnapshot> docs,
                                       double amount, String trx) {
        DocumentSnapshot best = null;
        for (DocumentSnapshot d : docs) {
            if (d == null || !d.exists()) continue;
            Double a = d.getDouble("amount");
            if (a == null) {
                Object o = d.get("amount");
                if (o instanceof Number) a = ((Number) o).doubleValue();
            }
            if (a == null) continue;
            if (Math.abs(a - amount) > 0.5) continue;

            String reqTrx = d.getString("transactionId");
            if (reqTrx == null) reqTrx = d.getString("trxId");
            if (reqTrx == null) reqTrx = d.getString("trx");
            if (trx != null && reqTrx != null && !reqTrx.isEmpty()) {
                if (trx.equalsIgnoreCase(reqTrx)) return d;
            }
            // amount-only match (first pending with same amount)
            if (best == null) best = d;
        }
        return best;
    }

    private void approveDeposit(DocumentSnapshot dep, double amount, String trx, String sms) {
        String uid = dep.getString("userId");
        if (uid == null) uid = dep.getString("uid");
        if (uid == null || uid.isEmpty()) return;

        Map<String, Object> depUpdates = new HashMap<>();
        depUpdates.put("status", "approved");
        depUpdates.put("approvedAt", System.currentTimeMillis());
        depUpdates.put("autoApproved", true);
        depUpdates.put("paymentMode", "auto");
        if (trx != null) depUpdates.put("smsTrxId", trx);
        depUpdates.put("smsSnippet", sms.length() > 180 ? sms.substring(0, 180) : sms);

        final String userId = uid;
        final double credit = amount;
        dep.getReference().set(depUpdates, SetOptions.merge())
                .addOnSuccessListener(a -> {
                    DocumentReference userRef = FirebaseHelper.getUsersFirestoreRef().document(userId);
                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        DocumentSnapshot u = transaction.get(userRef);
                        double bal = 0;
                        if (u.exists()) {
                            Double d = u.getDouble("depositBalance");
                            if (d == null) d = u.getDouble("deposit_balance");
                            if (d != null) bal = d;
                        }
                        Map<String, Object> up = new HashMap<>();
                        up.put("depositBalance", bal + credit);
                        up.put("deposit_balance", bal + credit);
                        transaction.set(userRef, up, SetOptions.merge());
                        return null;
                    }).addOnSuccessListener(x -> Log.i(TAG, "Auto deposit approved " + credit + " for " + userId))
                      .addOnFailureListener(e -> Log.e(TAG, "credit fail", e));
                });
    }

    private void approveTopup(DocumentSnapshot top, double amount, String trx, String sms) {
        String uid = top.getString("userId");
        if (uid == null) uid = top.getString("uid");
        if (uid == null || uid.isEmpty()) return;

        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "approved");
        updates.put("approvedAt", System.currentTimeMillis());
        updates.put("autoApproved", true);
        updates.put("paymentMode", "auto");
        if (trx != null) updates.put("smsTrxId", trx);
        updates.put("smsSnippet", sms.length() > 180 ? sms.substring(0, 180) : sms);

        final String userId = uid;
        final double credit = amount;
        top.getReference().set(updates, SetOptions.merge())
                .addOnSuccessListener(a -> {
                    DocumentReference userRef = FirebaseHelper.getUsersFirestoreRef().document(userId);
                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        DocumentSnapshot u = transaction.get(userRef);
                        double bal = 0;
                        if (u.exists()) {
                            Double d = u.getDouble("topupBalance");
                            if (d == null) d = u.getDouble("topup_balance");
                            if (d != null) bal = d;
                        }
                        Map<String, Object> up = new HashMap<>();
                        up.put("topupBalance", bal + credit);
                        up.put("topup_balance", bal + credit);
                        transaction.set(userRef, up, SetOptions.merge());
                        return null;
                    }).addOnSuccessListener(x -> Log.i(TAG, "Auto topup approved " + credit + " for " + userId))
                      .addOnFailureListener(e -> Log.e(TAG, "topup credit fail", e));
                });
    }
}
