package com.jiyam.primetourbd.admin.ui.withdraw;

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
import com.jiyam.primetourbd.admin.data.model.WithdrawRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class WithdrawAdapter extends RecyclerView.Adapter<WithdrawAdapter.WithdrawViewHolder> {

    public interface OnWithdrawActionListener {
        void onAcceptWithdraw(WithdrawRequest request);
        void onRejectWithdraw(WithdrawRequest request);
    }

    private final Context context;
    private final List<WithdrawRequest> withdrawList = new ArrayList<>();
    private final OnWithdrawActionListener listener;

    public WithdrawAdapter(Context context, OnWithdrawActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setWithdraws(List<WithdrawRequest> withdraws) {
        this.withdrawList.clear();
        if (withdraws != null) {
            this.withdrawList.addAll(withdraws);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public WithdrawViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_withdraw_card, parent, false);
        return new WithdrawViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull WithdrawViewHolder holder, int position) {
        WithdrawRequest req = withdrawList.get(position);

        holder.tvAmount.setText(String.format(Locale.US, "৳ %.2f", req.getAmount()));
        holder.tvUserName.setText("User: " + req.getUserName());
        // PTB ID chip: tap = copy
        final String ptb = req.getPtbId();
        if (ptb == null || ptb.isEmpty()) {
            holder.tvPtbId.setVisibility(View.GONE);
        } else {
            holder.tvPtbId.setVisibility(View.VISIBLE);
            holder.tvPtbId.setText("PTB ID: " + ptb);
            holder.tvPtbId.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("PTB ID", ptb));
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(context, "PTB ID copied: " + ptb);
                }
            });
        }
        holder.tvMethod.setText(req.getMethod());
        holder.tvNumber.setText(req.getNumber());
        long ts = req.getTimestamp();
        String dateText = req.getDate();
        if (ts > 0) {
            try {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.ENGLISH);
                dateText = sdf.format(new java.util.Date(ts));
            } catch (Exception ignored) {}
        } else if (dateText == null || dateText.isEmpty()
                || dateText.equalsIgnoreCase("Just Now") || dateText.equalsIgnoreCase("Just now")) {
            dateText = "—";
        }
        holder.tvDate.setText(dateText);

        String status = req.getStatus();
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
                if (listener != null) listener.onAcceptWithdraw(req);
            });

            holder.btnReject.setOnClickListener(v -> {
                holder.btnAccept.setEnabled(false);
                holder.btnReject.setEnabled(false);
                if (listener != null) listener.onRejectWithdraw(req);
            });
        }

        // Copy Receiver Mobile Number
        holder.btnCopyNumber.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Receiver Number", req.getNumber());
            if (clipboard != null) {
                clipboard.setPrimaryClip(clip);
                com.jiyam.primetourbd.admin.ui.PtbToast.show(context, "Number copied: " + req.getNumber());
            }
        });
    }

    @Override
    public int getItemCount() {
        return withdrawList.size();
    }

    static class WithdrawViewHolder extends RecyclerView.ViewHolder {
        View viewStatusStrip;
        TextView tvAmount, tvUserName, tvStatusBadge, tvPtbId;
        TextView tvMethod, tvNumber, tvDate;
        View btnCopyNumber, layoutActions, btnAccept, btnReject;

        public WithdrawViewHolder(@NonNull View itemView) {
            super(itemView);
            viewStatusStrip = itemView.findViewById(R.id.viewWithdrawStatusStrip);
            tvAmount = itemView.findViewById(R.id.tvWithdrawAmount);
            tvUserName = itemView.findViewById(R.id.tvWithdrawUserName);
            tvPtbId = itemView.findViewById(R.id.tvWithdrawPtbId);
            tvStatusBadge = itemView.findViewById(R.id.tvWithdrawStatusBadge);

            tvMethod = itemView.findViewById(R.id.tvWithdrawMethod);
            tvNumber = itemView.findViewById(R.id.tvWithdrawNumber);
            tvDate = itemView.findViewById(R.id.tvWithdrawDate);

            btnCopyNumber = itemView.findViewById(R.id.btnCopyWithdrawNumber);
            layoutActions = itemView.findViewById(R.id.layoutWithdrawActions);
            btnAccept = itemView.findViewById(R.id.btnAcceptWithdraw);
            btnReject = itemView.findViewById(R.id.btnRejectWithdraw);
        }
    }
}
