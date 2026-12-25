package com.jiyam.primetourbd.admin.data;

import android.content.Context;

import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes one "admin_logs" document for every important admin action
 * (Match Add / Match Delete / Refund / Result). The Admin History screen only reads these.
 * Logging never blocks or breaks the real action: every failure is swallowed.
 */
public class AdminLog {

    public static final String COLLECTION = "admin_logs";
    public static final String T_ADD = "match_add";
    public static final String T_DELETE = "match_delete";
    public static final String T_REFUND = "refund";
    public static final String T_RESULT = "result";

    private static String cachedUid = "";
    private static String cachedName = "";

    /** Remember who is logged in (called from the dashboard / payout screens). */
    public static void init(@Nullable Context ctx) {
        try {
            if (ctx != null) {
                com.jiyam.primetourbd.admin.data.model.AdminModel a = AdminSession.getSession(ctx);
                if (a != null) {
                    if (a.getUid() != null && !a.getUid().isEmpty()) cachedUid = a.getUid();
                    if (a.getDisplayName() != null && !a.getDisplayName().isEmpty()) cachedName = a.getDisplayName();
                }
            }
            if (cachedUid.isEmpty()) {
                FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
                if (u != null) cachedUid = u.getUid();
            }
        } catch (Exception ignored) { }
    }

    private static Map<String, Object> base(String type, String matchId, String matchTitle,
                                            String modeId, String modeName, long matchNo) {
        init(null);
        Map<String, Object> m = new HashMap<>();
        m.put("adminUid", cachedUid);
        m.put("adminName", cachedName);
        m.put("type", type);
        m.put("matchId", matchId == null ? "" : matchId);
        m.put("matchTitle", matchTitle == null ? "" : matchTitle);
        m.put("modeId", modeId == null ? "" : modeId);
        m.put("modeName", modeName == null ? "" : modeName);
        m.put("matchNo", matchNo);
        m.put("createdAt", System.currentTimeMillis());
        return m;
    }

    private static void write(DocumentReference ref, Map<String, Object> data) {
        try {
            if (String.valueOf(data.get("adminUid")).isEmpty()) return;
            ref.set(data);
        } catch (Exception ignored) { }
    }

    private static DocumentReference newDoc() {
        return FirebaseHelper.getFirestore().collection(COLLECTION).document();
    }

    /** Match created. {@code fields} = the full match map that was saved (shown read-only in history). */
    public static void matchAdded(String matchId, String title, String modeId, String modeName,
                                  long matchNo, Map<String, Object> fields) {
        try {
            Map<String, Object> d = base(T_ADD, matchId, title, modeId, modeName, matchNo);
            d.put("fields", fields == null ? new HashMap<String, Object>() : new HashMap<>(fields));
            write(newDoc(), d);
        } catch (Exception ignored) { }
    }

    /** Match deleted. {@code snap} = the match document read BEFORE deleting (full creation data + result rows). */
    public static void matchDeleted(com.jiyam.primetourbd.admin.data.model.Match m, String modeId, String modeName,
                                    boolean refunded, int percent, @Nullable DocumentSnapshot snap) {
        try {
            Map<String, Object> d = base(T_DELETE, m.getId(), m.getTitle(),
                    modeId != null && !modeId.isEmpty() ? modeId : m.getCategoryId(),
                    modeName != null && !modeName.isEmpty() ? modeName : m.getCategoryName(), m.getMatchNo());
            d.put("time", m.getMatchTime());
            d.put("map", m.getMap());
            d.put("matchType", m.getType());
            d.put("fee", m.getEntryFee());
            d.put("prize", m.getPrizePool());
            d.put("joined", m.getJoinedSlots());
            d.put("slots", m.getMaxSlots());
            d.put("refunded", refunded);
            d.put("refundPercent", percent);
            if (snap != null && snap.exists() && snap.getData() != null) {
                Map<String, Object> f = new HashMap<>(snap.getData());
                Object rows = f.remove("publishedResults");
                Object rows2 = f.remove("results");
                f.remove("joinedUserIds");
                f.remove("takenSlots");
                d.put("fields", f);
                Object use = rows instanceof List ? rows : rows2;
                if (use instanceof List) d.put("rows", use);
            }
            write(newDoc(), d);
        } catch (Exception ignored) { }
    }

    /** One log per refunded player. {@code matchDoc} may be null (match already gone). */
    public static void refund(String matchId, String matchTitle, @Nullable DocumentSnapshot matchDoc,
                              String userId, double paid, double refunded, int percent, String ign) {
        try {
            String modeId = "", modeName = "";
            long no = 0;
            if (matchDoc != null && matchDoc.exists()) {
                modeId = firstNonEmpty(matchDoc.getString("categoryId"), matchDoc.getString("category"));
                modeName = firstNonEmpty(matchDoc.getString("categoryName"), matchDoc.getString("section"));
                Long n = matchDoc.getLong("matchNo");
                if (n != null) no = n;
                if (matchTitle == null || matchTitle.isEmpty()) matchTitle = matchDoc.getString("title");
            }
            Map<String, Object> d = base(T_REFUND, matchId, matchTitle, modeId, modeName, no);
            d.put("userId", userId);
            d.put("paid", paid);
            d.put("refunded", refunded);
            d.put("percent", percent);
            d.put("ign", ign == null ? "" : ign);
            d.put("matchTime", matchDoc != null && matchDoc.exists()
                    ? firstNonEmpty(matchDoc.getString("matchTime"), matchDoc.getString("time")) : "");
            write(newDoc(), d);
        } catch (Exception ignored) { }
    }

    /** Result published. One document per (match, admin): re-publishing only updates it. */
    public static void result(String matchId, @Nullable DocumentSnapshot matchDoc, String fallbackTitle,
                              List<Map<String, Object>> rows) {
        try {
            String title = fallbackTitle, modeId = "", modeName = "";
            long no = 0;
            if (matchDoc != null && matchDoc.exists()) {
                String t = matchDoc.getString("title");
                if (t != null && !t.isEmpty()) title = t;
                modeId = firstNonEmpty(matchDoc.getString("categoryId"), matchDoc.getString("category"));
                modeName = firstNonEmpty(matchDoc.getString("categoryName"), matchDoc.getString("section"));
                Long n = matchDoc.getLong("matchNo");
                if (n != null) no = n;
            }
            Map<String, Object> d = base(T_RESULT, matchId, title, modeId, modeName, no);
            double total = 0;
            if (rows != null) {
                for (Map<String, Object> r : rows) {
                    Object p = r.get("prize");
                    if (p instanceof Number) total += ((Number) p).doubleValue();
                }
            }
            d.put("players", rows == null ? 0 : rows.size());
            d.put("totalPrize", total);
            d.put("rows", rows == null ? new java.util.ArrayList<>() : rows);
            String uid = String.valueOf(d.get("adminUid"));
            write(FirebaseHelper.getFirestore().collection(COLLECTION).document("result_" + matchId + "_" + uid), d);
        } catch (Exception ignored) { }
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.isEmpty()) return a;
        return b == null ? "" : b;
    }
}
