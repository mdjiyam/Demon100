package com.jiyam.primetourbd.admin.ui.deposits;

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
import com.jiyam.primetourbd.admin.data.PaymentModeHelper;
import com.jiyam.primetourbd.admin.data.model.DepositRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DepositsFragment extends Fragment implements DepositAdapter.OnDepositActionListener {

    private RecyclerView recyclerViewDeposits;
    private DepositAdapter adapter;
    private ProgressBar progressBarDeposits;
    private View layoutEmptyDeposits;
    private TextView tvEmptyDepositsText;
    private TextView tvDepositsSubtitle;
    private TabLayout tabLayoutDeposits;

    private final List<DepositRequest> allDepositsList = new ArrayList<>();
    private final List<DepositRequest> filteredDepositsList = new ArrayList<>();
    private ListenerRegistration depositsListener;
    private ListenerRegistration autoListener;
    private final List<DepositRequest> autoDepositsList = new ArrayList<>();
    private final java.util.Map<String, String> userNames = new java.util.HashMap<>();
    private final Runnable modeChangeListener = () -> {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(this::filterDepositsByTab);
    };

    // ---- date range filter (applies to every tab) ----
    private int dateRange = 0;                // 0 all time, 1 today, 2 last 7 days, 3 last month, 4 custom
    private long customFrom = 0, customTo = 0;
    private android.widget.LinearLayout layoutDateChips;
    private final java.util.Map<String, String> providerByTrx = new java.util.HashMap<>();
    private final java.util.Set<String> providerAsked = new java.util.HashSet<>();

    private boolean inDateRange(long ts) {
        if (dateRange == 0) return true;
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0);
        long from, to = Long.MAX_VALUE;
        if (dateRange == 1) from = c.getTimeInMillis();
        else if (dateRange == 2) { c.add(java.util.Calendar.DAY_OF_YEAR, -6); from = c.getTimeInMillis(); }
        else if (dateRange == 3) { c.add(java.util.Calendar.DAY_OF_YEAR, -29); from = c.getTimeInMillis(); }
        else { from = customFrom; to = customTo; }
        return ts >= from && ts <= to;
    }

    private void buildDateChips() {
        if (layoutDateChips == null || !isAdded()) return;
        layoutDateChips.removeAllViews();
        String[] names = {"All Time", "Today", "Last 7 Days", "Last Month", "Custom Range"};
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            boolean sel = dateRange == i;
            TextView t = new TextView(requireContext());
            String label = names[i];
            if (i == 4 && sel && customFrom > 0) {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd MMM", java.util.Locale.ENGLISH);
                label = f.format(new java.util.Date(customFrom)) + " → " + f.format(new java.util.Date(customTo));
            }
            t.setText(label);
            t.setTextSize(12);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setTextColor(sel ? android.graphics.Color.WHITE : android.graphics.Color.parseColor("#8B95A8"));
            t.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(sel ? android.graphics.Color.parseColor("#6366F1") : android.graphics.Color.parseColor("#131828"));
            g.setCornerRadius(20 * d);
            g.setStroke((int) d, sel ? android.graphics.Color.parseColor("#6366F1") : android.graphics.Color.parseColor("#222C42"));
            t.setBackground(g);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = (int) (8 * d);
            t.setLayoutParams(lp);
            t.setOnClickListener(v -> {
                if (idx == 4) pickCustomRange();
                else { dateRange = idx; buildDateChips(); filterDepositsByTab(); }
            });
            layoutDateChips.addView(t);
        }
    }

    private boolean rangePickerOpen = false;

    private void pickCustomRange() {
        if (rangePickerOpen) return;
        rangePickerOpen = true;
        com.google.android.material.datepicker.MaterialDatePicker.Builder<androidx.core.util.Pair<Long, Long>> bld =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText("Select date range (start – end)");
        if (customFrom > 0 && customTo > 0) {
            bld.setSelection(new androidx.core.util.Pair<>(utcOf(customFrom), utcOf(customTo)));
        }
        com.google.android.material.datepicker.MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker = bld.build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel == null || sel.first == null || sel.second == null) return;
            customFrom = localDayBound(sel.first, false);
            customTo = localDayBound(sel.second, true);
            dateRange = 4;
            buildDateChips();
            filterDepositsByTab();
        });
        picker.addOnDismissListener(d -> rangePickerOpen = false);
        picker.show(getParentFragmentManager(), "deposit_range");
    }

    private static long utcOf(long localMillis) {
        java.util.Calendar l = java.util.Calendar.getInstance();
        l.setTimeInMillis(localMillis);
        java.util.Calendar u = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        u.clear();
        u.set(l.get(java.util.Calendar.YEAR), l.get(java.util.Calendar.MONTH), l.get(java.util.Calendar.DAY_OF_MONTH), 0, 0, 0);
        return u.getTimeInMillis();
    }

    /** MaterialDatePicker gives UTC-midnight millis; convert to the phone's local start/end of that day. */
    private static long localDayBound(long utcMillis, boolean endOfDay) {
        java.util.Calendar u = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        u.setTimeInMillis(utcMillis);
        java.util.Calendar l = java.util.Calendar.getInstance();
        l.clear();
        if (endOfDay) l.set(u.get(java.util.Calendar.YEAR), u.get(java.util.Calendar.MONTH), u.get(java.util.Calendar.DAY_OF_MONTH), 23, 59, 59);
        else l.set(u.get(java.util.Calendar.YEAR), u.get(java.util.Calendar.MONTH), u.get(java.util.Calendar.DAY_OF_MONTH), 0, 0, 0);
        l.set(java.util.Calendar.MILLISECOND, endOfDay ? 999 : 0);
        return l.getTimeInMillis();
    }

    private static String detectWallet(Object raw) {
        String t;
        if (raw instanceof java.util.Map) {
            StringBuilder sb = new StringBuilder();
            for (Object v : ((java.util.Map<?, ?>) raw).values()) sb.append(v).append(' ');
            t = sb.toString().toLowerCase(java.util.Locale.ROOT);
        } else {
            t = raw == null ? "" : String.valueOf(raw).toLowerCase(java.util.Locale.ROOT);
        }
        if (t.contains("bkash") || t.contains("বিকাশ")) return "bKash";
        if (t.contains("nagad") || t.contains("নগদ")) return "Nagad";
        if (t.contains("rocket") || t.contains("রকেট")) return "Rocket";
        if (t.contains("upay")) return "Upay";
        return "";
    }

    /** Last resort for old records: bKash TrxIDs are 10 chars (letters+digits), Nagad 8 chars, Rocket digits only. */
    private static String guessWalletFromTrx(String trx) {
        if (trx == null) return "";
        String t = trx.trim().toUpperCase(java.util.Locale.ROOT);
        if (t.matches("[0-9]{10,12}")) return "Rocket";
        if (t.matches("[A-Z0-9]{10}") && t.matches(".*[A-Z].*")) return "bKash";
        if (t.matches("[A-Z0-9]{8}")) return "Nagad";
        return "";
    }

    /** Old auto payments have no provider saved: read it from the SMS Reader record once. */
    private void lookupProvider(String trx) {
        if (trx == null || trx.isEmpty() || "N/A".equals(trx) || !providerAsked.add(trx)) return;
        try {
            com.google.firebase.database.FirebaseDatabase.getInstance().getReference("XNXANIKPAY").child(trx).get()
                    .addOnSuccessListener(n -> {
                        String w = n.exists() ? detectWallet(n.getValue()) : "";
                        if (!w.isEmpty() && isAdded()) {
                            providerByTrx.put(trx, w);
                            rebuildAutoList(lastAutoSnapshot);
                        }
                    });
        } catch (Exception ignored) { }
    }

    private String currentTab = "pending"; // "pending", "accepted", "rejected", "all"

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_deposits, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        PaymentModeHelper.startListening(requireContext());
        PaymentModeHelper.addListener(modeChangeListener);
        fetchDepositsFromFirestore();
        fetchAutoPayments();
        com.jiyam.primetourbd.admin.utils.UserDirectory.load(this::applyDirectory);

        return view;
    }

    private void initViews(View view) {
        recyclerViewDeposits = view.findViewById(R.id.recyclerViewDeposits);
        progressBarDeposits = view.findViewById(R.id.progressBarDeposits);
        layoutEmptyDeposits = view.findViewById(R.id.layoutEmptyDeposits);
        tvEmptyDepositsText = view.findViewById(R.id.tvEmptyDepositsText);
        tvDepositsSubtitle = view.findViewById(R.id.tvDepositsSubtitle);
        tabLayoutDeposits = view.findViewById(R.id.tabLayoutDeposits);
        layoutDateChips = view.findViewById(R.id.layoutDepositDateChips);
        buildDateChips();
    }

    private void setupRecyclerView() {
        adapter = new DepositAdapter(requireContext(), this);
        recyclerViewDeposits.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerViewDeposits.setAdapter(adapter);
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnBackDeposits).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        tabLayoutDeposits.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int pos = tab.getPosition();
                if (pos == 0) {
                    currentTab = "pending";
                } else if (pos == 1) {
                    currentTab = "accepted";
                } else if (pos == 2) {
                    currentTab = "rejected";
                } else if (pos == 3) {
                    currentTab = "all";
                } else {
                    currentTab = "auto";
                }
                filterDepositsByTab();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void fetchDepositsFromFirestore() {
        progressBarDeposits.setVisibility(View.VISIBLE);

        depositsListener = FirebaseHelper.getDepositsFirestoreRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded()) return;
            progressBarDeposits.setVisibility(View.GONE);

            if (error != null) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + error.getMessage());
                return;
            }

            allDepositsList.clear();
            int pendingCount = 0;

            if (snapshot != null) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    DepositRequest req = doc.toObject(DepositRequest.class);
                    if (req == null) req = new DepositRequest();
                    if (req.getId() == null) req.setId(doc.getId());

                    // Fallbacks for alternative key namings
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
                    if (req.getTrxId().equals("N/A")) {
                        String t = doc.getString("transaction_id");
                        if (t == null) t = doc.getString("trx_id");
                        if (t != null) req.setTrxId(t);
                    }
                    if (req.getSenderNumber().equals("N/A")) {
                        String s = doc.getString("number");
                        if (s == null) s = doc.getString("sender_number");
                        if (s != null) req.setSenderNumber(s);
                    }

                    long ts = readMillis(doc, "createdAt", "timestamp", "time", "created_at");
                    if (ts <= 0) ts = req.getTimestamp();
                    if (ts > 0) {
                        req.setTimestamp(ts);
                        req.setDate(formatRequestDate(ts));
                    } else if (req.getDate() == null || req.getDate().isEmpty()
                            || req.getDate().equalsIgnoreCase("Just Now")
                            || req.getDate().equalsIgnoreCase("Just now")) {
                        req.setDate(formatRequestDate(System.currentTimeMillis()));
                    }

                    if ("pending".equalsIgnoreCase(req.getStatus())) {
                        pendingCount++;
                    }

                    enrichUser(req);
                    allDepositsList.add(req);
                }
            }

            if (PaymentModeHelper.isAuto(requireContext())) {
                tvDepositsSubtitle.setText("Auto Payment ON — pending hidden (SMS auto)");
            } else {
                tvDepositsSubtitle.setText("Manual Payment — " + pendingCount + " Pending • Total " + allDepositsList.size());
            }
            filterDepositsByTab();
        });
    }

    /** Auto payments = transactions written by the SMS auto-verify (method "Auto Deposit"). */
    private void fetchAutoPayments() {
        // user names (uid -> name) for display
        FirebaseHelper.getUsersFirestoreRef().get().addOnSuccessListener(qs -> {
            if (qs == null) return;
            for (DocumentSnapshot u : qs.getDocuments()) {
                String n = u.getString("username");
                if (n == null || n.trim().isEmpty()) n = u.getString("name");
                if (n != null && !n.trim().isEmpty()) userNames.put(u.getId(), n);
            }
            if (isAdded()) rebuildAutoList(lastAutoSnapshot);
        });

        autoListener = FirebaseHelper.getTransactionsFirestoreRef()
                .whereEqualTo("method", "Auto Deposit")
                .addSnapshotListener((snapshot, error) -> {
                    if (!isAdded()) return;
                    if (error != null) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Auto payments: " + error.getMessage());
                        return;
                    }
                    lastAutoSnapshot = snapshot;
                    rebuildAutoList(snapshot);
                });
    }

    private com.google.firebase.firestore.QuerySnapshot lastAutoSnapshot;

    private void rebuildAutoList(com.google.firebase.firestore.QuerySnapshot snapshot) {
        autoDepositsList.clear();
        if (snapshot != null) {
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                DepositRequest r = new DepositRequest();
                r.setId(doc.getId());
                r.setAuto(true);
                r.setStatus("approved");
                String uid = doc.getString("userId");
                r.setUserId(uid == null ? "" : uid);
                String name = uid != null ? userNames.get(uid) : null;
                r.setUserName(name != null ? name : "User");
                r.setPtbId(com.jiyam.primetourbd.admin.utils.UserDirectory.ptbId(uid));
                Object amt = doc.get("amount");
                if (amt instanceof Number) r.setAmount(((Number) amt).doubleValue());
                String prov = doc.getString("provider");
                if (prov == null || prov.isEmpty()) prov = detectWallet(doc.getString("wallet"));
                String note = doc.getString("note");
                String trx = "N/A";
                if (note != null) {
                    int i = note.indexOf("TrxID");
                    if (i >= 0) trx = note.substring(i + 5).trim();
                }
                r.setTrxId(trx);
                if (prov == null || prov.isEmpty()) {
                    prov = providerByTrx.get(trx);
                    if (prov == null || prov.isEmpty()) { prov = ""; lookupProvider(trx); }
                }
                if (prov.isEmpty()) prov = guessWalletFromTrx(trx);
                r.setMethod(prov.isEmpty() ? "Auto Deposit" : prov + " · Auto");
                long ts = readMillis(doc, "createdAt", "timestamp", "time", "created_at");
                r.setTimestamp(ts);
                if (ts > 0) r.setDate(formatRequestDate(ts));
                autoDepositsList.add(r);
            }
        }
        // Serial: oldest = #1 ... newest = highest number; list shown newest first
        java.util.Collections.sort(autoDepositsList, (a, b) -> Long.compare(a.getTimestamp(), b.getTimestamp()));
        for (int i = 0; i < autoDepositsList.size(); i++) autoDepositsList.get(i).setSerial(i + 1);
        java.util.Collections.reverse(autoDepositsList);
        if ("auto".equals(currentTab)) filterDepositsByTab();
    }


    /** Real user name + PTB ID from the users collection (request docs often hold "Player"/"User"). */
    private void enrichUser(DepositRequest req) {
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
        for (DepositRequest r : allDepositsList) enrichUser(r);
        filterDepositsByTab();
    }

    private void filterDepositsByTab() {
        filteredDepositsList.clear();
        boolean autoOn = PaymentModeHelper.isAuto(requireContext());

        if ("auto".equals(currentTab)) {
            for (DepositRequest r0 : autoDepositsList) if (inDateRange(r0.getTimestamp())) filteredDepositsList.add(r0); // newest first, serial kept
            adapter.setDeposits(filteredDepositsList);
            boolean empty = filteredDepositsList.isEmpty();
            layoutEmptyDeposits.setVisibility(empty ? View.VISIBLE : View.GONE);
            if (recyclerViewDeposits != null) recyclerViewDeposits.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (tvEmptyDepositsText != null) tvEmptyDepositsText.setText("No auto payments yet");
            if (tvDepositsSubtitle != null) {
                double sum = 0;
                for (DepositRequest r : filteredDepositsList) sum += r.getAmount();
                tvDepositsSubtitle.setText("Auto Payment — " + filteredDepositsList.size() + " paid • ৳"
                        + String.format(java.util.Locale.US, "%.0f", sum) + " total");
            }
            return;
        }

        for (DepositRequest req : allDepositsList) {
            String status = req.getStatus() != null ? req.getStatus() : "";

            if ("all".equalsIgnoreCase(currentTab)) {
                // Auto ON: hide pending from list (cannot manual-pay)
                if (autoOn && "pending".equalsIgnoreCase(status)) continue;
                filteredDepositsList.add(req);
            } else if ("accepted".equalsIgnoreCase(currentTab)) {
                if ("approved".equalsIgnoreCase(status) || "accepted".equalsIgnoreCase(status)) {
                    filteredDepositsList.add(req);
                }
            } else if ("rejected".equalsIgnoreCase(currentTab)) {
                if ("rejected".equalsIgnoreCase(status)) {
                    filteredDepositsList.add(req);
                }
            } else {
                // pending tab
                if (autoOn) {
                    continue; // Auto → pending দেখাবে না
                }
                if ("pending".equalsIgnoreCase(status)) {
                    filteredDepositsList.add(req);
                }
            }
        }

        // date range filter (Today / Last 7 Days / Last Month / Custom Range)
        for (java.util.Iterator<DepositRequest> it = filteredDepositsList.iterator(); it.hasNext(); ) {
            if (!inDateRange(it.next().getTimestamp())) it.remove();
        }

        // Newest deposit first, oldest at the bottom
        java.util.Collections.sort(filteredDepositsList, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));

        adapter.setDeposits(filteredDepositsList);

        if (filteredDepositsList.isEmpty()) {
            layoutEmptyDeposits.setVisibility(View.VISIBLE);
            if (recyclerViewDeposits != null) recyclerViewDeposits.setVisibility(View.GONE);
            if (tvEmptyDepositsText != null) {
                if (autoOn && "pending".equalsIgnoreCase(currentTab)) {
                    tvEmptyDepositsText.setText(
                            "Auto Payment চালু আছে\n\nPending request এখন দেখাবে না।\nManual Payment চালু করলে এখানে request এসে Accept করতে পারবেন।"
                    );
                } else {
                    tvEmptyDepositsText.setText("No " + currentTab + " deposit requests found");
                }
            }
        } else {
            layoutEmptyDeposits.setVisibility(View.GONE);
            if (recyclerViewDeposits != null) recyclerViewDeposits.setVisibility(View.VISIBLE);
        }

        if (tvDepositsSubtitle != null) {
            int pendingCount = 0;
            for (DepositRequest r : allDepositsList) {
                if (r.getStatus() != null && "pending".equalsIgnoreCase(r.getStatus())) pendingCount++;
            }
            if (autoOn) {
                tvDepositsSubtitle.setText("Auto Payment ON — pending লুকানো (" + pendingCount + " waiting for SMS)");
            } else {
                tvDepositsSubtitle.setText("Manual Payment — " + pendingCount + " Pending • Accept করতে পারবেন");
            }
        }
    }

    @Override
    public void onAcceptDeposit(DepositRequest request) {
        if (request.getId() == null) return;
        if (PaymentModeHelper.isAuto(requireContext())) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Auto Payment ON — manual accept বন্ধ। Manual mode চালু করুন।");
            return;
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Accept Deposit")
                .setMessage("Accept ৳" + String.format(Locale.US, "%.2f", request.getAmount()) + " for " + request.getUserName() + "?\nThis will credit their Deposit Balance.")
                .setPositiveButton("Accept & Credit", (dialog, which) -> {
                    DocumentReference depRef = FirebaseHelper.getDepositsFirestoreRef().document(request.getId());
                    String userId = request.getUserId();
                    double amountToAdd = request.getAmount();

                    com.jiyam.primetourbd.admin.data.DepositBonusHelper.find(amountToAdd, bonusAmt -> {
                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        // ALL READS FIRST (Firestore rule)
                        DocumentSnapshot depSnapshot = transaction.get(depRef);
                        if (!depSnapshot.exists()) {
                            throw new RuntimeException("Deposit request not found");
                        }
                        String currentStatus = depSnapshot.getString("status");
                        if (currentStatus != null && !currentStatus.equalsIgnoreCase("pending")) {
                            throw new RuntimeException("Already processed (" + currentStatus + ")");
                        }

                        DocumentReference userRef = null;
                        DocumentSnapshot userSnapshot = null;
                        double currentDeposit = 0.0;
                        if (userId != null && !userId.isEmpty() && amountToAdd > 0) {
                            userRef = FirebaseHelper.getUsersFirestoreRef().document(userId);
                            userSnapshot = transaction.get(userRef);
                            if (userSnapshot.exists()) {
                                Double d = userSnapshot.getDouble("depositBalance");
                                if (d == null) d = userSnapshot.getDouble("deposit_balance");
                                if (d != null) currentDeposit = d;
                            }
                        }

                        // ALL WRITES AFTER READS
                        Map<String, Object> depUpdates = new HashMap<>();
                        depUpdates.put("status", "approved");
                        depUpdates.put("approvedAt", System.currentTimeMillis());
                        if (bonusAmt > 0) depUpdates.put("bonusGiven", bonusAmt);
                        if (userRef == null || userSnapshot == null || !userSnapshot.exists()) {
                            // Never create a ghost user document: refuse instead of silently skipping
                            throw new IllegalStateException("User account not found - cannot credit balance");
                        }
                        transaction.update(depRef, depUpdates);

                        double newDeposit = currentDeposit + amountToAdd + bonusAmt;
                        transaction.update(userRef,
                                "depositBalance", newDeposit,
                                "deposit_balance", newDeposit);
                        return null;
                    }).addOnSuccessListener(aVoid -> {
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), bonusAmt > 0 ? "Deposit accepted successfully! Bonus ৳" + (long) bonusAmt + " added" : "Deposit accepted & balance credited successfully!");
                        }
                        // Create transaction audit log
                        if (userId != null && !userId.isEmpty() && amountToAdd > 0) {
                            DocumentReference txRef = FirebaseHelper.getTransactionsFirestoreRef().document();
                            Map<String, Object> tx = new HashMap<>();
                            tx.put("id", txRef.getId());
                            tx.put("userId", userId);
                            tx.put("type", "deposit");
                            tx.put("amount", amountToAdd);
                            tx.put("method", request.getMethod());
                            tx.put("senderNumber", request.getSenderNumber());
                            tx.put("trxId", request.getTrxId());
                            tx.put("status", "approved");
                            tx.put("timestamp", System.currentTimeMillis());
                            tx.put("description", "Deposit via " + request.getMethod() + " (Trx: " + request.getTrxId() + ")");
                            txRef.set(tx);
                            if (bonusAmt > 0) {
                                DocumentReference bRef = FirebaseHelper.getTransactionsFirestoreRef().document();
                                Map<String, Object> bt = new HashMap<>();
                                bt.put("id", bRef.getId());
                                bt.put("userId", userId);
                                bt.put("type", "bonus");
                                bt.put("amount", bonusAmt);
                                bt.put("status", "approved");
                                bt.put("timestamp", System.currentTimeMillis());
                                bt.put("description", "Deposit bonus for ৳" + (long) amountToAdd + " deposit");
                                bRef.set(bt);
                            }
                        }
                    }).addOnFailureListener(e -> {
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Action failed: " + e.getMessage());
                        }
                    });
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onRejectDeposit(DepositRequest request) {
        if (request.getId() == null) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Reject Deposit")
                .setMessage("Are you sure you want to reject this deposit of ৳" + String.format(Locale.US, "%.2f", request.getAmount()) + "?")
                .setPositiveButton("Reject", (dialog, which) -> {
                    DocumentReference depRef = FirebaseHelper.getDepositsFirestoreRef().document(request.getId());

                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        DocumentSnapshot depSnapshot = transaction.get(depRef);
                        if (!depSnapshot.exists()) {
                            throw new RuntimeException("Deposit request not found");
                        }
                        String currentStatus = depSnapshot.getString("status");
                        if (currentStatus != null && !currentStatus.equalsIgnoreCase("pending")) {
                            throw new RuntimeException("Already processed (" + currentStatus + ")");
                        }

                        Map<String, Object> map = new HashMap<>();
                        map.put("status", "rejected");
                        map.put("rejectedAt", System.currentTimeMillis());
                        transaction.update(depRef, map);
                        return null;
                    }).addOnSuccessListener(aVoid -> {
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Deposit Rejected");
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
    public void onDestroyView() {
        super.onDestroyView();
        PaymentModeHelper.removeListener(modeChangeListener);
        if (depositsListener != null) {
            depositsListener.remove();
        }
        if (autoListener != null) {
            autoListener.remove();
        }
    }

    private static String formatRequestDate(long ms) {
        if (ms <= 0) ms = System.currentTimeMillis();
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.ENGLISH);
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
                try { return Long.parseLong(((String) v).trim()); } catch (Exception ignored) {}
            }
        }
        return 0L;
    }

}
