package com.jiyam.primetourbd.admin.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.AdminModel;
import com.jiyam.primetourbd.admin.ui.dashboard.DashboardActivity;

public class AdminLoginActivity extends AppCompatActivity {

    private EditText etEmail, etPassword;
    private FrameLayout btnLogin;
    private TextView tvBtnText;
    private ProgressBar progressBar;
    private ImageView ivTogglePassword;
    private boolean isPasswordVisible = false;

    private static final String OWNER_EMAIL = "mafiaarif293@gmail.com";
    private static final String OWNER_UID = "tgME8iWu9oXPoFOwtgQbsp2GUbz2";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_login);

        initViews();
        setupListeners();
        checkExistingSession();
    }

    private void initViews() {
        etEmail = findViewById(R.id.etAdminEmail);
        etPassword = findViewById(R.id.etAdminPassword);
        btnLogin = findViewById(R.id.btnLoginAdmin);
        tvBtnText = findViewById(R.id.tvLoginBtnText);
        progressBar = findViewById(R.id.progressBarLogin);
        ivTogglePassword = findViewById(R.id.ivTogglePassword);
    }

    private void setupListeners() {
        ivTogglePassword.setOnClickListener(v -> {
            isPasswordVisible = !isPasswordVisible;
            if (isPasswordVisible) {
                etPassword.setInputType(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            etPassword.setSelection(etPassword.getText().length());
        });

        btnLogin.setOnClickListener(v -> performLogin());

        // PIN login removed — only Email + Password is used
        View pinBtn = findViewById(R.id.btnSwitchToPin);
        if (pinBtn != null) pinBtn.setVisibility(View.GONE);
    }

    private void checkExistingSession() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null && AdminSession.isLoggedIn(this)) {
            // Already logged in, verify permissions from Firestore
            FirebaseHelper.getAdminsFirestoreRef().document(currentUser.getUid()).get()
                    .addOnSuccessListener(doc -> {
                        if (doc != null && AdminSession.isRealAdminDoc(doc)) {
                            AdminModel admin = doc.toObject(AdminModel.class);
                        if (admin != null) admin = normalizeAdminFromDoc(doc, admin);
                            if (admin != null && admin.isActive()) {
                                admin = normalizeAdminFromDoc(doc, admin);
                                AdminSession.saveSession(this, admin);
                                navigateToDashboard();
                                return;
                            }
                        }
                    });
        }
    }

    private void performLogin() {
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";

        if (email.isEmpty()) {
            etEmail.setError("Admin Email is required");
            etEmail.requestFocus();
            return;
        }

        if (password.isEmpty()) {
            etPassword.setError("Password is required");
            etPassword.requestFocus();
            return;
        }

        setLoading(true);

        FirebaseAuth auth = FirebaseAuth.getInstance();
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        verifyAdminPrivileges(user, email);
                    } else {
                        setLoading(false);
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Login failed: No user returned");
                    }
                })
                .addOnFailureListener(e -> {
                    // If login failed, check if account needs creation for initial owner
                    if (email.equalsIgnoreCase(OWNER_EMAIL)) {
                        auth.createUserWithEmailAndPassword(email, password)
                                .addOnSuccessListener(createResult -> {
                                    FirebaseUser newUser = createResult.getUser();
                                    if (newUser != null) {
                                        initializeOwner(newUser, email);
                                    }
                                })
                                .addOnFailureListener(createError -> {
                                    setLoading(false);
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Auth Error: " + e.getMessage());
                                });
                    } else {
                        setLoading(false);
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Authentication failed: " + e.getMessage());
                    }
                });
    }

    private void verifyAdminPrivileges(FirebaseUser user, String email) {
        String uid = user.getUid();

        FirebaseHelper.getAdminsFirestoreRef().document(uid).get(com.google.firebase.firestore.Source.SERVER)
                .addOnSuccessListener(doc -> {
                    if (doc != null && AdminSession.isRealAdminDoc(doc)) {
                        AdminModel admin = doc.toObject(AdminModel.class);
                        if (admin != null) admin = normalizeAdminFromDoc(doc, admin);
                        if (admin == null) admin = new AdminModel();
                        admin.setUid(uid);
                        admin.setEmail(email);

                        if (!admin.isActive()) {
                            setLoading(false);
                            FirebaseAuth.getInstance().signOut();
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Your admin account is suspended by the Owner.");
                            return;
                        }

                        AdminSession.saveSession(this, admin);
                        setLoading(false);
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Welcome " + admin.getDisplayName());
                        navigateToDashboard();
                    } else {
                        // Document doesn't exist yet: check if this is the designated Owner or first admin
                        checkIfOwnerOrFirstAdmin(user, email);
                    }
                })
                .addOnFailureListener(e -> {
                    // In case of permission/network error, still allow owner fallback
                    if (email.equalsIgnoreCase(OWNER_EMAIL) || uid.equals(OWNER_UID)) {
                        initializeOwner(user, email);
                    } else {
                        // Could not confirm this account is an approved admin -> never stay signed in
                        setLoading(false);
                        FirebaseAuth.getInstance().signOut();
                        showNotAdmin();
                    }
                });
    }

    private void checkIfOwnerOrFirstAdmin(FirebaseUser user, String email) {
        FirebaseHelper.getAdminsFirestoreRef().get()
                .addOnSuccessListener(querySnapshot -> {
                    // Only the designated Owner can bootstrap itself. Everyone else needs an
                    // admins/{uid} document created by the Owner (Admin Management).
                    boolean isDesignatedOwner = email.equalsIgnoreCase(OWNER_EMAIL) || user.getUid().equals(OWNER_UID);

                    if (isDesignatedOwner) {
                        initializeOwner(user, email);
                    } else {
                        setLoading(false);
                        FirebaseAuth.getInstance().signOut();
                        showNotAdmin();
                    }
                })
                .addOnFailureListener(e -> {
                    if (email.equalsIgnoreCase(OWNER_EMAIL)) {
                        initializeOwner(user, email);
                    } else {
                        setLoading(false);
                        FirebaseAuth.getInstance().signOut();
                        showNotAdmin();
                    }
                });
    }

    private void initializeOwner(FirebaseUser user, String email) {
        AdminModel owner = new AdminModel();
        owner.setUid(user.getUid());
        owner.setEmail(email);
        owner.setDisplayName("ADMIN PANEL");
        owner.setRole("OWNER");
        owner.setStatus("active");
        owner.setPermissions(AdminSession.ALL_PERMISSIONS);
        owner.setCategoryScope("ALL");
        owner.setCreatedAt(System.currentTimeMillis());
        owner.setUpdatedAt(System.currentTimeMillis());

        FirebaseHelper.getAdminsFirestoreRef().document(user.getUid()).set(owner)
                .addOnSuccessListener(aVoid -> {
                    AdminSession.saveSession(this, owner);
                    setLoading(false);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Owner Access Initialized: ADMIN PANEL");
                    navigateToDashboard();
                })
                .addOnFailureListener(e -> {
                    // Offline or local fallback
                    AdminSession.saveSession(this, owner);
                    setLoading(false);
                    navigateToDashboard();
                });
    }


    /** Fix empty/map-style permissions from Firestore so dashboard modules show. */
    private boolean userUidEqualsOwner(String uid) {
        return OWNER_UID != null && !OWNER_UID.isEmpty() && OWNER_UID.equals(uid);
    }

    private AdminModel normalizeAdminFromDoc(com.google.firebase.firestore.DocumentSnapshot doc, AdminModel admin) {
        if (admin == null) return null;
        if (admin.getUid() == null || admin.getUid().isEmpty()) {
            admin.setUid(doc.getId());
        }
        // Role
        String role = doc.getString("role");
        if (role != null && !role.trim().isEmpty()) admin.setRole(role);

        java.util.List<String> perms = new java.util.ArrayList<>();
        Object raw = doc.get("permissions");
        if (raw instanceof java.util.List) {
            for (Object o : (java.util.List<?>) raw) {
                if (o != null) perms.add(String.valueOf(o));
            }
        } else if (raw instanceof java.util.Map) {
            java.util.Map<?, ?> map = (java.util.Map<?, ?>) raw;
            for (java.util.Map.Entry<?, ?> e : map.entrySet()) {
                Object v = e.getValue();
                boolean on = v instanceof Boolean ? (Boolean) v
                        : v != null && !"false".equalsIgnoreCase(String.valueOf(v)) && !"0".equals(String.valueOf(v));
                if (on && e.getKey() != null) perms.add(String.valueOf(e.getKey()));
            }
        }
        // Boolean allPermissions flag
        Boolean allFlag = doc.getBoolean("allPermissions");
        if (allFlag == null) allFlag = doc.getBoolean("all_permissions");
        String email = admin.getEmail() != null ? admin.getEmail() : "";
        if (email.isEmpty() && doc.getString("email") != null) {
            email = doc.getString("email");
            admin.setEmail(email);
        }
        // Designated owner email always full access
        boolean designatedOwner = email.equalsIgnoreCase(OWNER_EMAIL)
                || (userUidEqualsOwner(doc.getId()));
        if (designatedOwner) {
            admin.setRole("OWNER");
            admin.setPermissions(new java.util.ArrayList<>(AdminSession.ALL_PERMISSIONS));
        } else if (admin.isOwner() || Boolean.TRUE.equals(allFlag)) {
            admin.setRole("OWNER");
            admin.setPermissions(new java.util.ArrayList<>(AdminSession.ALL_PERMISSIONS));
        } else {
            // Sub-admin: exact list only
            admin.setPermissions(perms);
        }
        return admin;
    }

    private void showNotAdmin() {
        if (isFinishing() || isDestroyed()) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("You are not an admin")
                .setMessage("এই একাউন্টকে এডমিন দেওয়া হয়নি। Owner এর কাছ থেকে এডমিন অ্যাক্সেস নিন।")
                .setPositiveButton("OK", null)
                .show();
    }

    private void setLoading(boolean loading) {
        btnLogin.setEnabled(!loading);
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvBtnText.setVisibility(loading ? View.GONE : View.VISIBLE);
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(AdminLoginActivity.this, DashboardActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
