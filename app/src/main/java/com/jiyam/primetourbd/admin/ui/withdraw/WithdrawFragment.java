package com.jiyam.primetourbd.admin.ui.withdraw;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.WithdrawRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WithdrawFragment extends Fragment implements WithdrawAdapter.OnWithdrawActionListener {

    private RecyclerView recyclerViewWithdraw;
    private WithdrawAdapter adapter;
    private ProgressBar progressBarWithdraw;
    private View layoutEmptyWithdraw;
    private TextView tvEmptyWithdrawText;
    private TextView tvWithdrawSubtitle;
    private TabLayout tabLayoutWithdraw;

    private final List<WithdrawRequest> allWithdrawList = new ArrayList<>();
    private final List<WithdrawRequest> filteredWithdrawList = new ArrayList<>();
    private ListenerRegistration withdrawListener;

    private String currentTab = "pending"; // "pending", "accepted", "rejected", "all"

    // Date range filter: -1 = all, 0 = custom, otherwise number of days
    private int rangeDays = -1;
    private long customFrom = 0L, customTo = Long.MAX_VALUE;
    private TextView tvWithdrawCount;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_withdraw, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        setupRangeChips(view);
        fetchWithdrawsFromFirestore();
        com.jiyam.primetourbd.admin.utils.UserDirectory.load(this::applyDirectory);

        return view;
    }

    private void initViews(View view) {
        recyclerViewWithdraw = view.findViewById(R.id.recyclerViewWithdraw);
        progressBarWithdraw = view.findViewById(R.id.progressBarWithdraw);
        layoutEmptyWithdraw = view.findViewById(R.id.layoutEmptyWithdraw);
        tvEmptyWithdrawText = view.findViewById(R.id.tvEmptyWithdrawText);
        tvWithdrawSubtitle = view.findViewById(R.id.tvWithdrawSubtitle);
        tabLayoutWithdraw = view.findViewById(R.id.tabLayoutWithdraw);
        tvWithdrawCount = view.findViewById(R.id.tvWithdrawCount);
    }

    private void setupRangeChips(View view) {
        com.google.android.material.chip.ChipGroup group = view.findViewById(R.id.chipGroupWithdrawRange);
        if (group == null) return;
        String[] labels = {"All", "1 Day", "3 Days", "7 Days", "14 Days", "30 Days", "365 Days", "Custom"};
        int[] values = {-1, 1, 3, 7, 14, 30, 365, 0};
        android.content.Context ctx = requireContext();
        android.content.res.ColorStateList bg = new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{0xFF6C63FF, 0xFF1C1C2B});
        android.content.res.ColorStateList fg = new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{0xFFFFFFFF, 0xFFB0B0C0});
        for (int i = 0; i < labels.length; i++) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(ctx);
            chip.setText(labels[i]);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setChipBackgroundColor(bg);
            chip.setTextColor(fg);
            chip.setChipStrokeWidth(0f);
            chip.setId(View.generateViewId());
            final int val = values[i];
            chip.setOnClickListener(v -> {
                if (val == 0) {
                    showCustomRangePicker(chip);
                } else {
                    rangeDays = val;
                    filterWithdrawsByTab();
                }
            });
            group.addView(chip);
            if (val == rangeDays) chip.setChecked(true);
        }
    }

    private void showCustomRangePicker(com.google.android.material.chip.Chip chip) {
        com.google.android.material.datepicker.MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText("Select date range").build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel == null || sel.first == null || sel.second == null) return;
            rangeDays = 0;
            // The picker returns UTC midnights; convert to the device's local day boundaries.
            java.util.Calendar utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
            utc.setTimeInMillis(sel.first);
            java.util.Calendar from = java.util.Calendar.getInstance();
            from.clear();
            from.set(utc.get(java.util.Calendar.YEAR), utc.get(java.util.Calendar.MONTH), utc.get(java.util.Calendar.DAY_OF_MONTH), 0, 0, 0);
            utc.setTimeInMillis(sel.second);
            java.util.Calendar to = java.util.Calendar.getInstance();
            to.clear();
            to.set(utc.get(java.util.Calendar.YEAR), utc.get(java.util.Calendar.MONTH), utc.get(java.util.Calendar.DAY_OF_MONTH), 23, 59, 59);
            customFrom = from.getTimeInMillis();
            customTo = to.getTimeInMillis() + 999;
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd MMM", Locale.ENGLISH);
            chip.setText(f.format(new java.util.Date(customFrom)) + " - " + f.format(new java.util.Date(customTo)));
            filterWithdrawsByTab();
        });
        picker.show(getParentFragmentManager(), "withdraw_range");
    }

    private boolean inRange(WithdrawRequest req, long now) {
        if (rangeDays == -1) return true;
        long ts = req.getTimestamp();
        if (ts <= 0) return false;
        if (rangeDays == 0) return ts >= customFrom && ts <= customTo;
        return ts >= now - rangeDays * 24L * 3600L * 1000L;
    }

    private void setupRecyclerView() {
        adapter = new WithdrawAdapter(requireContext(), this);
        recyclerViewWithdraw.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerViewWithdraw.setAdapter(adapter);
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnBackWithdraw).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        tabLayoutWithdraw.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int pos = tab.getPosition();
                if (pos == 0) {
                    currentTab = "pending";
                } else if (pos == 1) {
                    currentTab = "accepted";
                } else if (pos == 2) {
                    currentTab = "rejected";
                } else {
                    currentTab = "all";
                }
                filterWithdrawsByTab();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void fetchWithdrawsFromFirestore() {
        progressBarWithdraw.setVisibility(View.VISIBLE);

        withdrawListener = FirebaseHelper.getWithdrawalsFirestoreRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded()) return;
            progressBarWithdraw.setVisibility(View.GONE);

            if (error != null) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + error.getMessage());
                return;
            }

            allWithdrawList.clear();
            int pendingCount = 0;

            if (snapshot != null) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    WithdrawRequest req = doc.toObject(WithdrawRequest.class);
                    if (req == null) req = new WithdrawRequest();
                    if (req.getId() == null) req.setId(doc.getId());

                    if (req.getUserId().isEmpty()) {
                        String u = doc.getString("uid");
                        if (u == null) u = doc.getString("user_id");
                        if (u != null) req.setUserId(u);
                    }
                    if (req.getUserName().equals("User")) {
                        String n = doc.getString("name");
                        if (n == null) n = doc.getString("user_name");
                        if (n != null) req.setUserName(n);
                    }
                    if (req.getNumber().equals("N/A")) {
                        String num = doc.getString("phone");
                        if (num == null) num = doc.getString("account_number");
                        if (num != null) req.setNumber(num);
                    }

                    if ("pending".equalsIgnoreCase(req.getStatus())) {
                        pendingCount++;
                    }

                    
                    long ts = readMillis(doc, "createdAt", "timestamp", "time", "created_at");
                    if (ts <= 0 && req.getTimestamp() > 0) ts = req.getTimestamp();
                    if (ts <= 0) ts = parseDateString(req.getDate());
                    if (ts > 0) {
                        req.setTimestamp(ts);
                        req.setDate(formatRequestDate(ts));
                    } else if (req.getDate() == null || req.getDate().isEmpty()
                            || req.getDate().equalsIgnoreCase("Just Now")
                            || req.getDate().equalsIgnoreCase("Just now")) {
                        req.setDate(formatRequestDate(System.currentTimeMillis()));
                    }

                    enrichUser(req);
                    allWithdrawList.add(req);
                }
            }

            tvWithdrawSubtitle.setText("Total " + allWithdrawList.size() + " Requests • " + pendingCount + " Pending");
            filterWithdrawsByTab();
        });
    }


    /** Real user name + PTB ID from the users collection (request docs often hold "Player"/"User"). */
    private void enrichUser(WithdrawRequest req) {
        String uid = req.getUserId();
        if (uid == null || uid.isEmpty()) return;
        String real = com.jiyam.primetourbd.admin.utils.UserDirectory.name(uid);
        String cur = req.getUserName();
        if (real != null && !real.isEmpty()
                && (cur == null || cur.trim().isEmpty() || cur.equalsIgnoreCase("User")
                || cur.equalsIgnoreCase("Player") || cur.equalsIgnoreCase("Unknown User"))) {
            req.setUserName(real);
        }
        String p = com.jiyam.primetourbd.admin.utils.UserDirectory.ptbId(uid);
        if (p != null && !p.isEmpty()) req.setPtbId(p);
    }

    private void applyDirectory() {
        if (!isAdded()) return;
        for (WithdrawRequest r : allWithdrawList) enrichUser(r);
        filterWithdrawsByTab();
    }

    private void filterWithdrawsByTab() {
        filteredWithdrawList.clear();
        long now = System.currentTimeMillis();

        // Newest first: today's requests on top, older ones below
        java.util.Collections.sort(allWithdrawList, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));

        for (WithdrawRequest req : allWithdrawList) {
            String status = req.getStatus();
            if (!inRange(req, now)) continue;

            if ("all".equalsIgnoreCase(currentTab)) {
                filteredWithdrawList.add(req);
            } else if ("accepted".equalsIgnoreCase(currentTab)) {
                if ("approved".equalsIgnoreCase(status) || "accepted".equalsIgnoreCase(status)) {
                    filteredWithdrawList.add(req);
                }
            } else if ("rejected".equalsIgnoreCase(currentTab)) {
                if ("rejected".equalsIgnoreCase(status)) {
                    filteredWithdrawList.add(req);
                }
            } else {
                if ("pending".equalsIgnoreCase(status)) {
                    filteredWithdrawList.add(req);
                }
            }
        }

        adapter.setWithdraws(filteredWithdrawList);
        if (tvWithdrawCount != null) {
            double total = 0;
            for (WithdrawRequest r : filteredWithdrawList) total += r.getAmount();
            tvWithdrawCount.setText(filteredWithdrawList.size() + " requests • ৳" + String.format(Locale.US, "%.2f", total));
        }

        if (filteredWithdrawList.isEmpty()) {
            layoutEmptyWithdraw.setVisibility(View.VISIBLE);
            tvEmptyWithdrawText.setText("No " + currentTab + " withdraw requests found");
        } else {
            layoutEmptyWithdraw.setVisibility(View.GONE);
        }
    }

    @Override
    public void onAcceptWithdraw(WithdrawRequest request) {
        if (request.getId() == null) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Mark as Paid (Accept)")
                .setMessage("Have you transferred ৳" + String.format(Locale.US, "%.2f", request.getAmount()) + " to " + request.getNumber() + " (" + request.getMethod() + ")?\nThis will approve the request.")
                .setPositiveButton("Confirm Paid", (dialog, which) -> {
                    DocumentReference withRef = FirebaseHelper.getWithdrawalsFirestoreRef().document(request.getId());

                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        DocumentSnapshot withSnapshot = transaction.get(withRef);
                        if (!withSnapshot.exists()) {
                            throw new RuntimeException("Withdrawal request not found");
                        }
                        String currentStatus = withSnapshot.getString("status");
                        if (currentStatus != null && !currentStatus.equalsIgnoreCase("pending")) {
                            throw new RuntimeException("Already processed (" + currentStatus + ")");
                        }

                        Map<String, Object> map = new HashMap<>();
                        map.put("status", "approved");
                        map.put("approvedAt", System.currentTimeMillis());
                        transaction.update(withRef, map);
                        return null;
                    }).addOnSuccessListener(aVoid -> {
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Withdraw request approved!");
                        }
                    }).addOnFailureListener(e -> {
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Action failed: " + e.getMessage());
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onRejectWithdraw(WithdrawRequest request) {
        if (request.getId() == null) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Reject & Refund")
                .setMessage("Reject withdraw of ৳" + String.format(Locale.US, "%.2f", request.getAmount()) + "?\nThis will REFUND the money back to the user's Winning Balance.")
                .setPositiveButton("Reject & Refund", (dialog, which) -> {
                    DocumentReference withRef = FirebaseHelper.getWithdrawalsFirestoreRef().document(request.getId());
                    String userId = request.getUserId();
                    double amountToRefund = request.getAmount();

                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        // ALL READS FIRST
                        DocumentSnapshot withSnapshot = transaction.get(withRef);
                        if (!withSnapshot.exists()) {
                            throw new RuntimeException("Withdrawal request not found");
                        }
                        String currentStatus = withSnapshot.getString("status");
                        if (currentStatus != null && !currentStatus.equalsIgnoreCase("pending")) {
                            throw new RuntimeException("Already processed (" + currentStatus + ")");
                        }

                        DocumentReference userRef = null;
                        DocumentSnapshot userSnapshot = null;
                        double currentWinning = 0.0;
                        if (userId != null && !userId.isEmpty() && amountToRefund > 0) {
                            userRef = FirebaseHelper.getUsersFirestoreRef().document(userId);
                            userSnapshot = transaction.get(userRef);
                            if (userSnapshot.exists()) {
                                Double w = userSnapshot.getDouble("winningBalance");
                                if (w == null) w = userSnapshot.getDouble("winning_balance");
                                if (w != null) currentWinning = w;
                            }
                        }

                        // ALL WRITES AFTER READS
                        Map<String, Object> map = new HashMap<>();
                        map.put("status", "rejected");
                        map.put("rejectedAt", System.currentTimeMillis());
                        transaction.update(withRef, map);

                        if (userRef != null && userSnapshot != null && userSnapshot.exists()) {
                            double newWinning = currentWinning + amountToRefund;
                            transaction.update(userRef,
                                    "winningBalance", newWinning,
                                    "winning_balance", newWinning);
                        }
                        return null;
                    }).addOnSuccessListener(aVoid -> {
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Withdraw rejected & refunded!");
                        }
                        // Create transaction audit log
                        if (userId != null && !userId.isEmpty() && amountToRefund > 0) {
                            DocumentReference txRef = FirebaseHelper.getTransactionsFirestoreRef().document();
                            Map<String, Object> tx = new HashMap<>();
                            tx.put("id", txRef.getId());
                            tx.put("userId", userId);
                            tx.put("type", "refund");
                            tx.put("amount", amountToRefund);
                            tx.put("method", request.getMethod());
                            tx.put("number", request.getNumber());
                            tx.put("status", "refunded");
                            tx.put("timestamp", System.currentTimeMillis());
                            tx.put("description", "Withdraw Refund for " + request.getMethod() + " (" + request.getNumber() + ")");
                            txRef.set(tx);
                        }
                    }).addOnFailureListener(e -> {
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Action failed: " + e.getMessage());
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    /** Old requests may only have a text date like "28 Oct 2026, 05:18 PM". */
    private static long parseDateString(String d) {
        if (d == null || d.trim().isEmpty()) return 0L;
        String[] fmts = {"dd MMM yyyy, hh:mm a", "dd MMM, hh:mm a", "dd MMM yyyy"};
        for (String f : fmts) {
            try {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(f, java.util.Locale.ENGLISH);
                java.util.Date dt = sdf.parse(d.trim());
                if (dt == null) continue;
                if (!f.contains("yyyy")) {
                    java.util.Calendar c = java.util.Calendar.getInstance();
                    int y = c.get(java.util.Calendar.YEAR);
                    c.setTime(dt);
                    c.set(java.util.Calendar.YEAR, y);
                    return c.getTimeInMillis();
                }
                return dt.getTime();
            } catch (Exception ignored) { }
        }
        return 0L;
    }

    private static String formatRequestDate(long ms) {
        if (ms <= 0) ms = System.currentTimeMillis();
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                    "dd MMM yyyy, hh:mm a", java.util.Locale.ENGLISH);
            sdf.setTimeZone(java.util.TimeZone.getDefault());
            return sdf.format(new java.util.Date(ms));
        } catch (Exception e) {
            return String.valueOf(ms);
        }
    }

    private static long readMillis(com.google.firebase.firestore.DocumentSnapshot doc, String... keys) {
        if (doc == null) return 0L;
        for (String k : keys) {
            if (!doc.contains(k)) continue;
            Object v = doc.get(k);
            if (v instanceof Long) return (Long) v;
            if (v instanceof Double) return ((Double) v).longValue();
            if (v instanceof Integer) return ((Integer) v).longValue();
            if (v instanceof com.google.firebase.Timestamp) {
                return ((com.google.firebase.Timestamp) v).toDate().getTime();
            }
            if (v instanceof String) {
                try {
                    return Long.parseLong(((String) v).trim());
                } catch (Exception ignored) {
                }
            }
        }
        return 0L;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (withdrawListener != null) {
            withdrawListener.remove();
        }
    }
}
