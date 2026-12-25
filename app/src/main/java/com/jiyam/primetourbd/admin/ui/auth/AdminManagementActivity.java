package com.jiyam.primetourbd.admin.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.AdminModel;
import com.jiyam.primetourbd.admin.data.model.Category;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminManagementActivity extends AppCompatActivity implements AdminAdapter.OnAdminActionListener {

    private TextView tvHeaderOwnerName;
    private EditText etAdminUid, etAdminName;
    private RadioGroup rgScope;
    private RadioButton rbScopeAll, rbScopeSpecific;
    private LinearLayout layoutSpecificCategoriesList;
    private RadioButton rbEditAll, rbEditSpecific;
    private RadioButton rbAssignAll, rbAssignSpecific;
    private View layoutAssignList;
    private LinearLayout layoutMatchEditFields;
    private final List<CheckBox> matchEditBoxes = new ArrayList<>();

    private CheckBox cbViewUsers, cbManageUsers, cbManageMatches, cbManageCategories;
    private CheckBox cbEditDeposit, cbEditTopupBal, cbEditWin;
    private CheckBox cbManagePayouts, cbManageWithdrawals, cbManageTopup, cbManageOrders;
    private CheckBox cbManageSettings, cbManageSupport, cbManageUpdate, cbManageSliders, cbAdminHistory, cbPushNotifications;
    private CheckBox cbManagePayment, cbViewAnalytics, cbAppMaintenance, cbDepositBonus;

    private RecyclerView rvAdmins;
    private AdminAdapter adapter;
    private ProgressBar pbLoading;
    private ListenerRegistration adminsListener;

    private final List<Category> availableCategories = new ArrayList<>();
    private final List<CheckBox> dynamicCategoryCheckBoxes = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_management);

        initViews();
        setupRecyclerView();
        loadCategoriesForScope();
        listenToAdmins();
    }

    private void initViews() {
        tvHeaderOwnerName = findViewById(R.id.tvHeaderOwnerName);
        AdminModel sessionAdmin = AdminSession.getSession(this);
        if (sessionAdmin != null) {
            tvHeaderOwnerName.setText(sessionAdmin.getDisplayName());
        }

        findViewById(R.id.btnBackToDashboard).setOnClickListener(v -> finish());
        findViewById(R.id.btnHeaderLogout).setOnClickListener(v -> showLogoutDialog());

        etAdminUid = findViewById(R.id.etNewAdminUid);
        etAdminName = findViewById(R.id.etNewAdminName);

        cbViewUsers = findViewById(R.id.cbViewUsers);
        cbManageUsers = findViewById(R.id.cbManageUsers);
        cbEditDeposit = findViewById(R.id.cbEditDeposit);
        cbEditTopupBal = findViewById(R.id.cbEditTopupBal);
        cbEditWin = findViewById(R.id.cbEditWin);
        cbManageMatches = findViewById(R.id.cbManageMatches);
        cbManageCategories = findViewById(R.id.cbManageCategories);
        cbManagePayouts = findViewById(R.id.cbManagePayouts);
        cbManageWithdrawals = findViewById(R.id.cbManageWithdrawals);
        cbManageTopup = findViewById(R.id.cbManageTopup);
        cbManageOrders = findViewById(R.id.cbManageOrders);
        cbManageSettings = findViewById(R.id.cbManageSettings);
        cbManageSupport = findViewById(R.id.cbManageSupport);
        cbManageUpdate = findViewById(R.id.cbManageUpdate);
        cbManageSliders = findViewById(R.id.cbManageSliders);
        cbAdminHistory = findViewById(R.id.cbAdminHistory);
        cbPushNotifications = findViewById(R.id.cbPushNotifications);
        cbManagePayment = findViewById(R.id.cbManagePayment);
        cbDepositBonus = findViewById(R.id.cbDepositBonus);
        cbViewAnalytics = findViewById(R.id.cbViewAnalytics);
        cbAppMaintenance = findViewById(R.id.cbAppMaintenance);

        rgScope = findViewById(R.id.rgCategoryScope);
        rbScopeAll = findViewById(R.id.rbScopeAll);
        rbScopeSpecific = findViewById(R.id.rbScopeSpecific);
        layoutSpecificCategoriesList = findViewById(R.id.layoutSpecificCategoriesList);

        rgScope.setOnCheckedChangeListener((group, checkedId) -> {
            boolean isSpecific = (checkedId == R.id.rbScopeSpecific);
            layoutSpecificCategoriesList.setVisibility(isSpecific ? View.VISIBLE : View.GONE);
        });

        // ASSIGN PERMISSIONS scope: All -> every permission, Specific -> list appears
        rbAssignAll = findViewById(R.id.rbAssignAll);
        rbAssignSpecific = findViewById(R.id.rbAssignSpecific);
        layoutAssignList = findViewById(R.id.layoutAssignList);
        ((RadioGroup) findViewById(R.id.rgAssignScope)).setOnCheckedChangeListener((group, checkedId) ->
                layoutAssignList.setVisibility(checkedId == R.id.rbAssignAll ? View.GONE : View.VISIBLE));

        // Match EDIT permission scope: All / Specific (+ one check box per match field)
        RadioGroup rgMatchEdit = findViewById(R.id.rgMatchEditScope);
        rbEditAll = findViewById(R.id.rbEditAll);
        rbEditSpecific = findViewById(R.id.rbEditSpecific);
        layoutMatchEditFields = findViewById(R.id.layoutMatchEditFields);
        final float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < AdminSession.MATCH_EDIT_KEYS.length; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(AdminSession.MATCH_EDIT_LABELS[i]);
            cb.setTag(AdminSession.MATCH_EDIT_KEYS[i]);
            cb.setTextColor(android.graphics.Color.WHITE);
            cb.setButtonDrawable(R.drawable.ptb_checkbox);
            cb.setPadding((int) (14 * d), 0, 0, 0);
            cb.setMinHeight((int) (52 * d));
            matchEditBoxes.add(cb);
            layoutMatchEditFields.addView(cb);
        }
        rgMatchEdit.setOnCheckedChangeListener((group, checkedId) ->
                layoutMatchEditFields.setVisibility(checkedId == R.id.rbEditAll ? View.GONE : View.VISIBLE));

        findViewById(R.id.btnGrantAdminAccess).setOnClickListener(v -> grantAdminAccess());

        rvAdmins = findViewById(R.id.rvApprovedAdmins);
        pbLoading = findViewById(R.id.pbLoadingAdmins);
    }

    private void setupRecyclerView() {
        adapter = new AdminAdapter(this, this);
        rvAdmins.setLayoutManager(new LinearLayoutManager(this));
        rvAdmins.setAdapter(adapter);
    }

    private void loadCategoriesForScope() {
        FirebaseHelper.getCategoriesFirestoreRef().get().addOnSuccessListener(snapshot -> {
            if (snapshot != null) {
                availableCategories.clear();
                dynamicCategoryCheckBoxes.clear();
                layoutSpecificCategoriesList.removeAllViews();

                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    Category cat = doc.toObject(Category.class);
                    if (cat == null) cat = new Category();
                    cat.setId(doc.getId());
                    availableCategories.add(cat);

                    CheckBox cb = new CheckBox(this);
                    cb.setText(cat.getName() + " (" + cat.getSection() + ")");
                    cb.setTag(cat.getId());
                    cb.setTextColor(android.graphics.Color.WHITE);
                    cb.setButtonDrawable(R.drawable.ptb_checkbox);
                    cb.setPadding((int) (14 * getResources().getDisplayMetrics().density), 0, 0, 0);
                    cb.setMinHeight((int) (52 * getResources().getDisplayMetrics().density));
                    dynamicCategoryCheckBoxes.add(cb);
                    layoutSpecificCategoriesList.addView(cb);
                }
            }
        });
    }

    private void listenToAdmins() {
        pbLoading.setVisibility(View.VISIBLE);
        adminsListener = FirebaseHelper.getAdminsFirestoreRef().addSnapshotListener((snapshot, error) -> {
            pbLoading.setVisibility(View.GONE);
            if (error != null) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Error: " + error.getMessage());
                return;
            }

            if (snapshot != null) {
                List<AdminModel> list = new ArrayList<>();
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    if (!com.jiyam.primetourbd.admin.data.AdminSession.isRealAdminDoc(doc)) continue; // hide leftover token-only docs
                    AdminModel admin = doc.toObject(AdminModel.class);
                    if (admin != null) {
                        admin.setUid(doc.getId());
                        list.add(admin);
                    }
                }

                // Sort: Owner first, then alphabetically
                Collections.sort(list, (a, b) -> {
                    if (a.isOwner() && !b.isOwner()) return -1;
                    if (!a.isOwner() && b.isOwner()) return 1;
                    return a.getDisplayName().compareToIgnoreCase(b.getDisplayName());
                });

                adapter.setAdmins(list);
            }
        });
    }

    private void grantAdminAccess() {
        String uid = etAdminUid.getText() != null ? etAdminUid.getText().toString().trim() : "";
        String name = etAdminName.getText() != null ? etAdminName.getText().toString().trim() : "";

        if (uid.isEmpty()) {
            etAdminUid.setError("Admin User UID is required");
            etAdminUid.requestFocus();
            return;
        }

        if (name.isEmpty()) {
            etAdminName.setError("Admin Display Name is required");
            etAdminName.requestFocus();
            return;
        }

        List<String> perms = new ArrayList<>();
        final boolean assignAll = rbAssignAll != null && rbAssignAll.isChecked();
        if (assignAll) {
            CheckBox[] every = {cbViewUsers, cbManageUsers, cbEditDeposit, cbEditTopupBal, cbEditWin, cbManageMatches,
                    cbManageCategories, cbManagePayouts, cbManageWithdrawals, cbManageTopup, cbManageOrders,
                    cbManageSettings, cbManageSupport, cbManageUpdate, cbManageSliders, cbAdminHistory, cbPushNotifications,
                    cbManagePayment, cbDepositBonus, cbViewAnalytics, cbAppMaintenance};
            for (CheckBox c : every) if (c != null) c.setChecked(true);
        }
        if (cbViewUsers.isChecked()) perms.add(AdminSession.PERM_VIEW_USERS);
        if (cbManageUsers.isChecked()) perms.add(AdminSession.PERM_MANAGE_USERS);
        if (cbEditDeposit != null && cbEditDeposit.isChecked()) perms.add(AdminSession.PERM_EDIT_DEPOSIT_BALANCE);
        if (cbEditTopupBal != null && cbEditTopupBal.isChecked()) perms.add(AdminSession.PERM_EDIT_TOPUP_BALANCE);
        if (cbEditWin != null && cbEditWin.isChecked()) perms.add(AdminSession.PERM_EDIT_WIN_BALANCE);
        if (cbManageMatches.isChecked()) perms.add(AdminSession.PERM_MANAGE_MATCHES);
        if (cbManageCategories.isChecked()) perms.add(AdminSession.PERM_MANAGE_CATEGORIES);
        if (cbManagePayouts.isChecked()) perms.add(AdminSession.PERM_MANAGE_PAYOUTS);
        if (cbManageWithdrawals.isChecked()) perms.add(AdminSession.PERM_MANAGE_WITHDRAWALS);
        if (cbManageTopup.isChecked()) perms.add(AdminSession.PERM_MANAGE_TOPUP);
        if (cbManageOrders.isChecked()) perms.add(AdminSession.PERM_MANAGE_ORDERS);
        if (cbManageSettings.isChecked()) perms.add(AdminSession.PERM_MANAGE_SETTINGS);
        if (cbManageSupport.isChecked()) perms.add(AdminSession.PERM_MANAGE_SUPPORT);
        if (cbManageUpdate.isChecked()) perms.add(AdminSession.PERM_MANAGE_UPDATE);
        if (cbManageSliders.isChecked()) perms.add(AdminSession.PERM_MANAGE_SLIDERS);
        if (cbAdminHistory.isChecked()) perms.add(AdminSession.PERM_ADMIN_HISTORY);
        if (cbPushNotifications.isChecked()) perms.add(AdminSession.PERM_PUSH_NOTIFICATIONS);
        if (cbManagePayment != null && cbManagePayment.isChecked()) perms.add(AdminSession.PERM_MANAGE_PAYMENT);
        if (cbDepositBonus != null && cbDepositBonus.isChecked()) perms.add(AdminSession.PERM_MANAGE_DEPOSIT_BONUS);
        if (cbViewAnalytics != null && cbViewAnalytics.isChecked()) perms.add(AdminSession.PERM_VIEW_ANALYTICS);
        if (cbAppMaintenance != null && cbAppMaintenance.isChecked()) perms.add(AdminSession.PERM_APP_MAINTENANCE);

        // Match edit permission: All -> match_edit_all, Specific -> only the ticked fields
        if (rbEditAll != null && rbEditAll.isChecked()) {
            perms.add(AdminSession.PERM_MATCH_EDIT_ALL);
        } else {
            for (CheckBox cb : matchEditBoxes) {
                if (cb.isChecked() && cb.getTag() != null) perms.add(cb.getTag().toString());
            }
        }

        String scope = rbScopeAll.isChecked() ? "ALL" : "SPECIFIC";
        List<String> assignedCats = new ArrayList<>();
        if ("SPECIFIC".equals(scope)) {
            for (CheckBox cb : dynamicCategoryCheckBoxes) {
                if (cb.isChecked() && cb.getTag() != null) {
                    assignedCats.add(cb.getTag().toString());
                }
            }
        }

        long now = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("displayName", name);
        data.put("role", "ADMIN");
        data.put("status", "active");
        data.put("permissions", perms);
        data.put("categoryScope", scope);
        data.put("assignedCategories", assignedCats);
        data.put("createdAt", now);
        data.put("updatedAt", now);

        FirebaseHelper.getAdminsFirestoreRef().document(uid).set(data)
                .addOnSuccessListener(aVoid -> {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Admin access granted to " + name);
                    etAdminUid.setText("");
                    etAdminName.setText("");
                    rbScopeAll.setChecked(true);
                    if (rbEditAll != null) rbEditAll.setChecked(true);
                    for (CheckBox ecb : matchEditBoxes) ecb.setChecked(false);
                    if (rbAssignAll != null) rbAssignAll.setChecked(true);
                    for (CheckBox cb : matchEditBoxes) cb.setChecked(false);
                })
                .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Failed: " + e.getMessage()));
    }

    @Override
    public void onEditPermissions(AdminModel admin) {
        if (admin.isOwner()) return;

        // Custom dialog to edit permissions for this admin
        String[] permLabels = {
                "View Users", "Manage Users (Ban / Delete)", "Edit User Balance", "Edit User Top-Up Balance", "Edit User Win Balance",
                "Manage Matches", "Manage Categories",
                "Manage Results & Payouts", "Manage Withdrawals", "Manage Top-Up Packages", "Manage Orders",
                "Manage App Settings", "Manage Support & Links", "Manage App Update", "Manage Sliders", "Admin History (View Activity)", "Push Notifications",
                "Payment System", "Deposit Bonus", "Analytics", "App Maintenance"
        };
        String[] permKeys = {
                AdminSession.PERM_VIEW_USERS, AdminSession.PERM_MANAGE_USERS, AdminSession.PERM_EDIT_DEPOSIT_BALANCE, AdminSession.PERM_EDIT_TOPUP_BALANCE, AdminSession.PERM_EDIT_WIN_BALANCE,
                AdminSession.PERM_MANAGE_MATCHES,
                AdminSession.PERM_MANAGE_CATEGORIES, AdminSession.PERM_MANAGE_PAYOUTS, AdminSession.PERM_MANAGE_WITHDRAWALS,
                AdminSession.PERM_MANAGE_TOPUP, AdminSession.PERM_MANAGE_ORDERS, AdminSession.PERM_MANAGE_SETTINGS,
                AdminSession.PERM_MANAGE_SUPPORT, AdminSession.PERM_MANAGE_UPDATE, AdminSession.PERM_MANAGE_SLIDERS, AdminSession.PERM_ADMIN_HISTORY,
                AdminSession.PERM_PUSH_NOTIFICATIONS,
                AdminSession.PERM_MANAGE_PAYMENT, AdminSession.PERM_MANAGE_DEPOSIT_BONUS, AdminSession.PERM_VIEW_ANALYTICS, AdminSession.PERM_APP_MAINTENANCE
        };

        boolean[] checkedItems = new boolean[permKeys.length];
        List<String> currentPerms = admin.getPermissions();
        for (int i = 0; i < permKeys.length; i++) {
            checkedItems[i] = currentPerms.contains(permKeys[i]);
        }

        final float dp = getResources().getDisplayMetrics().density;
        final android.widget.ScrollView scrollView = new android.widget.ScrollView(this);
        final android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding((int) (20 * dp), (int) (8 * dp), (int) (20 * dp), (int) (8 * dp));
        scrollView.addView(box);

        // ---- ASSIGN PERMISSIONS scope (All / Specific) ----
        android.widget.TextView assignTitle = new android.widget.TextView(this);
        assignTitle.setText("ASSIGN PERMISSIONS");
        assignTitle.setTextColor(0xFF8C86FF);
        assignTitle.setTextSize(13f);
        assignTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        assignTitle.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
        box.addView(assignTitle);

        final RadioGroup assignGroup = new RadioGroup(this);
        final android.widget.RadioButton rbAsAll = new android.widget.RadioButton(this);
        rbAsAll.setId(View.generateViewId());
        rbAsAll.setText("All (Every permission is granted)");
        final android.widget.RadioButton rbAsSpec = new android.widget.RadioButton(this);
        rbAsSpec.setId(View.generateViewId());
        rbAsSpec.setText("Specific (Choose which permissions to grant)");
        assignGroup.addView(rbAsAll);
        assignGroup.addView(rbAsSpec);
        box.addView(assignGroup);

        final android.widget.LinearLayout assignBox = new android.widget.LinearLayout(this);
        assignBox.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.addView(assignBox);
        boolean allGeneral = true;
        for (boolean b : checkedItems) if (!b) { allGeneral = false; break; }
        final boolean hadAssignAll = allGeneral;
        if (hadAssignAll) rbAsAll.setChecked(true); else rbAsSpec.setChecked(true);
        assignBox.setVisibility(hadAssignAll ? View.GONE : View.VISIBLE);
        assignGroup.setOnCheckedChangeListener((g, id) -> assignBox.setVisibility(id == rbAsAll.getId() ? View.GONE : View.VISIBLE));

        final CheckBox[] permBoxes = new CheckBox[permKeys.length];
        for (int i = 0; i < permKeys.length; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(permLabels[i]);
            cb.setChecked(checkedItems[i]);
            final int idx = i;
            cb.setOnCheckedChangeListener((b, c) -> checkedItems[idx] = c);
            permBoxes[i] = cb;
            assignBox.addView(cb);
        }

        // ---- Match category scope (editable) ----
        android.widget.TextView scopeTitle = new android.widget.TextView(this);
        scopeTitle.setText("MATCH CATEGORY SCOPE");
        scopeTitle.setTextColor(0xFF8C86FF);
        scopeTitle.setTextSize(13f);
        scopeTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        scopeTitle.setPadding(0, (int) (18 * dp), 0, (int) (6 * dp));
        box.addView(scopeTitle);

        final RadioGroup scopeGroup = new RadioGroup(this);
        final android.widget.RadioButton rbAll = new android.widget.RadioButton(this);
        rbAll.setId(View.generateViewId());
        rbAll.setText("All Categories (Can manage all match categories)");
        final android.widget.RadioButton rbSpec = new android.widget.RadioButton(this);
        rbSpec.setId(View.generateViewId());
        rbSpec.setText("Specific Categories (Choose designated categories)");
        scopeGroup.addView(rbAll);
        scopeGroup.addView(rbSpec);
        box.addView(scopeGroup);

        final android.widget.LinearLayout catBox = new android.widget.LinearLayout(this);
        catBox.setOrientation(android.widget.LinearLayout.VERTICAL);
        catBox.setPadding((int) (16 * dp), 0, 0, 0);
        final List<CheckBox> catBoxes = new ArrayList<>();
        List<String> assigned = admin.getAssignedCategories();
        for (Category cat : availableCategories) {
            CheckBox cb = new CheckBox(this);
            cb.setText(cat.getName() + " (" + cat.getSection() + ")");
            cb.setTag(cat.getId());
            cb.setChecked(assigned.contains(cat.getId()));
            catBoxes.add(cb);
            catBox.addView(cb);
        }
        box.addView(catBox);

        final boolean wasAll = admin.isAllCategoriesScope();
        if (wasAll) rbAll.setChecked(true); else rbSpec.setChecked(true);
        catBox.setVisibility(wasAll ? View.GONE : View.VISIBLE);
        scopeGroup.setOnCheckedChangeListener((g, id) -> catBox.setVisibility(id == rbSpec.getId() ? View.VISIBLE : View.GONE));

        // ---- Match EDIT permission scope (All / Specific + per-field) ----
        android.widget.TextView editTitle = new android.widget.TextView(this);
        editTitle.setText("MATCH EDIT PERMISSION SCOPE");
        editTitle.setTextColor(0xFF8C86FF);
        editTitle.setTextSize(13f);
        editTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        editTitle.setPadding(0, (int) (18 * dp), 0, (int) (6 * dp));
        box.addView(editTitle);

        final RadioGroup editGroup = new RadioGroup(this);
        final android.widget.RadioButton rbEdAll = new android.widget.RadioButton(this);
        rbEdAll.setId(View.generateViewId());
        rbEdAll.setText("All (Can edit every match field)");
        final android.widget.RadioButton rbEdSpec = new android.widget.RadioButton(this);
        rbEdSpec.setId(View.generateViewId());
        rbEdSpec.setText("Specific (Choose which fields can be edited)");
        editGroup.addView(rbEdAll);
        editGroup.addView(rbEdSpec);
        box.addView(editGroup);

        final android.widget.LinearLayout fieldBox = new android.widget.LinearLayout(this);
        fieldBox.setOrientation(android.widget.LinearLayout.VERTICAL);
        fieldBox.setPadding((int) (16 * dp), 0, 0, 0);
        final List<CheckBox> fieldBoxes = new ArrayList<>();
        for (int i = 0; i < AdminSession.MATCH_EDIT_KEYS.length; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(AdminSession.MATCH_EDIT_LABELS[i]);
            cb.setTag(AdminSession.MATCH_EDIT_KEYS[i]);
            cb.setChecked(currentPerms.contains(AdminSession.MATCH_EDIT_KEYS[i]));
            fieldBoxes.add(cb);
            fieldBox.addView(cb);
        }
        box.addView(fieldBox);
        final boolean hadEditAll = currentPerms.contains(AdminSession.PERM_MATCH_EDIT_ALL);
        if (hadEditAll) rbEdAll.setChecked(true); else rbEdSpec.setChecked(true);
        fieldBox.setVisibility(hadEditAll ? View.GONE : View.VISIBLE);
        editGroup.setOnCheckedChangeListener((g, id) -> fieldBox.setVisibility(id == rbEdAll.getId() ? View.GONE : View.VISIBLE));

        new MaterialAlertDialogBuilder(this)
                .setTitle("Edit Permissions: " + admin.getDisplayName())
                .setView(scrollView)
                .setPositiveButton("Save Permissions", (dialog, which) -> {
                    List<String> newPerms = new ArrayList<>();
                    for (int i = 0; i < permKeys.length; i++) {
                        if (rbAsAll.isChecked() || checkedItems[i]) newPerms.add(permKeys[i]);
                    }
                    if (rbEdAll.isChecked()) {
                        newPerms.add(AdminSession.PERM_MATCH_EDIT_ALL);
                    } else {
                        for (CheckBox cb : fieldBoxes) {
                            if (cb.isChecked() && cb.getTag() != null) newPerms.add(cb.getTag().toString());
                        }
                    }
                    boolean specific = rbSpec.isChecked();
                    List<String> newCats = new ArrayList<>();
                    if (specific) {
                        for (CheckBox cb : catBoxes) {
                            if (cb.isChecked() && cb.getTag() != null) newCats.add(cb.getTag().toString());
                        }
                    }

                    java.util.Map<String, Object> upd = new java.util.HashMap<>();
                    upd.put("permissions", newPerms);
                    upd.put("categoryScope", specific ? "SPECIFIC" : "ALL");
                    upd.put("assignedCategories", newCats);
                    upd.put("updatedAt", System.currentTimeMillis());
                    FirebaseHelper.getAdminsFirestoreRef().document(admin.getUid())
                            .update(upd)
                            .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Permissions updated successfully"))
                            .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Error: " + e.getMessage()));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onToggleSuspend(AdminModel admin) {
        if (admin.isOwner()) return;

        boolean newActive = !admin.isActive();
        String newStatus = newActive ? "active" : "suspended";
        String actionName = newActive ? "Activate" : "Suspend";

        new MaterialAlertDialogBuilder(this)
                .setTitle(actionName + " Admin")
                .setMessage("Are you sure you want to " + actionName.toLowerCase() + " " + admin.getDisplayName() + "?")
                .setPositiveButton(actionName, (dialog, which) -> {
                    FirebaseHelper.getAdminsFirestoreRef().document(admin.getUid())
                            .update("status", newStatus, "updatedAt", System.currentTimeMillis())
                            .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, admin.getDisplayName() + " " + newStatus))
                            .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Error: " + e.getMessage()));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onRevokeAdmin(AdminModel admin) {
        if (admin.isOwner()) return;

        new MaterialAlertDialogBuilder(this)
                .setTitle("Revoke Admin Privileges")
                .setMessage("Are you sure you want to permanently revoke admin access for \"" + admin.getDisplayName() + "\"?\nThis cannot be undone.")
                .setPositiveButton("Revoke", (dialog, which) -> {
                    FirebaseHelper.getAdminsFirestoreRef().document(admin.getUid()).delete()
                            .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Admin privileges revoked"))
                            .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Error: " + e.getMessage()));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showLogoutDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to log out?")
                .setPositiveButton("Logout", (dialog, which) -> {
                    AdminSession.clearSession(this);
                    Intent intent = new Intent(this, AdminLoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (adminsListener != null) {
            adminsListener.remove();
        }
    }
}
