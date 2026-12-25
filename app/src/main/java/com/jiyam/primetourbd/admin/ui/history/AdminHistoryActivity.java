package com.jiyam.primetourbd.admin.ui.history;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.jiyam.primetourbd.admin.data.AdminLog;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.AdminModel;
import com.jiyam.primetourbd.admin.ui.PtbToast;
import com.jiyam.primetourbd.admin.utils.UserDirectory;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Admin History — VIEW ONLY. Shows what one admin did (Match Add / Delete / Refund / Result),
 * filtered by date and by mode. Nothing here can be edited.
 */
public class AdminHistoryActivity extends AppCompatActivity {

    // palette
    private static final int C_BG = Color.parseColor("#0A0D17");
    private static final int C_CARD = Color.parseColor("#131828");
    private static final int C_STROKE = Color.parseColor("#222C42");
    private static final int C_MUTED = Color.parseColor("#8B95A8");
    private static final int C_ACCENT = Color.parseColor("#6366F1");
    private static final int C_GREEN = Color.parseColor("#00E676");
    private static final int C_RED = Color.parseColor("#FF1A40");
    private static final int C_GOLD = Color.parseColor("#FFD93D");
    private static final int C_TEAL = Color.parseColor("#00E5BA");

    private static final SimpleDateFormat FULL = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH);
    private static final SimpleDateFormat DAY = new SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH);

    private static class Log {
        String id, type, matchId, matchTitle, modeId, modeName, userId;
        long matchNo, createdAt;
        Map<String, Object> raw;
        String modeKey() { return !modeId.isEmpty() ? modeId : (!modeName.isEmpty() ? modeName : "-"); }
    }

    private static class Mode {
        String key, name;
        int order;
    }

    private boolean owner;
    private String viewUid = "", viewName = "";
    private final List<Log> logs = new ArrayList<>();
    private final List<Mode> modes = new ArrayList<>();
    private ListenerRegistration logListener;

    // filters
    private int range = 0;                 // 0 today, 1 last 7 days, 2 last month, 3 custom
    private long customFrom = 0, customTo = 0;
    private String typeFilter = null;
    private String modeFilter = null;

    private LinearLayout content;
    private ScrollView scroll;
    private boolean jumpToDetails = false;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;
        owner = AdminSession.isOwner(this);
        if (!owner && !AdminSession.hasPermission(this, AdminSession.PERM_ADMIN_HISTORY)) {
            PtbToast.show(this, "No permission for Admin History");
            finish();
            return;
        }
        AdminModel me = AdminSession.getSession(this);
        if (me != null) {
            viewUid = me.getUid() == null ? "" : me.getUid();
            viewName = me.getDisplayName() == null ? "" : me.getDisplayName();
        }
        if (viewUid.isEmpty()) {
            com.google.firebase.auth.FirebaseUser u = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
            if (u != null) viewUid = u.getUid();
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setFitsSystemWindows(true);

        // header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(px(16), px(12), px(16), px(12));
        TextView back = tv("←", 22, Color.WHITE, true);
        back.setPadding(0, 0, px(14), 0);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.addView(tv("Admin History", 20, Color.WHITE, true));
        ht.addView(tv("View only • nothing can be edited here", 11, C_MUTED, false));
        header.addView(ht);
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        scroll = sv;
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(px(16), px(4), px(16), px(28));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        UserDirectory.load(this::render);
        loadModes();
        startLogs();
        render();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (logListener != null) logListener.remove();
    }

    // ------------------------------------------------------------------ data

    private void loadModes() {
        FirebaseHelper.getCategoriesFirestoreRef().get().addOnSuccessListener(qs -> {
            modes.clear();
            for (DocumentSnapshot ds : qs.getDocuments()) {
                Mode m = new Mode();
                m.key = ds.getId();
                m.name = ds.getString("name") != null ? ds.getString("name") : ds.getString("categoryName");
                if (m.name == null) m.name = ds.getId();
                Long o = ds.getLong("order");
                m.order = o == null ? 9999 : o.intValue();
                modes.add(m);
            }
            Collections.sort(modes, (a, b) -> a.order != b.order ? Integer.compare(a.order, b.order)
                    : a.name.compareToIgnoreCase(b.name));
            render();
        });
    }

    private void startLogs() {
        if (logListener != null) logListener.remove();
        logs.clear();
        if (viewUid.isEmpty()) { render(); return; }
        logListener = FirebaseHelper.getFirestore().collection(AdminLog.COLLECTION)
                .whereEqualTo("adminUid", viewUid)
                .addSnapshotListener((qs, e) -> {
                    if (qs == null) {
                        if (e != null) PtbToast.show(this, "History load failed: " + e.getMessage());
                        return;
                    }
                    logs.clear();
                    for (QueryDocumentSnapshot ds : qs) {
                        Log l = new Log();
                        l.id = ds.getId();
                        l.raw = ds.getData();
                        l.type = str(l.raw.get("type"));
                        l.matchId = str(l.raw.get("matchId"));
                        l.matchTitle = str(l.raw.get("matchTitle"));
                        l.modeId = str(l.raw.get("modeId"));
                        l.modeName = str(l.raw.get("modeName"));
                        l.userId = str(l.raw.get("userId"));
                        l.matchNo = lng(l.raw.get("matchNo"));
                        l.createdAt = lng(l.raw.get("createdAt"));
                        logs.add(l);
                    }
                    Collections.sort(logs, (a, b) -> Long.compare(b.createdAt, a.createdAt)); // newest first
                    render();
                });
    }

    private long fromMs() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        switch (range) {
            case 1: c.add(Calendar.DAY_OF_YEAR, -6); return c.getTimeInMillis();
            case 2: c.add(Calendar.DAY_OF_YEAR, -29); return c.getTimeInMillis();
            case 3: return customFrom;
            default: return c.getTimeInMillis();
        }
    }

    private long toMs() {
        if (range == 3) return customTo;
        return Long.MAX_VALUE;
    }

    private List<Log> inRange() {
        long f = fromMs(), t = toMs();
        List<Log> out = new ArrayList<>();
        for (Log l : logs) if (l.createdAt >= f && l.createdAt <= t) out.add(l);
        return out;
    }

    // ------------------------------------------------------------------ rendering

    private void render() {
        if (content == null) return;
        content.removeAllViews();
        List<Log> ranged = inRange();

        // ---- admin card
        LinearLayout adminCard = card();
        adminCard.addView(tv("ADMIN", 11, C_MUTED, true));
        TextView name = tv((viewName.isEmpty() ? "Admin" : viewName) + (owner ? "  ▾" : ""), 20, Color.WHITE, true);
        name.setPadding(0, px(4), 0, px(2));
        if (owner) name.setOnClickListener(v -> pickAdmin());
        adminCard.addView(name);
        TextView uid = tv("UID: " + (viewUid.isEmpty() ? "-" : viewUid), 12, C_TEAL, false);
        uid.setOnClickListener(v -> copy(viewUid));
        adminCard.addView(uid);
        adminCard.addView(tv(owner ? "Tap the name to switch admin • tap UID to copy"
                : "Only your own activity is shown • tap UID to copy", 10, C_MUTED, false));
        content.addView(adminCard);

        // ---- date range chips
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"Today", "Last 7 Days", "Last Month", "Custom Range"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView c = chip(names[i], range == i);
            c.setOnClickListener(v -> { if (idx == 3) pickCustom(); else { range = idx; render(); } });
            chips.addView(c);
        }
        hs.addView(chips);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = px(12);
        content.addView(hs, hp);
        if (range == 3) {
            TextView r = tv(DAY.format(new Date(customFrom)) + "  →  " + DAY.format(new Date(customTo)), 11, C_MUTED, false);
            r.setPadding(px(4), px(6), 0, 0);
            content.addView(r);
        }

        // ---- totals
        int[] tot = count(ranged, null);
        LinearLayout row1 = new LinearLayout(this);
        row1.addView(totalTile("Total Match Add", tot[0], C_GREEN, AdminLog.T_ADD));
        row1.addView(totalTile("Total Match Delete", tot[1], C_RED, AdminLog.T_DELETE));
        LinearLayout row2 = new LinearLayout(this);
        row2.addView(totalTile("Total Refund", tot[2], C_GOLD, AdminLog.T_REFUND));
        row2.addView(totalTile("Total Result", tot[3], C_TEAL, AdminLog.T_RESULT));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = px(12);
        content.addView(row1, tp);
        content.addView(row2);

        // ---- modes
        TextView mt = tv("MODES  (tap a mode to see only its history)", 11, C_MUTED, true);
        mt.setPadding(px(2), px(18), 0, px(6));
        content.addView(mt);
        content.addView(modeRow(null, "All Modes", ranged));
        List<String> shown = new ArrayList<>();
        for (Mode m : modes) { content.addView(modeRow(m.key, m.name, ranged)); shown.add(m.key); }
        Map<String, String> extra = new LinkedHashMap<>();
        for (Log l : logs) {
            if (!shown.contains(l.modeKey()) && !extra.containsKey(l.modeKey()))
                extra.put(l.modeKey(), l.modeName.isEmpty() ? "(Other)" : l.modeName);
        }
        for (Map.Entry<String, String> e : extra.entrySet()) content.addView(modeRow(e.getKey(), e.getValue(), ranged));

        // ---- details
        List<Log> list = new ArrayList<>();
        for (Log l : ranged) {
            if (typeFilter != null && !typeFilter.equals(l.type)) continue;
            if (modeFilter != null && !modeFilter.equals(l.modeKey())) continue;
            list.add(l);
        }
        if (AdminLog.T_REFUND.equals(typeFilter)) {
            // refund list: by the MATCH date (30th on top, 1st at the bottom)
            Collections.sort(list, (x, y) -> Long.compare(
                    matchMillis(str(y.raw.get("matchTime")), y.createdAt),
                    matchMillis(str(x.raw.get("matchTime")), x.createdAt)));
        }
        String title = typeFilter == null ? "ALL ACTIVITY" : typeLabel(typeFilter).toUpperCase(Locale.ENGLISH);
        TextView dt = tv(title + "  (" + list.size() + ")" + (modeFilter != null ? "  •  " + modeNameOf(modeFilter) : ""), 12, Color.WHITE, true);
        dt.setPadding(px(2), px(18), 0, px(6));
        content.addView(dt);
        if (jumpToDetails) {
            jumpToDetails = false;
            final View anchor = dt;
            scroll.post(() -> scroll.smoothScrollTo(0, Math.max(0, anchor.getTop() - px(8))));
        }
        if (typeFilter != null || modeFilter != null) {
            TextView clr = tv("✕ Clear filters", 12, C_ACCENT, true);
            clr.setPadding(px(2), 0, 0, px(8));
            clr.setOnClickListener(v -> { typeFilter = null; modeFilter = null; render(); });
            content.addView(clr);
        }
        if (typeFilter == AdminLog.T_REFUND || AdminLog.T_REFUND.equals(typeFilter)) {
            double sum = 0;
            for (Log l : list) sum += dbl(l.raw.get("refunded"));
            content.addView(tv("Total refunded: ৳" + money(sum), 12, C_GOLD, true));
        }
        if (list.isEmpty()) {
            TextView e = tv("No history found for this selection.", 13, C_MUTED, false);
            e.setPadding(px(4), px(14), 0, 0);
            content.addView(e);
        }
        int shownCount = 0;
        for (Log l : list) {
            if (shownCount++ >= 300) {
                content.addView(tv("… showing latest 300 — narrow the date range to see more", 11, C_MUTED, false));
                break;
            }
            content.addView(detailCard(l, typeFilter != null));
        }
    }

    private int[] count(List<Log> src, String modeKey) {
        int[] c = new int[4];
        for (Log l : src) {
            if (modeKey != null && !modeKey.equals(l.modeKey())) continue;
            if (AdminLog.T_ADD.equals(l.type)) c[0]++;
            else if (AdminLog.T_DELETE.equals(l.type)) c[1]++;
            else if (AdminLog.T_REFUND.equals(l.type)) c[2]++;
            else if (AdminLog.T_RESULT.equals(l.type)) c[3]++;
        }
        return c;
    }

    private View totalTile(String label, int n, int color, String type) {
        LinearLayout t = card();
        boolean sel = type.equals(typeFilter);
        stroke(t, sel ? color : C_STROKE, sel ? 2 : 1);
        t.addView(tv(String.valueOf(n), 26, color, true));
        t.addView(tv(label, 12, Color.WHITE, true));
        t.addView(tv("tap for details", 10, C_MUTED, false));
        t.setOnClickListener(v -> { typeFilter = type.equals(typeFilter) ? null : type; jumpToDetails = true; render(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(px(3), px(3), px(3), px(3));
        t.setLayoutParams(lp);
        return t;
    }

    private View modeRow(String key, String name, List<Log> ranged) {
        int[] c = count(ranged, key);
        LinearLayout r = card();
        boolean sel = (key == null && modeFilter == null) || (key != null && key.equals(modeFilter));
        stroke(r, sel ? C_ACCENT : C_STROKE, sel ? 2 : 1);
        r.addView(tv(name, 14, Color.WHITE, true));
        LinearLayout nums = new LinearLayout(this);
        nums.setPadding(0, px(6), 0, 0);
        nums.addView(mini("Add", c[0], C_GREEN));
        nums.addView(mini("Result", c[3], C_TEAL));
        nums.addView(mini("Refund", c[2], C_GOLD));
        nums.addView(mini("Delete", c[1], C_RED));
        r.addView(nums);
        r.setOnClickListener(v -> { modeFilter = key; jumpToDetails = true; render(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, px(3), 0, px(3));
        r.setLayoutParams(lp);
        return r;
    }

    private View mini(String label, int n, int color) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.addView(tv(String.valueOf(n), 16, n > 0 ? color : C_MUTED, true));
        b.addView(tv(label, 10, C_MUTED, false));
        b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        return b;
    }

    // ------------------------------------------------------------------ detail cards

    private View detailCard(Log l, boolean full) {
        LinearLayout c = card();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, px(4), 0, px(4));
        c.setLayoutParams(lp);

        String no = l.matchNo > 0 ? "  #" + l.matchNo : "";
        int color = AdminLog.T_ADD.equals(l.type) ? C_GREEN : AdminLog.T_DELETE.equals(l.type) ? C_RED
                : AdminLog.T_REFUND.equals(l.type) ? C_GOLD : C_TEAL;
        c.addView(tv(typeLabel(l.type).toUpperCase(Locale.ENGLISH), 10, color, true));
        c.addView(tv((l.matchTitle.isEmpty() ? "(match)" : l.matchTitle) + no, 15, Color.WHITE, true));
        c.addView(tv((l.modeName.isEmpty() ? "-" : l.modeName) + "  •  " + FULL.format(new Date(l.createdAt)), 11, C_MUTED, false));

        Map<String, Object> r = l.raw;
        if (AdminLog.T_ADD.equals(l.type)) {
            // list entry: short summary + ONE button (View). No manage / payout / delete / notify here.
            Map<String, Object> f = map(r.get("fields"));
            kv(c, "Date", pick(f, "matchTime", "scheduleTime", "time"));
            kv(c, "Map / Type", pick(f, "map") + " - " + pick(f, "type"));
            kv(c, "Entry / Prize", "৳" + pick(f, "fee", "entryFee", "entry") + " / ৳" + pick(f, "prize", "prizePool", "totalPrize")
                    + " (Kill: ৳" + pick(f, "perKill") + ")");
            TextView view = tv("VIEW", 13, Color.WHITE, true);
            view.setGravity(Gravity.CENTER);
            GradientDrawable vg = new GradientDrawable();
            vg.setColor(C_ACCENT);
            vg.setCornerRadius(px(12));
            view.setBackground(vg);
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, px(44));
            vp.topMargin = px(12);
            view.setLayoutParams(vp);
            view.setOnClickListener(v -> showMatchView(l));
            c.addView(view);
        } else if (AdminLog.T_DELETE.equals(l.type)) {
            kv(c, "Match Time", str(r.get("time")));
            kv(c, "Map / Type", str(r.get("map")) + " / " + str(r.get("matchType")));
            kv(c, "Entry Fee", "৳" + money(dbl(r.get("fee"))));
            kv(c, "Total Win", "৳" + money(dbl(r.get("prize"))));
            kv(c, "Joined", str(r.get("joined")) + " / " + str(r.get("slots")));
            boolean ref = Boolean.TRUE.equals(r.get("refunded"));
            kv(c, "Refund", ref ? "Yes (" + str(r.get("refundPercent")) + "%)" : "No (deleted directly)");
            kv(c, "Deleted on", FULL.format(new Date(l.createdAt)));
            // only two options: how the match was made, and what result/payout it had
            LinearLayout btns = new LinearLayout(this);
            btns.setPadding(0, px(12), 0, 0);
            TextView b1 = actionBtn("MATCH CHECK", C_ACCENT, true);
            TextView b2 = actionBtn("PAYOUT CHECK", C_TEAL, false);
            b1.setOnClickListener(v -> showMatchView(l));
            b2.setOnClickListener(v -> showResultSnapshot(l));
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, px(44), 1f);
            l1.rightMargin = px(6);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, px(44), 1f);
            l2.leftMargin = px(6);
            btns.addView(b1, l1);
            btns.addView(b2, l2);
            c.addView(btns);
        } else if (AdminLog.T_REFUND.equals(l.type)) {
            String mt = str(r.get("matchTime"));
            kv(c, "Match date", mt.isEmpty() ? "-" : mt);
            kv(c, "Joined with", "৳" + money(dbl(r.get("paid"))));
            kv(c, "Refund sent", "৳" + money(dbl(r.get("refunded"))) + "  (" + str(r.get("percent")) + "%)");
            kv(c, "Refunded on", FULL.format(new Date(l.createdAt)));

            TextView hd = tv("SENT TO ACCOUNT", 10, C_MUTED, true);
            hd.setPadding(0, px(10), 0, px(2));
            c.addView(hd);
            final String uidCopy = l.userId;
            TextView u = tv("UID: " + l.userId + "   (tap to copy)", 12, C_TEAL, false);
            u.setOnClickListener(v -> copy(uidCopy, "UID copied"));
            c.addView(u);
            final String ptb = UserDirectory.ptbId(l.userId);
            if (ptb != null && !ptb.isEmpty()) {
                TextView pt = tv("PTB ID: " + ptb + "   (tap to copy)", 12, C_TEAL, true);
                pt.setPadding(0, px(3), 0, 0);
                pt.setOnClickListener(v -> copy(ptb, "PTB ID copied: " + ptb));
                c.addView(pt);
            }
            // view-only (plain text, not copyable)
            kv(c, "Account name", nz(UserDirectory.accountName(l.userId)));
            kv(c, "Username", nz(UserDirectory.username(l.userId)));
            kv(c, "In-game name", str(r.get("ign")));
        } else if (AdminLog.T_RESULT.equals(l.type)) {
            kv(c, "Players", str(r.get("players")));
            kv(c, "Total prize paid", "৳" + money(dbl(r.get("totalPrize"))));
            // one button only: look at the payout list (scroll & read, nothing can be changed)
            TextView chk = tv("CHECK PAYOUT", 13, C_TEAL, true);
            chk.setGravity(Gravity.CENTER);
            GradientDrawable cg = new GradientDrawable();
            cg.setColor(Color.parseColor("#0F2A2A"));
            cg.setCornerRadius(px(12));
            cg.setStroke(px(1), C_TEAL);
            chk.setBackground(cg);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, px(44));
            cp.topMargin = px(12);
            chk.setLayoutParams(cp);
            chk.setOnClickListener(v -> checkPayout(l));
            c.addView(chk);
        }
        return c;
    }

    private LinearLayout resultLine(String a, String b, String c2, String d2, String e, boolean head) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, px(head ? 8 : 3), 0, px(3));
        int col = head ? C_MUTED : Color.WHITE;
        row.addView(cell(a, 0.5f, col, head));
        row.addView(cell(b, 2.2f, col, head));
        row.addView(cell(c2, 0.8f, col, head));
        row.addView(cell(d2, 0.8f, col, head));
        row.addView(cell(e, 1.2f, head ? C_MUTED : C_GREEN, head));
        return row;
    }

    private TextView cell(String s, float w, int color, boolean bold) {
        TextView t = tv(s, 12, color, bold);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, w));
        return t;
    }

    private void kv(LinearLayout parent, String k, String v) {
        if (v == null || v.trim().isEmpty() || v.equals("৳")) return;
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, px(4), 0, 0);
        TextView a = tv(k, 12, C_MUTED, false);
        a.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 0.9f));
        TextView b = tv(v, 12, Color.WHITE, true);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.4f));
        row.addView(a);
        row.addView(b);
        parent.addView(row);
    }

    // ------------------------------------------------------------------ dialogs

    private static String nz(String s) { return s == null ? "" : s; }

    private TextView actionBtn(String label, int color, boolean filled) {
        TextView t = tv(label, 12, filled ? Color.WHITE : color, true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(filled ? color : Color.parseColor("#0F2A2A"));
        g.setCornerRadius(px(12));
        if (!filled) g.setStroke(px(1), color);
        t.setBackground(g);
        return t;
    }

    /** "30 Dec, 08:00 PM" (no year) -> millis; falls back to {@code fallback}. */
    private static long matchMillis(String t, long fallback) {
        if (t == null || t.trim().isEmpty()) return fallback;
        try {
            Calendar cal = Calendar.getInstance();
            int year = cal.get(Calendar.YEAR);
            String x = t.trim();
            Date d;
            try {
                d = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).parse(x);
            } catch (Exception e1) {
                d = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).parse(x.replaceFirst(",", " " + year + ","));
            }
            if (d == null) return fallback;
            long ms = d.getTime();
            long now = System.currentTimeMillis();
            if (ms - now > 200L * 86400000L) { Calendar c = Calendar.getInstance(); c.setTimeInMillis(ms); c.add(Calendar.YEAR, -1); ms = c.getTimeInMillis(); }
            return ms;
        } catch (Exception e) {
            return fallback;
        }
    }

    /** Opens the real payout screen in view-only mode; if the match was deleted, shows the saved payout table. */
    private void checkPayout(Log l) {
        if (l.matchId.isEmpty()) { showResultSnapshot(l); return; }
        FirebaseHelper.getMatchesFirestoreRef().document(l.matchId).get().addOnCompleteListener(t -> {
            boolean exists = t.isSuccessful() && t.getResult() != null && t.getResult().exists();
            if (!exists) { showResultSnapshot(l); return; }
            android.content.Intent i = new android.content.Intent(this,
                    com.jiyam.primetourbd.admin.ui.matches.PayoutActivity.class);
            i.putExtra(com.jiyam.primetourbd.admin.ui.matches.PayoutActivity.EXTRA_MATCH_ID, l.matchId);
            i.putExtra(com.jiyam.primetourbd.admin.ui.matches.PayoutActivity.EXTRA_MATCH_TITLE, l.matchTitle);
            i.putExtra(com.jiyam.primetourbd.admin.ui.matches.PayoutActivity.EXTRA_READ_ONLY, true);
            startActivity(i);
        });
    }

    private void showResultSnapshot(Log l) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(20), px(10), px(20), px(4));
        box.setBackgroundColor(C_CARD);
        boolean del = AdminLog.T_DELETE.equals(l.type);
        box.addView(tv(l.matchTitle + (del ? " — payout it had" : " — payout (saved copy)"), 15, Color.WHITE, true));
        box.addView(tv("View only", 11, C_MUTED, false));
        Object rows = l.raw.get("rows");
        boolean any = false, allZero = true;
        if (rows instanceof List) {
            for (Object o : (List<?>) rows) {
                Map<String, Object> m = map(o);
                if (dbl(m.get("prize")) > 0 || dbl(m.get("kills")) > 0) allZero = false;
                any = true;
            }
        }
        if (!any) {
            TextView t = tv("No result was given for this match (0).", 13, C_GOLD, true);
            t.setPadding(0, px(14), 0, px(8));
            box.addView(t);
        } else {
            if (allZero) {
                TextView t = tv("Result was saved but every kill and prize is 0.", 12, C_GOLD, true);
                t.setPadding(0, px(10), 0, 0);
                box.addView(t);
            }
            box.addView(resultLine("#", "Player", "Slot", "Kills", "Prize", true));
            for (Object o : (List<?>) rows) {
                Map<String, Object> m = map(o);
                box.addView(resultLine(str(m.get("rank")), str(m.get("playerName")), str(m.get("slot")),
                        str(m.get("kills")), "৳" + money(dbl(m.get("prize"))), false));
            }
        }
        ScrollView sc = new ScrollView(this);
        sc.addView(box);
        new MaterialAlertDialogBuilder(this).setView(sc).setPositiveButton("Back", null).show();
    }

    /** Read-only "how this match was created" sheet. Nothing can be changed, sent or deleted here. */
    private void showMatchView(Log l) {
        Map<String, Object> f = map(l.raw.get("fields"));
        if (f.isEmpty()) { // old delete logs: only a short snapshot exists
            f = new HashMap<>();
            f.put("matchTime", l.raw.get("time"));
            f.put("map", l.raw.get("map"));
            f.put("type", l.raw.get("matchType"));
            f.put("fee", l.raw.get("fee"));
            f.put("prize", l.raw.get("prize"));
            f.put("totalSlots", l.raw.get("slots"));
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(20), px(10), px(20), px(4));
        box.setBackgroundColor(C_CARD);

        box.addView(tv((l.matchTitle.isEmpty() ? "(match)" : l.matchTitle) + (l.matchNo > 0 ? "   #" + l.matchNo : ""), 16, Color.WHITE, true));
        box.addView(tv("View only — as it was created", 11, C_MUTED, false));

        kv(box, "Mode", l.modeName);
        kv(box, "Date & Time", pick(f, "matchTime", "scheduleTime", "time"));
        kv(box, "Status", pick(f, "status"));
        kv(box, "Map", pick(f, "map"));
        kv(box, "Type", pick(f, "type"));
        kv(box, "Total Slots", pick(f, "totalSlots", "maxSlots", "slots"));
        kv(box, "Entry Fee", "৳" + pick(f, "fee", "entryFee", "entry"));
        kv(box, "Total Prize", "৳" + pick(f, "prize", "prizePool", "totalPrize"));
        kv(box, "Per Kill", "৳" + pick(f, "perKill"));

        String wp = pick(f, "winnerPrizeMoney");
        if (!wp.isEmpty()) {
            TextView h = tv("WINNER PRIZE MONEY (৳)", 11, C_MUTED, true);
            h.setPadding(0, px(12), 0, px(2));
            box.addView(h);
            String[] parts = wp.split("[,\\n|]+");
            String[] ord = {"1st", "2nd", "3rd"};
            for (int i = 0; i < parts.length; i++) {
                String pv = parts[i].trim();
                if (pv.isEmpty()) continue;
                kv(box, i < 3 ? ord[i] : (i + 1) + "th", "৳" + pv);
            }
        }
        kv(box, "Room ID", pick(f, "roomId", "room_id"));
        kv(box, "Room Password", pick(f, "roomPassword", "roomPass", "room_pass"));
        kv(box, "Extra Note", pick(f, "extraNote"));
        kv(box, AdminLog.T_DELETE.equals(l.type) ? "Deleted on" : "Added on", FULL.format(new Date(l.createdAt)));

        ScrollView sc = new ScrollView(this);
        sc.addView(box);
        new MaterialAlertDialogBuilder(this)
                .setView(sc)
                .setPositiveButton("Back", null)
                .show();
    }

    private void pickAdmin() {
        FirebaseHelper.getFirestore().collection("admins").get().addOnSuccessListener(qs -> {
            final List<String> uids = new ArrayList<>();
            final List<String> labels = new ArrayList<>();
            for (DocumentSnapshot ds : qs.getDocuments()) {
                String n = ds.getString("displayName");
                if (n == null || n.isEmpty()) n = ds.getString("email");
                if (n == null || n.isEmpty()) n = ds.getId();
                String role = ds.getString("role");
                uids.add(ds.getId());
                labels.add(n + (role != null && role.equalsIgnoreCase("OWNER") ? "  (Owner)" : ""));
            }
            if (uids.isEmpty()) { PtbToast.show(this, "No other admin found"); return; }
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Switch admin (view only)")
                    .setItems(labels.toArray(new String[0]), (dlg, which) -> {
                        viewUid = uids.get(which);
                        viewName = labels.get(which).replace("  (Owner)", "");
                        typeFilter = null;
                        modeFilter = null;
                        startLogs();
                        render();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }).addOnFailureListener(e -> PtbToast.show(this, "Could not load admins: " + e.getMessage()));
    }

    private boolean rangePickerOpen = false;

    private void pickCustom() {
        if (rangePickerOpen) return;
        rangePickerOpen = true;
        com.google.android.material.datepicker.MaterialDatePicker.Builder<androidx.core.util.Pair<Long, Long>> bld =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText("Select date range (start – end)");
        if (customFrom > 0 && customTo > 0) {
            bld.setSelection(new androidx.core.util.Pair<>(utcOf(customFrom), utcOf(customTo)));
        }
        com.google.android.material.datepicker.MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker = bld.build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel == null || sel.first == null || sel.second == null) return;
            customFrom = localDayBound(sel.first, false);
            customTo = localDayBound(sel.second, true);
            range = 3;
            render();
        });
        picker.addOnDismissListener(d -> rangePickerOpen = false);
        picker.show(getSupportFragmentManager(), "history_range");
    }

    private static long utcOf(long localMillis) {
        Calendar l = Calendar.getInstance();
        l.setTimeInMillis(localMillis);
        Calendar u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        u.clear();
        u.set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        return u.getTimeInMillis();
    }

    /** MaterialDatePicker gives UTC-midnight millis; convert to the phone's local start/end of that day. */
    private static long localDayBound(long utcMillis, boolean endOfDay) {
        Calendar u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        u.setTimeInMillis(utcMillis);
        Calendar l = Calendar.getInstance();
        l.clear();
        if (endOfDay) l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 23, 59, 59);
        else l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        l.set(Calendar.MILLISECOND, endOfDay ? 999 : 0);
        return l.getTimeInMillis();
    }

    // ------------------------------------------------------------------ small helpers

    private String modeNameOf(String key) {
        for (Mode m : modes) if (m.key.equals(key)) return m.name;
        for (Log l : logs) if (l.modeKey().equals(key) && !l.modeName.isEmpty()) return l.modeName;
        return key;
    }

    private static String typeLabel(String t) {
        if (AdminLog.T_ADD.equals(t)) return "Match Add";
        if (AdminLog.T_DELETE.equals(t)) return "Match Delete";
        if (AdminLog.T_REFUND.equals(t)) return "Refund";
        return "Result";
    }

    private void copy(String text) { copy(text, "UID copied"); }

    private void copy(String text, String msg) {
        if (text == null || text.isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("UID", text));
        PtbToast.show(this, msg);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(px(14), px(12), px(14), px(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(C_CARD);
        g.setCornerRadius(px(14));
        g.setStroke(px(1), C_STROKE);
        c.setBackground(g);
        c.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return c;
    }

    private void stroke(View v, int color, int w) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(C_CARD);
        g.setCornerRadius(px(14));
        g.setStroke(px(w), color);
        v.setBackground(g);
    }

    private TextView chip(String s, boolean sel) {
        TextView t = tv(s, 12, sel ? Color.WHITE : C_MUTED, true);
        t.setPadding(px(14), px(8), px(14), px(8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(sel ? C_ACCENT : C_CARD);
        g.setCornerRadius(px(20));
        g.setStroke(px(1), sel ? C_ACCENT : C_STROKE);
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = px(8);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int px(int dp) { return (int) (dp * d); }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }

    private static long lng(Object o) { return o instanceof Number ? ((Number) o).longValue() : 0L; }

    private static double dbl(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return Double.parseDouble(str(o).trim()); } catch (Exception e) { return 0; }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : new HashMap<String, Object>();
    }

    private static String pick(Map<String, Object> m, String... keys) {
        for (String k : keys) {
            Object v = m.get(k);
            if (v != null && !String.valueOf(v).trim().isEmpty()) {
                if (v instanceof Number) return money(((Number) v).doubleValue());
                return String.valueOf(v);
            }
        }
        return "";
    }

    private static String money(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.005) return String.format(Locale.US, "%.0f", v);
        return String.format(Locale.US, "%.2f", v);
    }
}
