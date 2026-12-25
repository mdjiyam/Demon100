package com.jiyam.primetourbd.admin.ui.matches;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.Participant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PayoutActivity extends AppCompatActivity implements PayoutAdapter.OnParticipantPayoutListener {

    public static final String EXTRA_MATCH_ID = "extra_match_id";
    public static final String EXTRA_MATCH_TITLE = "extra_match_title";
    public static final String EXTRA_READ_ONLY = "extra_read_only";
    private boolean readOnly = false;

    private String matchId = "";
    private int matchTeamSize = 1;
    private String matchTitle = "";
    private double matchEntryFee = 0;
    private double matchPerKill = 0;

    private TextView tvPayoutMatchTitle;
    private TextInputEditText etDisplayWinnerName;
    private TextView tvCurrentStatusBanner;
    private TextView tvParticipantsCount;
    private RecyclerView recyclerViewPayouts;
    private ProgressBar progressBarPayouts;
    private View layoutEmptyPayouts;

    private PayoutAdapter payoutAdapter;
    private final List<Participant> participantList = new ArrayList<>();

    private ListenerRegistration matchEventListener;
    private ListenerRegistration participantsEventListener;
    private ListenerRegistration joinsEventListener;
    /** Merged from participants subcollection + top-level joins */
    private final Map<String, Participant> participantsByUser = new HashMap<>();

    /** Unique key per seat: userId + slot so Duo/Squad multi-slot each get a payout row */
    private String participantMapKey(Participant p) {
        if (p == null) return "";
        String uid = p.getUserId() != null ? p.getUserId() : "";
        int slot = p.getSlotNumber();
        if (slot > 0 && !uid.isEmpty()) return uid + "_s" + slot;
        if (p.getParticipantKey() != null && !p.getParticipantKey().isEmpty()) {
            return p.getParticipantKey();
        }
        return uid;
    }

    private String searchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_payout);

        matchId = getIntent().getStringExtra(EXTRA_MATCH_ID);
        matchTitle = getIntent().getStringExtra(EXTRA_MATCH_TITLE);
        if (matchTitle == null || matchTitle.isEmpty()) {
            matchTitle = "Match Payouts";
        }

        readOnly = getIntent().getBooleanExtra(EXTRA_READ_ONLY, false);
        initViews();
        setupRecyclerView();
        setupListeners();
        if (readOnly) applyReadOnly();
        fetchMatchDetails();
        fetchParticipants();
    }

    private void initViews() {
        tvPayoutMatchTitle = findViewById(R.id.tvPayoutMatchTitle);
        etDisplayWinnerName = findViewById(R.id.etDisplayWinnerName);
        tvCurrentStatusBanner = findViewById(R.id.tvCurrentStatusBanner);
        tvParticipantsCount = findViewById(R.id.tvParticipantsCount);
        recyclerViewPayouts = findViewById(R.id.recyclerViewPayouts);
        progressBarPayouts = findViewById(R.id.progressBarPayouts);
        layoutEmptyPayouts = findViewById(R.id.layoutEmptyPayouts);

        tvPayoutMatchTitle.setText(matchTitle);
    }

    /** Admin History "Check Payout": scroll & look only. Every action button is removed. */
    private void applyReadOnly() {
        int[] ids = {R.id.btnPayAllChanges, R.id.btnSaveWinnerName, R.id.btnMarkFinished, R.id.btnMarkOngoing};
        for (int id : ids) {
            View v = findViewById(id);
            if (v != null) {
                v.setVisibility(View.GONE);
                View par = (View) v.getParent();
                // hide an emptied row too, so the list moves up
                for (int i = 0; i < 2 && par instanceof android.view.ViewGroup && par.getId() != android.R.id.content; i++) {
                    android.view.ViewGroup g = (android.view.ViewGroup) par;
                    boolean allGone = true;
                    for (int k = 0; k < g.getChildCount(); k++) {
                        if (g.getChildAt(k).getVisibility() != View.GONE) { allGone = false; break; }
                    }
                    if (!allGone) break;
                    g.setVisibility(View.GONE);
                    par = g.getParent() instanceof View ? (View) g.getParent() : null;
                }
            }
        }
        if (etDisplayWinnerName != null) etDisplayWinnerName.setEnabled(false); // winners stay visible, not editable
        tvPayoutMatchTitle.setText(matchTitle + "  (View only)");
        if (payoutAdapter != null) payoutAdapter.setReadOnly(true);
    }

    private void setupRecyclerView() {
        payoutAdapter = new PayoutAdapter(this, this);
        payoutAdapter.setPerKill(matchPerKill);
        recyclerViewPayouts.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewPayouts.setAdapter(payoutAdapter);
        payoutAdapter.setTeamSize(matchTeamSize);
    }

    private void setupListeners() {
        findViewById(R.id.btnBackPayout).setOnClickListener(v -> finish());

        // Save Winner Name
        findViewById(R.id.btnSaveWinnerName).setOnClickListener(v -> {
            String raw = etDisplayWinnerName.getText() != null ? etDisplayWinnerName.getText().toString().trim() : "";
            if (raw.isEmpty()) {
                etDisplayWinnerName.setError("Enter winner name(s)");
                etDisplayWinnerName.requestFocus();
                return;
            }
            java.util.ArrayList<String> list = new java.util.ArrayList<>();
            for (String part : raw.split("·|,|\\n|/")) {
                String s = part.trim();
                if (!s.isEmpty() && !list.contains(s)) list.add(s);
            }
            int maxW = matchTeamSize <= 1 ? 1 : matchTeamSize;
            if (list.size() > maxW) list = new java.util.ArrayList<>(list.subList(0, maxW));
            String joined = android.text.TextUtils.join(" · ", list);
            etDisplayWinnerName.setText(joined);

            Map<String, Object> map = new HashMap<>();
            map.put("winner", list.isEmpty() ? "" : list.get(0));
            map.put("displayWinner", joined);
            map.put("winnerName", joined);
            map.put("winners", list);
            map.put("winnerNames", list);
            map.put("updatedAt", System.currentTimeMillis());
            FirebaseHelper.getMatchesFirestoreRef().document(matchId).set(map, SetOptions.merge())
                    .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Winners saved: " + joined))
                    .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Failed: " + e.getMessage()));
        });

        // Mark as Finished
        findViewById(R.id.btnMarkFinished).setOnClickListener(v -> updateMatchStatus("finished"));

        // Mark as Ongoing
        findViewById(R.id.btnMarkOngoing).setOnClickListener(v -> updateMatchStatus("ongoing"));

        // Bulk Payout Button: Pay All Changes
        findViewById(R.id.btnPayAllChanges).setOnClickListener(v -> performBulkPayout());

        EditText etSearch = findViewById(R.id.etSearchParticipant);
        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = s != null ? s.toString().trim().toLowerCase() : "";
                    publishParticipantList();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
        View btnCopyAll = findViewById(R.id.btnCopyAllNames);
        if (btnCopyAll != null) {
            btnCopyAll.setOnClickListener(v -> copyAllVisibleNames());
        }
    }

    private void updateMatchStatus(String status) {
        if (matchId == null || matchId.isEmpty()) return;

        Map<String, Object> map = new HashMap<>();
        map.put("status", status);

        FirebaseHelper.getMatchesFirestoreRef().document(matchId).update(map)
                .addOnSuccessListener(aVoid -> {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Match marked as " + status.toUpperCase());
                    tvCurrentStatusBanner.setText("Current Status: " + status.toUpperCase());
                })
                .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Error: " + e.getMessage()));
    }

    private void fetchMatchDetails() {
        if (matchId == null || matchId.isEmpty()) return;

        matchEventListener = FirebaseHelper.getMatchesFirestoreRef().document(matchId).addSnapshotListener((snapshot, error) -> {
            if (snapshot == null || !snapshot.exists()) return;

            String title = snapshot.getString("title");
            if (title != null && !title.isEmpty()) {
                tvPayoutMatchTitle.setText(title);
            }

            java.util.List<String> loadedWinners = new java.util.ArrayList<>();
            Object wArr = snapshot.get("winners");
            if (wArr == null) wArr = snapshot.get("winnerNames");
            if (wArr instanceof java.util.List) {
                for (Object o : (java.util.List<?>) wArr) {
                    if (o != null && !o.toString().trim().isEmpty()) loadedWinners.add(o.toString().trim());
                }
            }
            String winner = snapshot.getString("displayWinner");
            if (winner == null || winner.isEmpty()) winner = snapshot.getString("winnerName");
            if (winner == null || winner.isEmpty()) winner = snapshot.getString("winner");
            if (!loadedWinners.isEmpty()) {
                etDisplayWinnerName.setText(android.text.TextUtils.join(" · ", loadedWinners));
            } else if (winner != null && !winner.isEmpty()) {
                etDisplayWinnerName.setText(winner);
            }

            Double fee = snapshot.getDouble("fee");
            if (fee == null) fee = snapshot.getDouble("entryFee");
            if (fee == null) fee = snapshot.getDouble("entry");
            if (fee != null) matchEntryFee = fee;
            double pk = readNumber(snapshot, "perKill", "per_kill", "killPrize", "kill_prize",
                    "perKillPrize", "killRate", "kill_rate", "oneKill", "one_kill", "perKillAmount");

            String mType = snapshot.getString("type");
            if (mType == null) mType = snapshot.getString("matchType");
            if (mType == null) mType = "";
            matchTeamSize = teamSizeFromType(mType);
            if (payoutAdapter != null) payoutAdapter.setTeamSize(matchTeamSize);
            if (pk > 0) matchPerKill = pk;
            if (payoutAdapter != null) {
                payoutAdapter.setPerKill(matchPerKill);
                payoutAdapter.notifyDataSetChanged();
            }

            String status = snapshot.getString("status");
            if (status != null) {
                tvCurrentStatusBanner.setText("Current Status: " + status.toUpperCase());
                if ("finished".equalsIgnoreCase(status)) {
                    tvCurrentStatusBanner.setTextColor(ContextCompat.getColor(PayoutActivity.this, R.color.danger));
                } else if ("ongoing".equalsIgnoreCase(status)) {
                    tvCurrentStatusBanner.setTextColor(ContextCompat.getColor(PayoutActivity.this, R.color.warning));
                } else {
                    tvCurrentStatusBanner.setTextColor(ContextCompat.getColor(PayoutActivity.this, R.color.info));
                }
            }
        });
    }

    /**
     * Load players from:
     * 1) matches/{id}/participants (legacy admin path)
     * 2) joins where matchId == this match (user app writes here)
     * Merge by userId so payout never shows 0 when users have joined.
     */
    private void fetchParticipants() {
        if (matchId == null || matchId.isEmpty()) return;

        progressBarPayouts.setVisibility(View.VISIBLE);
        participantsByUser.clear();

        // A) participants subcollection
        participantsEventListener = FirebaseHelper.getMatchParticipantsFirestoreRef(matchId)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        // still try joins
                        loadJoinsAndRefresh();
                        return;
                    }
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            Participant p = parseParticipantDoc(doc, false);
                            if (p.getUserId().isEmpty()) continue;
                            // Prefer existing payout data if already in map from joins
                            String mk = participantMapKey(p);
                            Participant existing = participantsByUser.get(mk);
                            if (existing == null) {
                                participantsByUser.put(mk, p);
                            } else {
                                // Prefer participants subcollection payout data; merge slot/ign
                                if (p.getKills() > 0) existing.setKills(p.getKills());
                                if (p.getRewardAmount() > 0) existing.setRewardAmount(p.getRewardAmount());
                                if (p.isPaid()) existing.setPaid(true);
                                if (p.getCreditedAmount() > 0) existing.setCreditedAmount(p.getCreditedAmount());
                                else if (p.isPaid() && p.getRewardAmount() > 0) existing.setCreditedAmount(p.getRewardAmount());
                                if (p.getIgn() != null && !p.getIgn().isEmpty()) existing.setIgn(p.getIgn());
                                if (p.getSlotNumber() > 0) existing.setSlotNumber(p.getSlotNumber());
                                if (p.getParticipantKey() != null) existing.setParticipantKey(p.getParticipantKey());
                                participantsByUser.put(mk, existing);
                            }
                        }
                    }
                    loadJoinsAndRefresh();
                });
    }

    private void loadJoinsAndRefresh() {
        if (joinsEventListener != null) {
            joinsEventListener.remove();
            joinsEventListener = null;
        }
        joinsEventListener = FirebaseHelper.getFirestore().collection("joins")
                .whereEqualTo("matchId", matchId)
                .addSnapshotListener((snapshot, error) -> {
                    progressBarPayouts.setVisibility(View.GONE);
                    if (error != null) {
                        android.util.Log.w("PayoutActivity", "joins listen: " + error.getMessage());
                    }
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            mergeJoinDoc(doc);
                        }
                    }
                    // Always merge match-level joinedUserIds / slots so count matches PAYOUTS(n)
                    seedFromMatchJoinedUserIds();
                });
    }

    private void mergeJoinDoc(DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return;
        Participant p = parseParticipantDoc(doc, true);
        // Fallback UID fields used by older client builds
        if (p.getUserId() == null || p.getUserId().isEmpty()) {
            String uid = doc.getString("uid");
            if (uid == null || uid.isEmpty()) uid = doc.getString("user_id");
            if (uid == null || uid.isEmpty()) uid = doc.getString("joinedBy");
            if (uid == null || uid.isEmpty()) uid = doc.getString("playerId");
            if (uid != null && !uid.isEmpty()) p.setUserId(uid);
        }
        if (p.getIgn() == null || p.getIgn().isEmpty() || "Player".equals(p.getIgn())) {
            String ign = doc.getString("ign");
            if (ign == null || ign.isEmpty()) ign = doc.getString("playerName");
            if (ign == null || ign.isEmpty()) ign = doc.getString("name");
            if (ign == null || ign.isEmpty()) ign = doc.getString("username");
            if (ign != null && !ign.isEmpty()) p.setIgn(ign);
        }
        // Still no uid — keep row using join doc id so player is not dropped
        if (p.getUserId() == null || p.getUserId().isEmpty()) {
            p.setUserId("join_" + doc.getId());
            if (p.getParticipantKey() == null || p.getParticipantKey().isEmpty()) {
                p.setParticipantKey(doc.getId());
            }
        }
        String mk = participantMapKey(p);
        if (mk == null || mk.isEmpty()) mk = doc.getId();
        Participant existing = participantsByUser.get(mk);
        if (existing == null) {
            // Also avoid duplicate same uid+name when one has slot 0 and other has slot
            for (java.util.Map.Entry<String, Participant> e : new java.util.ArrayList<>(participantsByUser.entrySet())) {
                Participant ep = e.getValue();
                if (ep.getUserId() != null && ep.getUserId().equals(p.getUserId())
                        && ep.getSlotNumber() <= 0 && p.getSlotNumber() > 0) {
                    participantsByUser.remove(e.getKey());
                    break;
                }
            }
            participantsByUser.put(mk, p);
        } else {
            if ((existing.getIgn() == null || existing.getIgn().isEmpty() || "Player".equals(existing.getIgn()))
                    && p.getIgn() != null && !p.getIgn().isEmpty()) {
                existing.setIgn(p.getIgn());
            }
            if (existing.getSlotNumber() <= 0 && p.getSlotNumber() > 0) {
                existing.setSlotNumber(p.getSlotNumber());
            }
            participantsByUser.put(mk, existing);
        }
    }

    private void seedFromMatchJoinedUserIds() {
        FirebaseHelper.getMatchesFirestoreRef().document(matchId).get()
                .addOnSuccessListener(snap -> {
                    if (snap != null && snap.exists()) {
                        // joinedUserIds list
                        Object raw = snap.get("joinedUserIds");
                        if (raw == null) raw = snap.get("joined_user_ids");
                        if (raw == null) raw = snap.get("players");
                        if (raw instanceof List) {
                            for (Object o : (List<?>) raw) {
                                if (o == null) continue;
                                if (o instanceof java.util.Map) {
                                    @SuppressWarnings("unchecked")
                                    java.util.Map<String, Object> m = (java.util.Map<String, Object>) o;
                                    String uid = m.get("userId") != null ? String.valueOf(m.get("userId"))
                                            : (m.get("uid") != null ? String.valueOf(m.get("uid")) : "");
                                    String ign = m.get("ign") != null ? String.valueOf(m.get("ign"))
                                            : (m.get("name") != null ? String.valueOf(m.get("name")) : "Player");
                                    int slot = 0;
                                    Object so = m.get("slot");
                                    if (so instanceof Number) slot = ((Number) so).intValue();
                                    if (uid.isEmpty()) continue;
                                    addSeedPlayer(uid, ign, slot);
                                } else {
                                    String uid = o.toString();
                                    if (!uid.isEmpty()) addSeedPlayer(uid, "Player", 0);
                                }
                            }
                        }
                        // takenSlots map: slot -> uid or ign
                        Object slots = snap.get("takenSlots");
                        if (slots == null) slots = snap.get("slotMap");
                        if (slots instanceof java.util.Map) {
                            @SuppressWarnings("unchecked")
                            java.util.Map<String, Object> sm = (java.util.Map<String, Object>) slots;
                            for (java.util.Map.Entry<String, Object> e : sm.entrySet()) {
                                int slot = 0;
                                try { slot = Integer.parseInt(e.getKey()); } catch (Exception ignored) {}
                                String val = e.getValue() != null ? e.getValue().toString() : "";
                                if (val.isEmpty()) continue;
                                // value may be uid or ign
                                addSeedPlayer(val, val.contains("@") || val.length() > 20 ? "Player" : val, slot);
                            }
                        }
                    }
                    publishParticipantList();
                })
                .addOnFailureListener(e -> publishParticipantList());
    }

    private void addSeedPlayer(String uid, String ign, int slot) {
        if (uid == null || uid.isEmpty()) return;
        for (Participant ep : participantsByUser.values()) {
            if (uid.equals(ep.getUserId())) {
                if ((ep.getIgn() == null || "Player".equals(ep.getIgn())) && ign != null && !"Player".equals(ign)) {
                    ep.setIgn(ign);
                }
                if (ep.getSlotNumber() <= 0 && slot > 0) ep.setSlotNumber(slot);
                return;
            }
        }
        Participant p = new Participant();
        p.setUserId(uid);
        p.setIgn(ign != null ? ign : "Player");
        p.setSlotNumber(slot);
        p.setParticipantKey(slot > 0 ? uid + "_s" + slot : uid);
        participantsByUser.put(participantMapKey(p), p);
    }

    private Participant parseParticipantDoc(DocumentSnapshot doc, boolean fromJoins) {
        Participant p = doc.toObject(Participant.class);
        if (p == null) p = new Participant();
        p.setParticipantKey(doc.getId());

        String uid = p.getUserId();
        if (uid == null || uid.isEmpty()) {
            uid = doc.getString("userId");
            if (uid == null || uid.isEmpty()) uid = doc.getString("uid");
            if (uid == null || uid.isEmpty()) uid = doc.getString("user_id");
            if (uid == null || uid.isEmpty()) uid = doc.getString("joinedBy");
            if ((uid == null || uid.isEmpty()) && !fromJoins) uid = doc.getId();
            if (uid != null) p.setUserId(uid);
        }

        String ign = doc.getString("ign");
        if (ign == null || ign.isEmpty()) ign = doc.getString("playerName");
        if (ign == null || ign.isEmpty()) ign = doc.getString("userName");
        if (ign == null || ign.isEmpty()) ign = doc.getString("name");
        if (ign != null && !ign.isEmpty()) p.setIgn(ign);

        if (doc.contains("slot")) {
            Object s = doc.get("slot");
            if (s instanceof Number) p.setSlotNumber(((Number) s).intValue());
        } else if (doc.contains("slotNumber")) {
            Object s = doc.get("slotNumber");
            if (s instanceof Number) p.setSlotNumber(((Number) s).intValue());
        } else if (doc.contains("slotNum")) {
            Object s = doc.get("slotNum");
            if (s instanceof Number) p.setSlotNumber(((Number) s).intValue());
        }

        if (doc.contains("isPaid")) {
            Boolean paid = doc.getBoolean("isPaid");
            if (paid != null) p.setPaid(paid);
        } else if (doc.contains("is_paid")) {
            Boolean paid = doc.getBoolean("is_paid");
            if (paid != null) p.setPaid(paid);
        }

        if (doc.contains("kills")) {
            Object k = doc.get("kills");
            if (k instanceof Number) p.setKills(((Number) k).intValue());
        }
        if (doc.contains("rewardAmount")) {
            Object r = doc.get("rewardAmount");
            if (r instanceof Number) p.setRewardAmount(((Number) r).doubleValue());
        } else if (doc.contains("reward_amount")) {
            Object r = doc.get("reward_amount");
            if (r instanceof Number) p.setRewardAmount(((Number) r).doubleValue());
        }
        // Already credited to wallet (for delta adjustments)
        if (doc.contains("creditedAmount")) {
            Object c = doc.get("creditedAmount");
            if (c instanceof Number) p.setCreditedAmount(((Number) c).doubleValue());
        } else if (p.isPaid() && p.getRewardAmount() > 0) {
            p.setCreditedAmount(p.getRewardAmount());
        }

        // Save key: per-slot so Duo/Squad each seat is payable
        if (p.getSlotNumber() > 0 && p.getUserId() != null && !p.getUserId().isEmpty()) {
            p.setParticipantKey(p.getUserId() + "_s" + p.getSlotNumber());
        } else if (fromJoins && (p.getParticipantKey() == null || p.getParticipantKey().isEmpty())) {
            p.setParticipantKey(doc.getId());
        }
        if (fromJoins && (p.getParticipantKey() == null || p.getParticipantKey().isEmpty())) {
            p.setParticipantKey(p.getUserId());
        }
        if (fromJoins && p.getUserId() != null && !p.getUserId().isEmpty()) {
            // Keep join doc id as key only if no better; prefer userId for payout writes
            if (p.getParticipantKey() == null || p.getParticipantKey().isEmpty()) {
                p.setParticipantKey(p.getUserId());
            }
        }
        return p;
    }

    private void publishParticipantList() {
        participantList.clear();
        for (Participant p : participantsByUser.values()) {
            if (matchesSearch(p)) participantList.add(p);
        }
        // Sort by Duo/Squad group, then slot (so a squad stays together)
        java.util.Collections.sort(participantList, (a, b) -> {
            int ga = groupOfSlot(a.getSlotNumber());
            int gb = groupOfSlot(b.getSlotNumber());
            if (ga != gb) return Integer.compare(ga, gb);
            int sa = a.getSlotNumber();
            int sb = b.getSlotNumber();
            if (sa != sb) return Integer.compare(sa, sb);
            String na = a.getIgn() != null ? a.getIgn() : "";
            String nb = b.getIgn() != null ? b.getIgn() : "";
            return na.compareToIgnoreCase(nb);
        });


        int total = participantsByUser.size();
        int shown = participantList.size();
        if (searchQuery != null && !searchQuery.isEmpty()) {
            tvParticipantsCount.setText("PARTICIPANT PAYOUTS (" + shown + " / " + total + " PLAYERS)");
        } else {
            tvParticipantsCount.setText("PARTICIPANT PAYOUTS (" + total + " PLAYERS)");
        }
        payoutAdapter.setParticipants(participantList);

        if (participantList.isEmpty()) {
            layoutEmptyPayouts.setVisibility(View.VISIBLE);
        } else {
            layoutEmptyPayouts.setVisibility(View.GONE);
        }
    }

    private boolean matchesSearch(Participant p) {
        if (searchQuery == null || searchQuery.isEmpty()) return true;
        String q = searchQuery;
        if (p.getIgn() != null && p.getIgn().toLowerCase().contains(q)) return true;
        if (p.getUserName() != null && p.getUserName().toLowerCase().contains(q)) return true;
        if (p.getUserId() != null && p.getUserId().toLowerCase().contains(q)) return true;
        if (String.valueOf(p.getSlotNumber()).contains(q)) return true;
        return false;
    }

    private void copyAllVisibleNames() {
        if (participantList.isEmpty()) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "No players to copy");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < participantList.size(); i++) {
            Participant p = participantList.get(i);
            String name = p.getIgn();
            if (name == null || name.trim().isEmpty()) name = p.getUserName();
            if (name == null) name = "Player";
            if (p.getSlotNumber() > 0) {
                sb.append(p.getSlotNumber()).append(". ");
            }
            sb.append(name);
            if (i < participantList.size() - 1) sb.append("\n");
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("all_player_names", sb.toString()));
            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Copied " + participantList.size() + " names");
        }
    }

    @Override
    public void onSetAsWinner(Participant participant, int kills, double amount) {
        if (matchId == null || matchId.isEmpty() || participant == null) return;

        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        java.util.ArrayList<String> uids = new java.util.ArrayList<>();
        int slot = participant.getSlotNumber();
        int group = groupOfSlot(slot);

        java.util.List<Participant> pool = new java.util.ArrayList<>();
        if (payoutAdapter != null) pool.addAll(payoutAdapter.getParticipants());
        if (pool.isEmpty()) pool.addAll(participantList);

        if (matchTeamSize <= 1) {
            names.add(pickWinnerName(participant));
            if (participant.getUserId() != null && !participant.getUserId().isEmpty()) {
                uids.add(participant.getUserId());
            }
        } else {
            // Duo/Squad: whole group becomes winners together
            for (Participant p : pool) {
                if (groupOfSlot(p.getSlotNumber()) == group) {
                    String n = pickWinnerName(p);
                    if (n != null && !n.isEmpty()) names.add(n);
                    if (p.getUserId() != null && !p.getUserId().isEmpty() && !uids.contains(p.getUserId())) {
                        uids.add(p.getUserId());
                    }
                }
            }
            if (names.isEmpty()) names.add(pickWinnerName(participant));
        }

        java.util.ArrayList<String> winnerList = new java.util.ArrayList<>(names);
        int maxW = matchTeamSize <= 1 ? 1 : matchTeamSize;
        if (winnerList.size() > maxW) {
            winnerList = new java.util.ArrayList<>(winnerList.subList(0, maxW));
        }
        final java.util.ArrayList<String> finalWinners = winnerList;
        final String joined = android.text.TextUtils.join(" · ", finalWinners);
        final int winnerCount = finalWinners.size();
        if (etDisplayWinnerName != null) etDisplayWinnerName.setText(joined);

        Map<String, Object> map = new HashMap<>();
        map.put("winner", finalWinners.isEmpty() ? "" : finalWinners.get(0));
        map.put("displayWinner", joined);
        map.put("winnerName", joined);
        map.put("winners", finalWinners);
        map.put("winnerNames", finalWinners);
        map.put("winnerUserIds", uids);
        map.put("winnerGroup", group);
        map.put("winnerKills", kills);
        map.put("winnerPrize", amount);
        map.put("winnerSlot", slot);
        map.put("updatedAt", System.currentTimeMillis());

        FirebaseHelper.getMatchesFirestoreRef().document(matchId)
                .set(map, SetOptions.merge())
                .addOnSuccessListener(a -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Winners (" + winnerCount + "): " + joined))
                .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Failed: " + e.getMessage()));
    }

    private static String pickWinnerName(Participant p) {
        if (p == null) return "Player";
        String n = p.getIgn();
        if (n == null || n.trim().isEmpty()) n = p.getUserName();
        if (n == null || n.trim().isEmpty()) n = "Player";
        return n.trim();
    }

    @Override
    public void onSaveSinglePayout(Participant participant, int kills, double amount) {
        if (matchId == null || matchId.isEmpty()) return;
        String uid = participant.getUserId();
        if (uid == null || uid.trim().isEmpty()) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Missing player UID — cannot pay");
            return;
        }
        String key = participantMapKey(participant);
        if (key == null || key.isEmpty()) key = uid;
        // Prefer explicit participantKey if set
        if (participant.getParticipantKey() != null && !participant.getParticipantKey().isEmpty()) {
            key = participant.getParticipantKey();
        }

        Map<String, Object> partUpdates = new HashMap<>();
        partUpdates.put("userId", uid);
        partUpdates.put("uid", uid);
        partUpdates.put("ign", participant.getIgn());
        partUpdates.put("slotNumber", participant.getSlotNumber());
        partUpdates.put("slot", participant.getSlotNumber());
        partUpdates.put("kills", kills);
        double previousCredited = participant.getCreditedAmount();
        double delta = amount - previousCredited;

        partUpdates.put("rewardAmount", amount);
        partUpdates.put("reward_amount", amount);
        partUpdates.put("creditedAmount", amount);
        partUpdates.put("isPaid", amount > 0 || previousCredited > 0);
        partUpdates.put("is_paid", amount > 0 || previousCredited > 0);
        partUpdates.put("paidAt", System.currentTimeMillis());

        // set+merge so joins-only players get a participants doc created
        FirebaseHelper.getMatchParticipantsFirestoreRef(matchId).document(key)
                .set(partUpdates, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    if (Math.abs(delta) > 0.0001) {
                        adjustUserWinningBalance(uid, delta);
                    }
                    String msg;
                    if (delta > 0.0001) {
                        msg = "Paid ৳" + (long) amount + " (+৳" + (long) delta + ")";
                    } else if (delta < -0.0001) {
                        msg = "Adjusted to ৳" + (long) amount + " (removed ৳" + (long) Math.abs(delta) + ")";
                    } else {
                        msg = "Saved ৳" + (long) amount + " (no balance change)";
                    }
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, msg);
                    participant.setKills(kills);
                    participant.setRewardAmount(amount);
                    participant.setCreditedAmount(amount);
                    if (amount > 0 || previousCredited > 0) participant.setPaid(true);
                    participantsByUser.put(participantMapKey(participant), participant);
                    syncPublishedResultsToMatch();
                })
                .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Failed: " + e.getMessage()));
    }


    @Override
    public void onRefundAndRemove(Participant participant) {
        if (matchId == null || matchId.isEmpty() || participant == null) return;
        String uid = participant.getUserId();
        if (uid == null || uid.isEmpty()) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Missing user id");
            return;
        }
        String ign = participant.getIgn();
        int slot = participant.getSlotNumber();
        String partKey = participant.getParticipantKey();
        if (partKey == null || partKey.isEmpty()) partKey = uid;

        final String fKey = partKey;
        final double fee = matchEntryFee;

        progressBarPayouts.setVisibility(View.VISIBLE);
        // What did this player really pay? (summed over all his slots)
        MatchRefundHelper.collectPaid(matchId, fee, uid, (paid, err) -> {
            progressBarPayouts.setVisibility(View.GONE);
            if (isFinishing()) return;
            if (paid == null) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Could not read payment: " + err);
                return;
            }
            final double paidTotal = MatchRefundHelper.sum(paid);
            final String info = "Player: " + ign + "\nUID: " + uid
                    + "\nSlot: " + (slot > 0 ? slot : "-")
                    + "\n\nPaid for this match: ৳" + MatchRefundHelper.money(paidTotal);

            new MaterialAlertDialogBuilder(this)
                    .setTitle("Refund + Remove")
                    .setMessage(info + "\n\nFull refund goes to the player's deposit balance and the player is removed from this match.")
                    .setPositiveButton("Full Refund + Remove", (d, w) ->
                            executeRefundAndRemove(uid, ign, slot, fKey, paid, 100))
                    .setNeutralButton("Partial %", (d, w) ->
                            MatchRefundHelper.loadPercents(percents -> {
                                if (isFinishing()) return;
                                String[] items = new String[percents.length];
                                for (int i = 0; i < percents.length; i++) {
                                    items[i] = percents[i] + "%   →   ৳"
                                            + MatchRefundHelper.money(MatchRefundHelper.portion(paidTotal, percents[i]));
                                }
                                new MaterialAlertDialogBuilder(this)
                                        .setTitle("Refund how much to " + ign + "?")
                                        .setItems(items, (d2, which) ->
                                                executeRefundAndRemove(uid, ign, slot, fKey, paid, percents[which]))
                                        .setNegativeButton("Cancel", null)
                                        .show();
                            }))
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void executeRefundAndRemove(String uid, String ign, int slot, String partKey,
                                        java.util.Map<String, Double> paid, int percent) {
        progressBarPayouts.setVisibility(View.VISIBLE);
        // 1) Credit the refund (deposit balance + transaction history), 2) only then remove the player
        MatchRefundHelper.issueRefunds(matchId, matchTitleForRefund(), paid, percent, (users, total, err) -> {
            if (err != null) {
                progressBarPayouts.setVisibility(View.GONE);
                com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Refund failed: " + err);
                return;
            }
            lastRefundShown = total;
            lastRefundPercent = percent;
            removePlayerFromMatch(uid, ign, slot, partKey);
        });
    }

    private double lastRefundShown = 0;
    private int lastRefundPercent = 100;

    private String matchTitleForRefund() {
        String t = getIntent() != null ? getIntent().getStringExtra(EXTRA_MATCH_TITLE) : null;
        return t == null || t.isEmpty() ? matchId : t;
    }

    private void removePlayerFromMatch(String uid, String ign, int slot, String partKey) {
        // 2) Delete participants doc
        FirebaseHelper.getMatchParticipantsFirestoreRef(matchId).document(partKey).delete();

        // 3) Delete joins docs for this user+match (remember every slot the player held)
        final java.util.Set<Integer> freedSlots = new java.util.HashSet<>();
        if (slot > 0) freedSlots.add(slot);
        FirebaseHelper.getFirestore().collection("joins")
                .whereEqualTo("matchId", matchId)
                .whereEqualTo("userId", uid)
                .get()
                .addOnSuccessListener(qs -> {
                    if (qs != null) {
                        for (DocumentSnapshot doc : qs.getDocuments()) {
                            Long sl = doc.getLong("slot");
                            if (sl != null && sl > 0) freedSlots.add(sl.intValue());
                            doc.getReference().delete();
                        }
                    }
                    // also try joinedBy field
                    FirebaseHelper.getFirestore().collection("joins")
                            .whereEqualTo("matchId", matchId)
                            .whereEqualTo("joinedBy", uid)
                            .get()
                            .addOnCompleteListener(t2 -> {
                                if (t2.isSuccessful() && t2.getResult() != null) {
                                    for (DocumentSnapshot doc : t2.getResult().getDocuments()) {
                                        doc.getReference().delete();
                                    }
                                }
                                // 4) Update match counts / arrays
                                FirebaseHelper.getMatchesFirestoreRef().document(matchId).get()
                                        .addOnSuccessListener(matchSnap -> {
                                            Map<String, Object> updates = new HashMap<>();
                                            if (matchSnap != null && matchSnap.exists()) {
                                                // joinedUserIds remove
                                                List<String> ids = new ArrayList<>();
                                                Object rawIds = matchSnap.get("joinedUserIds");
                                                if (rawIds instanceof List) {
                                                    for (Object o : (List<?>) rawIds) {
                                                        if (o != null && !uid.equals(o.toString())) {
                                                            ids.add(o.toString());
                                                        }
                                                    }
                                                }
                                                updates.put("joinedUserIds", ids);

                                                // takenSlots remove
                                                List<Integer> slots = new ArrayList<>();
                                                Object rawSlots = matchSnap.get("takenSlots");
                                                if (rawSlots instanceof List) {
                                                    for (Object o : (List<?>) rawSlots) {
                                                        if (o instanceof Number) {
                                                            int s = ((Number) o).intValue();
                                                            if (!freedSlots.contains(s)) slots.add(s);
                                                        }
                                                    }
                                                }
                                                updates.put("takenSlots", slots);

                                                int joined = Math.max(slots.size(), ids.size());
                                                // prefer max of list size
                                                updates.put("joined", joined);
                                                updates.put("joinedSlots", joined);
                                                updates.put("joinedCount", joined);
                                            }
                                            FirebaseHelper.getMatchesFirestoreRef().document(matchId)
                                                    .set(updates, SetOptions.merge())
                                                    .addOnSuccessListener(a -> {
                                                        // remove all seats for this user
                                                        java.util.Iterator<Map.Entry<String, Participant>> it = participantsByUser.entrySet().iterator();
                                                        while (it.hasNext()) {
                                                            Map.Entry<String, Participant> e = it.next();
                                                            if (uid.equals(e.getValue().getUserId())) it.remove();
                                                        }
                                                        publishParticipantList();
                                                        progressBarPayouts.setVisibility(View.GONE);
                                                        com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Refunded ৳" + MatchRefundHelper.money(lastRefundShown)
                                                                        + " (" + lastRefundPercent + "%) & removed " + ign);
                                                    })
                                                    .addOnFailureListener(e -> {
                                                        progressBarPayouts.setVisibility(View.GONE);
                                                        com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Removed but match update failed: " + e.getMessage());
                                                    });
                                        })
                                        .addOnFailureListener(e -> {
                                            progressBarPayouts.setVisibility(View.GONE);
                                            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Error: " + e.getMessage());
                                        });
                            });
                })
                .addOnFailureListener(e -> {
                    progressBarPayouts.setVisibility(View.GONE);
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Join delete failed: " + e.getMessage());
                });
    }

    private void performBulkPayout() {
        List<Participant> currentList = payoutAdapter.getParticipants();
        if (currentList.isEmpty()) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "No participants to pay");
            return;
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle("Confirm Bulk Payout")
                .setMessage("Are you sure you want to process payouts and kills for all " + currentList.size() + " participants?\nThis will credit winning balances accordingly.")
                .setPositiveButton("Pay All", (dialog, which) -> {
                    int processed = 0;
                    for (Participant p : currentList) {
                        double amount = p.getRewardAmount();
                        int kills = p.getKills();
                        String key = p.getParticipantKey();
                        if (key == null || key.isEmpty()) key = p.getUserId();
                        if (key == null || key.isEmpty()) continue;

                        Map<String, Object> updates = new HashMap<>();
                        updates.put("userId", p.getUserId());
                        updates.put("uid", p.getUserId());
                        updates.put("ign", p.getIgn());
                        updates.put("slotNumber", p.getSlotNumber());
                        updates.put("slot", p.getSlotNumber());
                        updates.put("kills", kills);
                        updates.put("rewardAmount", amount);
                        updates.put("reward_amount", amount);
                        updates.put("creditedAmount", amount);
                        updates.put("isPaid", amount > 0);
                        updates.put("is_paid", amount > 0);
                        updates.put("paidAt", System.currentTimeMillis());

                        FirebaseHelper.getMatchParticipantsFirestoreRef(matchId).document(key)
                                .set(updates, com.google.firebase.firestore.SetOptions.merge());

                        if (!p.getUserId().isEmpty()) {
                            double prev = p.getCreditedAmount();
                            double delta = amount - prev;
                            if (Math.abs(delta) > 0.0001) {
                                adjustUserWinningBalance(p.getUserId(), delta);
                                processed++;
                            }
                            p.setCreditedAmount(amount);
                            p.setRewardAmount(amount);
                            if (amount > 0 || prev > 0) p.setPaid(true);
                        }
                    }

                    syncPublishedResultsToMatch();
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Bulk Payout Completed! (" + processed + " players rewarded)");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Adjust wallet by delta. Positive = pay more, negative = claw back wrong payout.
     * Example: was 50, now 20 → delta -30 (user keeps 20 net for this seat).
     */
    private void adjustUserWinningBalance(String userId, double delta) {
        if (userId == null || userId.isEmpty() || Math.abs(delta) < 0.0001) return;
        DocumentReference userRef = FirebaseHelper.getUsersFirestoreRef().document(userId);

        FirebaseHelper.getFirestore().runTransaction(transaction -> {
            DocumentSnapshot snapshot = transaction.get(userRef);
            double winning = 0.0;
            double totalEarn = 0.0;
            if (snapshot.exists()) {
                Double w = snapshot.getDouble("winningBalance");
                if (w == null) w = snapshot.getDouble("winning_balance");
                if (w != null) winning = w;
                Double te = snapshot.getDouble("totalEarnings");
                if (te == null) te = snapshot.getDouble("total_earnings");
                if (te != null) totalEarn = te;
            }
            double newWinning = winning + delta;
            if (newWinning < 0) newWinning = 0;
            double newTotalEarn = totalEarn + delta;
            if (newTotalEarn < 0) newTotalEarn = 0;
            java.util.Map<String, Object> upd = new java.util.HashMap<>();
            upd.put("winningBalance", newWinning);
            upd.put("winning_balance", newWinning);
            upd.put("totalEarnings", newTotalEarn);
            upd.put("total_earnings", newTotalEarn);
            transaction.update(userRef, upd);
            return null;
        }).addOnSuccessListener(v -> {
            // Log for Weekly / Monthly leaderboard (user app sums these by period)
            java.util.Map<String, Object> log = new java.util.HashMap<>();
            log.put("uid", userId);
            log.put("amount", delta);
            log.put("matchId", matchId == null ? "" : matchId);
            log.put("createdAt", System.currentTimeMillis());
            FirebaseHelper.getFirestore().collection("leaderboard_earnings").add(log)
                    .addOnSuccessListener(r -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Leaderboard updated ✓"))
                    .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(this,
                            "Leaderboard log FAILED: " + e.getMessage() + " (publish firestore.rules)"));
        });
    }

    private void creditUserWinningBalance(String userId, double amountToAdd) {
        adjustUserWinningBalance(userId, amountToAdd);
    }

    /** Read first positive/any number field from snapshot (Double or Long). */
    private static double readNumber(DocumentSnapshot snapshot, String... keys) {
        if (snapshot == null || keys == null) return 0;
        for (String key : keys) {
            if (!snapshot.contains(key)) continue;
            Object o = snapshot.get(key);
            if (o instanceof Number) {
                double v = ((Number) o).doubleValue();
                if (v > 0) return v;
            } else if (o != null) {
                try {
                    double v = Double.parseDouble(String.valueOf(o).trim());
                    if (v > 0) return v;
                } catch (Exception ignored) {}
            }
        }
        return 0;
    }


    /**
     * Publish kills + prize to match.publishedResults for user Results screen.
     * Rank by prize desc, then kills desc. Include ALL joined players (even 0 kill / 0 prize).
     */
    private void syncPublishedResultsToMatch() {
        if (matchId == null || matchId.isEmpty()) return;

        // Prefer latest values from adapter (edited kills/prize)
        if (payoutAdapter != null) {
            for (Participant p : payoutAdapter.getParticipants()) {
                if (p.getUserId() != null && !p.getUserId().isEmpty()) {
                    participantsByUser.put(participantMapKey(p), p);
                }
            }
        }

        List<Participant> all = new ArrayList<>(participantsByUser.values());
        java.util.Collections.sort(all, (a, b) -> {
            int c = Double.compare(b.getRewardAmount(), a.getRewardAmount());
            if (c != 0) return c;
            return Integer.compare(b.getKills(), a.getKills());
        });

        List<Map<String, Object>> rows = new ArrayList<>();
        java.util.HashSet<String> seenKeys = new java.util.HashSet<>();
        int rank = 1;
        for (Participant p : all) {
            if (p.getUserId() == null || p.getUserId().isEmpty()) continue;
            // Include 0 kill / 0 prize players in Full Result
            String dedupe = participantMapKey(p);
            if (dedupe.isEmpty()) dedupe = p.getUserId();
            if (!seenKeys.add(dedupe)) continue; // no duplicate rows

            String name = p.getIgn();
            if (name == null || name.trim().isEmpty()) name = p.getUserName();
            if (name == null || name.trim().isEmpty()) name = "Player";

            Map<String, Object> row = new HashMap<>();
            row.put("rank", rank);
            row.put("playerName", name);
            row.put("name", name);
            row.put("player", name);
            row.put("userId", p.getUserId());
            row.put("uid", p.getUserId());
            row.put("slot", p.getSlotNumber());
            row.put("kills", p.getKills());
            row.put("winning", p.getRewardAmount());
            row.put("prize", p.getRewardAmount());
            rows.add(row);
            rank++;
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put("publishedResults", rows);
        updates.put("results", rows);
        // Do NOT auto-set winner from highest prize — admin picks Winner button / Display Winner Name

        // resultAt = time the result was FIRST published (Results screen shows newest result on top)
        com.google.firebase.firestore.DocumentReference matchRef = FirebaseHelper.getMatchesFirestoreRef().document(matchId);
        matchRef.get().addOnCompleteListener(task -> {
            boolean hasResultAt = task.isSuccessful() && task.getResult() != null
                    && task.getResult().get("resultAt") != null;
            if (!hasResultAt) updates.put("resultAt", System.currentTimeMillis());
            final com.google.firebase.firestore.DocumentSnapshot matchDocSnap = task.isSuccessful() ? task.getResult() : null;
            matchRef.set(updates, SetOptions.merge())
                    .addOnSuccessListener(v -> {
                        com.jiyam.primetourbd.admin.data.AdminLog.init(this);
                        com.jiyam.primetourbd.admin.data.AdminLog.result(matchId, matchDocSnap, matchTitle, rows);
                    })
                    .addOnFailureListener(e ->
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, "Results publish failed: " + e.getMessage())
                    );
        });
    }


    private static int teamSizeFromType(String type) {
        if (type == null) return 1;
        String t = type.toLowerCase(java.util.Locale.US);
        if (t.contains("squad") || t.contains("4v") || t.contains("4-")) return 4;
        if (t.contains("duo") || t.contains("2v") || t.contains("2-")) return 2;
        return 1;
    }

    private int groupOfSlot(int slot) {
        if (matchTeamSize <= 1) return slot > 0 ? slot : 9999;
        if (slot <= 0) return 9999;
        return ((slot - 1) / matchTeamSize) + 1;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (matchEventListener != null) {
            matchEventListener.remove();
        }
        if (participantsEventListener != null) {
            participantsEventListener.remove();
        }
        if (joinsEventListener != null) {
            joinsEventListener.remove();
        }
    }
}
