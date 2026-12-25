package com.jiyam.primetourbd.admin.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.jiyam.primetourbd.admin.data.model.AdminModel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AdminSession {
    private static final String PREF_NAME = "prime_admin_session";
    private static final String KEY_LOGGED_IN = "is_logged_in";
    private static final String KEY_UID = "admin_uid";
    private static final String KEY_EMAIL = "admin_email";
    private static final String KEY_DISPLAY_NAME = "admin_display_name";
    private static final String KEY_ROLE = "admin_role";
    private static final String KEY_STATUS = "admin_status";
    private static final String KEY_PERMISSIONS = "admin_permissions";
    private static final String KEY_SCOPE = "admin_scope";
    private static final String KEY_CATEGORIES = "admin_categories";

    // Standard permission keys matching the UI
    public static final String PERM_VIEW_USERS = "view_users";
    public static final String PERM_MANAGE_USERS = "manage_users";
    public static final String PERM_MANAGE_MATCHES = "manage_matches";
    public static final String PERM_MANAGE_CATEGORIES = "manage_categories";
    public static final String PERM_MANAGE_PAYOUTS = "manage_payouts";
    public static final String PERM_MANAGE_WITHDRAWALS = "manage_withdrawals";
    public static final String PERM_MANAGE_TOPUP = "manage_topup";
    /** Edit user top-up wallet balance (Users Management). */
    public static final String PERM_EDIT_TOPUP_BALANCE = "edit_topup_balance";
    public static final String PERM_EDIT_DEPOSIT_BALANCE = "edit_deposit_balance";
    public static final String PERM_EDIT_WIN_BALANCE = "edit_win_balance";
    public static final String PERM_MANAGE_ORDERS = "manage_orders";
    public static final String PERM_MANAGE_SETTINGS = "manage_settings";
    public static final String PERM_MANAGE_SUPPORT = "manage_support";
    public static final String PERM_MANAGE_UPDATE = "manage_update";
    public static final String PERM_MANAGE_SLIDERS = "manage_sliders";
    public static final String PERM_ADMIN_HISTORY = "admin_history";
    public static final String PERM_PUSH_NOTIFICATIONS = "push_notifications";
    public static final String PERM_MANAGE_PAYMENT = "manage_payment";
    public static final String PERM_MANAGE_DEPOSIT_BONUS = "manage_deposit_bonus";
    public static final String PERM_VIEW_ANALYTICS = "view_analytics";
    public static final String PERM_APP_MAINTENANCE = "app_maintenance";

    // ---- Match EDIT permissions (only used when editing a match; adding a match needs none) ----
    /** "All" scope: every match field can be edited. */
    public static final String PERM_MATCH_EDIT_ALL = "match_edit_all";
    public static final String PERM_MATCH_EDIT_TITLE = "match_edit_title";
    public static final String PERM_MATCH_EDIT_DATETIME = "match_edit_datetime";
    public static final String PERM_MATCH_EDIT_STATUS = "match_edit_status";
    public static final String PERM_MATCH_EDIT_MAP = "match_edit_map";
    public static final String PERM_MATCH_EDIT_TYPE = "match_edit_type";
    public static final String PERM_MATCH_EDIT_SLOTS = "match_edit_slots";
    public static final String PERM_MATCH_EDIT_FEE = "match_edit_fee";
    public static final String PERM_MATCH_EDIT_TOTALWIN = "match_edit_totalwin";
    public static final String PERM_MATCH_EDIT_PERKILL = "match_edit_perkill";
    public static final String PERM_MATCH_EDIT_WINNERS = "match_edit_winners";
    public static final String PERM_MATCH_EDIT_ROOM = "match_edit_room";
    public static final String PERM_MATCH_EDIT_NOTE = "match_edit_note";

    /** One list drives the grant screen, the edit-permissions dialog and the Edit Match screen. */
    public static final String[] MATCH_EDIT_KEYS = {
            PERM_MATCH_EDIT_TITLE, PERM_MATCH_EDIT_DATETIME, PERM_MATCH_EDIT_STATUS, PERM_MATCH_EDIT_MAP,
            PERM_MATCH_EDIT_TYPE, PERM_MATCH_EDIT_SLOTS, PERM_MATCH_EDIT_FEE, PERM_MATCH_EDIT_TOTALWIN,
            PERM_MATCH_EDIT_PERKILL, PERM_MATCH_EDIT_WINNERS, PERM_MATCH_EDIT_ROOM, PERM_MATCH_EDIT_NOTE
    };
    public static final String[] MATCH_EDIT_LABELS = {
            "Title Permission", "Date & Time Permission", "Status Permission", "Map Permission",
            "Type Permission (Solo, Duo, Squad)", "Slot Permission", "Entry Fee Permission",
            "Total Win (Prize) Permission", "Per Kill Permission", "Winner Prize Permission",
            "Room ID & Password Permission", "Extra Note Permission"
    };

    /** true when this admin may change that match field (Owner and "All" can change everything). */
    public static boolean canEditMatchField(Context context, String fieldKey) {
        return hasPermission(context, PERM_MATCH_EDIT_ALL) || hasPermission(context, fieldKey);
    }

    public static final List<String> ALL_PERMISSIONS = Arrays.asList(
            PERM_VIEW_USERS,
            PERM_MANAGE_USERS,
            PERM_MANAGE_MATCHES,
            PERM_MANAGE_CATEGORIES,
            PERM_MANAGE_PAYOUTS,
            PERM_MANAGE_WITHDRAWALS,
            PERM_MANAGE_TOPUP,
            PERM_EDIT_TOPUP_BALANCE,
            PERM_EDIT_DEPOSIT_BALANCE,
            PERM_EDIT_WIN_BALANCE,
            PERM_MANAGE_ORDERS,
            PERM_MANAGE_SETTINGS,
            PERM_MANAGE_SUPPORT,
            PERM_MANAGE_UPDATE,
            PERM_MANAGE_SLIDERS,
            PERM_ADMIN_HISTORY,
            PERM_PUSH_NOTIFICATIONS,
            PERM_MANAGE_PAYMENT,
            PERM_MANAGE_DEPOSIT_BONUS,
            PERM_VIEW_ANALYTICS,
            PERM_APP_MAINTENANCE,
            PERM_MATCH_EDIT_ALL,
            PERM_MATCH_EDIT_TITLE, PERM_MATCH_EDIT_DATETIME, PERM_MATCH_EDIT_STATUS, PERM_MATCH_EDIT_MAP,
            PERM_MATCH_EDIT_TYPE, PERM_MATCH_EDIT_SLOTS, PERM_MATCH_EDIT_FEE, PERM_MATCH_EDIT_TOTALWIN,
            PERM_MATCH_EDIT_PERKILL, PERM_MATCH_EDIT_WINNERS, PERM_MATCH_EDIT_ROOM, PERM_MATCH_EDIT_NOTE
    );

    private static AdminModel currentAdmin;

    public static void saveSession(Context context, AdminModel admin) {
        currentAdmin = admin;
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_UID, admin.getUid())
                .putString(KEY_EMAIL, admin.getEmail())
                .putString(KEY_DISPLAY_NAME, admin.getDisplayName())
                .putString(KEY_ROLE, admin.getRole())
                .putString(KEY_STATUS, admin.getStatus())
                .putStringSet(KEY_PERMISSIONS, new HashSet<>(
                        admin.isOwner()
                                ? ALL_PERMISSIONS
                                : (admin.getPermissions() != null ? admin.getPermissions() : new ArrayList<String>())))
                .putString(KEY_SCOPE, admin.getCategoryScope())
                .putStringSet(KEY_CATEGORIES, new HashSet<>(admin.getAssignedCategories()))
                .apply();
    }

    public static AdminModel getSession(Context context) {
        if (currentAdmin != null) return currentAdmin;
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (!sp.getBoolean(KEY_LOGGED_IN, false)) return null;

        AdminModel admin = new AdminModel();
        admin.setUid(sp.getString(KEY_UID, ""));
        admin.setEmail(sp.getString(KEY_EMAIL, ""));
        admin.setDisplayName(sp.getString(KEY_DISPLAY_NAME, "ADMIN PANEL"));
        admin.setRole(sp.getString(KEY_ROLE, "OWNER"));
        admin.setStatus(sp.getString(KEY_STATUS, "active"));

        // Default empty for non-owner; owner role restored below gets full list in hasPermission via isOwner()
        Set<String> permsRaw = sp.getStringSet(KEY_PERMISSIONS, null);
        Set<String> perms = new HashSet<>();
        if (permsRaw != null) perms.addAll(permsRaw);
        // Owner always full access in memory even if prefs empty
        if ("OWNER".equalsIgnoreCase(admin.getRole()) || "SUPER_ADMIN".equalsIgnoreCase(admin.getRole())) {
            admin.setPermissions(new ArrayList<>(ALL_PERMISSIONS));
        } else {
            admin.setPermissions(new ArrayList<>(perms));
        }

        admin.setCategoryScope(sp.getString(KEY_SCOPE, "ALL"));
        Set<String> cats = sp.getStringSet(KEY_CATEGORIES, new HashSet<>());
        admin.setAssignedCategories(new ArrayList<>(cats));

        currentAdmin = admin;
        return admin;
    }

    /**
     * A device is "logged in" ONLY when Firebase Auth has a user AND this app saved an admin
     * session for that SAME uid (saved only after the Owner-approved admin check passed).
     * A plain Firebase login (e.g. a player account) is never enough.
     */
    public static boolean isLoggedIn(Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return false;
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_LOGGED_IN, false) && user.getUid().equals(sp.getString(KEY_UID, ""));
    }

    // ---------- Server-side re-check (admins/{uid} must exist and be active) ----------
    private static final String OWNER_EMAIL = "mafiaarif293@gmail.com";
    private static final String OWNER_UID = "tgME8iWu9oXPoFOwtgQbsp2GUbz2";

    public interface VerifyCallback {
        void onResult(boolean allowed, String message);
    }

    /** Applies an admins/{uid} snapshot: approves/denies the account and refreshes the saved session. */
    public static void handleAdminDoc(final Context app, com.google.firebase.firestore.DocumentSnapshot doc,
                                      final String uid, final String email, final boolean designatedOwner,
                                      final VerifyCallback callback) {
                    if (doc == null || !isRealAdminDoc(doc)) {
                        if (designatedOwner) {
                            AdminModel owner = new AdminModel();
                            owner.setUid(uid);
                            owner.setEmail(email);
                            owner.setDisplayName("ADMIN PANEL");
                            owner.setRole("OWNER");
                            owner.setStatus("active");
                            owner.setPermissions(new ArrayList<>(ALL_PERMISSIONS));
                            owner.setCategoryScope("ALL");
                            saveSession(app, owner);
                            callback.onResult(true, "");
                        } else {
                            clearSession(app);
                            callback.onResult(false, "You are not an admin! আপনাকে এডমিন দেওয়া হয়নি।");
                        }
                        return;
                    }

                    AdminModel admin = doc.toObject(AdminModel.class);
                    if (admin == null) admin = new AdminModel();
                    admin.setUid(uid);
                    String docEmail = doc.getString("email");
                    admin.setEmail(docEmail != null && !docEmail.isEmpty() ? docEmail : email);
                    String role = doc.getString("role");
                    if (role != null && !role.trim().isEmpty()) admin.setRole(role);
                    String st = doc.getString("status");
                    admin.setStatus(st != null ? st : "active");
                    String dn = doc.getString("displayName");
                    if (dn != null && !dn.trim().isEmpty()) admin.setDisplayName(dn);

                    if (!designatedOwner && !admin.isActive()) {
                        clearSession(app);
                        callback.onResult(false, "Your admin account is suspended by the Owner.");
                        return;
                    }

                    List<String> perms = new ArrayList<>();
                    Object raw = doc.get("permissions");
                    if (raw instanceof List) {
                        for (Object o : (List<?>) raw) {
                            if (o != null) perms.add(String.valueOf(o));
                        }
                    } else if (raw instanceof java.util.Map) {
                        for (java.util.Map.Entry<?, ?> e : ((java.util.Map<?, ?>) raw).entrySet()) {
                            Object v = e.getValue();
                            boolean on = v instanceof Boolean ? (Boolean) v
                                    : v != null && !"false".equalsIgnoreCase(String.valueOf(v)) && !"0".equals(String.valueOf(v));
                            if (on && e.getKey() != null) perms.add(String.valueOf(e.getKey()));
                        }
                    }
                    Boolean allFlag = doc.getBoolean("allPermissions");
                    if (allFlag == null) allFlag = doc.getBoolean("all_permissions");
                    boolean owner = designatedOwner
                            || "OWNER".equalsIgnoreCase(admin.getRole())
                            || "SUPER_ADMIN".equalsIgnoreCase(admin.getRole())
                            || Boolean.TRUE.equals(allFlag);
                    if (owner) {
                        admin.setRole("OWNER");
                        admin.setPermissions(new ArrayList<>(ALL_PERMISSIONS));
                    } else {
                        admin.setPermissions(perms);
                    }
                    saveSession(app, admin);
                    callback.onResult(true, "");
    }

    /** A real admin document has role/permissions/status; a doc holding only fcm token fields is a leftover, not an admin. */
    public static boolean isRealAdminDoc(com.google.firebase.firestore.DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return false;
        return doc.contains("role") || doc.contains("permissions") || doc.contains("status")
                || doc.contains("allPermissions") || doc.contains("all_permissions");
    }

    public static boolean isDesignatedOwner(String uid, String email) {
        return OWNER_UID.equals(uid) || (email != null && email.equalsIgnoreCase(OWNER_EMAIL));
    }

    /**
     * Re-checks the signed-in account against Firestore admins/{uid}.
     * allowed=true  -> session refreshed with latest role / permissions.
     * allowed=false -> not an approved admin (or suspended): session cleared and Firebase signed out.
     * If Firestore cannot be reached, a previously verified session for the same uid is kept.
     */
    public static void verifyAndRefresh(Context context, VerifyCallback callback) {
        final Context app = context.getApplicationContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onResult(false, "Please login");
            return;
        }
        final String uid = user.getUid();
        final String email = user.getEmail() != null ? user.getEmail() : "";
        final boolean designatedOwner = uid.equals(OWNER_UID) || email.equalsIgnoreCase(OWNER_EMAIL);

        FirebaseHelper.getAdminsFirestoreRef().document(uid).get(com.google.firebase.firestore.Source.SERVER)
                .addOnSuccessListener(doc -> handleAdminDoc(app, doc, uid, email, designatedOwner, callback))
                .addOnFailureListener(e -> {
                    // No connection / rules problem: only keep an already-verified session of the SAME uid
                    if (isLoggedIn(app)) {
                        callback.onResult(true, "");
                    } else {
                        FirebaseAuth.getInstance().signOut();
                        callback.onResult(false, "Could not verify admin access: " + e.getMessage());
                    }
                });
    }

    public static boolean isOwner(Context context) {
        AdminModel admin = getSession(context);
        return admin != null && admin.isOwner();
    }

    public static boolean hasPermission(Context context, String permKey) {
        AdminModel admin = getSession(context);
        if (admin == null) return false; // no session → deny
        if (admin.isOwner()) return true;
        return admin.hasPermission(permKey);
    }

    public static void clearSession(Context context) {
        currentAdmin = null;
        FirebaseAuth.getInstance().signOut();
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit().clear().apply();
    }
}
