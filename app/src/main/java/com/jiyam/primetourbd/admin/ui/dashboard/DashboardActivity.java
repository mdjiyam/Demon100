package com.jiyam.primetourbd.admin.ui.dashboard;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.PaymentModeHelper;
import com.jiyam.primetourbd.admin.data.SmsRederBridge;

public class DashboardActivity extends AppCompatActivity {

    private View headerLayout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        com.jiyam.primetourbd.admin.data.AdminLog.init(this);
        PaymentModeHelper.startListening(this);
        SmsRederBridge.start(this);
        setContentView(R.layout.activity_dashboard);
        refreshAdminSessionFromFirestore();
        startAdminLiveListener();

        headerLayout = findViewById(R.id.headerLayout);

        // Bind Admin Profile in Header
        android.widget.TextView tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        android.widget.TextView tvHeaderRoleBadge = findViewById(R.id.tvHeaderRoleBadge);
        View layoutHeaderProfile = findViewById(R.id.layoutHeaderProfile);

        com.jiyam.primetourbd.admin.data.model.AdminModel currentAdmin = com.jiyam.primetourbd.admin.data.AdminSession.getSession(this);
        if (currentAdmin != null) {
            if (tvHeaderTitle != null) tvHeaderTitle.setText(currentAdmin.getDisplayName());
            if (tvHeaderRoleBadge != null) {
                tvHeaderRoleBadge.setText(currentAdmin.getRole());
                if (currentAdmin.isOwner()) {
                    tvHeaderRoleBadge.setBackgroundResource(R.drawable.bg_owner_badge);
                    tvHeaderRoleBadge.setTextColor(android.graphics.Color.parseColor("#F59E0B"));
                } else {
                    tvHeaderRoleBadge.setBackgroundResource(R.drawable.bg_admin_role_badge);
                    tvHeaderRoleBadge.setTextColor(android.graphics.Color.parseColor("#3B82F6"));
                }
            }
        }

        if (layoutHeaderProfile != null) {
            layoutHeaderProfile.setOnClickListener(v -> {
                if (com.jiyam.primetourbd.admin.data.AdminSession.isOwner(this)) {
                    startActivity(new Intent(DashboardActivity.this, com.jiyam.primetourbd.admin.ui.auth.AdminManagementActivity.class));
                }
            });
        }

        // Header logout button
        findViewById(R.id.btnLogout).setOnClickListener(v -> showLogoutDialog());

