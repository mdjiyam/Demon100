package com.jiyam.primetourbd.admin.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import java.util.HashMap;
import java.util.Map;

/**
 * Admin only needs to enter:
 * 1) Current (old) version name
 * 2) New version name
 * 3) Download link
 * Optional: Force update on/off
 */
public class UpdateFragment extends Fragment {

    private TextView tvStatusBanner;
    private TextInputEditText etCurrentVersion;
    private TextInputEditText etNewVersion;
    private TextInputEditText etUpdateApkUrl;
    private TextInputEditText etUpdateNote;
    private MaterialSwitch switchForceUpdate;
    private MaterialSwitch switchMaintenanceMode;
    private boolean revertingMaintenance = false;
    private MaterialSwitch switchWelcomeNotice;
    private TextInputEditText etWelcomeTitle;
    private TextInputEditText etWelcomeBody;

    private ListenerRegistration updateListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_update, container, false);
        initViews(view);
        setupListeners(view);
        fetchUpdateConfig();
        return view;
    }

    private void initViews(View view) {
        tvStatusBanner = view.findViewById(R.id.tvCurrentUpdateStatusBanner);
        etCurrentVersion = view.findViewById(R.id.etCurrentVersion);
        etNewVersion = view.findViewById(R.id.etNewVersion);
        etUpdateApkUrl = view.findViewById(R.id.etUpdateApkUrl);
        etUpdateNote = view.findViewById(R.id.etUpdateNote);
        switchForceUpdate = view.findViewById(R.id.switchForceUpdate);
        switchMaintenanceMode = view.findViewById(R.id.switchMaintenanceMode);
        switchWelcomeNotice = view.findViewById(R.id.switchWelcomeNotice);
        etWelcomeTitle = view.findViewById(R.id.etWelcomeTitle);
        etWelcomeBody = view.findViewById(R.id.etWelcomeBody);
    }

    private void setupListeners(View view) {
        View btnBack = view.findViewById(R.id.btnBackUpdate);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                    getParentFragmentManager().popBackStack();
                } else {
                    requireActivity().onBackPressed();
                }
            });
        }

        View btnPublish = view.findViewById(R.id.btnPublishUpdate);
        if (btnPublish != null) {
            btnPublish.setOnClickListener(v -> publishUpdate(true));
        }

        View btnOff = view.findViewById(R.id.btnTurnOffUpdate);
        if (btnOff != null) {
            btnOff.setOnClickListener(v -> publishUpdate(false));
        }

        View btnWelcome = view.findViewById(R.id.btnPublishWelcome);
        if (btnWelcome != null) {
            btnWelcome.setOnClickListener(v -> publishWelcomeNotice(true));
        }
        View btnWelcomeOff = view.findViewById(R.id.btnTurnOffWelcome);
        if (btnWelcomeOff != null) {
            btnWelcomeOff.setOnClickListener(v -> publishWelcomeNotice(false));
        }

        setupInstantSwitches();

        // Instant save when maintenance toggle changes
        if (switchMaintenanceMode != null) {
            switchMaintenanceMode.setSaveEnabled(false);
            if (switchForceUpdate != null) switchForceUpdate.setSaveEnabled(false);
            if (switchWelcomeNotice != null) switchWelcomeNotice.setSaveEnabled(false);
            switchMaintenanceMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (revertingMaintenance || !buttonView.isPressed()) return; // ignore programmatic set
                if (isChecked) {
                    com.jiyam.primetourbd.admin.ui.MaintenanceDialog.showActivate(requireContext(), () -> {
                        if (!isAdded()) return;
                        buttonView.post(() -> {
                            revertingMaintenance = true;
                            switchMaintenanceMode.setChecked(false);
                            revertingMaintenance = false;
                        });
                    });
                } else {
                    com.jiyam.primetourbd.admin.ui.MaintenanceDialog.turnOff(requireContext());
                }
            });
        }
    }

    /** Force Update + Welcome Notice switches save instantly (only when the admin taps them). */
    private void setupInstantSwitches() {
        if (switchForceUpdate != null) {
            switchForceUpdate.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (!buttonView.isPressed()) return; // ignore programmatic set from Firestore
                Map<String, Object> map = new HashMap<>();
                map.put("force_update", isChecked);
                map.put("updated_at", System.currentTimeMillis());
                FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                        .addOnSuccessListener(aVoid -> {
                            if (isAdded()) com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(),
                                    isChecked ? "Force Update ON" : "Force Update OFF");
                        })
                        .addOnFailureListener(e -> {
                            if (!isAdded()) return;
                            buttonView.setOnCheckedChangeListener(null);
                            ((android.widget.CompoundButton) buttonView).setChecked(!isChecked);
                            setupInstantSwitches();
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                        });
            });
        }
        if (switchWelcomeNotice != null) {
            switchWelcomeNotice.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (!buttonView.isPressed()) return;
                Map<String, Object> map = new HashMap<>();
                map.put("welcome_notice_enabled", isChecked);
                map.put("welcomeNoticeEnabled", isChecked);
                map.put("show_welcome_notice", isChecked);
                map.put("updated_at", System.currentTimeMillis());
                FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                        .addOnSuccessListener(aVoid -> {
                            if (isAdded()) com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(),
                                    isChecked ? "Welcome Notice ON" : "Welcome Notice OFF");
                        })
                        .addOnFailureListener(e -> {
                            if (!isAdded()) return;
                            buttonView.setOnCheckedChangeListener(null);
                            ((android.widget.CompoundButton) buttonView).setChecked(!isChecked);
                            setupInstantSwitches();
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                        });
            });
        }
    }

    /** Publish or turn off welcome notice. Publishing bumps version so all users see it again. */
    private void publishWelcomeNotice(boolean enable) {
        String title = etWelcomeTitle != null && etWelcomeTitle.getText() != null
                ? etWelcomeTitle.getText().toString().trim() : "";
        String body = etWelcomeBody != null && etWelcomeBody.getText() != null
                ? etWelcomeBody.getText().toString().trim() : "";
        boolean switchOn = switchWelcomeNotice != null && switchWelcomeNotice.isChecked();

        if (enable) {
            if (body.isEmpty()) {
                if (etWelcomeBody != null) {
                    etWelcomeBody.setError("Notice body required");
                    etWelcomeBody.requestFocus();
                }
                return;
            }
            if (title.isEmpty()) title = "WELCOME NOTICE";
        }

        Map<String, Object> map = new HashMap<>();
        map.put("welcome_notice_enabled", enable && (switchOn || enable));
        map.put("welcomeNoticeEnabled", enable && (switchOn || enable));
        map.put("show_welcome_notice", enable && (switchOn || enable));
        if (enable) {
            map.put("welcome_notice_enabled", true);
            map.put("welcomeNoticeEnabled", true);
            map.put("show_welcome_notice", true);
            map.put("welcome_notice_title", title);
            map.put("welcomeNoticeTitle", title);
            map.put("welcome_notice_body", body);
            map.put("welcomeNoticeBody", body);
            map.put("welcome_notice_button", "ACCEPT & PROCEED");
            // New version → every user sees popup again after Accept
            map.put("welcome_notice_version", System.currentTimeMillis());
            map.put("welcomeNoticeVersion", System.currentTimeMillis());
        } else {
            map.put("welcome_notice_enabled", false);
            map.put("welcomeNoticeEnabled", false);
            map.put("show_welcome_notice", false);
        }
        map.put("updated_at", System.currentTimeMillis());

        FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    if (isAdded()) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), enable ? "Welcome notice published!" : "Welcome notice turned off");
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                    }
                });
    }

    private void saveMaintenanceMode(boolean enabled) {
        Map<String, Object> map = new HashMap<>();
        map.put("maintenance_mode", enabled);
        map.put("maintenanceMode", enabled);
        map.put("app_under_maintenance", enabled);
        map.put("maintenance_message",
                "Our App is currently undergoing scheduled maintenance. We should be back shortly. Thank you for your patience.");
        map.put("updated_at", System.currentTimeMillis());
        FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    if (!isAdded()) return;
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), enabled ? "Maintenance ON — User app blocked"
                                    : "Maintenance OFF — User app open");
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                    }
                });
    }

    private void fetchUpdateConfig() {
        updateListener = FirebaseHelper.getAppSettingsDocumentRef()
                .addSnapshotListener((snapshot, error) -> {
                    if (!isAdded() || snapshot == null || !snapshot.exists()) return;

                    String current = snapshot.getString("current_version");
                    if (current == null) current = snapshot.getString("min_version");
                    if (current != null && etCurrentVersion != null) {
                        etCurrentVersion.setText(current);
                    }

                    String latest = snapshot.getString("latest_version");
                    if (latest == null) latest = snapshot.getString("new_version");
                    if (latest == null) latest = snapshot.getString("app_version");
                    if (latest != null && etNewVersion != null) {
                        etNewVersion.setText(latest);
                    }

                    String apk = snapshot.getString("apk_link");
                    if (apk == null) apk = snapshot.getString("update_url");
                    if (apk != null && etUpdateApkUrl != null) {
                        etUpdateApkUrl.setText(apk);
                    }

                    String note = snapshot.getString("update_note");
                    if (note != null && etUpdateNote != null && !etUpdateNote.hasFocus()) {
                        etUpdateNote.setText(note);
                    }

                    Boolean force = snapshot.getBoolean("force_update");
                    if (force != null && switchForceUpdate != null) {
                        switchForceUpdate.setChecked(force);
                    }

                    Boolean maint = snapshot.getBoolean("maintenance_mode");
                    if (maint == null) maint = snapshot.getBoolean("maintenanceMode");
                    if (maint == null) maint = snapshot.getBoolean("app_under_maintenance");
                    if (maint != null && switchMaintenanceMode != null) {
                        revertingMaintenance = true;
                        switchMaintenanceMode.setChecked(maint);
                        revertingMaintenance = false;
                    }

                    Boolean welcomeOn = snapshot.getBoolean("welcome_notice_enabled");
                    if (welcomeOn == null) welcomeOn = snapshot.getBoolean("welcomeNoticeEnabled");
                    if (welcomeOn == null) welcomeOn = snapshot.getBoolean("show_welcome_notice");
                    if (welcomeOn != null && switchWelcomeNotice != null) {
                        switchWelcomeNotice.setChecked(welcomeOn);
                    }
                    String wTitle = snapshot.getString("welcome_notice_title");
                    if (wTitle == null) wTitle = snapshot.getString("welcomeNoticeTitle");
                    if (wTitle != null && etWelcomeTitle != null) etWelcomeTitle.setText(wTitle);
                    String wBody = snapshot.getString("welcome_notice_body");
                    if (wBody == null) wBody = snapshot.getString("welcomeNoticeBody");
                    if (wBody != null && etWelcomeBody != null) etWelcomeBody.setText(wBody);

                    Boolean enabled = snapshot.getBoolean("update_enabled");
                    boolean isEnabled = enabled != null && enabled;
                    if (tvStatusBanner != null) {
                        if (isEnabled) {
                            tvStatusBanner.setText("Update Notice: ACTIVE (LIVE)");
                            tvStatusBanner.setTextColor(
                                    ContextCompat.getColor(requireContext(), R.color.success));
                        } else {
                            tvStatusBanner.setText("Update Notice: DISABLED");
                            tvStatusBanner.setTextColor(
                                    ContextCompat.getColor(requireContext(), R.color.text_muted));
                        }
                    }
                });
    }

    private void publishUpdate(boolean enableUpdate) {
        String currentVer = etCurrentVersion != null && etCurrentVersion.getText() != null
                ? etCurrentVersion.getText().toString().trim() : "";
        String newVer = etNewVersion != null && etNewVersion.getText() != null
                ? etNewVersion.getText().toString().trim() : "";
        String apk = etUpdateApkUrl != null && etUpdateApkUrl.getText() != null
                ? etUpdateApkUrl.getText().toString().trim() : "";
        boolean force = switchForceUpdate != null && switchForceUpdate.isChecked();
        boolean maintenance = switchMaintenanceMode != null && switchMaintenanceMode.isChecked();

        if (enableUpdate) {
            if (newVer.isEmpty()) {
                if (etNewVersion != null) {
                    etNewVersion.setError("New version required");
                    etNewVersion.requestFocus();
                }
                return;
            }
            if (apk.isEmpty()) {
                if (etUpdateApkUrl != null) {
                    etUpdateApkUrl.setError("Download link required");
                    etUpdateApkUrl.requestFocus();
                }
                return;
            }
        }

        Map<String, Object> map = new HashMap<>();
        // Current / old version
        map.put("current_version", currentVer);
        map.put("min_version", currentVer);
        // New / latest version
        map.put("latest_version", newVer);
        map.put("new_version", newVer);
        map.put("app_version", newVer);
        // Download link
        map.put("apk_link", apk);
        map.put("update_url", apk);
        // Flags
        map.put("force_update", force);
        map.put("update_enabled", enableUpdate);
        map.put("update_timestamp", System.currentTimeMillis());
        // Maintenance mode (blocks user app completely)
        map.put("maintenance_mode", maintenance);
        map.put("maintenanceMode", maintenance);
        map.put("app_under_maintenance", maintenance);
        // (maintenance title / message are set from the Maintenance dialog and are not overwritten here)
        // Simple title for user app (optional)
        map.put("update_title", "UPDATE AVAILABLE");
        map.put("update_message", "A new version is ready to install");
        map.put("update_note", etUpdateNote != null && etUpdateNote.getText() != null
                ? etUpdateNote.getText().toString().trim() : "");

        FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    if (!isAdded()) return;
                    String toast = enableUpdate
                            ? "Update published: " + currentVer + " → " + newVer
                            : "Update notice turned OFF";
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), toast);
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                    }
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (updateListener != null) {
            updateListener.remove();
            updateListener = null;
        }
    }
}
