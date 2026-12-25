package com.jiyam.primetourbd.admin.ui.orders;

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
import com.jiyam.primetourbd.admin.data.model.TopupOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OrdersFragment extends Fragment implements OrderAdapter.OnOrderActionListener {

    private RecyclerView recyclerViewOrders;
    private OrderAdapter adapter;
    private ProgressBar progressBarOrders;
    private View layoutEmptyOrders;
    private TextView tvEmptyOrdersText;
    private TextView tvOrdersSubtitle;
    private TabLayout tabLayoutOrders;

    private final List<TopupOrder> allOrdersList = new ArrayList<>();
    private final List<TopupOrder> filteredOrdersList = new ArrayList<>();
    private ListenerRegistration ordersListener;

    private String currentTab = "pending"; // "pending", "accepted", "rejected", "all"

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_orders, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        fetchOrdersFromFirestore();

        return view;
    }

    private void initViews(View view) {
        recyclerViewOrders = view.findViewById(R.id.recyclerViewOrders);
        progressBarOrders = view.findViewById(R.id.progressBarOrders);
        layoutEmptyOrders = view.findViewById(R.id.layoutEmptyOrders);
        tvEmptyOrdersText = view.findViewById(R.id.tvEmptyOrdersText);
        tvOrdersSubtitle = view.findViewById(R.id.tvOrdersSubtitle);
        tabLayoutOrders = view.findViewById(R.id.tabLayoutOrders);
    }

    private void setupRecyclerView() {
        adapter = new OrderAdapter(requireContext(), this);
        recyclerViewOrders.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerViewOrders.setAdapter(adapter);
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnBackOrders).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        tabLayoutOrders.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int pos = tab.getPosition();
                if (pos == 0) currentTab = "pending";
                else if (pos == 1) currentTab = "accepted";
                else if (pos == 2) currentTab = "rejected";
                else currentTab = "all";

                filterOrdersByTab();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void fetchOrdersFromFirestore() {
        progressBarOrders.setVisibility(View.VISIBLE);

        ordersListener = FirebaseHelper.getTopupOrdersFirestoreRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded()) return;
            progressBarOrders.setVisibility(View.GONE);

            if (error != null) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + error.getMessage());
                return;
            }

            allOrdersList.clear();
            int pendingCount = 0;

            if (snapshot != null) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    TopupOrder order = doc.toObject(TopupOrder.class);
                    if (order == null) order = new TopupOrder();
                    if (order.getId() == null) order.setId(doc.getId());

                    if (order.getPlayerUid().equals("N/A")) {
                        String uid = doc.getString("player_uid");
                        if (uid == null) uid = doc.getString("uid");
                        if (uid != null) order.setPlayerUid(uid);
                    }
                    if (order.getUserName().equals("User")) {
                        String name = doc.getString("user_name");
                        if (name == null) name = doc.getString("name");
                        if (name != null) order.setUserName(name);
                    }

                    long ts = readMillis(doc, "createdAt", "timestamp", "time", "created_at");
                    if (ts <= 0) ts = order.getTimestamp();
                    if (ts > 0) {
                        order.setTimestamp(ts);
                        order.setDate(formatRequestDate(ts));
                    } else if (order.getDate() == null || order.getDate().isEmpty()
                            || order.getDate().equalsIgnoreCase("Just Now")
                            || order.getDate().equalsIgnoreCase("Just now")) {
                        order.setDate(formatRequestDate(System.currentTimeMillis()));
                    }

                    if ("pending".equalsIgnoreCase(order.getStatus())) {
                        pendingCount++;
                    }

                    allOrdersList.add(order);
                }
            }

            // newest first (orders without a timestamp use their printed date)
            java.util.Collections.sort(allOrdersList, (a, b) -> Long.compare(orderTime(b), orderTime(a)));

            tvOrdersSubtitle.setText("Total " + allOrdersList.size() + " Orders • " + pendingCount + " Pending");
            filterOrdersByTab();
        });
    }

    private long orderTime(TopupOrder o) {
        long t = o.getTimestamp();
        if (t > 0) return t;
        String d = o.getDate();
        if (d == null) return 0L;
        String[] fmts = {"dd MMM yyyy, hh:mm a", "dd MMM, hh:mm a", "dd MMM yyyy"};
        for (String f : fmts) {
            try {
                java.util.Date dt = new java.text.SimpleDateFormat(f, Locale.ENGLISH).parse(d);
                if (dt != null) return dt.getTime();
            } catch (Exception ignored) {}
        }
        return 0L;
    }

    private void filterOrdersByTab() {
        filteredOrdersList.clear();

        for (TopupOrder order : allOrdersList) {
            String status = order.getStatus();

            if ("all".equalsIgnoreCase(currentTab)) {
                filteredOrdersList.add(order);
            } else if ("accepted".equalsIgnoreCase(currentTab)) {
                if ("approved".equalsIgnoreCase(status) || "accepted".equalsIgnoreCase(status)) {
                    filteredOrdersList.add(order);
                }
            } else if ("rejected".equalsIgnoreCase(currentTab)) {
                if ("rejected".equalsIgnoreCase(status)) {
                    filteredOrdersList.add(order);
                }
            } else {
                if ("pending".equalsIgnoreCase(status)) {
                    filteredOrdersList.add(order);
                }
            }
        }

        adapter.setOrders(filteredOrdersList);

        if (filteredOrdersList.isEmpty()) {
            layoutEmptyOrders.setVisibility(View.VISIBLE);
            tvEmptyOrdersText.setText("No " + currentTab + " top-up orders found");
        } else {
            layoutEmptyOrders.setVisibility(View.GONE);
        }
    }

    /** The user's "Topup Order" history row is created as Pending; flip it when the order is processed. */
    private void syncOrderTransaction(TopupOrder order, String newStatus) {
        String uid = order.getUserId();
        if (uid == null || uid.isEmpty()) return;
        FirebaseHelper.getTransactionsFirestoreRef().whereEqualTo("userId", uid).get()
                .addOnSuccessListener(qs -> {
                    for (DocumentSnapshot d : qs.getDocuments()) {
                        String type = d.getString("type");
                        String st = d.getString("status");
                        Double amt = d.getDouble("amount");
                        String note = d.getString("note");
                        if (type == null || !type.equalsIgnoreCase("Topup Order")) continue;
                        if (st == null || !st.equalsIgnoreCase("pending")) continue;
                        if (amt == null || Math.abs(amt - order.getAmount()) > 0.01) continue;
                        if (order.getPlayerUid() != null && note != null && !note.contains(order.getPlayerUid())) continue;
                        d.getReference().update("status", newStatus, "updatedAt", System.currentTimeMillis());
                        break;
                    }
                });
    }

    @Override
    public void onAcceptOrder(TopupOrder order) {
        if (order.getId() == null) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Complete Order")
                .setMessage("Have you sent " + order.getDiamonds() + " Diamonds to Player UID: " + order.getPlayerUid() + "?\nThis will mark the order as Completed/Accepted.")
                .setPositiveButton("Complete Order", (dialog, which) -> {
                    DocumentReference orderRef = FirebaseHelper.getTopupOrdersFirestoreRef().document(order.getId());

                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        DocumentSnapshot snap = transaction.get(orderRef);
                        if (!snap.exists()) {
                            throw new RuntimeException("Order not found");
                        }
                        String status = snap.getString("status");
                        if (status != null && !status.equalsIgnoreCase("pending")) {
                            throw new RuntimeException("Already processed (" + status + ")");
                        }

                        Map<String, Object> map = new HashMap<>();
                        map.put("status", "approved");
                        map.put("completedAt", System.currentTimeMillis());
                        transaction.update(orderRef, map);
                        return null;
                    }).addOnSuccessListener(aVoid -> {
                        syncOrderTransaction(order, "Success");
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Order Completed!");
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
    public void onRejectOrder(TopupOrder order) {
        if (order.getId() == null) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Reject & Refund Order")
                .setMessage("Reject order for " + order.getDiamonds() + " Diamonds?\nThis will REFUND ৳" + String.format(Locale.US, "%.2f", order.getAmount()) + " back to the user's Topup Balance.")
                .setPositiveButton("Reject & Refund", (dialog, which) -> {
                    DocumentReference orderRef = FirebaseHelper.getTopupOrdersFirestoreRef().document(order.getId());
                    String userId = order.getUserId();
                    double amountToRefund = order.getAmount();

                    FirebaseHelper.getFirestore().runTransaction(transaction -> {
                        // ALL READS FIRST (Firestore rule)
                        DocumentSnapshot snap = transaction.get(orderRef);
                        if (!snap.exists()) {
                            throw new RuntimeException("Order not found");
                        }
                        String status = snap.getString("status");
                        if (status != null && !status.equalsIgnoreCase("pending")) {
                            throw new RuntimeException("Already processed (" + status + ")");
                        }

                        DocumentReference userRef = null;
                        DocumentSnapshot userSnap = null;
                        double topupBal = 0.0;
                        if (userId != null && !userId.isEmpty() && amountToRefund > 0) {
                            userRef = FirebaseHelper.getUsersFirestoreRef().document(userId);
                            userSnap = transaction.get(userRef);
                            if (userSnap.exists()) {
                                Double d = userSnap.getDouble("topupBalance");
                                if (d == null) d = userSnap.getDouble("topup_balance");
                                if (d == null) d = userSnap.getDouble("topup");
                                if (d != null) topupBal = d;
                            }
                        }

                        // ALL WRITES AFTER READS
                        Map<String, Object> map = new HashMap<>();
                        map.put("status", "rejected");
                        map.put("rejectedAt", System.currentTimeMillis());
                        map.put("refunded", true);
                        transaction.update(orderRef, map);

                        if (userRef != null && userSnap != null && userSnap.exists()) {
                            double newTopup = topupBal + amountToRefund;
                            transaction.update(userRef,
                                    "topupBalance", newTopup,
                                    "topup_balance", newTopup);
                        }
                        return null;
                    }).addOnSuccessListener(aVoid -> {
                        syncOrderTransaction(order, "Rejected");
                        if (isAdded()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Order rejected & refunded!");
                        }
                        // Create transaction audit log
                        if (userId != null && !userId.isEmpty() && amountToRefund > 0) {
                            DocumentReference txRef = FirebaseHelper.getTransactionsFirestoreRef().document();
                            Map<String, Object> tx = new HashMap<>();
                            tx.put("id", txRef.getId());
                            tx.put("userId", userId);
                            tx.put("type", "order_refund");
                            tx.put("amount", amountToRefund);
                            tx.put("description", "Refund for Order (" + order.getDiamonds() + " Diamonds, UID: " + order.getPlayerUid() + ")");
                            tx.put("status", "refunded");
                            tx.put("timestamp", System.currentTimeMillis());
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
                try { return Long.parseLong(((String) v).trim()); } catch (Exception ignored) {}
            }
        }
        return 0L;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (ordersListener != null) {
            ordersListener.remove();
        }
    }
}
