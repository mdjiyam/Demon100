package com.jiyam.primetourbd.admin.ui.deposits;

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
import com.jiyam.primetourbd.admin.data.model.DepositRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DepositAdapter extends RecyclerView.Adapter<DepositAdapter.DepositViewHolder> {

    public interface OnDepositActionListener {
        void onAcceptDeposit(DepositRequest request);
        void onRejectDeposit(DepositRequest request);
    }

    private final Context context;
    private final List<DepositRequest> depositList = new ArrayList<>();
    private final OnDepositActionListener listener;

    public DepositAdapter(Context context, OnDepositActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setDeposits(List<DepositRequest> deposits) {
        this.depositList.clear();
        if (deposits != null) {
            this.depositList.addAll(deposits);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public DepositViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_deposit_card, parent, false);
        return new DepositViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull DepositViewHolder holder, int position) {
        DepositRequest req = depositList.get(position);

        holder.tvAmount.setText(String.format(Locale.US, "৳ %.2f", req.getAmount()));
        holder.tvUserName.setText((req.isAuto() && req.getSerial() > 0 ? "#" + req.getSerial() + "  " : "")
                + "User: " + req.getUserName());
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
        String sn = req.getSenderNumber();
        if (req.isAuto() && (sn == null || sn.trim().isEmpty() || "N/A".equalsIgnoreCase(sn.trim()))) {
            holder.tvSenderNumber.setVisibility(View.GONE);
        } else {
            holder.tvSenderNumber.setVisibility(View.VISIBLE);
            holder.tvSenderNumber.setText(sn);
        }
        holder.tvTrxId.setText(req.getTrxId());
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
        if (req.isAuto()) {
            holder.tvStatusBadge.setText("AUTO PAID");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_accepted);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.success));
            holder.viewStatusStrip.setBackgroundColor(ContextCompat.getColor(context, R.color.success));
            holder.layoutActions.setVisibility(View.GONE);
        } else if ("approved".equalsIgnoreCase(status) || "accepted".equalsIgnoreCase(status)) {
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
                if (listener != null) listener.onAcceptDeposit(req);
            });

            holder.btnReject.setOnClickListener(v -> {
                holder.btnAccept.setEnabled(false);
                holder.btnReject.setEnabled(false);
                if (listener != null) listener.onRejectDeposit(req);
            });
        }

        // Copy Trx ID
        holder.btnCopyTrxId.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Trx ID", req.getTrxId());
            if (clipboard != null) {
                clipboard.setPrimaryClip(clip);
                com.jiyam.primetourbd.admin.ui.PtbToast.show(context, "Trx ID copied: " + req.getTrxId());
            }
        });
    }

    @Override
    public int getItemCount() {
        return depositList.size();
    }

    static class DepositViewHolder extends RecyclerView.ViewHolder {
        View viewStatusStrip;
        TextView tvAmount, tvUserName, tvStatusBadge, tvPtbId;
        TextView tvMethod, tvSenderNumber, tvTrxId, tvDate;
        View btnCopyTrxId, layoutActions, btnAccept, btnReject;

        public DepositViewHolder(@NonNull View itemView) {
            super(itemView);
            viewStatusStrip = itemView.findViewById(R.id.viewStatusStrip);
            tvAmount = itemView.findViewById(R.id.tvDepositAmount);
            tvUserName = itemView.findViewById(R.id.tvDepositUserName);
            tvPtbId = itemView.findViewById(R.id.tvDepositPtbId);
            tvStatusBadge = itemView.findViewById(R.id.tvDepositStatusBadge);

            tvMethod = itemView.findViewById(R.id.tvDepositMethod);
            tvSenderNumber = itemView.findViewById(R.id.tvDepositSenderNumber);
            tvTrxId = itemView.findViewById(R.id.tvDepositTrxId);
            tvDate = itemView.findViewById(R.id.tvDepositDate);

            btnCopyTrxId = itemView.findViewById(R.id.btnCopyTrxId);
            layoutActions = itemView.findViewById(R.id.layoutDepositActions);
            btnAccept = itemView.findViewById(R.id.btnAcceptDeposit);
            btnReject = itemView.findViewById(R.id.btnRejectDeposit);
        }
    }
}
