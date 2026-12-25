package com.jiyam.primetourbd.admin.ui.settings;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import android.widget.EditText;
import android.widget.ProgressBar;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.FcmPushHelper;
import com.jiyam.primetourbd.admin.data.model.User;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class NotifyFragment extends Fragment {

    private RadioGroup rgAudience;
    private RadioButton rbAllUsers;
    private RadioButton rbSpecificUser;
    private RadioGroup rgNotifyCategory;
    private RadioButton rbCatApp;
    private RadioButton rbCatMatches;
    private RadioButton rbCatYours;
    private TextInputLayout layoutPtbId;
    private TextInputEditText etTargetPtbId;
    private TextInputEditText etNotifyTitle;
    private TextInputEditText etNotifyBody;
    private MaterialButton btnSendNotify;
    private MaterialButton btnSelectUser;
    private RecyclerView rvNotifications;
    private TextView tvEmptyNotifications;

    private NotificationAdapter adapter;
    private final List<NotificationItem> notificationList = new ArrayList<>();
    private ListenerRegistration historyListener;

    public static class NotificationItem {
        public String id;
        public String title;
        public String message;
        public String audience;
        public String targetType;
        public String targetPtbId;
        public String targetUserId;
        public long timestamp;

        public NotificationItem() {}
    }

    private static final int PAGE_SIZE = 20;
    private int shownLimit = PAGE_SIZE;
    private TextView tvMoreNotices;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_notify, container, false);
        initViews(view);
        setupRecyclerView();
        listenToHistory();
        return view;
    }

    private void initViews(View view) {
        rgAudience = view.findViewById(R.id.rgAudience);
        rbAllUsers = view.findViewById(R.id.rbAllUsers);
        rbSpecificUser = view.findViewById(R.id.rbSpecificUser);
        rgNotifyCategory = view.findViewById(R.id.rgNotifyCategory);
        rbCatApp = view.findViewById(R.id.rbCatApp);
        rbCatMatches = view.findViewById(R.id.rbCatMatches);
        rbCatYours = view.findViewById(R.id.rbCatYours);
        layoutPtbId = view.findViewById(R.id.layoutPtbId);
        etTargetPtbId = view.findViewById(R.id.etTargetPtbId);
        etNotifyTitle = view.findViewById(R.id.etNotifyTitle);
        etNotifyBody = view.findViewById(R.id.etNotifyBody);
        btnSendNotify = view.findViewById(R.id.btnSendNotify);
        rvNotifications = view.findViewById(R.id.rvNotifications);
        setupRangeChips(view);
        tvEmptyNotifications = view.findViewById(R.id.tvEmptyNotifications);
        tvMoreNotices = view.findViewById(R.id.tvMoreNotices);
        if (tvMoreNotices != null) {
            tvMoreNotices.setOnClickListener(v -> {
                shownLimit += PAGE_SIZE;
                applyHistoryFilter();
            });
        }

        view.findViewById(R.id.btnBackNotify).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        btnSelectUser = view.findViewById(R.id.btnSelectUser);

        rgAudience.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbSpecificUser) {
                layoutPtbId.setVisibility(View.VISIBLE);
                btnSelectUser.setVisibility(View.VISIBLE);
            } else {
                layoutPtbId.setVisibility(View.GONE);
                btnSelectUser.setVisibility(View.GONE);
            }
        });

        btnSelectUser.setOnClickListener(v -> showUserSelectionDialog());
        btnSendNotify.setOnClickListener(v -> processNotificationDispatch());
    }

    private void setupRecyclerView() {
        adapter = new NotificationAdapter(notificationList, this::confirmDeleteNotification);
        rvNotifications.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvNotifications.setAdapter(adapter);
    }

    // ---- history filter ----
    private final List<NotificationItem> allNotifications = new ArrayList<>();
    private int rangeDays = -1;           // 0 = custom, -1 = all
    private long customFrom = 0L, customTo = Long.MAX_VALUE;
    private TextView tvHistoryCount;
    private com.google.android.material.chip.ChipGroup chipGroupRange;

    private void setupRangeChips(View view) {
        chipGroupRange = view.findViewById(R.id.chipGroupRange);
        tvHistoryCount = view.findViewById(R.id.tvHistoryCount);
        String[] labels = {"3 Days", "7 Days", "14 Days", "365 Days", "All", "Custom"};
        int[] values = {3, 7, 14, 365, -1, 0};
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
                    shownLimit = PAGE_SIZE;
                    applyHistoryFilter();
                }
            });
            chipGroupRange.addView(chip);
            if (val == rangeDays) chip.setChecked(true);
        }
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

    private boolean rangePickerOpen = false;

    private void showCustomRangePicker(com.google.android.material.chip.Chip chip) {
        if (rangePickerOpen) return;
        rangePickerOpen = true;
        com.google.android.material.datepicker.MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText("Select date range").build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel == null || sel.first == null || sel.second == null) return;
            rangeDays = 0;
            shownLimit = PAGE_SIZE;
            customFrom = localDayBound(sel.first, false);
            customTo = localDayBound(sel.second, true);
            SimpleDateFormat f = new SimpleDateFormat("dd MMM", Locale.getDefault());
            chip.setText(f.format(new Date(customFrom)) + " - " + f.format(new Date(customTo)));
            applyHistoryFilter();
        });
        picker.addOnDismissListener(d -> rangePickerOpen = false);
        picker.show(getParentFragmentManager(), "notif_range");
    }

    private void applyHistoryFilter() {
        long now = System.currentTimeMillis();
        notificationList.clear();
        for (NotificationItem n : allNotifications) {
            boolean ok;
            if (rangeDays == -1) ok = true;
            else if (rangeDays == 0) ok = n.timestamp >= customFrom && n.timestamp <= customTo;
            else ok = n.timestamp == 0 || n.timestamp >= now - rangeDays * 24L * 3600 * 1000;
            if (ok) notificationList.add(n);
        }
        // Draw only a page at a time (keeps the screen smooth even with hundreds of notices)
        final int total = notificationList.size();
        if (total > shownLimit) {
            notificationList.subList(shownLimit, total).clear();
        }
        adapter.notifyDataSetChanged();
        if (tvMoreNotices != null) {
            tvMoreNotices.setVisibility(total > shownLimit ? View.VISIBLE : View.GONE);
            tvMoreNotices.setText("Show more (" + (total - shownLimit) + " more)");
        }
        if (tvHistoryCount != null) tvHistoryCount.setText(total + " notice");
        if (tvEmptyNotifications != null) {
            tvEmptyNotifications.setVisibility(notificationList.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private static long readTime(DocumentSnapshot doc, String... keys) {
        for (String k : keys) {
            Object v = doc.get(k);
            if (v instanceof Number) return ((Number) v).longValue();
            if (v instanceof com.google.firebase.Timestamp) return ((com.google.firebase.Timestamp) v).toDate().getTime();
            if (v instanceof String) { try { return Long.parseLong(((String) v).trim()); } catch (Exception ignored) {} }
        }
        return 0L;
    }

    private void listenToHistory() {
        // No orderBy/limit: orderBy("timestamp") silently hides notices that lack that field.
        historyListener = FirebaseHelper.getNotificationsFirestoreRef()
                .addSnapshotListener((snapshot, error) -> {
                    if (!isAdded()) return;
                    if (error != null) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "History load failed: " + error.getMessage());
                        return;
                    }
                    if (snapshot == null) return;
                    allNotifications.clear();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        try {
                            NotificationItem item = new NotificationItem();
                            item.id = doc.getId();
                            String title = doc.getString("title");
                            item.title = (title == null || title.trim().isEmpty()) ? "Notice" : title;

                            String body = doc.getString("body");
                            if (body == null) body = doc.getString("message");
                            item.message = body == null ? "" : body;

                            item.audience = doc.getString("audience");
                            item.targetType = doc.getString("targetType");
                            item.targetPtbId = doc.getString("targetPtbId");
                            item.targetUserId = doc.getString("targetUserId");
                            item.timestamp = readTime(doc, "timestamp", "createdAt", "created_at", "time");
                            allNotifications.add(item);
                        } catch (Exception ignored) {}
                    }
                    allNotifications.sort((x, y) -> Long.compare(y.timestamp, x.timestamp));
                    applyHistoryFilter();
                });
    }

    private void processNotificationDispatch() {
        String title = etNotifyTitle.getText() != null ? etNotifyTitle.getText().toString().trim() : "";
        String message = etNotifyBody.getText() != null ? etNotifyBody.getText().toString().trim() : "";

        if (TextUtils.isEmpty(title) || TextUtils.isEmpty(message)) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Title and message body cannot be empty");
            return;
        }

        if (rbSpecificUser.isChecked()) {
            String ptbId = etTargetPtbId.getText() != null ? etTargetPtbId.getText().toString().trim() : "";
            if (TextUtils.isEmpty(ptbId)) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Please enter target PTB ID");
                return;
            }

            btnSendNotify.setEnabled(false);
            // Lookup user in Firestore users collection
            // Fast path: targeted query by PTB ID (no download of the whole users collection)
            FirebaseHelper.getUsersFirestoreRef().whereEqualTo("ptbId", ptbId).limit(1).get()
                    .addOnSuccessListener(fast -> {
                if (!isAdded()) return;
                if (fast != null && !fast.isEmpty()) {
                    pushNotificationToFirestore(title, message, "user", ptbId, fast.getDocuments().get(0).getId());
                    return;
                }
            FirebaseHelper.getUsersFirestoreRef().get().addOnSuccessListener(querySnapshot -> {
                if (!isAdded()) return;
                String matchedUid = null;
                if (querySnapshot != null) {
                    for (DocumentSnapshot userDoc : querySnapshot.getDocuments()) {
                        String userPtb = userDoc.getString("ptbId");
                        if (userPtb == null) userPtb = userDoc.getString("ptb_id");
                        if (userPtb != null && userPtb.equalsIgnoreCase(ptbId)) {
                            matchedUid = userDoc.getId();
                            break;
                        }
                    }
                }

                if (matchedUid == null) {
                    btnSendNotify.setEnabled(true);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "User with PTB ID: " + ptbId + " not found!");
                } else {
                    pushNotificationToFirestore(title, message, "user", ptbId, matchedUid);
                }
            }).addOnFailureListener(e -> {
                if (isAdded()) {
                    btnSendNotify.setEnabled(true);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error searching user: " + e.getMessage());
                }
            });
            }).addOnFailureListener(e -> {
                if (isAdded()) {
                    btnSendNotify.setEnabled(true);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error searching user: " + e.getMessage());
                }
            });

        } else {
            btnSendNotify.setEnabled(false);
            pushNotificationToFirestore(title, message, "all", null, "all");
        }
    }

    /** Selected tab category for user app: App / Matches / Yours */
    private String getSelectedNotifyCategory() {
        if (rbCatMatches != null && rbCatMatches.isChecked()) return "Matches";
        if (rbCatYours != null && rbCatYours.isChecked()) return "Yours";
        return "App";
    }

    private void pushNotificationToFirestore(String title, String message, String audience, String targetPtbId, String targetUserId) {
        DocumentReference ref = FirebaseHelper.getNotificationsFirestoreRef().document();
        String id = ref.getId();
        long now = System.currentTimeMillis();
        String dateString = new Date().toString();

        Map<String, Object> data = new HashMap<>();
        String category = getSelectedNotifyCategory();
        // Specific-user messages default to Yours if admin left App selected
        if ("user".equals(audience) && "App".equals(category) && rbCatYours != null) {
            // keep admin choice; do not force
        }
        data.put("id", id);
        data.put("title", title);
        data.put("body", message);                          // MUST — User body পড়ে
        data.put("message", message);                       // backup
        data.put("category", category);                     // App | Matches | Yours
        data.put("audience", audience);                     // "all" or "user"
        data.put("targetUserId", targetUserId);             // uid or "all"
        data.put("targetType", "user".equals(audience) ? "specific" : "all"); // backup
        if (targetPtbId != null) data.put("targetPtbId", targetPtbId);
        data.put("createdAt", now);
        data.put("timestamp", now);
        data.put("time", dateString);

        ref.set(data).addOnCompleteListener(task -> {
            if (!isAdded()) return;
            if (!task.isSuccessful()) {
                btnSendNotify.setEnabled(true);
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + task.getException());
                return;
            }
            // In-app notification saved — now send real device PUSH via FCM
            FcmPushHelper.sendPush(title, message, targetUserId, id, (ok, msg) -> {
                if (!isAdded()) return;
                btnSendNotify.setEnabled(true);
                etNotifyTitle.setText("");
                etNotifyBody.setText("");
                etTargetPtbId.setText("");
                if (ok) {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Saved + Push sent: " + msg);
                } else {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Saved in app. Push failed: " + msg);
                }
            });
        });
    }

    private void confirmDeleteNotification(NotificationItem item) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Notification")
                .setMessage("Are you sure you want to remove this notification?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    FirebaseHelper.getNotificationsFirestoreRef().document(item.id).delete()
                            .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Notification deleted"))
                            .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + e.getMessage()));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (historyListener != null) {
            historyListener.remove();
        }
    }

    // Inner Adapter
    private static class NotificationAdapter extends RecyclerView.Adapter<NotificationAdapter.NotificationViewHolder> {
        public interface OnDeleteClickListener {
            void onDelete(NotificationItem item);
        }

        private final List<NotificationItem> list;
        private final OnDeleteClickListener deleteClickListener;
        private final SimpleDateFormat sdf = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault());

        public NotificationAdapter(List<NotificationItem> list, OnDeleteClickListener deleteClickListener) {
            this.list = list;
            this.deleteClickListener = deleteClickListener;
        }

        @NonNull
        @Override
        public NotificationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_notification_row, parent, false);
            return new NotificationViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull NotificationViewHolder holder, int position) {
            NotificationItem item = list.get(position);
            holder.tvNotificationTitle.setText(item.title);
            holder.tvNotificationBody.setText(item.message);

            if ("user".equalsIgnoreCase(item.audience) || "specific".equalsIgnoreCase(item.targetType)) {
                String targetDisplay = item.targetPtbId != null ? item.targetPtbId : (item.targetUserId != null ? item.targetUserId : "USER");
                holder.tvNotificationTarget.setText("TO: " + targetDisplay);
                holder.tvNotificationTarget.setBackgroundColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.primary));
            } else {
                holder.tvNotificationTarget.setText("ALL USERS");
                holder.tvNotificationTarget.setBackgroundResource(R.drawable.bg_badge_red);
            }

            if (item.timestamp > 0) {
                holder.tvNotificationTime.setText(sdf.format(new Date(item.timestamp)));
            } else {
                holder.tvNotificationTime.setText("");
            }

            if (holder.btnDeleteNotification != null) {
                holder.btnDeleteNotification.setOnClickListener(v -> {
                    if (deleteClickListener != null) deleteClickListener.onDelete(item);
                });
            }
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        static class NotificationViewHolder extends RecyclerView.ViewHolder {
            TextView tvNotificationTarget;
            TextView tvNotificationTime;
            TextView tvNotificationTitle;
            TextView tvNotificationBody;
            View btnDeleteNotification;

            public NotificationViewHolder(@NonNull View itemView) {
                super(itemView);
                tvNotificationTarget = itemView.findViewById(R.id.tvNotificationTarget);
                tvNotificationTime = itemView.findViewById(R.id.tvNotificationTime);
                tvNotificationTitle = itemView.findViewById(R.id.tvNotificationTitle);
                tvNotificationBody = itemView.findViewById(R.id.tvNotificationBody);
                btnDeleteNotification = itemView.findViewById(R.id.btnDeleteNotification);
            }
        }
    }

    private void showUserSelectionDialog() {
        if (!isAdded()) return;

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_select_user, null);
        EditText etSearchDialogUser = dialogView.findViewById(R.id.etSearchDialogUser);
        RecyclerView rvDialogUsers = dialogView.findViewById(R.id.rvDialogUsers);
        ProgressBar progressBarDialogUsers = dialogView.findViewById(R.id.progressBarDialogUsers);

        if (rvDialogUsers == null) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "User list UI error");
            return;
        }

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext(),
                com.google.android.material.R.style.ThemeOverlay_Material3_MaterialAlertDialog)
                .setView(dialogView)
                .create();

        rvDialogUsers.setLayoutManager(new LinearLayoutManager(requireContext()));
        final List<User> userList = new ArrayList<>();
        final List<User> filteredList = new ArrayList<>();

        UserSelectAdapter selectAdapter = new UserSelectAdapter(filteredList, user -> {
            if (etTargetPtbId != null && user != null) {
                etTargetPtbId.setText(user.getPtbId());
            }
            if (isAdded()) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Selected: " + (user != null ? user.getName() : "") + " (" + (user != null ? user.getPtbId() : "") + ")");
            }
            dialog.dismiss();
        });
        rvDialogUsers.setAdapter(selectAdapter);

        if (progressBarDialogUsers != null) progressBarDialogUsers.setVisibility(View.VISIBLE);

        FirebaseHelper.getUsersFirestoreRef().get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!isAdded()) return;
                    if (progressBarDialogUsers != null) progressBarDialogUsers.setVisibility(View.GONE);

                    userList.clear();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            try {
                                User user = parseUserForSelect(doc);
                                if (user != null) userList.add(user);
                            } catch (Exception e) {
                                // skip bad document — do not crash
                                android.util.Log.w("NotifyFragment", "Skip user " + doc.getId() + ": " + e.getMessage());
                            }
                        }
                    }
                    filteredList.clear();
                    filteredList.addAll(userList);
                    selectAdapter.notifyDataSetChanged();
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        if (progressBarDialogUsers != null) progressBarDialogUsers.setVisibility(View.GONE);
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed to load users: " + e.getMessage());
                    }
                });

        if (etSearchDialogUser != null) {
            etSearchDialogUser.addTextChangedListener(new android.text.TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String query = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                    filteredList.clear();
                    for (User u : userList) {
                        if (u == null) continue;
                        String name = safeStr(u.getName()).toLowerCase(Locale.ROOT);
                        String ptb = safeStr(u.getPtbId()).toLowerCase(Locale.ROOT);
                        String phone = safeStr(u.getPhone()).toLowerCase(Locale.ROOT);
                        if (query.isEmpty() || name.contains(query) || ptb.contains(query) || phone.contains(query)) {
                            filteredList.add(u);
                        }
                    }
                    selectAdapter.notifyDataSetChanged();
                }

                @Override
                public void afterTextChanged(android.text.Editable s) {}
            });
        }

        dialog.show();
    }

    /** Safe user parse for select dialog — never crashes on bad Firestore data */
    private User parseUserForSelect(DocumentSnapshot doc) {
        if (doc == null) return null;
        User user = null;
        try {
            user = doc.toObject(User.class);
        } catch (Exception ignored) {}
        if (user == null) user = new User();
        if (user.getUid() == null || user.getUid().isEmpty()) {
            user.setUid(doc.getId());
        }
        // flexible fields
        if (doc.contains("ptbId") || doc.contains("ptb_id")) {
            Object p = doc.get("ptbId");
            if (p == null) p = doc.get("ptb_id");
            if (p != null) user.setPtbId(String.valueOf(p));
        }
        if (doc.contains("number") && ("N/A".equals(user.getPhone()) || user.getPhone() == null)) {
            String ph = doc.getString("number");
            if (ph != null) user.setPhone(ph);
        }
        if (doc.contains("name") || doc.contains("username")) {
            String n = doc.getString("name");
            if (n == null) n = doc.getString("username");
            if (n != null && !n.isEmpty()) user.setName(n);
        }
        return user;
    }

    private static String safeStr(String v) {
        return v == null ? "" : v;
    }

    private static class UserSelectAdapter extends RecyclerView.Adapter<UserSelectAdapter.ViewHolder> {
        public interface OnUserSelectedListener {
            void onSelect(User user);
        }

        private final List<User> list;
        private final OnUserSelectedListener listener;

        public UserSelectAdapter(List<User> list, OnUserSelectedListener listener) {
            this.list = list;
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_user_select_row, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            User user = list.get(position);
            if (user == null) return;
            if (holder.tvSelectUserName != null) holder.tvSelectUserName.setText(user.getName());
            if (holder.tvSelectUserPtb != null)
                holder.tvSelectUserPtb.setText("PTB ID: " + user.getPtbId() + " | Phone: " + user.getPhone());
            View.OnClickListener click = v -> {
                if (listener != null) listener.onSelect(user);
            };
            if (holder.btnSelectThisUser != null) holder.btnSelectThisUser.setOnClickListener(click);
            holder.itemView.setOnClickListener(click);
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvSelectUserName;
            TextView tvSelectUserPtb;
            View btnSelectThisUser;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvSelectUserName = itemView.findViewById(R.id.tvSelectUserName);
                tvSelectUserPtb = itemView.findViewById(R.id.tvSelectUserPtb);
                btnSelectThisUser = itemView.findViewById(R.id.btnSelectThisUser);
            }
        }
    }
}

