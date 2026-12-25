package com.jiyam.primetourbd.admin.ui.matches;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.Match;
import com.jiyam.primetourbd.admin.utils.ImageLoader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MatchListFragment extends Fragment implements MatchAdapter.OnMatchActionListener {

    private static final String ARG_CATEGORY_ID = "arg_cat_id";
    private static final String ARG_CATEGORY_NAME = "arg_cat_name";
    private static final String ARG_GROUP_NAME = "arg_group_name";
    private static final String ARG_CATEGORY_IMG = "arg_cat_img";

    private String categoryId = "";
    private String categoryName = "";
    private String groupName = "";
    private String categoryImg = "";

    private ImageView ivCategoryThumb;
    private TextView tvCategoryTitle;
    private TextView tvCategorySubtitle;
    private MaterialButton btnTabActiveMatches;
    private MaterialButton btnTabFinishedMatches;
    private RecyclerView recyclerViewMatches;
    private ProgressBar progressBarMatches;
    private View layoutEmptyMatches;
    private TextView tvEmptyMatchesTitle;
    private FloatingActionButton fabCreateMatch;

    private MatchAdapter matchAdapter;
    private final List<Match> allCategoryMatches = new ArrayList<>();
    private final List<Match> currentTabMatches = new ArrayList<>();
    private ListenerRegistration matchesListener;

    private boolean isFinishedTab = false; // false = Active, true = Finished

    public static MatchListFragment newInstance(String catId, String catName, String groupName, String imgUrl) {
        MatchListFragment fragment = new MatchListFragment();
        Bundle args = new Bundle();
        args.putString(ARG_CATEGORY_ID, catId);
        args.putString(ARG_CATEGORY_NAME, catName);
        args.putString(ARG_GROUP_NAME, groupName);
        args.putString(ARG_CATEGORY_IMG, imgUrl);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            categoryId = getArguments().getString(ARG_CATEGORY_ID, "");
            categoryName = getArguments().getString(ARG_CATEGORY_NAME, "Category");
            groupName = getArguments().getString(ARG_GROUP_NAME, "");
            categoryImg = getArguments().getString(ARG_CATEGORY_IMG, "");
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_match_list, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        fetchMatches();

        return view;
    }

    private void initViews(View view) {
        ivCategoryThumb = view.findViewById(R.id.ivMatchListCategoryThumb);
        tvCategoryTitle = view.findViewById(R.id.tvMatchListCategoryTitle);
        tvCategorySubtitle = view.findViewById(R.id.tvMatchListCategorySubtitle);
        btnTabActiveMatches = view.findViewById(R.id.btnTabActiveMatches);
        btnTabFinishedMatches = view.findViewById(R.id.btnTabFinishedMatches);
        recyclerViewMatches = view.findViewById(R.id.recyclerViewMatches);
        progressBarMatches = view.findViewById(R.id.progressBarMatches);
        layoutEmptyMatches = view.findViewById(R.id.layoutEmptyMatches);
        tvEmptyMatchesTitle = view.findViewById(R.id.tvEmptyMatchesTitle);
        fabCreateMatch = view.findViewById(R.id.fabCreateMatch);

        tvCategoryTitle.setText(categoryName);
        tvCategorySubtitle.setText("0 Matches (active)");
        ImageLoader.load(categoryImg, ivCategoryThumb, R.drawable.ic_image_placeholder);
    }

    private void setupRecyclerView() {
        matchAdapter = new MatchAdapter(requireContext(), this);
        recyclerViewMatches.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerViewMatches.setAdapter(matchAdapter);
    }

    private void setupListeners(View view) {
        // Back to Categories
        view.findViewById(R.id.btnBackMatchList).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        // Tabs switching — only selected tab is blue
        btnTabActiveMatches.setOnClickListener(v -> {
            if (!isFinishedTab) return;
            isFinishedTab = false;
            updateTabButtonsUI();
            filterMatchesByTab();
        });

        btnTabFinishedMatches.setOnClickListener(v -> {
            if (isFinishedTab) return;
            isFinishedTab = true;
            updateTabButtonsUI();
            filterMatchesByTab();
        });

        // Apply correct tab colors on first load
        updateTabButtonsUI();

        fabCreateMatch.setOnClickListener(v -> showEditMatchDialog(null));
    }

    private void updateTabButtonsUI() {
        // Unselected must NOT use transparent (MaterialButton shows primary blue) —
        // use dark capsule color instead so only the active tab is blue.
        int selectedBg = Color.parseColor("#6366F1");
        int unselectedBg = Color.parseColor("#16172B");
        int selectedText = Color.WHITE;
        int unselectedText = Color.parseColor("#8E92BC");

        if (!isFinishedTab) {
            btnTabActiveMatches.setBackgroundTintList(ColorStateList.valueOf(selectedBg));
            btnTabActiveMatches.setTextColor(selectedText);
            btnTabFinishedMatches.setBackgroundTintList(ColorStateList.valueOf(unselectedBg));
            btnTabFinishedMatches.setTextColor(unselectedText);
        } else {
            btnTabFinishedMatches.setBackgroundTintList(ColorStateList.valueOf(selectedBg));
            btnTabFinishedMatches.setTextColor(selectedText);
            btnTabActiveMatches.setBackgroundTintList(ColorStateList.valueOf(unselectedBg));
            btnTabActiveMatches.setTextColor(unselectedText);
        }
    }

    private void fetchMatches() {
        progressBarMatches.setVisibility(View.VISIBLE);

        matchesListener = FirebaseHelper.getMatchesFirestoreRef()
                .addSnapshotListener((value, error) -> {
                    if (error != null) {
                        if (isAdded()) {
                            progressBarMatches.setVisibility(View.GONE);
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + error.getMessage());
                        }
                        return;
                    }

                    allCategoryMatches.clear();
                    if (value != null) {
                        for (DocumentSnapshot ds : value.getDocuments()) {
                            Match match = ds.toObject(Match.class);
                            if (match == null) match = new Match();
                            match.setId(ds.getId());
                            Long serialNo = ds.getLong("matchNo");
                            match.setMatchNo(serialNo != null ? serialNo : 0L);

                            // Check both category and categoryId
                            String matchCatId = ds.getString("category");
                            if (matchCatId == null || matchCatId.isEmpty()) {
                                matchCatId = ds.getString("categoryId");
                            }
                            if (matchCatId == null || matchCatId.isEmpty()) {
                                matchCatId = ds.getString("category_id");
                            }
                            if (matchCatId == null || matchCatId.isEmpty()) {
                                matchCatId = match.getCategoryId();
                            }
                            if (matchCatId != null) match.setCategoryId(matchCatId);

                            String status = ds.getString("status");
                            if (status != null) match.setStatus(status);

                            // Joined count — user app writes "joined" + "joinedUserIds"
                            // Take MAX across fields so a stale joinedSlots=0 never hides real joins
                            int joined = readMaxIntField(ds,
                                    "joined", "joinedSlots", "joinedCount", "playersJoined", "currentPlayers");
                            int fromIds = readListSize(ds, "joinedUserIds", "joined_user_ids", "participants");
                            int fromSlots = readListSize(ds, "takenSlots", "taken_slots");
                            joined = Math.max(joined, Math.max(fromIds, fromSlots));
                            match.setJoinedSlots(joined);

                            int maxSlots = readMaxIntField(ds, "maxSlots", "totalSlots", "slots", "maxPlayers");
                            if (maxSlots > 0) {
                                match.setMaxSlots(maxSlots);
                            }

                            if (categoryId.isEmpty() || categoryId.equals(matchCatId)) {
                                allCategoryMatches.add(match);
                            }
                        }
                    }

                    if (isAdded()) {
                        progressBarMatches.setVisibility(View.GONE);
                        filterMatchesByTab();
                        // Also count joins collection / participants — never lower the count
                        syncJoinedCounts();
                    }
                });
    }

    /** Max numeric value among keys (missing/null treated as 0) */
    private int readMaxIntField(DocumentSnapshot ds, String... keys) {
        int max = 0;
        for (String key : keys) {
            if (!ds.contains(key)) continue;
            Object raw = ds.get(key);
            int v = 0;
            if (raw instanceof Number) {
                v = ((Number) raw).intValue();
            } else if (raw instanceof String) {
                try {
                    v = Integer.parseInt(((String) raw).trim());
                } catch (NumberFormatException ignored) {}
            }
            if (v > max) max = v;
        }
        return max;
    }

    private int readListSize(DocumentSnapshot ds, String... keys) {
        for (String key : keys) {
            if (!ds.contains(key)) continue;
            Object raw = ds.get(key);
            if (raw instanceof java.util.List) {
                return ((java.util.List<?>) raw).size();
            }
        }
        return 0;
    }

    /** Read first non-null numeric field from document */
    private int readIntField(DocumentSnapshot ds, String... keys) {
        for (String key : keys) {
            if (!ds.contains(key)) continue;
            Object raw = ds.get(key);
            if (raw instanceof Number) {
                return ((Number) raw).intValue();
            }
            if (raw instanceof String) {
                try {
                    return Integer.parseInt(((String) raw).trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    /**
     * Sync join count from:
     * 1) matches/{id}/participants subcollection
     * 2) top-level joins where matchId == id
     * Never decreases an already-higher count from match.joined / joinedUserIds.
     */
    private void syncJoinedCounts() {
        if (!isAdded() || allCategoryMatches.isEmpty()) return;

        for (Match match : allCategoryMatches) {
            if (match.getId() == null || match.getId().isEmpty()) continue;
            final String matchId = match.getId();
            final int existing = match.getJoinedSlots();

            // A) participants subcollection
            FirebaseHelper.getMatchParticipantsFirestoreRef(matchId)
                    .get()
                    .addOnSuccessListener(snapshot -> {
                        if (!isAdded()) return;
                        int partCount = snapshot != null ? snapshot.size() : 0;
                        applyJoinedCount(matchId, Math.max(existing, partCount));
                    });

            // B) top-level joins collection (what user app writes)
            FirebaseHelper.getFirestore().collection("joins")
                    .whereEqualTo("matchId", matchId)
                    .get()
                    .addOnSuccessListener(snapshot -> {
                        if (!isAdded()) return;
                        int joinCount = snapshot != null ? snapshot.size() : 0;
                        applyJoinedCount(matchId, Math.max(existing, joinCount));
                    })
                    .addOnFailureListener(e -> {
                        // ignore query permission errors
                    });
        }
    }

    private void applyJoinedCount(String matchId, int count) {
        if (count <= 0 || matchId == null) return;
        boolean changed = false;
        for (Match m : allCategoryMatches) {
            if (matchId.equals(m.getId())) {
                if (count > m.getJoinedSlots()) {
                    m.setJoinedSlots(count);
                    changed = true;
                    // Keep document fields in sync for next open
                    FirebaseHelper.getMatchesFirestoreRef().document(matchId)
                            .update(
                                    "joined", count,
                                    "joinedSlots", count,
                                    "joinedCount", count
                            );
                }
                break;
            }
        }
        if (changed && isAdded()) {
            filterMatchesByTab();
        }
    }

    /** Parses the admin schedule text ("dd MMM, hh:mm a" or with year) into millis; unknown -> end of list. */
    private long matchTimeMillis(Match m) {
        String t = m.getMatchTime();
        if (t == null) return Long.MAX_VALUE;
        t = t.trim();
        String[] fmts = {"dd MMM yyyy, hh:mm a", "dd MMM, hh:mm a", "d MMM, h:mm a", "dd MMM yyyy hh:mm a", "hh:mm a", "h:mm a"};
        for (String f : fmts) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(f, Locale.US);
                sdf.setLenient(false);
                Date d = sdf.parse(t);
                if (d == null) continue;
                Calendar c = Calendar.getInstance();
                Calendar p = Calendar.getInstance();
                p.setTime(d);
                if (!f.contains("yyyy")) {
                    if (f.startsWith("hh") || f.startsWith("h:")) {
                        c.set(Calendar.HOUR_OF_DAY, p.get(Calendar.HOUR_OF_DAY));
                        c.set(Calendar.MINUTE, p.get(Calendar.MINUTE));
                        c.set(Calendar.SECOND, 0);
                        c.set(Calendar.MILLISECOND, 0);
                        return c.getTimeInMillis();
                    }
                    c.set(Calendar.MONTH, p.get(Calendar.MONTH));
                    c.set(Calendar.DAY_OF_MONTH, p.get(Calendar.DAY_OF_MONTH));
                    c.set(Calendar.HOUR_OF_DAY, p.get(Calendar.HOUR_OF_DAY));
                    c.set(Calendar.MINUTE, p.get(Calendar.MINUTE));
                    c.set(Calendar.SECOND, 0);
                    c.set(Calendar.MILLISECOND, 0);
                    // no year in text: a date far in the past means next year
                    if (c.getTimeInMillis() < System.currentTimeMillis() - 180L * 24 * 3600 * 1000) {
                        c.add(Calendar.YEAR, 1);
                    }
                    return c.getTimeInMillis();
                }
                return d.getTime();
            } catch (Exception ignored) { }
        }
        return Long.MAX_VALUE;
    }

    private void filterMatchesByTab() {
        currentTabMatches.clear();
        int activeCount = 0;

        for (Match m : allCategoryMatches) {
            String status = m.getStatus();
            boolean isFinished = "finished".equalsIgnoreCase(status) || "completed".equalsIgnoreCase(status);

            if (!isFinished) {
                activeCount++;
            }

            if (isFinishedTab && isFinished) {
                currentTabMatches.add(m);
            } else if (!isFinishedTab && !isFinished) {
                currentTabMatches.add(m);
            }
        }

        // Earliest match time first (3:40 -> 3:50 -> 4:20 ...); finished tab shows newest first
        final boolean newestFirst = isFinishedTab;
        java.util.Collections.sort(currentTabMatches, (a, b) -> {
            int c = Long.compare(matchTimeMillis(a), matchTimeMillis(b));
            return newestFirst ? -c : c;
        });

        tvCategorySubtitle.setText(activeCount + " Matches (active)");
        matchAdapter.setMatches(currentTabMatches);

        if (currentTabMatches.isEmpty()) {
            layoutEmptyMatches.setVisibility(View.VISIBLE);
            tvEmptyMatchesTitle.setText(isFinishedTab ? "No finished matches" : "No active matches");
        } else {
            layoutEmptyMatches.setVisibility(View.GONE);
        }
    }

    // ==========================================
    // DIALOG: EDIT / CREATE MATCH
    // ==========================================

    private void showEditMatchDialog(@Nullable Match existingMatch) {
        boolean isEdit = (existingMatch != null);

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_edit_match);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = dialog.findViewById(R.id.tvDialogMatchTitle);
        TextInputEditText etTitle = dialog.findViewById(R.id.etMatchTitle);
        TextInputLayout tilSchedule = dialog.findViewById(R.id.tilMatchSchedule);
        TextInputEditText etSchedule = dialog.findViewById(R.id.etMatchSchedule);
        TextView btnQuickPick = dialog.findViewById(R.id.btnQuickPickDateTime);
        TextView chipPickCalendar = dialog.findViewById(R.id.chipPickCalendar);
        TextView chipToday8pm = dialog.findViewById(R.id.chipToday8pm);
        TextView chipTonight9pm = dialog.findViewById(R.id.chipTonight9pm);
        TextView chipTomorrow8pm = dialog.findViewById(R.id.chipTomorrow8pm);
        TextView chipManualSchedule = dialog.findViewById(R.id.chipManualSchedule);

        Spinner spinnerStatus = dialog.findViewById(R.id.spinnerMatchStatus);
        Spinner spinnerMap = dialog.findViewById(R.id.spinnerMatchMap);
        AutoCompleteTextView etType = dialog.findViewById(R.id.etMatchType);
        TextInputEditText etTotalSlots = dialog.findViewById(R.id.etMatchTotalSlots);
        TextInputEditText etFee = dialog.findViewById(R.id.etMatchEntryFee);
        TextInputEditText etPrize = dialog.findViewById(R.id.etMatchTotalPrize);
        TextInputEditText etPerKill = dialog.findViewById(R.id.etMatchPerKill);
        TextInputEditText etWinnerPrize = dialog.findViewById(R.id.etMatchWinnerPrize);
        TextInputEditText etExtraNote = dialog.findViewById(R.id.etMatchExtraNote);
        TextInputEditText etRoomId = dialog.findViewById(R.id.etMatchRoomId);
        TextInputEditText etRoomPass = dialog.findViewById(R.id.etMatchRoomPassword);
        MaterialButton btnCancel = dialog.findViewById(R.id.btnCancelMatchDialog);
        MaterialButton btnSave = dialog.findViewById(R.id.btnSaveMatchDialog);
        MaterialButton btnSendRoomNotify = dialog.findViewById(R.id.btnSendRoomNotify);
        if (btnSendRoomNotify != null) {
            if (isEdit) {
                btnSendRoomNotify.setVisibility(View.VISIBLE);
                btnSendRoomNotify.setOnClickListener(v -> {
                    String rid = etRoomId.getText() != null ? etRoomId.getText().toString().trim() : "";
                    String rps = etRoomPass.getText() != null ? etRoomPass.getText().toString().trim() : "";
                    if (rid.isEmpty()) {
                        etRoomId.setError("Enter Room ID first");
                        etRoomId.requestFocus();
                        return;
                    }
                    String mTitle = etTitle.getText() != null && !etTitle.getText().toString().trim().isEmpty()
                            ? etTitle.getText().toString().trim() : existingMatch.getTitle();
                    // save the room details on the match, then notify ONLY its joined players
                    Map<String, Object> roomMap = new HashMap<>();
                    roomMap.put("roomId", rid);
                    roomMap.put("room_id", rid);
                    roomMap.put("roomPassword", rps);
                    roomMap.put("roomPass", rps);
                    roomMap.put("room_pass", rps);
                    btnSendRoomNotify.setEnabled(false);
                    FirebaseHelper.getMatchesFirestoreRef().document(existingMatch.getId()).update(roomMap)
                            .addOnCompleteListener(t -> {
                                btnSendRoomNotify.setEnabled(true);
                                if (!isAdded()) return;
                                if (!t.isSuccessful()) {
                                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + (t.getException() != null ? t.getException().getMessage() : ""));
                                    return;
                                }
                                notifyJoinedPlayersAboutRoom(existingMatch.getId(), mTitle, rid, rps);
                            });
                });
            } else {
                btnSendRoomNotify.setVisibility(View.GONE);
            }
        }
        MaterialButton btnDelete = dialog.findViewById(R.id.btnDeleteMatchDialog);

        // Dynamic prize rows (1st / 2nd / 3rd + Add / Delete)
        final LinearLayout layoutPrizeRows = dialog.findViewById(R.id.layoutPrizeRows);
        MaterialButton btnAddPrizeRow = dialog.findViewById(R.id.btnAddPrizeRow);
        final List<View> prizeRowViews = new ArrayList<>();

        if (btnAddPrizeRow != null) {
            btnAddPrizeRow.setOnClickListener(v ->
                    addPrizeMoneyRow(layoutPrizeRows, prizeRowViews, "0"));
        }

        // Date & Time Picker listeners
        View.OnClickListener openCalendarListener = v -> showDateTimePicker(etSchedule);
        etSchedule.setOnClickListener(openCalendarListener);
        if (tilSchedule != null) {
            tilSchedule.setEndIconOnClickListener(openCalendarListener);
        }
        if (btnQuickPick != null) {
            btnQuickPick.setOnClickListener(openCalendarListener);
        }
        if (chipPickCalendar != null) {
            chipPickCalendar.setOnClickListener(openCalendarListener);
        }

        if (chipToday8pm != null) {
            chipToday8pm.setOnClickListener(v -> {
                Calendar c = Calendar.getInstance();
                c.set(Calendar.HOUR_OF_DAY, 20);
                c.set(Calendar.MINUTE, 0);
                SimpleDateFormat sdf = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
                etSchedule.setText(sdf.format(c.getTime()));
                etSchedule.setError(null);
            });
        }

        if (chipTonight9pm != null) {
            chipTonight9pm.setOnClickListener(v -> {
                Calendar c = Calendar.getInstance();
                c.set(Calendar.HOUR_OF_DAY, 21);
                c.set(Calendar.MINUTE, 0);
                SimpleDateFormat sdf = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
                etSchedule.setText(sdf.format(c.getTime()));
                etSchedule.setError(null);
            });
        }

        if (chipTomorrow8pm != null) {
            chipTomorrow8pm.setOnClickListener(v -> {
                Calendar c = Calendar.getInstance();
                c.add(Calendar.DAY_OF_YEAR, 1);
                c.set(Calendar.HOUR_OF_DAY, 20);
                c.set(Calendar.MINUTE, 0);
                SimpleDateFormat sdf = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
                etSchedule.setText(sdf.format(c.getTime()));
                etSchedule.setError(null);
            });
        }

        if (chipManualSchedule != null) {
            chipManualSchedule.setOnClickListener(v -> {
                android.widget.EditText input = new android.widget.EditText(requireContext());
                input.setText(etSchedule.getText());
                input.setHint("e.g. 15 Oct, 08:30 PM or TBA");
                input.setTextColor(Color.WHITE);
                input.setHintTextColor(Color.GRAY);
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Manual Schedule Input")
                        .setMessage("Type exact custom date/time text:")
                        .setView(input)
                        .setPositiveButton("Set", (d, which) -> {
                            String customText = input.getText().toString().trim();
                            if (!customText.isEmpty()) {
                                etSchedule.setText(customText);
                                etSchedule.setError(null);
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }

        // Spinners Setup
        String[] statuses = {"upcoming", "ongoing", "finished"};
        ArrayAdapter<String> statusAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, statuses);
        spinnerStatus.setAdapter(statusAdapter);

        String[] maps = {"Bermuda", "Nextterra", "Kalahari", "Purgatory", "Alpine", "Lone Wolf"};
        ArrayAdapter<String> mapAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, maps);
        spinnerMap.setAdapter(mapAdapter);

        String[] matchTypes = {"Solo", "Duo", "Squad"};
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, matchTypes);
        etType.setAdapter(typeAdapter);
        etType.setOnClickListener(v -> etType.showDropDown());

        if (isEdit) {
            tvTitle.setText("Edit Match");
            btnSave.setText("Update Match");

            if (btnDelete != null) {
                btnDelete.setVisibility(View.VISIBLE);
                btnDelete.setOnClickListener(v -> {
                    dialog.dismiss();
                    showCustomDeleteMatchDialog(existingMatch);
                });
            }

            etTitle.setText(existingMatch.getTitle());
            etSchedule.setText(existingMatch.getMatchTime());
            etType.setText(existingMatch.getType());
            etTotalSlots.setText(String.valueOf(existingMatch.getMaxSlots()));
            etFee.setText(String.format(Locale.US, "%.0f", existingMatch.getEntryFee()));
            etPrize.setText(String.format(Locale.US, "%.0f", existingMatch.getPrizePool()));
            etPerKill.setText(String.format(Locale.US, "%.0f", existingMatch.getPerKill()));
            populatePrizeRowsFromString(layoutPrizeRows, prizeRowViews, existingMatch.getWinnerPrizeMoney());
            etExtraNote.setText(existingMatch.getExtraNote());
            etRoomId.setText(existingMatch.getRoomId());
            etRoomPass.setText(existingMatch.getRoomPassword());

            for (int i = 0; i < statuses.length; i++) {
                if (statuses[i].equalsIgnoreCase(existingMatch.getStatus())
                        || ("finished".equalsIgnoreCase(statuses[i]) && "completed".equalsIgnoreCase(existingMatch.getStatus()))) {
                    spinnerStatus.setSelection(i);
                    break;
                }
            }
            for (int i = 0; i < maps.length; i++) {
                if (maps[i].equalsIgnoreCase(existingMatch.getMap())) {
                    spinnerMap.setSelection(i);
                    break;
                }
            }
        } else {
            tvTitle.setText("Create New Match");
            btnSave.setText("Publish Match");
            etType.setText("Solo");
            etTotalSlots.setText("48");
            etFee.setText("50");
            etPrize.setText("500");
            etPerKill.setText("10");
            // Default 1st / 2nd / 3rd prize rows
            populatePrizeRowsFromString(layoutPrizeRows, prizeRowViews, "1st: 300, 2nd: 150, 3rd: 50");

            Calendar defCal = Calendar.getInstance();
            defCal.add(Calendar.HOUR_OF_DAY, 2);
            defCal.set(Calendar.MINUTE, 0);
            SimpleDateFormat defSdf = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
            etSchedule.setText(defSdf.format(defCal.getTime()));
        }

        // ===== EDIT permissions: Add = no permission needed, Edit = only the allowed fields =====
        final android.content.Context permCtx = requireContext();
        final boolean pTitle = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_TITLE);
        final boolean pDate = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_DATETIME);
        final boolean pStatus = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_STATUS);
        final boolean pMap = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_MAP);
        final boolean pType = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_TYPE);
        final boolean pSlots = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_SLOTS);
        final boolean pFee = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_FEE);
        final boolean pTotalWin = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_TOTALWIN);
        final boolean pPerKill = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_PERKILL);
        final boolean pWinners = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_WINNERS);
        final boolean pRoom = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_ROOM);
        final boolean pNote = !isEdit || AdminSession.canEditMatchField(permCtx, AdminSession.PERM_MATCH_EDIT_NOTE);

        if (isEdit) {
            if (!pTitle) lockView(etTitle);
            if (!pDate) lockView(etSchedule, tilSchedule, btnQuickPick, chipPickCalendar, chipToday8pm,
                    chipTonight9pm, chipTomorrow8pm, chipManualSchedule);
            if (!pStatus) lockView(spinnerStatus);
            if (!pMap) lockView(spinnerMap);
            if (!pType) lockView(etType);
            if (!pSlots) lockView(etTotalSlots);
            if (!pFee) lockView(etFee);
            if (!pTotalWin) lockView(etPrize);
            if (!pPerKill) lockView(etPerKill);
            if (!pWinners) { lockView(layoutPrizeRows, btnAddPrizeRow); setTreeEnabled(layoutPrizeRows, false); }
            if (!pRoom) {
                lockView(etRoomId, etRoomPass);
                if (btnSendRoomNotify != null) btnSendRoomNotify.setVisibility(View.GONE);
            }
            if (!pNote) lockView(etExtraNote);

            boolean anyEdit = pTitle || pDate || pStatus || pMap || pType || pSlots || pFee
                    || pTotalWin || pPerKill || pWinners || pRoom || pNote;
            if (!anyEdit) {
                btnSave.setEnabled(false);
                btnSave.setAlpha(0.45f);
                btnSave.setText("No edit permission");
                com.jiyam.primetourbd.admin.ui.PtbToast.show(permCtx,
                        "আপনার এই ম্যাচ Edit করার Permission নেই — শুধু দেখতে পারবেন");
            }
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String title = etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
            String schedule = etSchedule.getText() != null ? etSchedule.getText().toString().trim() : "TBA";
            String rawStatus = spinnerStatus.getSelectedItem().toString();
            String status = "finished".equalsIgnoreCase(rawStatus) ? "completed" : rawStatus;

            String map = spinnerMap.getSelectedItem().toString();
            String type = etType.getText() != null ? etType.getText().toString().trim() : "Solo";
            String slotsStr = etTotalSlots.getText() != null ? etTotalSlots.getText().toString().trim() : "48";
            String feeStr = etFee.getText() != null ? etFee.getText().toString().trim() : "0";
            String prizeStr = etPrize.getText() != null ? etPrize.getText().toString().trim() : "0";
            String perKillStr = etPerKill.getText() != null ? etPerKill.getText().toString().trim() : "0";
            // Build winner prize string from dynamic rows (1st: x, 2nd: y, ...)
            String winnerPrize = buildWinnerPrizeString(prizeRowViews);
            if (etWinnerPrize != null) etWinnerPrize.setText(winnerPrize);
            String extraNote = etExtraNote.getText() != null ? etExtraNote.getText().toString().trim() : "";
            String roomId = etRoomId.getText() != null ? etRoomId.getText().toString().trim() : "";
            String roomPass = etRoomPass.getText() != null ? etRoomPass.getText().toString().trim() : "";

            if (title.isEmpty()) {
                etTitle.setError("Title is required");
                etTitle.requestFocus();
                return;
            }

            int slots = 48;
            double fee = 0, prize = 0, perKill = 0;
            try { slots = Integer.parseInt(slotsStr); } catch (Exception ignored) {}
            try { fee = Double.parseDouble(feeStr); } catch (Exception ignored) {}
            try { prize = Double.parseDouble(prizeStr); } catch (Exception ignored) {}
            try { perKill = Double.parseDouble(perKillStr); } catch (Exception ignored) {}

            long now = System.currentTimeMillis();

            Map<String, Object> mapUpdates = new HashMap<>();
            mapUpdates.put("title", title);
            mapUpdates.put("category", categoryId);
            mapUpdates.put("categoryId", categoryId);
            mapUpdates.put("categoryName", categoryName);
            mapUpdates.put("section", groupName);
            mapUpdates.put("status", status);
            mapUpdates.put("fee", fee);
            mapUpdates.put("entryFee", fee);
            mapUpdates.put("entry", fee);
            mapUpdates.put("prize", prize);
            mapUpdates.put("prizePool", prize);
            mapUpdates.put("total_prize", prize);
            mapUpdates.put("totalPrize", prize);
            mapUpdates.put("perKill", perKill);
            mapUpdates.put("totalSlots", slots);
            mapUpdates.put("maxSlots", slots);
            mapUpdates.put("slots", slots);
            mapUpdates.put("map", map);
            mapUpdates.put("type", type);
            mapUpdates.put("matchTime", schedule);
            mapUpdates.put("scheduleTime", schedule);
            mapUpdates.put("time", schedule);
            mapUpdates.put("winnerPrizeMoney", winnerPrize);
            mapUpdates.put("prizeBreakdown", buildPrizeBreakdownList(prizeRowViews));
            mapUpdates.put("extraNote", extraNote);
            mapUpdates.put("roomId", roomId);
            mapUpdates.put("room_id", roomId);
            mapUpdates.put("roomPassword", roomPass);
            mapUpdates.put("roomPass", roomPass);
            mapUpdates.put("room_pass", roomPass);
            mapUpdates.put("order", now);

            if (isEdit) {
                // Only the fields this admin is allowed to edit are written; everything else stays as created
                Map<String, Object> allowed = new HashMap<>();
                if (pTitle) copyKeys(mapUpdates, allowed, "title");
                if (pDate) copyKeys(mapUpdates, allowed, "matchTime", "scheduleTime", "time");
                if (pStatus) copyKeys(mapUpdates, allowed, "status");
                if (pMap) copyKeys(mapUpdates, allowed, "map");
                if (pType) copyKeys(mapUpdates, allowed, "type");
                if (pSlots) copyKeys(mapUpdates, allowed, "totalSlots", "maxSlots", "slots");
                if (pFee) copyKeys(mapUpdates, allowed, "fee", "entryFee", "entry");
                if (pTotalWin) copyKeys(mapUpdates, allowed, "prize", "prizePool", "total_prize", "totalPrize");
                if (pPerKill) copyKeys(mapUpdates, allowed, "perKill");
                if (pWinners) copyKeys(mapUpdates, allowed, "winnerPrizeMoney", "prizeBreakdown");
                if (pRoom) copyKeys(mapUpdates, allowed, "roomId", "room_id", "roomPassword", "roomPass", "room_pass");
                if (pNote) copyKeys(mapUpdates, allowed, "extraNote");
                if (allowed.isEmpty()) {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No edit permission");
                    return;
                }
                final String oldRoomId = existingMatch.getRoomId() != null ? existingMatch.getRoomId() : "";
                final String oldRoomPass = existingMatch.getRoomPassword() != null ? existingMatch.getRoomPassword() : "";
                final boolean roomChanged = !roomId.isEmpty()
                        && (!roomId.equals(oldRoomId) || !roomPass.equals(oldRoomPass));
                final String matchIdFinal = existingMatch.getId();
                final String matchTitleFinal = title;
                final String roomIdFinal = roomId;
                final String roomPassFinal = roomPass;
                FirebaseHelper.getMatchesFirestoreRef().document(existingMatch.getId()).update(allowed)
                        .addOnSuccessListener(aVoid -> {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Match updated!");
                            dialog.dismiss();
                        })
                        .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + e.getMessage()));
            } else {
                DocumentReference newRef = FirebaseHelper.getMatchesFirestoreRef().document();
                mapUpdates.put("id", newRef.getId());
                mapUpdates.put("joined", 0);
                mapUpdates.put("joinedSlots", 0);
                mapUpdates.put("joinedCount", 0);
                mapUpdates.put("createdAt", now);

                com.jiyam.primetourbd.admin.data.MatchNumbering.createWithNumber(newRef, mapUpdates, (ok, msg) -> {
                    if (!isAdded()) return;
                    if (ok) {
                        com.jiyam.primetourbd.admin.data.AdminLog.init(requireContext());
                        {
                            long mn = 0L;
                            try { mn = Long.parseLong(String.valueOf(msg).replaceAll("[^0-9]", "")); } catch (Exception ignored) { }
                            if (mn > 0) mapUpdates.put("matchNo", mn);
                            com.jiyam.primetourbd.admin.data.AdminLog.matchAdded(newRef.getId(), title, categoryId, categoryName,
                                    mn, mapUpdates);
                        }
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), (msg == null || msg.isEmpty() ? "Match" : "Match " + msg) + " created successfully!");
                        dialog.dismiss();
                    } else {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + msg);
                    }
                });
            }
        });

        dialog.show();
    }

    private static void copyKeys(Map<String, Object> src, Map<String, Object> dst, String... keys) {
        for (String k : keys) if (src.containsKey(k)) dst.put(k, src.get(k));
    }

    /** Greys out and disables fields the admin is not allowed to edit. */
    private static void lockView(View... views) {
        for (View v : views) {
            if (v == null) continue;
            v.setEnabled(false);
            v.setAlpha(0.45f);
        }
    }

    private static void setTreeEnabled(View v, boolean enabled) {
        if (v == null) return;
        v.setEnabled(enabled);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) setTreeEnabled(g.getChildAt(i), enabled);
        }
    }

    /** Push (once per device) ONLY to players who joined this match when Room ID / Password is set or changed. */
    private void notifyJoinedPlayersAboutRoom(String matchId, String matchTitle, String roomId, String roomPass) {
        final java.util.Set<String> uids = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());
        final java.util.concurrent.atomic.AtomicInteger pending = new java.util.concurrent.atomic.AtomicInteger(3);
        final Runnable finish = () -> {
            if (pending.decrementAndGet() != 0) return;
            String body = matchTitle + "\nRoom ID: " + roomId + (roomPass.isEmpty() ? "" : "  |  Password: " + roomPass);
            com.jiyam.primetourbd.admin.data.FcmPushHelper.sendToUsers(
                    "Room ID & Password Ready", body, uids, matchId, (ok, msg) -> {
                        if (!isAdded()) return;
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(),
                                ok ? "Room notification sent to joined players" : "Room push: " + msg);
                    });
        };
        final String[] idKeys = {"userId", "uid", "user_id", "joinedBy", "playerId"};

        // 1) joins collection
        FirebaseHelper.getFirestore().collection("joins").whereEqualTo("matchId", matchId).get()
                .addOnCompleteListener(t -> {
                    if (t.isSuccessful() && t.getResult() != null) {
                        for (com.google.firebase.firestore.DocumentSnapshot d : t.getResult().getDocuments()) {
                            for (String k : idKeys) {
                                String v = d.getString(k);
                                if (v != null && !v.isEmpty()) { uids.add(v); break; }
                            }
                        }
                    }
                    finish.run();
                });
        // 2) participants subcollection
        FirebaseHelper.getMatchParticipantsFirestoreRef(matchId).get().addOnCompleteListener(t -> {
            if (t.isSuccessful() && t.getResult() != null) {
                for (com.google.firebase.firestore.DocumentSnapshot d : t.getResult().getDocuments()) {
                    for (String k : idKeys) {
                        String v = d.getString(k);
                        if (v != null && !v.isEmpty()) { uids.add(v); break; }
                    }
                }
            }
            finish.run();
        });
        // 3) joinedUserIds on the match itself
        FirebaseHelper.getMatchesFirestoreRef().document(matchId).get().addOnCompleteListener(t -> {
            if (t.isSuccessful() && t.getResult() != null) {
                Object raw = t.getResult().get("joinedUserIds");
                if (raw instanceof java.util.List) {
                    for (Object o : (java.util.List<?>) raw) {
                        if (o != null && !String.valueOf(o).isEmpty()) uids.add(String.valueOf(o));
                    }
                }
            }
            finish.run();
        });
    }

    // ==========================================
    // DYNAMIC PRIZE ROWS (1st / 2nd / 3rd + Add)
    // ==========================================

    private void addPrizeMoneyRow(LinearLayout container, List<View> rowViews, String amount) {
        if (container == null || !isAdded()) return;
        View row = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_prize_row, container, false);
        TextInputEditText etAmount = row.findViewById(R.id.etPrizeAmount);
        View btnDel = row.findViewById(R.id.btnDeletePrizeRow);
        if (etAmount != null && amount != null) {
            etAmount.setText(amount);
        }
        if (btnDel != null) {
            btnDel.setOnClickListener(v -> {
                if (rowViews.size() <= 1) {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "At least one prize row required");
                    return;
                }
                container.removeView(row);
                rowViews.remove(row);
                refreshPrizePositionLabels(rowViews);
            });
        }
        container.addView(row);
        rowViews.add(row);
        refreshPrizePositionLabels(rowViews);
    }

    private void refreshPrizePositionLabels(List<View> rowViews) {
        String[] labels = {"1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th"};
        for (int i = 0; i < rowViews.size(); i++) {
            TextView tv = rowViews.get(i).findViewById(R.id.tvPrizePosition);
            if (tv != null) {
                tv.setText(i < labels.length ? labels[i] : ((i + 1) + "th"));
            }
        }
    }

    /** Parse "1st: 300, 2nd: 150, 3rd: 50" into rows; if empty → 3 default rows */
    private void populatePrizeRowsFromString(LinearLayout container, List<View> rowViews, String raw) {
        if (container == null) return;
        container.removeAllViews();
        rowViews.clear();

        List<String> amounts = new ArrayList<>();
        if (raw != null && !raw.trim().isEmpty()) {
            // Split by comma; each part like "1st: 300" or just "300"
            String[] parts = raw.split("[,;|]");
            for (String part : parts) {
                String p = part.trim();
                if (p.isEmpty()) continue;
                int colon = p.indexOf(':');
                String num = colon >= 0 ? p.substring(colon + 1).trim() : p;
                num = num.replaceAll("[^0-9.]", "");
                if (!num.isEmpty()) amounts.add(num);
            }
        }
        if (amounts.isEmpty()) {
            amounts.add("0");
            amounts.add("0");
            amounts.add("0");
        }
        for (String a : amounts) {
            addPrizeMoneyRow(container, rowViews, a);
        }
    }

    private String buildWinnerPrizeString(List<View> rowViews) {
        String[] labels = {"1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rowViews.size(); i++) {
            TextInputEditText et = rowViews.get(i).findViewById(R.id.etPrizeAmount);
            String amt = "0";
            if (et != null && et.getText() != null) {
                String t = et.getText().toString().trim();
                if (!t.isEmpty()) amt = t;
            }
            String label = i < labels.length ? labels[i] : ((i + 1) + "th");
            if (sb.length() > 0) sb.append(", ");
            sb.append(label).append(": ").append(amt);
        }
        return sb.toString();
    }

    private List<Map<String, Object>> buildPrizeBreakdownList(List<View> rowViews) {
        String[] labels = {"1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th"};
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < rowViews.size(); i++) {
            TextInputEditText et = rowViews.get(i).findViewById(R.id.etPrizeAmount);
            double amt = 0;
            if (et != null && et.getText() != null) {
                try {
                    amt = Double.parseDouble(et.getText().toString().trim());
                } catch (Exception ignored) {}
            }
            Map<String, Object> item = new HashMap<>();
            item.put("position", i < labels.length ? labels[i] : ((i + 1) + "th"));
            item.put("amount", amt);
            item.put("rank", i + 1);
            list.add(item);
        }
        return list;
    }

    // ==========================================
    // CUSTOM DELETE MATCH DIALOG (Screenshot 2)
    // ==========================================

    private void showCustomDeleteMatchDialog(Match match) {
        if (match == null || match.getId() == null) return;

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_delete_match);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvSubtitle = dialog.findViewById(R.id.tvDeleteMatchSubtitle);
        MaterialButton btnRefundAndDelete = dialog.findViewById(R.id.btnRefundAndDelete);
        MaterialButton btnDeleteDirectly = dialog.findViewById(R.id.btnDeleteDirectly);
        View btnCancel = dialog.findViewById(R.id.btnCancelDelete);

        MaterialButton btnPartial = dialog.findViewById(R.id.btnPartialRefundAndDelete);
        if (btnPartial != null) btnPartial.setVisibility(View.VISIBLE);

        final double fallbackFee = match.getEntryFee();
        final String matchId = match.getId();
        // full match data is read now, so Admin History can still show it after the match is deleted
        final com.google.firebase.firestore.DocumentSnapshot[] matchSnap = new com.google.firebase.firestore.DocumentSnapshot[1];
        FirebaseHelper.getMatchesFirestoreRef().document(matchId).get()
                .addOnSuccessListener(ds -> matchSnap[0] = ds);
        final String matchTitle = match.getTitle();
        final double[] fullTotal = {-1};
        final Map<String, Double>[] paidHolder = new Map[1];

        // Real amount paid by the players (so the number shown here = the number refunded)
        MatchRefundHelper.collectPaid(matchId, fallbackFee, null, (paid, err) -> {
            if (!isAdded()) return;
            if (paid != null) {
                paidHolder[0] = paid;
                fullTotal[0] = MatchRefundHelper.sum(paid);
                tvSubtitle.setText("Would you like to refund entry fees (৳" + MatchRefundHelper.money(fullTotal[0])
                        + ") to all participants before deleting, or delete directly?");
            }
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        Runnable lock = () -> {
            btnDeleteDirectly.setEnabled(false);
            btnRefundAndDelete.setEnabled(false);
            if (btnPartial != null) btnPartial.setEnabled(false);
        };
        Runnable unlock = () -> {
            btnDeleteDirectly.setEnabled(true);
            btnRefundAndDelete.setEnabled(true);
            if (btnPartial != null) btnPartial.setEnabled(true);
        };

        // Delete directly without refund
        btnDeleteDirectly.setOnClickListener(v -> {
            lock.run();
            FirebaseHelper.getMatchesFirestoreRef().document(matchId).delete()
                    .addOnSuccessListener(aVoid -> {
                        com.jiyam.primetourbd.admin.data.AdminLog.matchDeleted(match, categoryId, categoryName, false, 0, matchSnap[0]);
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Match deleted directly");
                        dialog.dismiss();
                    })
                    .addOnFailureListener(e -> {
                        unlock.run();
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error deleting match: " + e.getMessage());
                    });
        });

        // Refund (percent) to everybody, then delete the match
        java.util.function.IntConsumer refundAndDelete = percent -> {
            lock.run();
            MatchRefundHelper.collectPaid(matchId, fallbackFee, null, (paid, err) -> {
                if (!isAdded()) return;
                if (paid == null) {
                    unlock.run();
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error checking participants: " + err);
                    return;
                }
                MatchRefundHelper.issueRefunds(matchId, matchTitle, paid, percent, (users, total, rErr) -> {
                    if (!isAdded()) return;
                    if (rErr != null) {
                        // Nothing is deleted if the refund failed, so no money is lost
                        unlock.run();
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Refund FAILED: " + rErr);
                        return;
                    }
                    MatchRefundHelper.deleteMatchData(matchId, dErr ->
                            FirebaseHelper.getMatchesFirestoreRef().document(matchId).delete()
                                    .addOnSuccessListener(aVoid -> {
                                        com.jiyam.primetourbd.admin.data.AdminLog.matchDeleted(match, categoryId, categoryName, true, percent, matchSnap[0]);
                                        if (isAdded()) {
                                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(),
                                                    "Refunded ৳" + MatchRefundHelper.money(total) + " (" + percent + "%) to "
                                                            + users + " player(s) & match deleted");
                                        }
                                        dialog.dismiss();
                                    })
                                    .addOnFailureListener(e -> {
                                        unlock.run();
                                        if (isAdded()) com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(),
                                                "Refund done, but delete failed: " + e.getMessage());
                                    }));
                });
            });
        };

        btnRefundAndDelete.setOnClickListener(v -> refundAndDelete.accept(100));

        if (btnPartial != null) {
            btnPartial.setOnClickListener(v -> MatchRefundHelper.loadPercents(percents -> {
                if (!isAdded()) return;
                double base = fullTotal[0] >= 0 ? fullTotal[0] : 0;
                String[] items = new String[percents.length];
                for (int i = 0; i < percents.length; i++) {
                    items[i] = percents[i] + "%   →   ৳" + MatchRefundHelper.money(MatchRefundHelper.portion(base, percents[i]));
                }
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Refund how much to all players?")
                        .setItems(items, (d, which) -> refundAndDelete.accept(percents[which]))
                        .setNegativeButton("Cancel", null)
                        .show();
            }));
        }

        dialog.show();
    }

    // ==========================================
    // CALENDAR & TIME PICKER
    // ==========================================

    private void showDateTimePicker(TextInputEditText targetField) {
        if (!isAdded() || getContext() == null) return;

        Calendar calendar = Calendar.getInstance();
        String currentText = targetField.getText() != null ? targetField.getText().toString().trim() : "";
        if (!currentText.isEmpty()) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
                Date d = parser.parse(currentText);
                if (d != null) {
                    Calendar parsedCal = Calendar.getInstance();
                    parsedCal.setTime(d);
                    calendar.set(Calendar.MONTH, parsedCal.get(Calendar.MONTH));
                    calendar.set(Calendar.DAY_OF_MONTH, parsedCal.get(Calendar.DAY_OF_MONTH));
                    calendar.set(Calendar.HOUR_OF_DAY, parsedCal.get(Calendar.HOUR_OF_DAY));
                    calendar.set(Calendar.MINUTE, parsedCal.get(Calendar.MINUTE));
                }
            } catch (Exception ignored) {
                try {
                    SimpleDateFormat parserFull = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US);
                    Date d = parserFull.parse(currentText);
                    if (d != null) calendar.setTime(d);
                } catch (Exception ignored2) {}
            }
        }

        DatePickerDialog datePickerDialog = new DatePickerDialog(
                requireContext(),
                (view, year, month, dayOfMonth) -> {
                    calendar.set(Calendar.YEAR, year);
                    calendar.set(Calendar.MONTH, month);
                    calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);

                    TimePickerDialog timePickerDialog = new TimePickerDialog(
                            requireContext(),
                            (timeView, hourOfDay, minute) -> {
                                calendar.set(Calendar.HOUR_OF_DAY, hourOfDay);
                                calendar.set(Calendar.MINUTE, minute);

                                SimpleDateFormat formatter = new SimpleDateFormat("dd MMM, hh:mm a", Locale.US);
                                String formattedDate = formatter.format(calendar.getTime());
                                targetField.setText(formattedDate);
                                targetField.setError(null);
                            },
                            calendar.get(Calendar.HOUR_OF_DAY),
                            calendar.get(Calendar.MINUTE),
                            false
                    );
                    timePickerDialog.setTitle("Match Time (সময়)");
                    timePickerDialog.show();
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        );

        datePickerDialog.setTitle("Match Date (তারিখ)");
        datePickerDialog.getDatePicker().setMinDate(System.currentTimeMillis() - 1000);
        datePickerDialog.show();
    }

    // ==========================================
    // ACTION LISTENERS IMPLEMENTATION
    // ==========================================

    @Override
    public void onManageMatch(Match match) {
        showEditMatchDialog(match);
    }

    @Override
    public void onPayouts(Match match) {
        if (match.getId() == null) return;
        android.content.Intent intent = new android.content.Intent(requireContext(), PayoutActivity.class);
        intent.putExtra(PayoutActivity.EXTRA_MATCH_ID, match.getId());
        intent.putExtra(PayoutActivity.EXTRA_MATCH_TITLE, match.getTitle());
        startActivity(intent);
    }

    @Override
    public void onDeleteMatch(Match match) {
        showCustomDeleteMatchDialog(match);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (matchesListener != null) {
            matchesListener.remove();
        }
    }
}
