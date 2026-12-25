package com.jiyam.primetourbd.admin.data;

import com.google.firebase.firestore.DocumentSnapshot;

/** Finds the Deposit Bonus rule (collection "deposit_bonuses") that matches a deposit amount. */
public final class DepositBonusHelper {
    public interface Callback { void onResult(double bonus); }

    private DepositBonusHelper() {}

    public static void find(double depositAmount, Callback cb) {
        FirebaseHelper.getFirestore().collection("deposit_bonuses").get()
                .addOnSuccessListener(snap -> {
                    double bonus = 0;
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Boolean active = d.getBoolean("active");
                        if (active != null && !active) continue;
                        Double amt = d.getDouble("amount");
                        Double b = d.getDouble("bonus");
                        if (amt == null || b == null) continue;
                        if (Math.abs(amt - depositAmount) < 0.001 && b > bonus) bonus = b;
                    }
                    cb.onResult(bonus);
                })
                .addOnFailureListener(e -> cb.onResult(0));
    }
}
