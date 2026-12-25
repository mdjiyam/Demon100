package com.jiyam.primetourbd.admin.ui.auth;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.model.AdminModel;
import java.util.ArrayList;
import java.util.List;

public class AdminAdapter extends RecyclerView.Adapter<AdminAdapter.AdminViewHolder> {

    public interface OnAdminActionListener {
        void onEditPermissions(AdminModel admin);
        void onToggleSuspend(AdminModel admin);
        void onRevokeAdmin(AdminModel admin);
    }

    private final Context context;
    private final List<AdminModel> adminList = new ArrayList<>();
    private final OnAdminActionListener listener;

    public AdminAdapter(Context context, OnAdminActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setAdmins(List<AdminModel> list) {
        this.adminList.clear();
        if (list != null) {
            this.adminList.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public AdminViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_admin_card, parent, false);
        return new AdminViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AdminViewHolder holder, int position) {
        AdminModel admin = adminList.get(position);

        holder.tvName.setText(admin.getDisplayName());
        holder.tvUid.setText("UID: " + admin.getUid());

        boolean isOwner = admin.isOwner();
        boolean isActive = admin.isActive();

        // Role Badge
        if (isOwner) {
            holder.tvRole.setText("OWNER");
            holder.tvRole.setBackgroundResource(R.drawable.bg_owner_badge);
            holder.tvRole.setTextColor(Color.parseColor("#F59E0B"));
        } else {
            holder.tvRole.setText("ADMIN");
            holder.tvRole.setBackgroundResource(R.drawable.bg_admin_role_badge);
            holder.tvRole.setTextColor(Color.parseColor("#3B82F6"));
        }

        // Status Badge
        if (isActive) {
            holder.tvStatus.setText("ACTIVE");
            holder.tvStatus.setBackgroundResource(R.drawable.bg_active_pill);
            holder.tvStatus.setTextColor(Color.parseColor("#10B981"));
        } else {
            holder.tvStatus.setText("SUSPENDED");
            holder.tvStatus.setBackgroundResource(R.drawable.bg_suspended_pill);
            holder.tvStatus.setTextColor(Color.parseColor("#EF4444"));
        }

        // Permissions Text
        if (isOwner) {
            holder.tvPermissions.setText("👑 Full Owner Access (All permissions)");
            holder.tvPermissions.setTextColor(Color.parseColor("#F59E0B"));
            holder.layoutActions.setVisibility(View.GONE);
        } else {
            holder.layoutActions.setVisibility(View.VISIBLE);
            holder.tvPermissions.setTextColor(Color.parseColor("#38BDF8"));

            StringBuilder sb = new StringBuilder("Permissions: ");
            List<String> perms = admin.getPermissions();
            List<String> friendlyNames = new ArrayList<>();

            for (String p : perms) {
                switch (p) {
                    case AdminSession.PERM_VIEW_USERS: friendlyNames.add("View Users"); break;
                    case AdminSession.PERM_MANAGE_USERS: friendlyNames.add("Manage Users (Ban / Delete)"); break;
                    case AdminSession.PERM_MANAGE_MATCHES:
                        String scope = admin.isAllCategoriesScope() ? "(All Categories)" : "(Assigned Categories)";
                        friendlyNames.add("Manage Matches " + scope);
                        break;
                    case AdminSession.PERM_MANAGE_CATEGORIES: friendlyNames.add("Manage Categories"); break;
                    case AdminSession.PERM_MANAGE_PAYOUTS: friendlyNames.add("Manage Results & Payouts"); break;
                    case AdminSession.PERM_MANAGE_WITHDRAWALS: friendlyNames.add("Manage Withdrawals"); break;
                    case AdminSession.PERM_EDIT_TOPUP_BALANCE: friendlyNames.add("Edit User Top-Up Balance"); break;
                    case AdminSession.PERM_EDIT_DEPOSIT_BALANCE: friendlyNames.add("Edit User Balance"); break;
                    case AdminSession.PERM_EDIT_WIN_BALANCE: friendlyNames.add("Edit User Win Balance"); break;
                    case AdminSession.PERM_MANAGE_TOPUP: friendlyNames.add("Manage Top-Up Packages"); break;
                    case AdminSession.PERM_MANAGE_ORDERS: friendlyNames.add("Manage Orders"); break;
                    case AdminSession.PERM_MANAGE_SETTINGS: friendlyNames.add("Manage App Settings"); break;
                    case AdminSession.PERM_MANAGE_SUPPORT: friendlyNames.add("Manage Support & Links"); break;
                    case AdminSession.PERM_MANAGE_UPDATE: friendlyNames.add("Manage App Update"); break;
                    case AdminSession.PERM_MANAGE_SLIDERS: friendlyNames.add("Manage Sliders"); break;
                    case AdminSession.PERM_ADMIN_HISTORY: friendlyNames.add("Admin History"); break;
                    case AdminSession.PERM_PUSH_NOTIFICATIONS: friendlyNames.add("Push Notifications"); break;
                    case AdminSession.PERM_MANAGE_PAYMENT: friendlyNames.add("Payment System"); break;
                    case AdminSession.PERM_MANAGE_DEPOSIT_BONUS: friendlyNames.add("Deposit Bonus"); break;
                    case AdminSession.PERM_VIEW_ANALYTICS: friendlyNames.add("Analytics"); break;
                    case AdminSession.PERM_APP_MAINTENANCE: friendlyNames.add("App Maintenance"); break;
                }
            }

            if (friendlyNames.isEmpty()) {
                sb.append("No active permissions assigned");
            } else {
                for (int i = 0; i < friendlyNames.size(); i++) {
                    sb.append(friendlyNames.get(i));
                    if (i < friendlyNames.size() - 1) sb.append(", ");
                }
            }
            holder.tvPermissions.setText(sb.toString());

            // Action Buttons
            holder.btnPermissions.setOnClickListener(v -> {
                if (listener != null) listener.onEditPermissions(admin);
            });

            if (isActive) {
                holder.btnSuspend.setText("SUSPEND");
                holder.btnSuspend.setTextColor(Color.parseColor("#D97706"));
                holder.btnSuspend.setBackgroundResource(R.drawable.bg_btn_suspend);
            } else {
                holder.btnSuspend.setText("ACTIVATE");
                holder.btnSuspend.setTextColor(Color.parseColor("#10B981"));
                holder.btnSuspend.setBackgroundResource(R.drawable.bg_btn_activate);
            }

            holder.btnSuspend.setOnClickListener(v -> {
                if (listener != null) listener.onToggleSuspend(admin);
            });

            holder.btnRevoke.setOnClickListener(v -> {
                if (listener != null) listener.onRevokeAdmin(admin);
            });
        }
    }

    @Override
    public int getItemCount() {
        return adminList.size();
    }

    static class AdminViewHolder extends RecyclerView.ViewHolder {
        final TextView tvName, tvRole, tvStatus, tvUid, tvPermissions;
        final View layoutActions;
        final TextView btnPermissions, btnSuspend, btnRevoke;

        AdminViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvAdminItemName);
            tvRole = itemView.findViewById(R.id.tvAdminItemRole);
            tvStatus = itemView.findViewById(R.id.tvAdminItemStatus);
            tvUid = itemView.findViewById(R.id.tvAdminItemUid);
            tvPermissions = itemView.findViewById(R.id.tvAdminItemPermissions);
            layoutActions = itemView.findViewById(R.id.layoutAdminActions);
            btnPermissions = itemView.findViewById(R.id.btnItemPermissions);
            btnSuspend = itemView.findViewById(R.id.btnItemSuspendToggle);
            btnRevoke = itemView.findViewById(R.id.btnItemRevoke);
        }
    }
}
