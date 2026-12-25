package com.jiyam.primetourbd.admin.ui.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Analytics — requires view_analytics permission (Owner can assign). */
public class AnalyticsFragment extends Fragment {

    private TextView tvMoneyOverview, tvToday, tvPending, tvUsers, tvUserWin;
    private TextView tvMatches, tvCategories, tvAdmins;
    private TextView tvDeposits, tvWithdrawals, tvTopup, tvPrize, tvTopWinners, tvApp;

    private ListenerRegistration usersL, matchL, catL, adminL, depL, wdL, topL, notifL, settingsL;

    // Deposit Bonus analytics
    private TextView tvBonus;
    private TextView[] bonusChips;
    private int bonusDays = 7; // 0 = all
    private ListenerRegistration bonusTxL;
    private final List<double[]> bonusRows = new ArrayList<>();   // {ts, bonusAmount}
    private final List<double[]> autoRows = new ArrayList<>();      // {ts, amount} auto (SMS) deposits
    private final List<double[]> depositRows = new ArrayList<>(); // {ts, depositAmount} approved only

    // Auto (SMS) deposits are stored in transactions, not in the deposits collection
    private int autoCount, autoToday;
    private double autoAmt, autoTodayAmt;

    private int depApprovedCount, depRejectedCount;
    private int pendingDep, pendingWd, pendingTop;
    private double depApprovedAmt, wdPaidAmt, topApprovedAmt;
    private double totalUserWinBal, totalUserEarn, totalDepositBal, totalTopupBal;
    private int depToday, wdToday, topToday, notifCount;
    private double depTodayAmt, wdTodayAmt, topTodayAmt;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_analytics, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (!AdminSession.hasPermission(requireContext(), AdminSession.PERM_VIEW_ANALYTICS)) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No Analytics permission");
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            }
            return;
        }

        tvMoneyOverview = view.findViewById(R.id.tvAnalyticsMoneyOverview);
        tvToday = view.findViewById(R.id.tvAnalyticsToday);
        tvPending = view.findViewById(R.id.tvAnalyticsPending);
        tvUsers = view.findViewById(R.id.tvAnalyticsUsers);
        tvUserWin = view.findViewById(R.id.tvAnalyticsUserWin);
        tvMatches = view.findViewById(R.id.tvAnalyticsMatches);
        tvCategories = view.findViewById(R.id.tvAnalyticsCategories);
        tvAdmins = view.findViewById(R.id.tvAnalyticsAdmins);
        tvDeposits = view.findViewById(R.id.tvAnalyticsDeposits);
        tvWithdrawals = view.findViewById(R.id.tvAnalyticsWithdrawals);
        tvTopup = view.findViewById(R.id.tvAnalyticsTopup);
        tvPrize = view.findViewById(R.id.tvAnalyticsPrize);
        tvTopWinners = view.findViewById(R.id.tvAnalyticsTopWinners);
        tvApp = view.findViewById(R.id.tvAnalyticsApp);
        tvBonus = view.findViewById(R.id.tvAnalyticsBonus);
        bonusChips = new TextView[]{
                view.findViewById(R.id.chipBonus7), view.findViewById(R.id.chipBonus30),
                view.findViewById(R.id.chipBonus365), view.findViewById(R.id.chipBonusAll)};
        final int[] days = {7, 30, 365, 0};
        for (int i = 0; i < bonusChips.length; i++) {
            final int d = days[i];
            if (bonusChips[i] != null) bonusChips[i].setOnClickListener(v -> { bonusDays = d; renderBonus(); });
        }

        attachListeners();
        renderBonus();
    }

    private void attachListeners() {
        long startOfDay = startOfTodayMs();

        bonusTxL = FirebaseHelper.getTransactionsFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded()) return;
            bonusRows.clear();
            autoCount = 0; autoToday = 0; autoAmt = 0; autoTodayAmt = 0;
            autoRows.clear();
            if (snap != null) {
                for (QueryDocumentSnapshot d : snap) {
                    String type = statusOf(sget(d,"type"));
                    String method = statusOf(sget(d,"method"));
                    if ("auto deposit".equals(method) && !"bonus".equals(type)) {
                        String ast = statusOf(sget(d,"status"));
                        if (!"rejected".equals(ast) && !"failed".equals(ast)) {
                            double a = num(d.get("amount"));
                            long t = timeOf(d);
                            autoCount++;
                            autoAmt += a;
                            if (t >= startOfDay) { autoToday++; autoTodayAmt += a; }
                            autoRows.add(new double[]{t, a});
                        }
                        continue;
                    }
                    if (!"bonus".equals(type)) continue;
                    String st = statusOf(sget(d,"status"));
                    if ("rejected".equals(st) || "cancelled".equals(st) || "failed".equals(st)) continue;
                    bonusRows.add(new double[]{timeOf(d), num(d.get("amount"))});
                }
            }
            renderBonus();
            refreshDepositCard();
            refreshMoneyAndPending();
            refreshToday();
        });

        usersL = FirebaseHelper.getUsersFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded()) return;
            int total = 0, banned = 0, deletedUsers = 0;
            totalUserWinBal = 0;
            totalTopupBal = 0;
            totalUserEarn = 0;
            totalDepositBal = 0;
            List<UserEarn> top = new ArrayList<>();
            if (snap != null) {
                for (QueryDocumentSnapshot d : snap) {
                    String st = statusOf(sget(d,"accountStatus"));
                    if (st.isEmpty()) st = statusOf(sget(d,"status"));
                    boolean deletedUser = "deleted".equals(st) || Boolean.TRUE.equals(d.getBoolean("isDeleted"));
                    if (deletedUser) { deletedUsers++; continue; }   // not counted anywhere below
                    total++;
                    boolean blocked = Boolean.TRUE.equals(d.getBoolean("isBlocked"));
                    if (blocked || "banned".equals(st) || "blocked".equals(st)) banned++;

                    double winBal = num(d.get("winningBalance"));
                    if (winBal <= 0) winBal = num(d.get("winning_balance"));
                    totalUserWinBal += winBal;

                    double depBal = num(d.get("depositBalance"));
                    if (depBal <= 0) depBal = num(d.get("deposit_balance"));
                    totalDepositBal += depBal;

                    double topBal = num(d.get("topupBalance"));
                    if (topBal <= 0) topBal = num(d.get("topup_balance"));
                    totalTopupBal += topBal;

                    double earn = num(d.get("totalEarnings"));
                    if (earn <= 0) earn = num(d.get("total_earnings"));
                    totalUserEarn += earn;

                    String name = sget(d, "username");
                    if (name.isEmpty()) name = sget(d, "name");
                    if (name.isEmpty()) name = "Player";
                    if (earn > 0) top.add(new UserEarn(name, earn));
                }
            }
            Collections.sort(top, (a, b) -> Double.compare(b.earn, a.earn));
            StringBuilder topSb = new StringBuilder();
            int limit = Math.min(5, top.size());
            if (limit == 0) topSb.append("No winners data yet");
            for (int i = 0; i < limit; i++) {
                UserEarn u = top.get(i);
                topSb.append((i + 1)).append(". ").append(u.name)
                        .append(" — ৳ ").append(fmt(u.earn));
                if (i < limit - 1) topSb.append("\n");
            }
            if (tvUsers != null) {
                tvUsers.setText("Total registered: " + total + "\nBlocked / Banned: " + banned + "\nDeleted: " + deletedUsers);
            }
            if (tvUserWin != null) {
                tvUserWin.setText("-- User Balances (all accounts) --\n" + "Total Winning Balance: Tk " + fmt(totalUserWinBal) + "\n" + "Total Top-up Balance: Tk " + fmt(totalTopupBal) + "\n" + "Total Deposit Balance: Tk " + fmt(totalDepositBal) + "\n\n" + "Lifetime earnings: Tk " + fmt(totalUserEarn));
            }
            if (tvTopWinners != null) tvTopWinners.setText(topSb.toString());
            refreshMoneyAndPending();
        });

        matchL = FirebaseHelper.getMatchesFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded() || tvMatches == null) return;
            int total = 0, ongoing = 0, finished = 0, upcoming = 0;
            Map<String, Integer> byCat = new HashMap<>();
            if (snap != null) {
                for (QueryDocumentSnapshot d : snap) {
                    String st = statusOf(sget(d,"status"));
                    if (st.isEmpty()) st = statusOf(sget(d,"matchStatus"));
                    if ("cancelled".equals(st) || "canceled".equals(st)) continue;
                    total++;
                    if ("live".equals(st) || "active".equals(st) || "ongoing".equals(st)) ongoing++;
                    else if ("finished".equals(st) || "completed".equals(st) || "done".equals(st)) finished++;
                    else upcoming++;
                    if ("finished".equals(st) || "completed".equals(st) || "done".equals(st)) continue; // category list = active matches only
                    String cat = sget(d,"categoryName");
                    if (cat.isEmpty()) cat = sget(d,"category");
                    if (cat.isEmpty()) cat = "Other";
                    Integer c = byCat.get(cat);
                    byCat.put(cat, c == null ? 1 : c + 1);
                }
            }
            int active = ongoing + upcoming;
            StringBuilder catLine = new StringBuilder();
            List<Map.Entry<String, Integer>> entries = new ArrayList<>(byCat.entrySet());
            Collections.sort(entries, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            int shown = 0;
            for (Map.Entry<String, Integer> en : entries) {
                if (shown >= 4) break;
                if (shown > 0) catLine.append(" · ");
                catLine.append(en.getKey()).append("(").append(en.getValue()).append(")");
                shown++;
            }
            tvMatches.setText("Active: " + active + "  (Upcoming " + upcoming + " · Ongoing " + ongoing + ")"
                    + "\nFinished: " + finished
                    + "\nTotal: " + total
                    + (catLine.length() > 0 ? "\nActive by category: " + catLine : ""));
        });

        catL = FirebaseHelper.getCategoriesFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded() || tvCategories == null) return;
            tvCategories.setText("Total categories: " + (snap != null ? snap.size() : 0));
        });

        adminL = FirebaseHelper.getAdminsFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded() || tvAdmins == null) return;
            int total = 0, active = 0, suspended = 0, owners = 0;
            if (snap != null) {
                total = snap.size();
                for (QueryDocumentSnapshot d : snap) {
                    String st = statusOf(sget(d,"status"));
                    String role = statusOf(sget(d,"role"));
                    if ("owner".equals(role)) owners++;
                    if ("suspended".equals(st) || "blocked".equals(st) || "inactive".equals(st)) suspended++;
                    else active++;
                }
            }
            tvAdmins.setText("Total admins: " + total
                    + "\nActive: " + active
                    + "\nSuspended: " + suspended
                    + "\nOwner accounts: " + owners);
        });

        depL = FirebaseHelper.getDepositsFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded()) return;
            int pending = 0, approved = 0, rejected = 0, today = 0;
            double amount = 0, todayAmt = 0;
            depositRows.clear();
            if (snap != null) {
                for (QueryDocumentSnapshot d : snap) {
                    String st = statusOf(sget(d,"status"));
                    double amt = num(d.get("amount"));
                    long ts = timeOf(d);
                    if (ts >= startOfDay && !"rejected".equals(st) && !"cancelled".equals(st)) {
                        today++;
                        todayAmt += amt;
                    }
                    if ("pending".equals(st) || st.isEmpty()) pending++;
                    else if (isSuccess(st)) {
                        approved++;
                        amount += amt;
                        depositRows.add(new double[]{ts, amt});
                    } else if ("rejected".equals(st) || "cancelled".equals(st)) rejected++;
                }
            }
            pendingDep = pending;
            depApprovedAmt = amount;
            depToday = today;
            depTodayAmt = todayAmt;
            depApprovedCount = approved;
            depRejectedCount = rejected;
            refreshDepositCard();
            renderBonus();
            refreshMoneyAndPending();
            refreshToday();
        });

        wdL = FirebaseHelper.getWithdrawalsFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded()) return;
            int pending = 0, paid = 0, rejected = 0, today = 0;
            double amount = 0, todayAmt = 0;
            if (snap != null) {
                for (QueryDocumentSnapshot d : snap) {
                    String st = statusOf(sget(d,"status"));
                    double amt = num(d.get("amount"));
                    long ts = timeOf(d);
                    if (ts >= startOfDay) {
                        today++;
                        todayAmt += amt;
                    }
                    if ("pending".equals(st) || st.isEmpty()) pending++;
                    else if (isSuccess(st) || "paid".equals(st)) {
                        paid++;
                        amount += amt;
                    } else if ("rejected".equals(st) || "cancelled".equals(st)) rejected++;
                }
            }
            pendingWd = pending;
            wdPaidAmt = amount;
            wdToday = today;
            wdTodayAmt = todayAmt;
            if (tvWithdrawals != null) {
                tvWithdrawals.setText("⏳ Pending: " + pending
                        + "\n✅ Paid: " + paid + " · ৳ " + fmt(amount)
                        + "\n❌ Rejected: " + rejected
                        + "\n📅 Today: " + today + " · ৳ " + fmt(todayAmt));
            }
            refreshMoneyAndPending();
            refreshToday();
        });

        topL = FirebaseHelper.getTopupOrdersFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded()) return;
            int pending = 0, approved = 0, rejected = 0, today = 0;
            double amount = 0, todayAmt = 0;
            if (snap != null) {
                for (QueryDocumentSnapshot d : snap) {
                    String st = statusOf(sget(d,"status"));
                    double amt = num(d.get("amount"));
                    if (amt <= 0) amt = num(d.get("price"));
                    long ts = timeOf(d);
                    if (ts >= startOfDay) {
                        today++;
                        todayAmt += amt;
                    }
                    if ("pending".equals(st) || st.isEmpty()) pending++;
                    else if (isSuccess(st)) {
                        approved++;
                        amount += amt;
                    } else if ("rejected".equals(st) || "cancelled".equals(st)) rejected++;
                }
            }
            pendingTop = pending;
            topApprovedAmt = amount;
            topToday = today;
            topTodayAmt = todayAmt;
            if (tvTopup != null) {
                tvTopup.setText("⏳ Pending: " + pending
                        + "\n✅ Approved: " + approved + " · ৳ " + fmt(amount)
                        + "\n❌ Rejected: " + rejected
                        + "\n📅 Today: " + today + " · ৳ " + fmt(todayAmt));
            }
            refreshMoneyAndPending();
            refreshToday();
        });

        notifL = FirebaseHelper.getNotificationsFirestoreRef().addSnapshotListener((snap, e) -> {
            if (!isAdded()) return;
            notifCount = snap != null ? snap.size() : 0;
            refreshAppCard(null);
        });

        settingsL = FirebaseHelper.getAppSettingsDocumentRef().addSnapshotListener((snap, e) -> {
            if (!isAdded()) return;
            refreshAppCard(snap);
        });
    }

    private void refreshDepositCard() {
        if (tvDeposits == null || !isAdded()) return;
        tvDeposits.setText("⏳ Pending: " + pendingDep
                + "\n✅ Approved (manual): " + depApprovedCount + " · ৳ " + fmt(depApprovedAmt)
                + "\n🤖 Auto payment: " + autoCount + " · ৳ " + fmt(autoAmt)
                + "\n❌ Rejected: " + depRejectedCount
                + "\n📅 Today: " + (depToday + autoToday) + " · ৳ " + fmt(depTodayAmt + autoTodayAmt));
    }

    private void renderBonus() {
        if (tvBonus == null || !isAdded()) return;
        long cutoff = bonusDays > 0 ? System.currentTimeMillis() - bonusDays * 86400000L : 0L;
        double bonusSum = 0, depSum = 0;
        int bonusCnt = 0, depCnt = 0;
        for (double[] r : bonusRows) {
            if (r[0] >= cutoff) { bonusSum += r[1]; bonusCnt++; }
        }
        for (double[] r : depositRows) {
            if (r[0] >= cutoff) { depSum += r[1]; depCnt++; }
        }
        for (double[] r : autoRows) {
            if (r[0] >= cutoff) { depSum += r[1]; depCnt++; }
        }
        String label = bonusDays == 7 ? "Last 7 days" : bonusDays == 30 ? "Last 30 days" : bonusDays == 365 ? "Last 1 year" : "All time";
        tvBonus.setText("📅 " + label
                + "\n🎁 Bonus given: ৳ " + fmt(bonusSum) + " (" + bonusCnt + " times)"
                + "\n💰 Deposits approved: ৳ " + fmt(depSum) + " (" + depCnt + ")"
                + (depSum > 0 ? "\n📊 Bonus share: " + String.format(Locale.US, "%.1f", bonusSum * 100.0 / depSum) + "% of deposits" : ""));
        int[] vals = {7, 30, 365, 0};
        for (int i = 0; i < bonusChips.length; i++) {
            TextView c = bonusChips[i];
            if (c == null) continue;
            boolean sel = vals[i] == bonusDays;
            c.setTextColor(sel ? 0xFFFFD93D : 0xFF8A8FA8);
            c.setAlpha(sel ? 1f : 0.7f);
        }
    }

    private void refreshToday() {
        if (tvToday == null || !isAdded()) return;
        tvToday.setText("Deposits: " + depToday + " · ৳ " + fmt(depTodayAmt)
                + "\nWithdrawals: " + wdToday + " · ৳ " + fmt(wdTodayAmt)
                + "\nTop-Up: " + topToday + " · ৳ " + fmt(topTodayAmt));
    }

    private void refreshMoneyAndPending() {
        if (!isAdded()) return;
        if (tvPending != null) {
            int total = pendingDep + pendingWd + pendingTop;
            tvPending.setText("Deposit pending: " + pendingDep
                    + "\nWithdraw pending: " + pendingWd
                    + "\nTop-Up pending: " + pendingTop
                    + "\n⚠ Total pending actions: " + total);
        }
        if (tvPrize != null) {
            tvPrize.setText("Lifetime user earnings: ৳ " + fmt(totalUserEarn)
                    + "\nCurrent win balance: ৳ " + fmt(totalUserWinBal)
                    + "\nDeposit approved: ৳ " + fmt(depApprovedAmt + autoAmt)
                    + "\nWithdraw paid: ৳ " + fmt(wdPaidAmt)
                    + "\nTop-Up approved: ৳ " + fmt(topApprovedAmt));
        }
        if (tvMoneyOverview != null) {
            tvMoneyOverview.setText("-- Balances --\n" + "Total Winning Balance: Tk " + fmt(totalUserWinBal) + "\n" + "Total Top-up Balance: Tk " + fmt(totalTopupBal) + "\n" + "Total Deposit Balance: Tk " + fmt(totalDepositBal) + "\n\n" + "-- Money Flow --\n" + "Deposit approved: Tk " + fmt(depApprovedAmt + autoAmt) + "\n" + "Top-Up approved: Tk " + fmt(topApprovedAmt) + "\n" + "Withdraw paid: Tk " + fmt(wdPaidAmt) + "\n" + "Lifetime earnings: Tk " + fmt(totalUserEarn));
        }
    }

    private void refreshAppCard(DocumentSnapshot settingsSnap) {
        if (tvApp == null || !isAdded()) return;
        String maint = "—";
        String force = "—";
        String ver = "—";
        if (settingsSnap != null && settingsSnap.exists()) {
            Object m = settingsSnap.get("maintenance_mode");
            if (m == null) m = settingsSnap.get("maintenanceMode");
            if (m == null) m = settingsSnap.get("maintenance");
            if (m instanceof Boolean) maint = (Boolean) m ? "ON" : "OFF";
            else if (m != null) maint = String.valueOf(m);

            Object f = settingsSnap.get("force_update");
            if (f == null) f = settingsSnap.get("forceUpdate");
            if (f instanceof Boolean) force = (Boolean) f ? "ON" : "OFF";
            else if (f != null) force = String.valueOf(f);

            String v = sget(settingsSnap, "latest_version");
            if (v.isEmpty()) v = sget(settingsSnap, "new_version");
            if (v.isEmpty()) v = sget(settingsSnap, "latestVersion");
            if (v.isEmpty()) v = sget(settingsSnap, "appVersion");
            if (v.isEmpty()) v = sget(settingsSnap, "versionName");
            if (!v.isEmpty()) ver = v;
        }
        tvApp.setText("Notifications sent: " + notifCount
                + "\nMaintenance: " + maint
                + "\nForce update: " + force
                + "\nLatest version: " + ver);
    }

    /** Never throws, even when a field holds a number/boolean instead of text. */
    private static String sget(DocumentSnapshot d, String key) {
        try {
            Object o = d.get(key);
            return o == null ? "" : o.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static long startOfTodayMs() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static long timeOf(DocumentSnapshot d) {
        Object t = d.get("createdAt");
        if (t == null) t = d.get("timestamp");
        if (t == null) t = d.get("time");
        if (t instanceof Number) return ((Number) t).longValue();
        if (t instanceof com.google.firebase.Timestamp) {
            return ((com.google.firebase.Timestamp) t).toDate().getTime();
        }
        return 0;
    }

    private static boolean isSuccess(String st) {
        return "approved".equals(st) || "completed".equals(st) || "success".equals(st);
    }

    private static String statusOf(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.US);
    }

    private static double num(Object o) {
        if (o == null) return 0;
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(o).replace(",", "").trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static String fmt(double v) {
        if (v == (long) v) return String.valueOf((long) v);
        return String.format(Locale.US, "%.2f", v);
    }

    private static class UserEarn {
        final String name;
        final double earn;
        UserEarn(String name, double earn) {
            this.name = name;
            this.earn = earn;
        }
    }

    @Override
    public void onDestroyView() {
        if (bonusTxL != null) bonusTxL.remove();
        if (usersL != null) usersL.remove();
        if (matchL != null) matchL.remove();
        if (catL != null) catL.remove();
        if (adminL != null) adminL.remove();
        if (depL != null) depL.remove();
        if (wdL != null) wdL.remove();
        if (topL != null) topL.remove();
        if (notifL != null) notifL.remove();
        if (settingsL != null) settingsL.remove();
        super.onDestroyView();
    }
}
