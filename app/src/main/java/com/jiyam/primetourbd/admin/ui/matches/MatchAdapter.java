package com.jiyam.primetourbd.admin.ui.matches;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.Match;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MatchAdapter extends RecyclerView.Adapter<MatchAdapter.MatchViewHolder> {

    public interface OnMatchActionListener {
        void onManageMatch(Match match);
        void onPayouts(Match match);
        void onDeleteMatch(Match match);
    }

    private final Context context;
    private final List<Match> matchList = new ArrayList<>();
    private final OnMatchActionListener listener;

    public MatchAdapter(Context context, OnMatchActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setMatches(List<Match> matches) {
        this.matchList.clear();
        if (matches != null) {
            this.matchList.addAll(matches);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public MatchViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_match_card, parent, false);
        return new MatchViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MatchViewHolder holder, int position) {
        Match match = matchList.get(position);

        holder.tvMatchTitle.setText(match.getTitle());
        holder.tvMatchDate.setText(match.getMatchTime());
        holder.tvMatchMapAndType.setText(match.getMap() + " - " + match.getType());
        holder.tvMatchEntryPrize.setText(String.format(Locale.US, "৳%.0f / ৳%.0f (Kill: ৳%.0f)", match.getEntryFee(), match.getPrizePool(), match.getPerKill()));
        holder.tvMatchJoinedSlots.setText(match.getJoinedSlots() + "/" + match.getMaxSlots());
        holder.tvMatchAdminName.setText("All Admins");

        // Match serial (#37) — hidden for old matches that have no number yet
        if (match.getMatchNo() > 0) {
            holder.tvMatchNumber.setText("#" + match.getMatchNo());
            holder.tvMatchNumber.setVisibility(View.VISIBLE);
        } else {
            holder.tvMatchNumber.setVisibility(View.GONE);
        }

        // Status Badge
        String status = match.getStatus();
        if ("ongoing".equalsIgnoreCase(status)) {
            holder.tvMatchStatusBadge.setText("ONGOING");
            holder.tvMatchStatusBadge.setBackgroundResource(R.drawable.bg_badge_ongoing);
            holder.tvMatchStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning));
        } else if ("finished".equalsIgnoreCase(status) || "completed".equalsIgnoreCase(status)) {
            holder.tvMatchStatusBadge.setText("FINISHED");
            holder.tvMatchStatusBadge.setBackgroundResource(R.drawable.bg_badge_deleted);
            holder.tvMatchStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.text_muted));
        } else {
            holder.tvMatchStatusBadge.setText("UPCOMING");
            holder.tvMatchStatusBadge.setBackgroundResource(R.drawable.bg_badge_upcoming);
            holder.tvMatchStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.warning));
        }

        // Payouts count
        int joined = match.getJoinedSlots();
        holder.btnPayoutsMatch.setText("PAYOUTS (" + joined + ")");

        // MANAGE (edit) disappears the moment the match start time has passed (or it is finished);
        // the remaining buttons then share the full row so no empty gap is left.
        boolean canManage = !isMatchTimeOver(match);
        holder.btnManageMatch.setVisibility(canManage ? View.VISIBLE : View.GONE);
        if (holder.btnManageMatch.getParent() instanceof android.widget.LinearLayout) {
            ((android.widget.LinearLayout) holder.btnManageMatch.getParent()).setWeightSum(canManage ? 3f : 2f);
        }

        // Action button clicks
        holder.btnManageMatch.setOnClickListener(v -> {
            if (listener != null) listener.onManageMatch(match);
        });

        holder.btnPayoutsMatch.setOnClickListener(v -> {
            if (listener != null) listener.onPayouts(match);
        });

        holder.btnDeleteMatch.setOnClickListener(v -> {
            if (listener != null) listener.onDeleteMatch(match);
        });
    }

    /** True when the match is finished/cancelled or its scheduled start time is already in the past. */
    static boolean isMatchTimeOver(Match m) {
        String st = m.getStatus();
        if ("finished".equalsIgnoreCase(st) || "completed".equalsIgnoreCase(st) || "cancelled".equalsIgnoreCase(st)) return true;
        String t = m.getMatchTime();
        if (t == null || t.trim().isEmpty()) return false;
        t = t.trim();
        long now = System.currentTimeMillis();
        String[] withYear = {"dd MMM yyyy, hh:mm a", "dd MMM yyyy, hh:mm aa"};
        for (String f : withYear) {
            try {
                java.util.Date d = new java.text.SimpleDateFormat(f, Locale.US).parse(t);
                if (d != null) return d.getTime() <= now;
            } catch (Exception ignored) {}
        }
        try {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int year = cal.get(java.util.Calendar.YEAR);
            java.util.Date d = new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
                    .parse(t.replaceFirst(",", " " + year + ","));
            if (d == null) return false;
            long ms = d.getTime();
            // year rollover: a date ~months in the future/past of the wrong year
            if (ms - now > 200L * 86400000L) ms = shiftYear(ms, -1);
            else if (now - ms > 200L * 86400000L) ms = shiftYear(ms, 1);
            return ms <= now;
        } catch (Exception e) {
            return false; // unknown format (e.g. "TBA") -> keep Manage available
        }
    }

    private static long shiftYear(long ms, int delta) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.add(java.util.Calendar.YEAR, delta);
        return c.getTimeInMillis();
    }

    private final android.os.Handler tick = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tickRun = new Runnable() {
        @Override public void run() {
            notifyDataSetChanged();
            tick.postDelayed(this, 30000);
        }
    };

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView rv) {
        super.onAttachedToRecyclerView(rv);
        tick.postDelayed(tickRun, 30000);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView rv) {
        tick.removeCallbacks(tickRun);
        super.onDetachedFromRecyclerView(rv);
    }

    @Override
    public int getItemCount() {
        return matchList.size();
    }

    static class MatchViewHolder extends RecyclerView.ViewHolder {
        TextView tvMatchTitle, tvMatchStatusBadge, tvMatchNumber;
        TextView tvMatchDate, tvMatchMapAndType, tvMatchEntryPrize, tvMatchJoinedSlots, tvMatchAdminName;
        MaterialButton btnManageMatch, btnPayoutsMatch, btnDeleteMatch;

        public MatchViewHolder(@NonNull View itemView) {
            super(itemView);
            tvMatchTitle = itemView.findViewById(R.id.tvMatchTitle);
            tvMatchStatusBadge = itemView.findViewById(R.id.tvMatchStatusBadge);
            tvMatchNumber = itemView.findViewById(R.id.tvMatchNumber);

            tvMatchDate = itemView.findViewById(R.id.tvMatchDate);
            tvMatchMapAndType = itemView.findViewById(R.id.tvMatchMapAndType);
            tvMatchEntryPrize = itemView.findViewById(R.id.tvMatchEntryPrize);
            tvMatchJoinedSlots = itemView.findViewById(R.id.tvMatchJoinedSlots);
            tvMatchAdminName = itemView.findViewById(R.id.tvMatchAdminName);

            btnManageMatch = itemView.findViewById(R.id.btnManageMatch);
            btnPayoutsMatch = itemView.findViewById(R.id.btnPayoutsMatch);
            btnDeleteMatch = itemView.findViewById(R.id.btnDeleteMatch);
        }
    }
}