        // Header visibility automatically syncs with back stack:
        // Dashboard root -> header visible
        // Any sub-fragment (which has its own action bar) -> header hidden
        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            int backStackCount = getSupportFragmentManager().getBackStackEntryCount();
            if (headerLayout != null) {
                headerLayout.setVisibility(backStackCount > 0 ? View.GONE : View.VISIBLE);
            }
        });

        // Device hardware back button dispatcher
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
                    getSupportFragmentManager().popBackStack();
                } else {
                    showExitConfirmDialog();
                }
            }
        });

        // Load DashboardFragment by default
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragment_container, new DashboardFragment())
                    .commit();
        }
    }

    /**
     * Loads a fragment into the container with back stack history and smooth transition.
     */
    public void loadFragment(Fragment fragment) {
        if (fragment == null) return;
        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .setCustomAnimations(
                        R.anim.slide_in_right,
                        R.anim.slide_out_left,
                        R.anim.slide_in_left,
                        R.anim.slide_out_right
                )
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(fragment.getClass().getSimpleName())
                .commit();
    }

    /**
     * Pops top fragment from back stack or returns to dashboard
     */
    public void popBack() {
        if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
            getSupportFragmentManager().popBackStack();
        }
    }

    private void showExitConfirmDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Exit Admin Panel?")
                .setMessage("Are you sure you want to exit the application?")
                .setPositiveButton("Exit", (dialog, which) -> finish())
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Logout", (dialog, which) -> showLogoutDialog())
                .show();
    }

    private com.google.firebase.firestore.ListenerRegistration adminLive;
    private String lastPermKey = null;

    /**
     * Live watch on admins/{uid}: when the Owner grants / changes / removes permissions the panel
     * updates immediately (no more waiting minutes), and removed / suspended admins are kicked out.
     */
    private void startAdminLiveListener() {
        com.google.firebase.auth.FirebaseUser u = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;
        final String uid = u.getUid();
        final String email = u.getEmail() != null ? u.getEmail() : "";
        final boolean designatedOwner = com.jiyam.primetourbd.admin.data.AdminSession.isDesignatedOwner(uid, email);
        com.jiyam.primetourbd.admin.data.model.AdminModel cur =
                com.jiyam.primetourbd.admin.data.AdminSession.getSession(this);
        lastPermKey = cur == null ? null : permKey(cur);

        adminLive = com.jiyam.primetourbd.admin.data.FirebaseHelper.getAdminsFirestoreRef().document(uid)
                .addSnapshotListener((doc, err) -> {
                    if (err != null || doc == null || isFinishing() || isDestroyed()) return;
                    // A copy from the phone cache may be old; only trust server data for "removed"
                    if (doc.getMetadata().isFromCache() && !doc.exists()) return;
                    com.jiyam.primetourbd.admin.data.AdminSession.handleAdminDoc(
                            getApplicationContext(), doc, uid, email, designatedOwner, (allowed, message) -> {
                                if (isFinishing() || isDestroyed()) return;
                                if (!allowed) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, message);
                                    com.google.firebase.auth.FirebaseAuth.getInstance().signOut();
                                    Intent intent = new Intent(DashboardActivity.this,
                                            com.jiyam.primetourbd.admin.ui.auth.AdminLoginActivity.class);
                                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                    startActivity(intent);
                                    finish();
                                    return;
                                }
                                com.jiyam.primetourbd.admin.data.model.AdminModel now =
                                        com.jiyam.primetourbd.admin.data.AdminSession.getSession(this);
                                if (now == null) return;
                                String key = permKey(now);
                                if (lastPermKey != null && !key.equals(lastPermKey)
                                        && getSupportFragmentManager().getBackStackEntryCount() == 0) {
                                    getSupportFragmentManager().beginTransaction()
                                            .replace(R.id.fragment_container,
                                                    new com.jiyam.primetourbd.admin.ui.dashboard.DashboardFragment())
                                            .commitAllowingStateLoss();
                                }
                                lastPermKey = key;
                            });
                });
    }

    private static String permKey(com.jiyam.primetourbd.admin.data.model.AdminModel a) {
        java.util.List<String> p = new java.util.ArrayList<>(
                a.getPermissions() == null ? new java.util.ArrayList<String>() : a.getPermissions());
        java.util.Collections.sort(p);
        return a.getRole() + "|" + p;
    }

    @Override
    protected void onDestroy() {
        if (adminLive != null) adminLive.remove();
        super.onDestroy();
    }

    /**
     * Re-checks admin access on every open: only accounts approved by the Owner (admins/{uid}, active)
     * may stay. Also reloads permissions so module cards match Firestore.
     */
    private void refreshAdminSessionFromFirestore() {
        com.jiyam.primetourbd.admin.data.AdminSession.verifyAndRefresh(this, (allowed, message) -> {
            if (isFinishing() || isDestroyed()) return;
            if (!allowed) {
                if (message != null && !message.isEmpty()) {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, message);
                }
                com.jiyam.primetourbd.admin.data.AdminSession.clearSession(this);
                Intent intent = new Intent(DashboardActivity.this,
                        com.jiyam.primetourbd.admin.ui.auth.AdminLoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
                return;
            }
            com.jiyam.primetourbd.admin.data.model.AdminModel admin =
                    com.jiyam.primetourbd.admin.data.AdminSession.getSession(this);
            if (admin == null) return;
            // Reload dashboard fragment so cards appear with the latest permissions
            if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container,
                                new com.jiyam.primetourbd.admin.ui.dashboard.DashboardFragment())
                        .commitAllowingStateLoss();
            }
            android.widget.TextView tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
            android.widget.TextView tvHeaderRoleBadge = findViewById(R.id.tvHeaderRoleBadge);
            if (tvHeaderTitle != null) tvHeaderTitle.setText(admin.getDisplayName());
            if (tvHeaderRoleBadge != null) {
                tvHeaderRoleBadge.setText(admin.getRole());
                if (admin.isOwner()) {
                    tvHeaderRoleBadge.setBackgroundResource(R.drawable.bg_owner_badge);
                    tvHeaderRoleBadge.setTextColor(android.graphics.Color.parseColor("#F59E0B"));
                }
            }
        });
    }

    private void showLogoutDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Logout Admin Panel?")
                .setMessage("Are you sure you want to log out of the administration console?")
                .setPositiveButton("Logout", (dialog, which) -> {
                    com.jiyam.primetourbd.admin.data.AdminSession.clearSession(this);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Logged out successfully");
                    Intent intent = new Intent(DashboardActivity.this, com.jiyam.primetourbd.admin.ui.auth.AdminLoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}

