package com.jiyam.primetourbd.admin.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import java.util.HashMap;
import java.util.Map;

public class SupportFragment extends Fragment {

    private TextInputEditText etSupportLink;
    private TextInputEditText etShopLink;
    private TextInputEditText etBanSupportLink;
    private TextInputEditText etVideoAddMoney;
    private TextInputEditText etVideoWithdraw;
    private TextInputEditText etVideoJoinMatch;
    private TextInputEditText etVideoJoinRoom;

    private ListenerRegistration supportListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_support, container, false);

        initViews(view);
        setupListeners(view);
        fetchSupportLinks();

        return view;
    }

    private void initViews(View view) {
        etSupportLink = view.findViewById(R.id.etSupportLink);
        etShopLink = view.findViewById(R.id.etShopLink);
        etBanSupportLink = view.findViewById(R.id.etBanSupportLink);
        etVideoAddMoney = view.findViewById(R.id.etVideoAddMoney);
        etVideoWithdraw = view.findViewById(R.id.etVideoWithdraw);
        etVideoJoinMatch = view.findViewById(R.id.etVideoJoinMatch);
        etVideoJoinRoom = view.findViewById(R.id.etVideoJoinRoom);
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnBackSupport).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        view.findViewById(R.id.btnSaveSupportSettings).setOnClickListener(v -> saveSupportLinks());
    }

    private void fetchSupportLinks() {
        supportListener = FirebaseHelper.getAppSettingsDocumentRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded() || snapshot == null || !snapshot.exists()) return;

            String support = snapshot.getString("support_link");
            if (support != null) etSupportLink.setText(support);

            String banLink = snapshot.getString("ban_support_link");
            if (banLink != null) etBanSupportLink.setText(banLink);

            String shop = snapshot.getString("shop_link");
            if (shop != null) etShopLink.setText(shop);

            String vAdd = snapshot.getString("how_to_add_money_url");
            if (vAdd != null) etVideoAddMoney.setText(vAdd);

            String vWithdraw = snapshot.getString("how_to_withdraw_url");
            if (vWithdraw != null) etVideoWithdraw.setText(vWithdraw);

            String vJoinMatch = snapshot.getString("how_to_join_match_url");
            if (vJoinMatch != null) etVideoJoinMatch.setText(vJoinMatch);

            String vJoinRoom = snapshot.getString("how_to_join_room_url");
            if (vJoinRoom != null) etVideoJoinRoom.setText(vJoinRoom);
        });
    }

    private void saveSupportLinks() {
        String support = etSupportLink.getText() != null ? etSupportLink.getText().toString().trim() : "";
        String shop = etShopLink.getText() != null ? etShopLink.getText().toString().trim() : "";
        String vAdd = etVideoAddMoney.getText() != null ? etVideoAddMoney.getText().toString().trim() : "";
        String vWithdraw = etVideoWithdraw.getText() != null ? etVideoWithdraw.getText().toString().trim() : "";
        String vJoinMatch = etVideoJoinMatch.getText() != null ? etVideoJoinMatch.getText().toString().trim() : "";
        String vJoinRoom = etVideoJoinRoom.getText() != null ? etVideoJoinRoom.getText().toString().trim() : "";

        String banLink = etBanSupportLink.getText() != null ? etBanSupportLink.getText().toString().trim() : "";
        Map<String, Object> map = new HashMap<>();
        map.put("ban_support_link", banLink);
        map.put("support_link", support);
        map.put("shop_link", shop);
        map.put("how_to_add_money_url", vAdd);
        map.put("how_to_withdraw_url", vWithdraw);
        map.put("how_to_join_match_url", vJoinMatch);
        map.put("how_to_join_room_url", vJoinRoom);
        map.put("support_updated_at", System.currentTimeMillis());

        FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Support & links saved successfully!"))
                .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (supportListener != null) {
            supportListener.remove();
        }
    }
}
