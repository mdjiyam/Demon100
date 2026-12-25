package com.jiyam.primetourbd.admin.ui.orders;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.TopupOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.OrderViewHolder> {

    public interface OnOrderActionListener {
        void onAcceptOrder(TopupOrder order);
        void onRejectOrder(TopupOrder order);
    }

    private final Context context;
    private final List<TopupOrder> orderList = new ArrayList<>();
    private final OnOrderActionListener listener;

    public OrderAdapter(Context context, OnOrderActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setOrders(List<TopupOrder> orders) {
        this.orderList.clear();
        if (orders != null) {
            this.orderList.addAll(orders);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_order_card, parent, false);
        return new OrderViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
        TopupOrder order = orderList.get(position);

        holder.tvAmount.setText(String.format(Locale.US, "৳ %.2f", order.getAmount()));
        holder.tvUserName.setText("User: " + order.getUserName());
        holder.tvPlayerUid.setText(order.getPlayerUid());
        holder.tvPackageInfo.setText(order.getDiamonds() + " Diamonds (" + order.getPackageName() + " • " + order.getCategoryName() + ")");
        long ts = order.getTimestamp();
        String dateText = order.getDate();
        if (ts > 0) {
            try {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                        "dd MMM yyyy, hh:mm a", java.util.Locale.ENGLISH);
                dateText = sdf.format(new java.util.Date(ts));
            } catch (Exception ignored) {}
        } else if (dateText == null || dateText.isEmpty()
                || dateText.equalsIgnoreCase("Just Now") || dateText.equalsIgnoreCase("Just now")) {
            dateText = "—";
        }
        holder.tvDate.setText(dateText);

        String status = order.getStatus();
        if ("approved".equalsIgnoreCase(status) || "accepted".equalsIgnoreCase(status)) {
            holder.tvStatusBadge.setText("ACCEPTED");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_accepted);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.success));
            holder.viewStatusStrip.setBackgroundColor(ContextCompat.getColor(context, R.color.success));
            holder.layoutActions.setVisibility(View.GONE);
        } else if ("rejected".equalsIgnoreCase(status)) {
            holder.tvStatusBadge.setText("REJECTED");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_banned);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.danger));
            holder.viewStatusStrip.setBackgroundColor(ContextCompat.getColor(context, R.color.danger));
            holder.layoutActions.setVisibility(View.GONE);
        } else {
            // Default: PENDING
            holder.tvStatusBadge.setText("PENDING");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_ongoing);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning));
            holder.viewStatusStrip.setBackgroundColor(ContextCompat.getColor(context, R.color.warning));
            holder.layoutActions.setVisibility(View.VISIBLE);

            holder.btnAccept.setOnClickListener(v -> {
                holder.btnAccept.setEnabled(false);
                holder.btnReject.setEnabled(false);
                if (listener != null) listener.onAcceptOrder(order);
            });

            holder.btnReject.setOnClickListener(v -> {
                holder.btnAccept.setEnabled(false);
                holder.btnReject.setEnabled(false);
                if (listener != null) listener.onRejectOrder(order);
            });
        }

        // Copy Free Fire Player UID
        holder.btnCopyPlayerUid.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Player UID", order.getPlayerUid());
            if (clipboard != null) {
                clipboard.setPrimaryClip(clip);
                com.jiyam.primetourbd.admin.ui.PtbToast.show(context, "Player UID copied: " + order.getPlayerUid());
            }
        });
    }

    @Override
    public int getItemCount() {
        return orderList.size();
    }

    static class OrderViewHolder extends RecyclerView.ViewHolder {
        View viewStatusStrip;
        TextView tvAmount, tvUserName, tvStatusBadge;
        TextView tvPlayerUid, tvPackageInfo, tvDate;
        View btnCopyPlayerUid, layoutActions, btnAccept, btnReject;

        public OrderViewHolder(@NonNull View itemView) {
            super(itemView);
            viewStatusStrip = itemView.findViewById(R.id.viewOrderStatusStrip);
            tvAmount = itemView.findViewById(R.id.tvOrderAmount);
            tvUserName = itemView.findViewById(R.id.tvOrderUserName);
            tvStatusBadge = itemView.findViewById(R.id.tvOrderStatusBadge);

            tvPlayerUid = itemView.findViewById(R.id.tvOrderPlayerUid);
            tvPackageInfo = itemView.findViewById(R.id.tvOrderPackageInfo);
            tvDate = itemView.findViewById(R.id.tvOrderDate);

            btnCopyPlayerUid = itemView.findViewById(R.id.btnCopyPlayerUid);
            layoutActions = itemView.findViewById(R.id.layoutOrderActions);
            btnAccept = itemView.findViewById(R.id.btnAcceptOrder);
            btnReject = itemView.findViewById(R.id.btnRejectOrder);
        }
    }
}
