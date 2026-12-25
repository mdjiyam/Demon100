package com.jiyam.primetourbd.admin.ui.users;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.User;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class UserAdapter extends RecyclerView.Adapter<UserAdapter.UserViewHolder> {

    public interface OnUserActionListener {
        void onEditBalance(User user);
        void onBanUser(User user);
        void onUnbanUser(User user);
        void onSoftDeleteUser(User user);
        void onDeleteUserOptions(User user);
        void onRestoreUser(User user);
        void onPermanentDeleteUser(User user);
    }

    private final Context context;
    private final List<User> userList = new ArrayList<>();
    private final OnUserActionListener listener;

    public UserAdapter(Context context, OnUserActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setUsers(List<User> users) {
        this.userList.clear();
        if (users != null) {
            this.userList.addAll(users);
        }
        notifyDataSetChanged();
    }

    /** If the user's name has no real letters/digits (e.g. only an emoji), show the user code instead. */
    private static String displayName(User user) {
        String n = user.getName();
        boolean hasText = false;
        if (n != null) {
            for (int i = 0; i < n.length(); i++) {
                if (Character.isLetterOrDigit(n.charAt(i))) { hasText = true; break; }
            }
        }
        if (hasText) return n;
        String id = user.getPtbId();
        return "User " + (id == null || id.isEmpty() ? "" : id);
    }

    @NonNull
    @Override
    public UserViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_user_card, parent, false);
        return new UserViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull UserViewHolder holder, int position) {
        User user = userList.get(position);
        if (user == null) return;

        if (holder.tvSerial != null) {
            holder.tvSerial.setText("#" + (position + 1));
            holder.tvSerial.setVisibility(View.VISIBLE);
        }
        if (holder.tvUserName != null) {
            holder.tvUserName.setText(displayName(user));
        }

        // PTB ID - main identifier (copyable). Notifications & actions use this.
        final String ptbId = user.getPtbId();
        if (holder.tvUserPtbId != null) {
            holder.tvUserPtbId.setText("PTB ID: " + ptbId + "  (tap to copy)");
            holder.tvUserPtbId.setOnClickListener(v -> {
                android.content.ClipboardManager clipboard =
                        (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                android.content.ClipData clip = android.content.ClipData.newPlainText("PTB ID", ptbId);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(clip);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(context, "PTB ID copied: " + ptbId);
                }
            });
        }

        // Name click → full details (PTB ID, Phone, Email, Password, UID)
        if (holder.tvUserName != null) {
            holder.tvUserName.setOnClickListener(v -> {
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
                        .setTitle("User Details")
                        .setMessage("Name: " + user.getName() +
                                "\nPTB ID: " + ptbId +
                                "\nPhone: " + user.getPhone() +
                                "\nEmail: " + user.getEmail() +
                                "\nPassword: " + user.getPassword() +
                                "\nUID: " + user.getUid())
                        .setPositiveButton("OK", null)
                        .show();
            });
        }

        // Show all fields: Email, Password, Phone, UID
        if (holder.tvUserEmail != null) holder.tvUserEmail.setText(user.getEmail());
        if (holder.tvUserPassword != null) holder.tvUserPassword.setText(user.getPassword());
        if (holder.tvUserPhone != null) holder.tvUserPhone.setText(user.getPhone());
        if (holder.tvUserUid != null) holder.tvUserUid.setText(user.getUid() != null ? user.getUid() : "N/A");
        // Tap any of these to copy it instantly
        copyOnTap(holder.tvUserEmail, "Email", user.getEmail());
        copyOnTap(holder.tvUserPassword, "Password", user.getPassword());
        copyOnTap(holder.tvUserPhone, "Phone", user.getPhone());
        copyOnTap(holder.tvUserUid, "UID", user.getUid());
        if (holder.tvDepositBalance != null)
            holder.tvDepositBalance.setText(String.format(Locale.US, "৳ %.2f", user.getDepositBalance()));
        if (holder.tvWinningBalance != null)
            holder.tvWinningBalance.setText(String.format(Locale.US, "৳ %.2f", user.getWinningBalance()));
        if (holder.tvTopupBalance != null)
            holder.tvTopupBalance.setText(String.format(Locale.US, "৳ %.2f", user.getTopupBalance()));
        if (holder.tvTotalEarned != null)
            holder.tvTotalEarned.setText(String.format(Locale.US, "Total Earned (Leaderboard): ৳ %.2f", user.getTotalEarnings()));

        String status = user.getStatus();
        if ("banned".equalsIgnoreCase(status)) {
            holder.tvStatusBadge.setText("BANNED");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_banned);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning));

            holder.layoutActiveButtons.setVisibility(View.GONE);
            holder.layoutBannedButtons.setVisibility(View.VISIBLE);
            holder.layoutDeletedButtons.setVisibility(View.GONE);

            holder.btnEditBalanceBanned.setOnClickListener(v -> listener.onEditBalance(user));
            holder.btnUnban.setOnClickListener(v -> listener.onUnbanUser(user));
            holder.btnDeleteBanned.setOnClickListener(v -> listener.onDeleteUserOptions(user));

        } else if ("deleted".equalsIgnoreCase(status)) {
            holder.tvStatusBadge.setText("DELETED");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_deleted);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.text_muted));

            holder.layoutActiveButtons.setVisibility(View.GONE);
            holder.layoutBannedButtons.setVisibility(View.GONE);
            holder.layoutDeletedButtons.setVisibility(View.VISIBLE);

            holder.btnRestore.setOnClickListener(v -> listener.onRestoreUser(user));
            holder.btnPermanentDelete.setOnClickListener(v -> listener.onPermanentDeleteUser(user));

        } else {
            // Default: ACTIVE
            holder.tvStatusBadge.setText("ACTIVE");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_active);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.success));

            holder.layoutActiveButtons.setVisibility(View.VISIBLE);
            holder.layoutBannedButtons.setVisibility(View.GONE);
            holder.layoutDeletedButtons.setVisibility(View.GONE);

            holder.btnEditBalance.setOnClickListener(v -> listener.onEditBalance(user));
            holder.btnBan.setOnClickListener(v -> listener.onBanUser(user));
            holder.btnDelete.setOnClickListener(v -> listener.onDeleteUserOptions(user));
        }
    }

    @Override
    public int getItemCount() {
        return userList.size();
    }

    private void copyOnTap(TextView tv, String label, String value) {
        if (tv == null) return;
        final String v = value == null ? "" : value.trim();
        if (v.isEmpty() || "N/A".equalsIgnoreCase(v)) {
            tv.setOnClickListener(null);
            tv.setClickable(false);
            return;
        }
        tv.setClickable(true);
        tv.setOnClickListener(view -> {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText(label, v));
                com.jiyam.primetourbd.admin.ui.PtbToast.show(context, label + " copied: " + v);
            }
        });
    }

    static class UserViewHolder extends RecyclerView.ViewHolder {
        TextView tvSerial, tvUserName, tvUserPtbId, tvStatusBadge;
        TextView tvUserEmail, tvUserPassword, tvUserPhone, tvUserUid;
        TextView tvDepositBalance, tvWinningBalance, tvTopupBalance, tvTotalEarned;

        LinearLayout layoutActiveButtons, layoutBannedButtons, layoutDeletedButtons;

        // Active Buttons
        View btnEditBalance, btnBan, btnDelete;

        // Banned Buttons
        View btnEditBalanceBanned, btnUnban, btnDeleteBanned;

        // Deleted Buttons
        View btnRestore, btnPermanentDelete;

        public UserViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSerial = itemView.findViewById(R.id.tvSerial);
            tvUserName = itemView.findViewById(R.id.tvUserName);
            tvUserPtbId = itemView.findViewById(R.id.tvUserPtbId);
            tvStatusBadge = itemView.findViewById(R.id.tvStatusBadge);

            tvUserEmail = itemView.findViewById(R.id.tvUserEmail);
            tvUserUid = itemView.findViewById(R.id.tvUserUid);
            tvUserPassword = itemView.findViewById(R.id.tvUserPassword);
            tvUserPhone = itemView.findViewById(R.id.tvUserPhone);

            tvDepositBalance = itemView.findViewById(R.id.tvDepositBalance);
            tvWinningBalance = itemView.findViewById(R.id.tvWinningBalance);
            tvTopupBalance = itemView.findViewById(R.id.tvTopupBalance);
            tvTotalEarned = itemView.findViewById(R.id.tvTotalEarned);

            layoutActiveButtons = itemView.findViewById(R.id.layoutActiveButtons);
            layoutBannedButtons = itemView.findViewById(R.id.layoutBannedButtons);
            layoutDeletedButtons = itemView.findViewById(R.id.layoutDeletedButtons);

            btnEditBalance = itemView.findViewById(R.id.btnEditBalance);
            btnBan = itemView.findViewById(R.id.btnBan);
            btnDelete = itemView.findViewById(R.id.btnDelete);

            btnEditBalanceBanned = itemView.findViewById(R.id.btnEditBalanceBanned);
            btnUnban = itemView.findViewById(R.id.btnUnban);
            btnDeleteBanned = itemView.findViewById(R.id.btnDeleteBanned);

            btnRestore = itemView.findViewById(R.id.btnRestore);
            btnPermanentDelete = itemView.findViewById(R.id.btnPermanentDelete);
        }
    }
}
