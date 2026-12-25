package com.jiyam.primetourbd.admin.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import java.util.HashMap;
import java.util.Map;

public class SettingsFragment extends Fragment {

    // General Info
    private TextInputEditText etAppName;
    private TextInputEditText etLogoUrl;
    private TextInputEditText etMarqueeNotice;
    private TextInputEditText etStartupPopupText;
    private MaterialSwitch switchEnablePopup;

    // Payment Info & Limits
    private TextInputEditText etBkashNumber;
    private TextInputEditText etNagadNumber;
    private TextInputEditText etRocketNumber;
    private TextInputEditText etMinAddMoney;
    private final TextInputEditText[] etRefundPercent = new TextInputEditText[4];
    private TextInputEditText etMinWithdraw;
    private TextInputEditText etWithdrawNotice;
    private TextInputEditText etSignupBonus;
    private TextInputEditText etWithdrawOpen, etWithdrawClose;
    private int withdrawOpenMin = 10 * 60, withdrawCloseMin = 23 * 60;

    // Visibility
    private MaterialSwitch switchShowParticipants;

    private ListenerRegistration settingsListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_settings, container, false);

        initViews(view);
        setupListeners(view);
        fetchSettings();

        return view;
    }

    private void initViews(View view) {
        etAppName = view.findViewById(R.id.etAppName);
        etLogoUrl = view.findViewById(R.id.etLogoUrl);
        etMarqueeNotice = view.findViewById(R.id.etMarqueeNotice);
        etStartupPopupText = view.findViewById(R.id.etStartupPopupText);
        switchEnablePopup = view.findViewById(R.id.switchEnablePopup);

        etBkashNumber = view.findViewById(R.id.etBkashNumber);
        etNagadNumber = view.findViewById(R.id.etNagadNumber);
        etRocketNumber = view.findViewById(R.id.etRocketNumber);
        etMinAddMoney = view.findViewById(R.id.etMinAddMoney);
        etRefundPercent[0] = view.findViewById(R.id.etRefundPercent1);
        etRefundPercent[1] = view.findViewById(R.id.etRefundPercent2);
        etRefundPercent[2] = view.findViewById(R.id.etRefundPercent3);
        etRefundPercent[3] = view.findViewById(R.id.etRefundPercent4);
        etMinWithdraw = view.findViewById(R.id.etMinWithdraw);
        etWithdrawNotice = view.findViewById(R.id.etWithdrawNotice);
        etSignupBonus = view.findViewById(R.id.etSignupBonus);
        etWithdrawOpen = view.findViewById(R.id.etWithdrawOpen);
        etWithdrawClose = view.findViewById(R.id.etWithdrawClose);
        etWithdrawOpen.setOnClickListener(v -> pickWithdrawTime(true));
        etWithdrawClose.setOnClickListener(v -> pickWithdrawTime(false));
        showWithdrawTimes();

        switchShowParticipants = view.findViewById(R.id.switchShowParticipants);
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnBackSettings).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        view.findViewById(R.id.btnSaveAppSettings).setOnClickListener(v -> saveSettings());
    }

    private void fetchSettings() {
        settingsListener = FirebaseHelper.getAppSettingsDocumentRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded() || snapshot == null || !snapshot.exists()) return;

            // 1. General Info & Notice / Marquee
            String appName = snapshot.getString("app_name");
            if (appName == null) appName = snapshot.getString("appName");
            if (appName != null) etAppName.setText(appName);

            String logoUrl = snapshot.getString("logo_url");
            if (logoUrl == null) logoUrl = snapshot.getString("logoUrl");
            if (logoUrl != null) etLogoUrl.setText(logoUrl);

            String notice = snapshot.getString("notice");
            if (notice == null) notice = snapshot.getString("marquee_notice");
            if (notice == null) notice = snapshot.getString("marquee");
            if (notice != null) etMarqueeNotice.setText(notice);

            String popupText = snapshot.getString("popup_text");
            if (popupText == null) popupText = snapshot.getString("startup_popup_text");
            if (popupText == null) popupText = snapshot.getString("popupText");
            if (popupText != null) etStartupPopupText.setText(popupText);

            Boolean showPopup = snapshot.getBoolean("show_popup");
            if (showPopup == null) showPopup = snapshot.getBoolean("enable_startup_popup");
            if (showPopup == null) showPopup = snapshot.getBoolean("enable_popup");
            if (showPopup != null) switchEnablePopup.setChecked(showPopup);

            // 2. Payment Info & Limits
            String bkash = snapshot.getString("bkash_number");
            if (bkash != null) etBkashNumber.setText(bkash);

            String nagad = snapshot.getString("nagad_number");
            if (nagad != null) etNagadNumber.setText(nagad);

            String rocket = snapshot.getString("rocket_number");
            if (rocket != null) etRocketNumber.setText(rocket);

            Double minAdd = snapshot.getDouble("min_add_money");
            if (minAdd != null) etMinAddMoney.setText(String.valueOf(minAdd));

            int[] defaults = {20, 40, 60, 50};
            for (int i = 0; i < 4; i++) {
                Object rp = snapshot.get("refund_percent_" + (i + 1));
                int val = rp instanceof Number ? ((Number) rp).intValue() : defaults[i];
                if (etRefundPercent[i] != null) etRefundPercent[i].setText(String.valueOf(val));
            }

            Double minWithdraw = snapshot.getDouble("min_withdraw");
            if (minWithdraw != null) etMinWithdraw.setText(String.valueOf(minWithdraw));
            String wNotice = snapshot.getString("withdraw_notice");
            if (wNotice == null) wNotice = snapshot.getString("withdrawNotice");
            if (wNotice != null && etWithdrawNotice != null) etWithdrawNotice.setText(wNotice);

            Object sb = snapshot.get("signup_bonus");
            if (sb instanceof Number && etSignupBonus != null && !etSignupBonus.hasFocus()) {
                double v = ((Number) sb).doubleValue();
                etSignupBonus.setText(v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v));
            }

            Object wo = snapshot.get("withdraw_open_min");
            Object wc = snapshot.get("withdraw_close_min");
            if (wo instanceof Number) withdrawOpenMin = ((Number) wo).intValue();
            if (wc instanceof Number) withdrawCloseMin = ((Number) wc).intValue();
            showWithdrawTimes();

            // 3. Visibility
            Boolean showPart = snapshot.getBoolean("show_participants");
            if (showPart != null) switchShowParticipants.setChecked(showPart);
        });
    }

    private static String fmtMin(int min) {
        int h24 = (min / 60) % 24, m = min % 60;
        int h12 = h24 % 12 == 0 ? 12 : h24 % 12;
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, m, h24 >= 12 ? "PM" : "AM");
    }

    private void showWithdrawTimes() {
        if (etWithdrawOpen != null) etWithdrawOpen.setText(fmtMin(withdrawOpenMin));
        if (etWithdrawClose != null) etWithdrawClose.setText(fmtMin(withdrawCloseMin));
    }

    private void pickWithdrawTime(boolean open) {
        int cur = open ? withdrawOpenMin : withdrawCloseMin;
        com.google.android.material.timepicker.MaterialTimePicker tp =
                new com.google.android.material.timepicker.MaterialTimePicker.Builder()
                        .setTimeFormat(com.google.android.material.timepicker.TimeFormat.CLOCK_12H)
                        .setHour(cur / 60).setMinute(cur % 60)
                        .setTitleText(open ? "Withdraw opens at" : "Withdraw closes at")
                        .build();
        tp.addOnPositiveButtonClickListener(v -> {
            int mins = tp.getHour() * 60 + tp.getMinute();
            if (open) withdrawOpenMin = mins; else withdrawCloseMin = mins;
            showWithdrawTimes();
        });
        tp.show(getParentFragmentManager(), open ? "wd_open" : "wd_close");
    }

    private void saveSettings() {
        String appName = etAppName.getText() != null ? etAppName.getText().toString().trim() : "PRIME TOUR BD";
        String logoUrl = etLogoUrl.getText() != null ? etLogoUrl.getText().toString().trim() : "";
        String marquee = etMarqueeNotice.getText() != null ? etMarqueeNotice.getText().toString().trim() : "";
        String popupText = etStartupPopupText.getText() != null ? etStartupPopupText.getText().toString().trim() : "";
        boolean enablePopup = switchEnablePopup.isChecked();

        String bkash = etBkashNumber.getText() != null ? etBkashNumber.getText().toString().trim() : "";
        String nagad = etNagadNumber.getText() != null ? etNagadNumber.getText().toString().trim() : "";
        String rocket = etRocketNumber.getText() != null ? etRocketNumber.getText().toString().trim() : "";

        double minAdd = 50.0;
        double minWithdraw = 100.0;
        try { minAdd = Double.parseDouble(etMinAddMoney.getText().toString().trim()); } catch (Exception ignored) {}
        try { minWithdraw = Double.parseDouble(etMinWithdraw.getText().toString().trim()); } catch (Exception ignored) {}

        boolean showParticipants = switchShowParticipants.isChecked();

        Map<String, Object> map = new HashMap<>();
        // App Name
        map.put("app_name", appName);
        map.put("appName", appName);

        // Logo
        map.put("logo_url", logoUrl);
        map.put("logoUrl", logoUrl);

        // Notice / Marquee (EXACT: notice, backup: marquee_notice, marquee)
        map.put("notice", marquee);
        map.put("marquee_notice", marquee);
        map.put("marquee", marquee);

        // Popup Text (EXACT: popup_text, backup: startup_popup_text, popupText)
        map.put("popup_text", popupText);
        map.put("startup_popup_text", popupText);
        map.put("popupText", popupText);

        // Show Popup (EXACT: show_popup, backup: enable_startup_popup, enable_popup)
        map.put("show_popup", enablePopup);
        map.put("enable_startup_popup", enablePopup);
        map.put("enable_popup", enablePopup);

        // Payment Info & Limits
        map.put("bkash_number", bkash);
        map.put("nagad_number", nagad);
        map.put("rocket_number", rocket);
        map.put("min_add_money", minAdd);
        map.put("min_withdraw", minWithdraw);
        int[] rpDefaults = {20, 40, 60, 50};
        for (int i = 0; i < 4; i++) {
            int val = rpDefaults[i];
            try {
                if (etRefundPercent[i] != null && etRefundPercent[i].getText() != null) {
                    val = Integer.parseInt(etRefundPercent[i].getText().toString().trim());
                }
            } catch (Exception ignored) { }
            if (val < 1) val = 1;
            if (val > 100) val = 100;
            map.put("refund_percent_" + (i + 1), val);
        }
        if (etWithdrawNotice != null && etWithdrawNotice.getText() != null) {
            map.put("withdraw_notice", etWithdrawNotice.getText().toString().trim());
            map.put("withdrawNotice", etWithdrawNotice.getText().toString().trim());
        }


        // Withdraw open / close time (minutes after midnight, Bangladesh time)
        map.put("withdraw_open_min", withdrawOpenMin);
        map.put("withdraw_close_min", withdrawCloseMin);

        // Login / Signup bonus (0 = off)
        double signupBonus = 0;
        try { signupBonus = Double.parseDouble(etSignupBonus.getText().toString().trim()); } catch (Exception ignored) {}
        if (signupBonus < 0) signupBonus = 0;
        map.put("signup_bonus", signupBonus);

        // Visibility
        map.put("show_participants", showParticipants);
        map.put("updated_at", System.currentTimeMillis());

        FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "App settings saved successfully!"))
                .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (settingsListener != null) {
            settingsListener.remove();
        }
    }
}
