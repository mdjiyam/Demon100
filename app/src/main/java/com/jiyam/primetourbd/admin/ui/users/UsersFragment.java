package com.jiyam.primetourbd.admin.ui.users;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.User;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class UsersFragment extends Fragment implements UserAdapter.OnUserActionListener {

    private RecyclerView recyclerViewUsers;
    private UserAdapter userAdapter;
    private ProgressBar progressBarUsers;
    private View layoutEmptyUsers;
    private TextView tvEmptyMessage;
    private TextView tvUsersSubtitle;
    private EditText etSearch;
    private ImageView btnClearSearch;
    private TabLayout tabLayoutUsers;

    private final List<User> allUsersList = new ArrayList<>();
    private final List<User> filteredUsersList = new ArrayList<>();

    private ListenerRegistration usersListener;
    private String currentTab = "active";
    private String currentSearchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_users, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        fetchUsersFromFirestore();

        return view;
    }

    private void initViews(View view) {
        recyclerViewUsers = view.findViewById(R.id.recyclerViewUsers);
        progressBarUsers = view.findViewById(R.id.progressBarUsers);
        layoutEmptyUsers = view.findViewById(R.id.layoutEmptyUsers);
        tvEmptyMessage = view.findViewById(R.id.tvEmptyMessage);
        tvUsersSubtitle = view.findViewById(R.id.tvUsersSubtitle);
        etSearch = view.findViewById(R.id.etSearch);
        btnClearSearch = view.findViewById(R.id.btnClearSearch);
        tabLayoutUsers = view.findViewById(R.id.tabLayoutUsers);
    }

    private void setupRecyclerView() {
        userAdapter = new UserAdapter(requireContext(), this);
        recyclerViewUsers.setLayoutManager(
                new LinearLayoutManager(requireContext()));
        recyclerViewUsers.setAdapter(userAdapter);
    }

    private void setupListeners(View view) {
        View btnBack = view.findViewById(R.id.btnBack);

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                    getParentFragmentManager().popBackStack();
                } else {
                    requireActivity().onBackPressed();
                }
            });
        }

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {
                currentSearchQuery =
                        s.toString().trim().toLowerCase(Locale.ROOT);

                btnClearSearch.setVisibility(
                        currentSearchQuery.isEmpty()
                                ? View.GONE : View.VISIBLE);

                applyFilterAndSearch();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        btnClearSearch.setOnClickListener(v -> etSearch.setText(""));

        tabLayoutUsers.addOnTabSelectedListener(
                new TabLayout.OnTabSelectedListener() {
                    @Override
                    public void onTabSelected(TabLayout.Tab tab) {
                        int position = tab.getPosition();

                        if (position == 0) {
                            currentTab = "active";
                        } else if (position == 1) {
                            currentTab = "banned";
                        } else {
                            currentTab = "deleted";
                        }

                        applyFilterAndSearch();
                    }

                    @Override
                    public void onTabUnselected(TabLayout.Tab tab) {
                    }

                    @Override
                    public void onTabReselected(TabLayout.Tab tab) {
                    }
                });
    }

    private void fetchUsersFromFirestore() {
        progressBarUsers.setVisibility(View.VISIBLE);

        try {
            if (FirebaseHelper.getUsersFirestoreRef() == null) {
                progressBarUsers.setVisibility(View.GONE);

                if (isAdded()) {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "User database is not available. Check Firebase setup.");
                }
                return;
            }

            usersListener = FirebaseHelper.getUsersFirestoreRef()
                    .addSnapshotListener((snapshot, error) -> {
                        if (!isAdded() || getView() == null) return;

                        progressBarUsers.setVisibility(View.GONE);

                        if (error != null) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed to load users: " + error.getMessage());
                            return;
                        }

                        allUsersList.clear();

                        if (snapshot != null) {
                            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                                // Ghost document (no email, name, username or phone): not a real account -> hide
                                if (isEmptyField(doc, "email") && isEmptyField(doc, "username")
                                        && isEmptyField(doc, "name") && isEmptyField(doc, "phone")) {
                                    continue;
                                }
                                try {
                                    User user = parseUserSafely(doc);
                                    if (user == null) {
                                        user = new User();
                                        user.setUid(doc.getId());
                                        user.setName("Unknown");
                                    }
                                    // Always show every users/ document (matches Home count)
                                    allUsersList.add(user);
                                } catch (Exception e) {
                                    android.util.Log.w("UsersFragment",
                                            "Recovered bad user doc: " + doc.getId() + " → " + e.getMessage());
                                    User fallback = new User();
                                    fallback.setUid(doc.getId());
                                    fallback.setName("User " + doc.getId().substring(0, Math.min(6, doc.getId().length())));
                                    fallback.setStatus("active");
                                    allUsersList.add(fallback);
                                }
                            }
                        }

                        if (tvUsersSubtitle != null) {
                            tvUsersSubtitle.setText(
                                    "Total " + allUsersList.size() + " Users");
                        }

                        applyFilterAndSearch();
                    });

        } catch (Exception e) {
            progressBarUsers.setVisibility(View.GONE);

            if (isAdded()) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Could not open users: " + e.getMessage());
            }
        }
    }

    private void applyFilterAndSearch() {
        if (userAdapter == null
                || layoutEmptyUsers == null
                || tvEmptyMessage == null) {
            return;
        }

        // Oldest accounts first (serial 1, 2, 3...)
        java.util.Collections.sort(allUsersList, (a, b) -> {
            long ca = a != null ? a.getCreatedAt() : 0L;
            long cb = b != null ? b.getCreatedAt() : 0L;
            if (ca == 0L && cb == 0L) {
                String ia = a != null && a.getUid() != null ? a.getUid() : "";
                String ib = b != null && b.getUid() != null ? b.getUid() : "";
                return ia.compareTo(ib);
            }
            if (ca == 0L) return 1;
            if (cb == 0L) return -1;
            return Long.compare(ca, cb);
        });

        filteredUsersList.clear();

        for (User user : allUsersList) {
            String status = user.getStatus();

            boolean matchesTab;

            if ("banned".equalsIgnoreCase(currentTab)) {
                matchesTab = "banned".equalsIgnoreCase(status);
            } else if ("deleted".equalsIgnoreCase(currentTab)) {
                matchesTab = "deleted".equalsIgnoreCase(status);
            } else {
                matchesTab = !"banned".equalsIgnoreCase(status)
                        && !"deleted".equalsIgnoreCase(status);
            }

            if (!matchesTab) continue;

            if (currentSearchQuery.isEmpty()) {
                filteredUsersList.add(user);
            } else {
                String name = safeString(user.getName()).toLowerCase(Locale.ROOT);
                String email = safeString(user.getEmail()).toLowerCase(Locale.ROOT);
                String phone = safeString(user.getPhone()).toLowerCase(Locale.ROOT);
                String ptbId = safeString(user.getPtbId()).toLowerCase(Locale.ROOT);
                String uid = safeString(user.getUid()).toLowerCase(Locale.ROOT);

                boolean matchesSearch =
                        name.contains(currentSearchQuery)
                        || email.contains(currentSearchQuery)
                        || phone.contains(currentSearchQuery)
                        || ptbId.contains(currentSearchQuery)
                        || uid.contains(currentSearchQuery);

                if (matchesSearch) {
                    filteredUsersList.add(user);
                }
            }
        }

        userAdapter.setUsers(filteredUsersList);

        if (filteredUsersList.isEmpty()) {
            layoutEmptyUsers.setVisibility(View.VISIBLE);
            tvEmptyMessage.setText(currentSearchQuery.isEmpty()
                    ? "No " + currentTab + " users found"
                    : "No results for \"" + currentSearchQuery + "\"");
        } else {
            layoutEmptyUsers.setVisibility(View.GONE);
        }
    }

    @NonNull
    private String safeString(@Nullable String value) {
        return value == null ? "" : value;
    }

    /**
     * Safely maps a Firestore document to User.
     * Handles mixed field names (camelCase / snake_case) and type mismatches
     * so one bad document cannot crash the entire Users screen.
     */
    @Nullable
    private User parseUserSafely(@NonNull DocumentSnapshot doc) {
        User user = null;
        try {
            user = doc.toObject(User.class);
        } catch (Exception ignored) {
            // Fall through to manual mapping
        }

        if (user == null) {
            user = new User();
        }

        // ALWAYS use Firestore document ID as uid (never trust nested uid field)
        user.setUid(doc.getId());

        // Always prefer explicit balance fields from document (0 is a valid value)
        Double depVal = getDoubleFlexible(doc, "depositBalance", "deposit_balance", "deposit");
        if (depVal != null) {
            user.setDepositBalance(depVal);
        }
        Double winVal = getDoubleFlexible(doc, "winningBalance", "winning_balance", "winning");
        if (winVal != null) {
            user.setWinningBalance(winVal);
        }
        Double earnVal = getDoubleFlexible(doc, "totalEarnings", "total_earnings");
        if (earnVal != null) {
            user.setTotalEarnings(earnVal);
        }
        Double topVal = getDoubleFlexible(doc, "topupBalance", "topup_balance", "topup");
        if (topVal != null) {
            user.setTopupBalance(topVal);
        }

        // password / pass / pwd / userPassword etc.
        if ("N/A".equals(user.getPassword()) || user.getPassword() == null) {
            String pass = getStringFlexible(doc, "password", "pass", "pwd", "userPassword", "user_pass", "Password");
            if (pass != null) user.setPassword(pass);
        }

        // phone / number
        if ("N/A".equals(user.getPhone()) || user.getPhone() == null) {
            String phone = getStringFlexible(doc, "phone", "number");
            if (phone != null) user.setPhone(phone);
        }

        // name / username / displayName
        if (user.getName() == null || "Unknown User".equals(user.getName())) {
            String name = getStringFlexible(doc, "name", "username", "displayName");
            if (name != null) user.setName(name);
        }

        // email
        if (user.getEmail() == null || "No Email".equals(user.getEmail())) {
            String email = getStringFlexible(doc, "email");
            if (email != null) user.setEmail(email);
        }

        // status / accountStatus / isBlocked
        if (user.getStatus() == null || user.getStatus().isEmpty()) {
            String status = getStringFlexible(doc, "status", "accountStatus", "account_status");
            if (status != null) user.setStatus(status);
        }
        // Same rule as the user app: status text decides; flags only when no status text exists
        String statusText = getStringFlexible(doc, "status", "accountStatus", "account_status");
        if (statusText != null) {
            user.setStatus(statusText.trim().toLowerCase());
        } else if (Boolean.TRUE.equals(doc.getBoolean("isBlocked"))
                || Boolean.TRUE.equals(doc.getBoolean("blocked"))
                || Boolean.TRUE.equals(doc.getBoolean("banned"))
                || Boolean.TRUE.equals(doc.getBoolean("isBanned"))) {
            user.setStatus("banned");
        }
        if (user.getStatus() == null || user.getStatus().trim().isEmpty()) {
            user.setStatus("active");
        }

        // createdAt — support Long / Timestamp / Double
        if (user.getCreatedAt() == 0 && doc.contains("createdAt")) {
            user.setCreatedAt(readTimestampMs(doc, "createdAt"));
        }
        if (user.getCreatedAt() == 0 && doc.contains("created_at")) {
            user.setCreatedAt(readTimestampMs(doc, "created_at"));
        }

        // ptbId
        if (user.getPtbId() == null || user.getPtbId().isEmpty() || "N/A".equals(user.getPtbId())) {
            String ptb = getStringFlexible(doc, "ptbId", "ptb_id", "ptbID", "playerId");
            if (ptb != null) user.setPtbId(ptb);
        }

        // Account without a numeric PTB ID (old/auto-created doc): give it one and save it to Firestore
        try {
            String zvy = doc.getString("zvyId");
            String cur = doc.getString("ptbId");
            boolean hasId = (cur != null && !cur.isEmpty()) || (zvy != null && !zvy.isEmpty());
            if (!hasId && !idFixed.contains(doc.getId())) {
                idFixed.add(doc.getId());
                String num = User.numericIdFromUid(doc.getId());
                java.util.Map<String, Object> idMap = new java.util.HashMap<>();
                idMap.put("ptbId", num);
                idMap.put("zvyId", num);
                doc.getReference().set(idMap, com.google.firebase.firestore.SetOptions.merge());
                user.setPtbId(num);
            }
        } catch (Exception ignored) {}

        return user;
    }

    private static boolean isEmptyField(DocumentSnapshot doc, String key) {
        Object v = doc.get(key);
        return v == null || String.valueOf(v).trim().isEmpty();
    }

    private static final java.util.Set<String> idFixed = new java.util.HashSet<>();

    private static long readTimestampMs(DocumentSnapshot doc, String key) {
        try {
            Object raw = doc.get(key);
            if (raw == null) return 0;
            if (raw instanceof Number) return ((Number) raw).longValue();
            if (raw instanceof com.google.firebase.Timestamp) {
                return ((com.google.firebase.Timestamp) raw).toDate().getTime();
            }
            if (raw instanceof java.util.Date) {
                return ((java.util.Date) raw).getTime();
            }
        } catch (Exception ignored) {}
        return 0;
    }

    @Nullable
    private Double getDoubleFlexible(DocumentSnapshot doc, String... keys) {
        for (String key : keys) {
            if (!doc.contains(key)) continue;
            Object raw = doc.get(key);
            if (raw == null) continue;
            if (raw instanceof Number) {
                return ((Number) raw).doubleValue();
            }
            if (raw instanceof String) {
                try {
                    return Double.parseDouble(((String) raw).trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        return null;
    }

    @Nullable
    private String getStringFlexible(DocumentSnapshot doc, String... keys) {
        for (String key : keys) {
            if (!doc.contains(key)) continue;
            Object raw = doc.get(key);
            if (raw == null) continue;
            if (raw instanceof String) {
                String s = ((String) raw).trim();
                if (!s.isEmpty()) return s;
            } else {
                return String.valueOf(raw);
            }
        }
        return null;
    }

    // Only one onDestroyView() method should exist in this class.
    @Override
    public void onDestroyView() {
        if (usersListener != null) {
            usersListener.remove();
            usersListener = null;
        }

        super.onDestroyView();
    }

    @Override
    public void onEditBalance(User user) {
        final boolean isOwner = com.jiyam.primetourbd.admin.data.AdminSession.isOwner(requireContext());
        final boolean canEditDeposit = isOwner || com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(
                requireContext(), com.jiyam.primetourbd.admin.data.AdminSession.PERM_EDIT_DEPOSIT_BALANCE);
        final boolean canEditTopup = isOwner || com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(
                requireContext(), com.jiyam.primetourbd.admin.data.AdminSession.PERM_EDIT_TOPUP_BALANCE);
        final boolean canEditWin = isOwner || com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(
                requireContext(), com.jiyam.primetourbd.admin.data.AdminSession.PERM_EDIT_WIN_BALANCE);

        if (!canEditDeposit && !canEditTopup && !canEditWin) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No permission to edit balances");
            return;
        }

        if (user.getUid() == null || !isAdded()) return;

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_edit_balance);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvDialogUserName =
                dialog.findViewById(R.id.tvDialogUserName);
        TextInputEditText etDeposit =
                dialog.findViewById(R.id.etDepositBalance);
        TextInputEditText etWinning =
                dialog.findViewById(R.id.etWinningBalance);
        TextInputEditText etTopup =
                dialog.findViewById(R.id.etTopupBalance);
        View btnCancel = dialog.findViewById(R.id.btnCancelBalance);
        View btnSave = dialog.findViewById(R.id.btnSaveBalance);

        tvDialogUserName.setText(user.getName() + " (" + user.getPtbId() + ")");
        etDeposit.setText(String.format(
                Locale.US, "%.2f", user.getDepositBalance()));
        etWinning.setText(String.format(
                Locale.US, "%.2f", user.getWinningBalance()));
        if (etTopup != null) {
            etTopup.setText(String.format(
                    Locale.US, "%.2f", user.getTopupBalance()));
        }

        // Field-level permissions
        if (etDeposit != null) {
            etDeposit.setEnabled(canEditDeposit);
            etDeposit.setFocusable(canEditDeposit);
            etDeposit.setFocusableInTouchMode(canEditDeposit);
        }
        if (etWinning != null) {
            etWinning.setEnabled(canEditWin);
            etWinning.setFocusable(canEditWin);
            etWinning.setFocusableInTouchMode(canEditWin);
        }
        if (etTopup != null) {
            etTopup.setEnabled(canEditTopup);
            etTopup.setFocusable(canEditTopup);
            etTopup.setFocusableInTouchMode(canEditTopup);
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        // Capture target uid once — never rely on list object mutating
        final String targetUid = user.getUid();
        if (targetUid == null || targetUid.trim().isEmpty()) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Invalid user id");
            return;
        }

        btnSave.setOnClickListener(v -> {
            try {
                String depStr = etDeposit.getText() != null
                        ? etDeposit.getText().toString().trim() : "0";
                String winStr = etWinning.getText() != null
                        ? etWinning.getText().toString().trim() : "0";
                String topStr = (etTopup != null && etTopup.getText() != null)
                        ? etTopup.getText().toString().trim() : "0";

                // Strip non-numeric except dot
                depStr = depStr.replaceAll("[^0-9.]", "");
                winStr = winStr.replaceAll("[^0-9.]", "");
                topStr = topStr.replaceAll("[^0-9.]", "");

                // Only the fields this admin is allowed to edit are changed; others keep their current value
                final double depositVal = !canEditDeposit ? user.getDepositBalance()
                        : (depStr.isEmpty() ? 0.0 : Double.parseDouble(depStr));
                final double winningVal = !canEditWin ? user.getWinningBalance()
                        : (winStr.isEmpty() ? 0.0 : Double.parseDouble(winStr));
                final double topupVal = !canEditTopup ? user.getTopupBalance()
                        : (topStr.isEmpty() ? 0.0 : Double.parseDouble(topStr));

                // Real change of the user's money (new total - old total), logged for the user's history
                final double oldTotalBal = user.getDepositBalance() + user.getWinningBalance() + user.getTopupBalance();
                final double balanceDelta = (depositVal + winningVal + topupVal) - oldTotalBal;

                Map<String, Object> updates = new HashMap<>();
                if (canEditDeposit) {
                    updates.put("depositBalance", depositVal);
                    updates.put("deposit_balance", depositVal);
                    updates.put("deposit", depositVal);
                }
                if (canEditWin) {
                    updates.put("winningBalance", winningVal);
                    updates.put("winning_balance", winningVal);
                    updates.put("winning", winningVal);
                }
                if (canEditTopup) {
                    updates.put("topupBalance", topupVal);
                    updates.put("topup_balance", topupVal);
                }
                updates.put("balance", depositVal + winningVal + topupVal);
                updates.put("uid", targetUid);

                if (FirebaseHelper.getUsersFirestoreRef() == null) {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "User database is not available.");
                    return;
                }

                FirebaseHelper.getUsersFirestoreRef()
                        .document(targetUid)
                        .set(updates, com.google.firebase.firestore.SetOptions.merge())
                        .addOnSuccessListener(aVoid -> {
                            if (!isAdded()) return;

                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Balance updated successfully!");

                            // Optimistic local update so UI reflects 0 immediately
                            for (int i = 0; i < allUsersList.size(); i++) {
                                User u = allUsersList.get(i);
                                if (u != null && targetUid.equals(u.getUid())) {
                                    u.setDepositBalance(depositVal);
                                    u.setWinningBalance(winningVal);
                                    u.setTopupBalance(topupVal);
                                    break;
                                }
                            }
                            applyFilterAndSearch();

                            // Record transaction log.
                            try {
                                if (FirebaseHelper.getTransactionsFirestoreRef()
                                        != null) {
                                    com.google.firebase.firestore.DocumentReference txRef =
                                            FirebaseHelper.getTransactionsFirestoreRef()
                                                    .document();

                                    Map<String, Object> tx = new HashMap<>();
                                    tx.put("id", txRef.getId());
                                    tx.put("userId", targetUid);
                                    tx.put("type", "admin_adjustment");
                                    tx.put("depositBalance", depositVal);
                                    tx.put("winningBalance", winningVal);
                                    tx.put("topupBalance", topupVal);
                                    tx.put("description",
                                            "Admin Balance Adjustment (Deposit: ৳"
                                                    + String.format(Locale.US,
                                                    "%.2f", depositVal)
                                                    + ", Winning: ৳"
                                                    + String.format(Locale.US,
                                                    "%.2f", winningVal) + ")");
                                    tx.put("status", "completed");
                                    tx.put("amount", Math.abs(balanceDelta));
                                    tx.put("direction", balanceDelta >= 0 ? "credit" : "debit");
                                    tx.put("method", "Admin");
                                    tx.put("note", (balanceDelta >= 0 ? "Admin added ৳" : "Admin deducted ৳")
                                            + String.format(Locale.US, "%.0f", Math.abs(balanceDelta))
                                            + " (Deposit: ৳" + String.format(Locale.US, "%.0f", depositVal)
                                            + ", Winning: ৳" + String.format(Locale.US, "%.0f", winningVal)
                                            + ", Topup: ৳" + String.format(Locale.US, "%.0f", topupVal) + ")");
                                    tx.put("createdAt", System.currentTimeMillis());
                                    tx.put("timestamp", System.currentTimeMillis());

                                    txRef.set(tx);
                                }
                            } catch (Exception ignored) {
                            }

                            dialog.dismiss();
                        })
                        .addOnFailureListener(e -> {
                            if (isAdded()) {
                                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + e.getMessage());
                            }
                        });

            } catch (NumberFormatException e) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Please enter valid balance amounts.");
            }
        });

        dialog.show();
    }

    @Override
    public void onBanUser(User user) {
        if (!com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(requireContext(),
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_USERS)
                && !com.jiyam.primetourbd.admin.data.AdminSession.isOwner(requireContext())) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No permission to manage users");
            return;
        }

        if (user.getUid() == null || !isAdded()) return;

        final android.widget.EditText etReason = new android.widget.EditText(requireContext());
        etReason.setHint("Ban reason (shown to the user)");
        etReason.setMinLines(2);
        etReason.setMaxLines(4);
        etReason.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        android.widget.FrameLayout box = new android.widget.FrameLayout(requireContext());
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(etReason);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Ban User")
                .setMessage("Ban " + user.getName()
                        + "? The user will not be able to log in or play matches. Write the reason below:")
                .setView(box)
                .setPositiveButton("Ban", (dialog, which) -> {
                    if (FirebaseHelper.getUsersFirestoreRef() == null) return;
                    String reason = etReason.getText().toString().trim();
                    if (reason.isEmpty()) reason = "Violation of app rules";
                    java.util.Map<String, Object> fields = statusFields("banned");
                    fields.put("banReason", reason);
                    fields.put("bannedAt", System.currentTimeMillis());

                    FirebaseHelper.getUsersFirestoreRef()
                            .document(user.getUid())
                            .update(fields)
                            .addOnSuccessListener(aVoid -> {
                                if (isAdded()) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), user.getName() + " has been banned");
                                }
                            })
                            .addOnFailureListener(e -> {
                                if (isAdded()) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onUnbanUser(User user) {
        if (!com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(requireContext(),
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_USERS)
                && !com.jiyam.primetourbd.admin.data.AdminSession.isOwner(requireContext())) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No permission to manage users");
            return;
        }

        if (user.getUid() == null || !isAdded()) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Unban User")
                .setMessage("Restore active status for " + user.getName() + "?")
                .setPositiveButton("Unban", (dialog, which) -> {
                    if (FirebaseHelper.getUsersFirestoreRef() == null) return;

                    applyActiveStatus(user, user.getName() + " unbanned successfully");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    @Override
    public void onDeleteUserOptions(User user) {
        if (!com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(requireContext(),
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_USERS)
                && !com.jiyam.primetourbd.admin.data.AdminSession.isOwner(requireContext())) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No permission to manage users");
            return;
        }

        if (user == null || user.getUid() == null || !isAdded()) return;
        final String[] options = new String[]{
                "Move to Trash (can restore)",
                "Permanent Delete (cannot undo)"
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete " + user.getName())
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        onSoftDeleteUser(user);
                    } else {
                        onPermanentDeleteUser(user);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onSoftDeleteUser(User user) {
        if (user.getUid() == null || !isAdded()) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Move to Deleted")
                .setMessage("Move " + user.getName()
                        + " to Trash? You can restore this user anytime.")
                .setPositiveButton("Move to Trash", (dialog, which) -> {
                    if (FirebaseHelper.getUsersFirestoreRef() == null) return;

                    FirebaseHelper.getUsersFirestoreRef()
                            .document(user.getUid())
                            .update(statusFields("deleted"))
                            .addOnSuccessListener(aVoid -> {
                                if (isAdded()) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), user.getName() + " moved to Trash");
                                }
                            })
                            .addOnFailureListener(e -> {
                                if (isAdded()) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onRestoreUser(User user) {
        if (user.getUid() == null || !isAdded()) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Restore User")
                .setMessage("Restore " + user.getName()
                        + " as an active user?")
                .setPositiveButton("Restore", (dialog, which) -> {
                    if (FirebaseHelper.getUsersFirestoreRef() == null) return;

                    applyActiveStatus(user, user.getName() + " restored to Active");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onPermanentDeleteUser(User user) {
        if (user.getUid() == null || !isAdded()) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Permanent Delete")
                .setMessage("WARNING: This will permanently wipe "
                        + user.getName()
                        + " from the database! This action cannot be undone.")
                .setPositiveButton("Delete Permanently", (dialog, which) -> {
                    if (FirebaseHelper.getUsersFirestoreRef() == null) return;

                    FirebaseHelper.getUsersFirestoreRef()
                            .document(user.getUid())
                            .delete()
                            .addOnSuccessListener(aVoid -> {
                                if (isAdded()) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), user.getName() + " deleted permanently");
                                }
                            })
                            .addOnFailureListener(e -> {
                                if (isAdded()) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Writes every status flag the user app / admin app may read, so ban & unban always stay in sync. */
    private static java.util.Map<String, Object> statusFields(String status) {
        boolean bad = "banned".equals(status) || "deleted".equals(status);
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("status", status);
        m.put("accountStatus", status);
        m.put("account_status", status);
        m.put("isBlocked", bad);
        m.put("blocked", bad);
        m.put("isBanned", bad);
        m.put("banned", bad);
        if ("active".equals(status)) {
            m.put("banReason", com.google.firebase.firestore.FieldValue.delete());
        }
        return m;
    }

    /** Restores a user to active (Unban / Restore): writes all status fields, then re-reads from the server to confirm. */
    private void applyActiveStatus(User user, String okMessage) {
        final com.google.firebase.firestore.DocumentReference ref =
                FirebaseHelper.getUsersFirestoreRef().document(user.getUid());
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("status", "active");
        m.put("accountStatus", "active");
        m.put("account_status", "active");
        m.put("isBlocked", false);
        m.put("blocked", false);
        m.put("isBanned", false);
        m.put("banned", false);
        m.put("banReason", "");
        m.put("unbannedAt", System.currentTimeMillis());

        ref.set(m, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener(aVoid ->
                        ref.get(com.google.firebase.firestore.Source.SERVER)
                                .addOnSuccessListener(doc -> {
                                    if (!isAdded()) return;
                                    String st = doc.getString("status");
                                    if ("active".equals(st)) {
                                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), okMessage);
                                    } else {
                                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Saved, but server still shows status=" + st
                                                        + ". Check Firestore rules / another writer.");
                                    }
                                })
                                .addOnFailureListener(e -> {
                                    if (isAdded()) com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), okMessage);
                                }))
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Unban failed: " + e.getMessage());
                    }
                });
    }
}
