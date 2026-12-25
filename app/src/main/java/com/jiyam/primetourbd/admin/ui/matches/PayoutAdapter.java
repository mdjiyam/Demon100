package com.jiyam.primetourbd.admin.ui.matches;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.Participant;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PayoutAdapter extends RecyclerView.Adapter<PayoutAdapter.PayoutViewHolder> {

    public interface OnParticipantPayoutListener {
        void onSaveSinglePayout(Participant participant, int kills, double amount);
        void onRefundAndRemove(Participant participant);
        void onSetAsWinner(Participant participant, int kills, double amount);
    }

    private final Context context;
    private boolean readOnly = false;

    /** View-only mode (Admin History): no winner / save / refund buttons, inputs locked. */
    public void setReadOnly(boolean ro) { this.readOnly = ro; notifyDataSetChanged(); }
    private final List<Participant> participantList = new ArrayList<>();
    private final OnParticipantPayoutListener listener;
    private double perKillRate = 0;
    private int teamSize = 1; // 1=solo, 2=duo, 4=squad

    public PayoutAdapter(Context context, OnParticipantPayoutListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setPerKill(double perKill) {
        this.perKillRate = perKill;
    }

    public void setTeamSize(int teamSize) {
        this.teamSize = Math.max(1, teamSize);
    }

    private int groupOf(Participant p) {
        if (teamSize <= 1) return 0;
        int slot = p.getSlotNumber();
        if (slot <= 0) return 9999;
        return ((slot - 1) / teamSize) + 1;
    }

    public void setParticipants(List<Participant> participants) {
        this.participantList.clear();
        if (participants != null) {
            this.participantList.addAll(participants);
        }
        notifyDataSetChanged();
    }

    public List<Participant> getParticipants() {
        return new ArrayList<>(participantList);
    }

    @NonNull
    @Override
    public PayoutViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_payout_row, parent, false);
        return new PayoutViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PayoutViewHolder holder, int position) {
        Participant participant = participantList.get(position);
        holder.boundParticipant = participant;

        // Duo/Squad: show Group header on first row of each group
        if (holder.tvGroupHeader != null) {
            int group = groupOf(participant);
            boolean show = teamSize > 1 && group > 0 && group < 9999;
            if (show && position > 0) {
                int prevGroup = groupOf(participantList.get(position - 1));
                show = group != prevGroup;
            } else if (show && position == 0) {
                show = true;
            } else {
                show = false;
            }
            if (show) {
                int startSlot = (group - 1) * teamSize + 1;
                int endSlot = group * teamSize;
                String label = teamSize == 2
                        ? ("Group " + group + "  ·  Duo  ·  Slots " + startSlot + "-" + endSlot)
                        : ("Group " + group + "  ·  Squad  ·  Slots " + startSlot + "-" + endSlot);
                holder.tvGroupHeader.setText(label);
                holder.tvGroupHeader.setVisibility(android.view.View.VISIBLE);
            } else {
                holder.tvGroupHeader.setVisibility(android.view.View.GONE);
            }
        }

        // Remove old watchers BEFORE setText (prevents cross-player data leak)
        if (holder.killsWatcher != null) {
            holder.etKills.removeTextChangedListener(holder.killsWatcher);
            holder.killsWatcher = null;
        }
        if (holder.prizeWatcher != null) {
            holder.etPrize.removeTextChangedListener(holder.prizeWatcher);
            holder.prizeWatcher = null;
        }

        holder.tvRank.setText("#" + (position + 1));
        holder.tvIgn.setText(participant.getIgn());
        String uid = participant.getUserId();
        if (uid == null) uid = "";
        holder.tvUid.setText("UID: " + (uid.length() > 14 ? uid.substring(0, 14) + "…" : uid));

        if (participant.isPaid() || participant.getCreditedAmount() > 0) {
            holder.tvPaidBadge.setText(String.format(Locale.US, "Paid: ৳%.0f",
                    participant.getCreditedAmount() > 0 ? participant.getCreditedAmount() : participant.getRewardAmount()));
            holder.tvPaidBadge.setBackgroundResource(R.drawable.bg_badge_active);
            holder.tvPaidBadge.setTextColor(ContextCompat.getColor(context, R.color.success));
        } else {
            holder.tvPaidBadge.setText("Not Paid");
            holder.tvPaidBadge.setBackgroundResource(R.drawable.bg_badge_banned);
            holder.tvPaidBadge.setTextColor(ContextCompat.getColor(context, R.color.warning));
        }

        double displayPrize = participant.getRewardAmount();
        if (displayPrize <= 0 && perKillRate > 0 && participant.getKills() > 0) {
            displayPrize = participant.getKills() * perKillRate;
        }
        holder.etKills.setText(String.valueOf(participant.getKills()));
        holder.etPrize.setText(String.format(Locale.US, "%.0f", displayPrize));

        holder.killsWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                Participant bound = holder.boundParticipant;
                if (bound == null) return;
                int k = 0;
                try {
                    k = Integer.parseInt(s.toString().trim());
                } catch (Exception ignored) {}
                bound.setKills(k);
                if (perKillRate > 0) {
                    double auto = k * perKillRate;
                    bound.setRewardAmount(auto);
                    if (holder.prizeWatcher != null) {
                        holder.etPrize.removeTextChangedListener(holder.prizeWatcher);
                    }
                    holder.etPrize.setText(String.format(Locale.US, "%.0f", auto));
                    if (holder.prizeWatcher != null) {
                        holder.etPrize.addTextChangedListener(holder.prizeWatcher);
                    }
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        holder.etKills.addTextChangedListener(holder.killsWatcher);

        holder.prizeWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                Participant bound = holder.boundParticipant;
                if (bound == null) return;
                try {
                    bound.setRewardAmount(Double.parseDouble(s.toString().trim()));
                } catch (Exception e) {
                    bound.setRewardAmount(0);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        holder.etPrize.addTextChangedListener(holder.prizeWatcher);

        View.OnClickListener copyName = v -> {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("ign", participant.getIgn()));
                com.jiyam.primetourbd.admin.ui.PtbToast.show(context, "Copied: " + participant.getIgn());
            }
        };
        holder.tvIgn.setOnClickListener(copyName);

        if (readOnly) {
            holder.etKills.setEnabled(false);
            holder.etPrize.setEnabled(false);
            holder.btnSave.setVisibility(android.view.View.GONE);
            if (holder.btnRefundRemove != null) holder.btnRefundRemove.setVisibility(android.view.View.GONE);
            if (holder.btnSetWinner != null) holder.btnSetWinner.setVisibility(android.view.View.GONE);
        }

        holder.btnSave.setOnClickListener(v -> {
            Participant bound = holder.boundParticipant;
            if (bound == null || listener == null) return;
            int kills = parseIntSafe(holder.etKills.getText() != null ? holder.etKills.getText().toString() : "0");
            double amount = parseDoubleSafe(holder.etPrize.getText() != null ? holder.etPrize.getText().toString() : "0");
            if (perKillRate > 0 && kills > 0 && amount <= 0) {
                amount = kills * perKillRate;
            }
            // Critical: only this player's UID / seat
            bound.setKills(kills);
            bound.setRewardAmount(amount);
            listener.onSaveSinglePayout(bound, kills, amount);
        });

        if (holder.btnRefundRemove != null) {
            holder.btnRefundRemove.setOnClickListener(v -> {
                Participant bound = holder.boundParticipant;
                if (bound != null && listener != null) {
                    listener.onRefundAndRemove(bound);
                }
            });
        }

        if (holder.btnSetWinner != null) {
            holder.btnSetWinner.setOnClickListener(v -> {
                Participant bound = holder.boundParticipant;
                if (bound == null || listener == null) return;
                int kills = parseIntSafe(holder.etKills.getText() != null ? holder.etKills.getText().toString() : "0");
                double amount = parseDoubleSafe(holder.etPrize.getText() != null ? holder.etPrize.getText().toString() : "0");
                bound.setKills(kills);
                bound.setRewardAmount(amount);
                listener.onSetAsWinner(bound, kills, amount);
            });
        }
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static double parseDoubleSafe(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public int getItemCount() {
        return participantList.size();
    }

    static class PayoutViewHolder extends RecyclerView.ViewHolder {
        final TextView tvGroupHeader;
        TextView tvRank, tvIgn, tvUid, tvPaidBadge;
        EditText etKills, etPrize;
        View btnSave;
        View btnRefundRemove;
        View btnSetWinner;
        TextWatcher prizeWatcher;
        TextWatcher killsWatcher;
        Participant boundParticipant;

        public PayoutViewHolder(@NonNull View itemView) {
            super(itemView);
            tvGroupHeader = itemView.findViewById(R.id.tvGroupHeader);
            tvRank = itemView.findViewById(R.id.tvParticipantRank);
            tvIgn = itemView.findViewById(R.id.tvParticipantIgn);
            tvUid = itemView.findViewById(R.id.tvParticipantUid);
            tvPaidBadge = itemView.findViewById(R.id.tvPaidStatusBadge);
            etKills = itemView.findViewById(R.id.etParticipantKills);
            etPrize = itemView.findViewById(R.id.etParticipantPrize);
            btnSave = itemView.findViewById(R.id.btnSingleSavePayout);
            btnRefundRemove = itemView.findViewById(R.id.btnRefundRemove);
            btnSetWinner = itemView.findViewById(R.id.btnSetWinner);
        }
    }
}
