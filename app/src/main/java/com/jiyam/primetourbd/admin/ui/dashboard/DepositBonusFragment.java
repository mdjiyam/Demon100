package com.jiyam.primetourbd.admin.ui.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.ui.PtbToast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Admin > Deposit Bonus: "deposit ৳X  ->  bonus ৳Y" rules. */
public class DepositBonusFragment extends Fragment {

    private LinearLayout bonusList;
    private TextView tvEmpty;
    private ListenerRegistration listener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        View v = inflater.inflate(R.layout.fragment_deposit_bonus, container, false);
        bonusList = v.findViewById(R.id.bonusList);
        tvEmpty = v.findViewById(R.id.tvBonusEmpty);
        v.findViewById(R.id.btnBackBonus).setOnClickListener(x -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) getParentFragmentManager().popBackStack();
            else requireActivity().onBackPressed();
        });
        v.findViewById(R.id.btnAddBonus).setOnClickListener(x -> showDialog(null));

        listener = FirebaseHelper.getFirestore().collection("deposit_bonuses")
                .addSnapshotListener((snap, err) -> {
                    if (!isAdded() || snap == null) return;
                    render(new ArrayList<>(snap.getDocuments()));
                });
        return v;
    }

    private static String money(double d) {
        return d == Math.floor(d) ? String.format(Locale.US, "%d", (long) d) : String.format(Locale.US, "%.2f", d);
    }

    private void render(List<DocumentSnapshot> docs) {
        Collections.sort(docs, (a, b) -> Double.compare(num(a, "amount"), num(b, "amount")));
        bonusList.removeAllViews();
        tvEmpty.setVisibility(docs.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inf = LayoutInflater.from(requireContext());
        for (DocumentSnapshot d : docs) {
            View row = inf.inflate(R.layout.item_deposit_bonus, bonusList, false);
            ((TextView) row.findViewById(R.id.tvBonusAmount)).setText("৳" + money(num(d, "amount")) + " deposit");
            ((TextView) row.findViewById(R.id.tvBonusGet)).setText("Bonus ৳" + money(num(d, "bonus")));
            SwitchMaterial sw = row.findViewById(R.id.swBonusActive);
            sw.setSaveEnabled(false);
            Boolean act = d.getBoolean("active");
            sw.setChecked(act == null || act);
            sw.setOnCheckedChangeListener((b, on) -> {
                if (!b.isPressed()) return;
                d.getReference().update("active", on)
                        .addOnSuccessListener(x -> PtbToast.show(requireContext(), on ? "Bonus enabled successfully" : "Bonus turned off successfully"))
                        .addOnFailureListener(e -> PtbToast.show(requireContext(), "Failed: " + e.getMessage()));
            });
            row.findViewById(R.id.btnBonusEdit).setOnClickListener(x -> showDialog(d));
            row.findViewById(R.id.btnBonusDelete).setOnClickListener(x ->
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle("Delete bonus?")
                            .setMessage("৳" + money(num(d, "amount")) + " → ৳" + money(num(d, "bonus")) + " bonus will be removed.")
                            .setPositiveButton("Delete", (dlg, w) -> d.getReference().delete()
                                    .addOnSuccessListener(r -> PtbToast.show(requireContext(), "Bonus deleted successfully"))
                                    .addOnFailureListener(e -> PtbToast.show(requireContext(), "Failed: " + e.getMessage())))
                            .setNegativeButton("Cancel", null)
                            .show());
            bonusList.addView(row);
        }
    }

    private static double num(DocumentSnapshot d, String k) {
        Double v = d.getDouble(k);
        return v == null ? 0 : v;
    }

    private void showDialog(@Nullable DocumentSnapshot existing) {
        View dv = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_deposit_bonus, null);
        TextInputEditText etDep = dv.findViewById(R.id.etBonusDeposit);
        TextInputEditText etBon = dv.findViewById(R.id.etBonusAmount);
        ((TextView) dv.findViewById(R.id.tvBonusDialogTitle)).setText(existing == null ? "Add Bonus" : "Edit Bonus");
        if (existing != null) {
            etDep.setText(money(num(existing, "amount")));
            etBon.setText(money(num(existing, "bonus")));
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setView(dv)
                .setPositiveButton("Save", (dlg, w) -> {
                    double dep, bon;
                    try {
                        dep = Double.parseDouble(String.valueOf(etDep.getText()).trim());
                        bon = Double.parseDouble(String.valueOf(etBon.getText()).trim());
                    } catch (Exception e) {
                        PtbToast.show(requireContext(), "Enter valid amounts");
                        return;
                    }
                    if (dep <= 0 || bon <= 0) {
                        PtbToast.show(requireContext(), "Amounts must be more than 0");
                        return;
                    }
                    Map<String, Object> m = new HashMap<>();
                    m.put("amount", dep);
                    m.put("bonus", bon);
                    if (existing == null) {
                        m.put("active", true);
                        m.put("createdAt", System.currentTimeMillis());
                        FirebaseHelper.getFirestore().collection("deposit_bonuses").add(m)
                                .addOnSuccessListener(r -> PtbToast.show(requireContext(), "Bonus added successfully"))
                                .addOnFailureListener(e -> PtbToast.show(requireContext(), "Failed: " + e.getMessage()));
                    } else {
                        existing.getReference().update(m)
                                .addOnSuccessListener(r -> PtbToast.show(requireContext(), "Bonus updated successfully"))
                                .addOnFailureListener(e -> PtbToast.show(requireContext(), "Failed: " + e.getMessage()));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (listener != null) listener.remove();
    }
}
