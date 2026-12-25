package com.jiyam.primetourbd.admin.ui.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.PaymentModeHelper;
import com.jiyam.primetourbd.admin.data.SmsRederBridge;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;
import androidx.core.app.ActivityCompat;

import java.util.HashMap;
import java.util.Map;

/**
 * Home → Payment: Auto / Manual mode + bKash / Nagad / Rocket numbers (one category).
 */
public class PaymentFragment extends Fragment {

    private RadioGroup rgPaymentMode;
    private RadioButton rbAuto, rbManual;
    private TextInputEditText etBkash, etNagad, etRocket, etNotice;
    private com.google.android.material.switchmaterial.SwitchMaterial switchEnableAddMoney, switchEnableWithdraw;
    private com.google.android.material.switchmaterial.SwitchMaterial switchEnableBkash, switchEnableNagad, switchEnableRocket;
    private MaterialButton btnSavePayment;
    private ListenerRegistration settingsListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_payment, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (!com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(
                requireContext(), com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_PAYMENT)) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No Payment permission");
            if (getActivity() != null) getActivity().onBackPressed();
            return;
        }
        rgPaymentMode = view.findViewById(R.id.rgPaymentMode);
        rbAuto = view.findViewById(R.id.rbAutoPayment);
        rbManual = view.findViewById(R.id.rbManualPayment);
        etBkash = view.findViewById(R.id.etPayBkash);
        etNagad = view.findViewById(R.id.etPayNagad);
        etRocket = view.findViewById(R.id.etPayRocket);
        etNotice = view.findViewById(R.id.etPayNotice);
        switchEnableAddMoney = view.findViewById(R.id.switchEnableAddMoney);
        switchEnableWithdraw = view.findViewById(R.id.switchEnableWithdraw);
        switchEnableBkash = view.findViewById(R.id.switchEnableBkash);
        switchEnableNagad = view.findViewById(R.id.switchEnableNagad);
        switchEnableRocket = view.findViewById(R.id.switchEnableRocket);
        btnSavePayment = view.findViewById(R.id.btnSavePayment);

        view.findViewById(R.id.btnPaymentBack).setOnClickListener(v -> {
            if (getActivity() != null) getActivity().onBackPressed();
        });

        btnSavePayment.setOnClickListener(v -> savePayment());
        PaymentModeHelper.startListening(requireContext());
        listenSettings();

        View btnSms = view.findViewById(R.id.btnRequestSmsPermission);
        if (btnSms != null) {
            btnSms.setOnClickListener(v -> requestSmsPermissionsNow());
        }
        updateSmsPermissionUi(view);
        // If Auto already on, prompt once
        ensureSmsPermissionIfAuto();
    }

    private void listenSettings() {
        if (settingsListener != null) settingsListener.remove();
        settingsListener = FirebaseHelper.getAppSettingsDocumentRef()
                .addSnapshotListener((snap, e) -> {
                    if (!isAdded() || snap == null || !snap.exists()) return;
                    String mode = snap.getString("payment_mode");
                    if (mode == null) mode = snap.getString("paymentMode");
                    if (mode != null && mode.equalsIgnoreCase("auto")) {
                        if (rbAuto != null) rbAuto.setChecked(true);
                    } else {
                        if (rbManual != null) rbManual.setChecked(true);
                    }
                    String bkash = snap.getString("bkash_number");
                    if (bkash == null) bkash = snap.getString("bkashNumber");
                    String nagad = snap.getString("nagad_number");
                    if (nagad == null) nagad = snap.getString("nagadNumber");
                    String rocket = snap.getString("rocket_number");
                    if (rocket == null) rocket = snap.getString("rocketNumber");
                    if (etBkash != null && bkash != null) etBkash.setText(bkash);
                    if (etNagad != null && nagad != null) etNagad.setText(nagad);
                    if (etRocket != null && rocket != null) etRocket.setText(rocket);
                    String nt = snap.getString("add_money_notice");
                    if (nt == null) nt = snap.getString("addMoneyNotice");
                    if (etNotice != null && nt != null && !etNotice.hasFocus()) etNotice.setText(nt);
                    if (switchEnableAddMoney != null) switchEnableAddMoney.setChecked(boolVal(snap, true, "enable_add_money", "enableAddMoney", "add_money_enabled"));
                    if (switchEnableWithdraw != null) switchEnableWithdraw.setChecked(boolVal(snap, true, "enable_withdraw", "enableWithdraw", "withdraw_enabled"));
                    if (switchEnableBkash != null) switchEnableBkash.setChecked(boolVal(snap, true, "enable_bkash", "enableBkash", "bkash_enabled"));
                    if (switchEnableNagad != null) switchEnableNagad.setChecked(boolVal(snap, true, "enable_nagad", "enableNagad", "nagad_enabled"));
                    if (switchEnableRocket != null) switchEnableRocket.setChecked(boolVal(snap, true, "enable_rocket", "enableRocket", "rocket_enabled"));
                });
    }

    private void savePayment() {
        boolean auto = rbAuto != null && rbAuto.isChecked();
        String mode = auto ? "auto" : "manual";
        String bkash = etBkash != null && etBkash.getText() != null ? etBkash.getText().toString().trim() : "";
        String nagad = etNagad != null && etNagad.getText() != null ? etNagad.getText().toString().trim() : "";
        String rocket = etRocket != null && etRocket.getText() != null ? etRocket.getText().toString().trim() : "";

        Map<String, Object> map = new HashMap<>();
        map.put("payment_mode", mode);
        map.put("paymentMode", mode);
        map.put("auto_payment", auto);
        map.put("autoPayment", auto);
        map.put("bkash_number", bkash);
        map.put("bkashNumber", bkash);
        map.put("nagad_number", nagad);
        map.put("nagadNumber", nagad);
        map.put("rocket_number", rocket);
        map.put("rocketNumber", rocket);
        String noticeTxt = etNotice != null && etNotice.getText() != null ? etNotice.getText().toString().trim() : "";
        map.put("add_money_notice", noticeTxt);
        map.put("addMoneyNotice", noticeTxt);
        boolean enAdd = switchEnableAddMoney == null || switchEnableAddMoney.isChecked();
        boolean enWd = switchEnableWithdraw == null || switchEnableWithdraw.isChecked();
        boolean enB = switchEnableBkash == null || switchEnableBkash.isChecked();
        boolean enN = switchEnableNagad == null || switchEnableNagad.isChecked();
        boolean enR = switchEnableRocket == null || switchEnableRocket.isChecked();
        map.put("enable_add_money", enAdd);
        map.put("enableAddMoney", enAdd);
        map.put("enable_withdraw", enWd);
        map.put("enableWithdraw", enWd);
        map.put("enable_bkash", enB);
        map.put("enableBkash", enB);
        map.put("enable_nagad", enN);
        map.put("enableNagad", enN);
        map.put("enable_rocket", enR);
        map.put("enableRocket", enR);
        map.put("updated_at", System.currentTimeMillis());

        FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                .addOnSuccessListener(a -> {
                    PaymentModeHelper.setModeLocal(requireContext(), mode);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), auto
                                    ? "Auto Payment ON — pending request লুকাবে, SMS অটো"
                                    : "Manual Payment ON — pending request দেখাবে, Accept করতে পারবেন");
                    if (auto) {
                        ensureSmsPermissionIfAuto();
                        SmsRederBridge.start(requireContext());
                    } else {
                        SmsRederBridge.stop();
                    }
                })
                .addOnFailureListener(err -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + err.getMessage()));
    }


    private static boolean boolVal(com.google.firebase.firestore.DocumentSnapshot snap, boolean def, String... keys) {
        if (snap == null) return def;
        for (String k : keys) {
            Object v = snap.get(k);
            if (v instanceof Boolean) return (Boolean) v;
            if (v instanceof Number) return ((Number) v).intValue() != 0;
            if (v instanceof String) {
                String s = ((String) v).trim().toLowerCase();
                if (s.equals("true") || s.equals("1") || s.equals("on") || s.equals("yes")) return true;
                if (s.equals("false") || s.equals("0") || s.equals("off") || s.equals("no")) return false;
            }
        }
        return def;
    }

    private void ensureSmsPermissionIfAuto() {
        if (!isAdded()) return;
        if (!PaymentModeHelper.isAuto(requireContext())) return;
        if (!hasSmsPermission()) {
            requestSmsPermissionsNow();
        }
    }

    private boolean hasSmsPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestSmsPermissionsNow() {
        if (!isAdded()) return;
        requestPermissions(new String[]{
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_SMS
        }, 4401);
    }

    private void updateSmsPermissionUi(View root) {
        if (root == null || !isAdded()) return;
        android.widget.TextView tv = root.findViewById(R.id.tvSmsPermissionStatus);
        if (tv == null) return;
        if (hasSmsPermission()) {
            tv.setText("SMS Permission: GRANTED");
            tv.setTextColor(0xFF4CAF50);
        } else {
            tv.setText("SMS Permission: NOT GRANTED — Auto Payment / built-in SMS reader needs this. Tap button below, or Settings → Apps → ADMIN PANEL → Permissions → SMS.");
            tv.setTextColor(0xFFFF5252);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 4401) {
            boolean ok = hasSmsPermission();
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), ok ? "SMS permission granted" : "SMS permission denied — enable from App Settings");
            if (getView() != null) updateSmsPermissionUi(getView());
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() != null) updateSmsPermissionUi(getView());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (settingsListener != null) {
            settingsListener.remove();
            settingsListener = null;
        }
    }
}
