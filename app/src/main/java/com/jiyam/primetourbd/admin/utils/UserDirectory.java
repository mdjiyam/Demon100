package com.jiyam.primetourbd.admin.utils;

import com.google.firebase.firestore.DocumentSnapshot;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.User;

import java.util.HashMap;
import java.util.Map;

/** uid -> (real user name, PTB ID). Loaded once and reused by the Deposit / Withdraw screens. */
public final class UserDirectory {

    private UserDirectory() {}

    private static final Map<String, String> NAMES = new HashMap<>();
    private static final Map<String, String> PTB_IDS = new HashMap<>();
    private static final Map<String, String> ACCOUNT_NAMES = new HashMap<>();
    private static final Map<String, String> USERNAMES = new HashMap<>();
    private static boolean loaded = false;
    private static boolean loading = false;

    public interface Listener { void onReady(); }

    public static void load(Listener l) {
        if (loaded) {
            if (l != null) l.onReady();
            // refresh silently in background so new users appear next time
        }
        if (loading) {
            if (!loaded && l != null) pending = l;
            return;
        }
        loading = true;
        FirebaseHelper.getUsersFirestoreRef().get().addOnCompleteListener(t -> {
            loading = false;
            if (t.isSuccessful() && t.getResult() != null) {
                for (DocumentSnapshot d : t.getResult().getDocuments()) {
                    String n = str(d, "username");
                    if (n.isEmpty()) n = str(d, "name");
                    if (n.isEmpty()) n = str(d, "displayName");
                    String p = str(d, "ptbId");
                    if (p.isEmpty()) p = str(d, "ptb_id");
                    if (p.isEmpty()) p = User.numericIdFromUid(d.getId());
                    String an = str(d, "name");
                    if (an.isEmpty()) an = str(d, "displayName");
                    if (an.isEmpty()) an = str(d, "username");
                    if (!an.isEmpty()) ACCOUNT_NAMES.put(d.getId(), an);
                    String un = str(d, "username");
                    if (!un.isEmpty()) USERNAMES.put(d.getId(), un);
                    if (!n.isEmpty()) NAMES.put(d.getId(), n);
                    PTB_IDS.put(d.getId(), p);
                }
                boolean first = !loaded;
                loaded = true;
                if (first && l != null) l.onReady();
                if (first && pending != null && pending != l) pending.onReady();
                pending = null;
            }
        });
    }

    private static Listener pending;

    private static String str(DocumentSnapshot d, String key) {
        try {
            Object o = d.get(key);
            return o == null ? "" : o.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    public static String name(String uid) {
        return uid == null ? null : NAMES.get(uid);
    }

    public static String accountName(String uid) {
        return uid == null ? null : ACCOUNT_NAMES.get(uid);
    }

    public static String username(String uid) {
        return uid == null ? null : USERNAMES.get(uid);
    }

    public static String ptbId(String uid) {
        return uid == null ? null : PTB_IDS.get(uid);
    }
}
