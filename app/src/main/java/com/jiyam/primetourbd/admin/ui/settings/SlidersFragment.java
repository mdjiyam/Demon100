package com.jiyam.primetourbd.admin.ui.settings;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.utils.ImageLoader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SlidersFragment extends Fragment {

    private TextInputEditText etBannerImageUrl;
    private TextInputEditText etBannerLink;
    private TextInputEditText etBannerOrder;
    private MaterialButton btnAddBanner;
    private RecyclerView rvBanners;
    private TextView tvEmptyBanners;

    private BannerAdapter adapter;
    private final List<BannerItem> bannerList = new ArrayList<>();
    private ListenerRegistration bannersListener;

    public static class BannerItem {
        public String id;
        public String imageUrl;
        public String link;
        public String linkUrl;
        public long order;

        public BannerItem() {}

        public BannerItem(String id, String imageUrl, String link, String linkUrl, long order) {
            this.id = id;
            this.imageUrl = imageUrl;
            this.link = link;
            this.linkUrl = linkUrl;
            this.order = order;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_sliders, container, false);
        initViews(view);
        setupRecyclerView();
        listenToBanners();
        return view;
    }

    private void initViews(View view) {
        etBannerImageUrl = view.findViewById(R.id.etBannerImageUrl);
        etBannerLink = view.findViewById(R.id.etBannerLink);
        etBannerOrder = view.findViewById(R.id.etBannerOrder);
        btnAddBanner = view.findViewById(R.id.btnAddBanner);
        rvBanners = view.findViewById(R.id.rvBanners);
        tvEmptyBanners = view.findViewById(R.id.tvEmptyBanners);

        view.findViewById(R.id.btnBackSliders).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        btnAddBanner.setOnClickListener(v -> addBanner());
    }

    private void setupRecyclerView() {
        adapter = new BannerAdapter(bannerList, this::confirmDeleteBanner, this::showEditBanner);
        rvBanners.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvBanners.setAdapter(adapter);
    }

    private void listenToBanners() {
        bannersListener = FirebaseHelper.getBannersFirestoreRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded()) return;
            if (error != null) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Banners load failed: " + error.getMessage());
                return;
            }
            if (snapshot == null) return;
            bannerList.clear();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                try {
                    String id = doc.getId();
                    String imgUrl = firstStr(doc, "imageUrl", "image", "imageURL", "image_url", "url", "banner", "photo");
                    String linkUrl = firstStr(doc, "linkUrl", "link", "link_url", "action");
                    String link = linkUrl;
                    long order = 1L;
                    Object o = doc.get("order");
                    if (o instanceof Number) order = ((Number) o).longValue();
                    else if (o != null) {
                        try { order = Long.parseLong(o.toString().trim()); } catch (Exception ignored) {}
                    }
                    bannerList.add(new BannerItem(id, imgUrl == null ? "" : imgUrl, link, linkUrl, order));
                } catch (Exception ignored) {}
            }

            bannerList.sort((b1, b2) -> Long.compare(b1.order, b2.order));

            adapter.notifyDataSetChanged();
            tvEmptyBanners.setVisibility(bannerList.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private static String firstStr(DocumentSnapshot doc, String... keys) {
        for (String k : keys) {
            Object v = doc.get(k);
            if (v != null && !v.toString().trim().isEmpty()) return v.toString().trim();
        }
        return null;
    }

    private void addBanner() {
        String url = etBannerImageUrl.getText() != null ? etBannerImageUrl.getText().toString().trim() : "";
        String link = etBannerLink.getText() != null ? etBannerLink.getText().toString().trim() : "";
        String orderStr = etBannerOrder != null && etBannerOrder.getText() != null ? etBannerOrder.getText().toString().trim() : "1";

        if (TextUtils.isEmpty(url)) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Please provide image URL");
            return;
        }

        long order = 1L;
        try {
            order = Long.parseLong(orderStr);
        } catch (Exception ignored) {}

        DocumentReference ref = FirebaseHelper.getBannersFirestoreRef().document();
        String id = ref.getId();
        long now = System.currentTimeMillis();

        Map<String, Object> map = new HashMap<>();
        map.put("id", id);
        // EXACT FIELDS USER APP EXPECTS:
        map.put("imageUrl", url);
        map.put("image", url);                // backup
        map.put("linkUrl", link);             // EXACT: linkUrl for User app
        map.put("link", link);                // backup
        map.put("order", order);              // EXACT: order for User app
        map.put("title", "");
        map.put("subtitle", "");
        map.put("createdAt", now);
        map.put("created_at", now);

        btnAddBanner.setEnabled(false);
        ref.set(map).addOnCompleteListener(task -> {
            if (isAdded()) {
                btnAddBanner.setEnabled(true);
                if (task.isSuccessful()) {
                    etBannerImageUrl.setText("");
                    etBannerLink.setText("");
                    if (etBannerOrder != null) etBannerOrder.setText(String.valueOf(bannerList.size() + 2));
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Banner added successfully!");
                } else {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + task.getException());
                }
            }
        });
    }

    private void showEditBanner(BannerItem item) {
        android.content.Context ctx = requireContext();
        android.widget.LinearLayout box = new android.widget.LinearLayout(ctx);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (20 * ctx.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);

        final android.widget.EditText etImg = new android.widget.EditText(ctx);
        etImg.setHint("Image URL");
        etImg.setText(item.imageUrl);
        final android.widget.EditText etLink = new android.widget.EditText(ctx);
        etLink.setHint("Click Action Link (Optional)");
        String curLink = !TextUtils.isEmpty(item.linkUrl) ? item.linkUrl : item.link;
        etLink.setText(curLink == null ? "" : curLink);
        final android.widget.EditText etOrd = new android.widget.EditText(ctx);
        etOrd.setHint("Display Order");
        etOrd.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        etOrd.setText(String.valueOf(item.order));
        for (android.widget.EditText e : new android.widget.EditText[]{etImg, etLink, etOrd}) {
            e.setTextColor(0xFFFFFFFF);
            e.setHintTextColor(0xFF8A8A94);
            box.addView(e);
        }

        new MaterialAlertDialogBuilder(ctx, com.google.android.material.R.style.ThemeOverlay_Material3_MaterialAlertDialog)
                .setTitle("Edit Banner")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String url = etImg.getText().toString().trim();
                    String link = etLink.getText().toString().trim();
                    if (TextUtils.isEmpty(url)) {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(ctx, "Please provide image URL");
                        return;
                    }
                    long ord = item.order;
                    try { ord = Long.parseLong(etOrd.getText().toString().trim()); } catch (Exception ignored) {}
                    Map<String, Object> upd = new HashMap<>();
                    upd.put("imageUrl", url);
                    upd.put("image", url);
                    upd.put("linkUrl", link);
                    upd.put("link", link);
                    upd.put("order", ord);
                    upd.put("updatedAt", System.currentTimeMillis());
                    FirebaseHelper.getBannersFirestoreRef().document(item.id).update(upd)
                            .addOnSuccessListener(x -> {
                                if (isAdded()) com.jiyam.primetourbd.admin.ui.PtbToast.show(ctx, "Banner updated");
                            })
                            .addOnFailureListener(e -> {
                                if (isAdded()) com.jiyam.primetourbd.admin.ui.PtbToast.show(ctx, "Failed: " + e.getMessage());
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteBanner(BannerItem item) {
        new MaterialAlertDialogBuilder(requireContext(), com.google.android.material.R.style.ThemeOverlay_Material3_MaterialAlertDialog)
                .setTitle("Delete Banner")
                .setMessage("Are you sure you want to remove this banner?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    FirebaseHelper.getBannersFirestoreRef().document(item.id).delete();
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Banner deleted");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (bannersListener != null) {
            bannersListener.remove();
        }
    }

    // Inner Adapter
    private static class BannerAdapter extends RecyclerView.Adapter<BannerAdapter.BannerViewHolder> {
        private final List<BannerItem> list;
        private final OnDeleteListener onDeleteListener;
        private final OnDeleteListener onEditListener;

        interface OnDeleteListener {
            void onDelete(BannerItem item);
        }

        public BannerAdapter(List<BannerItem> list, OnDeleteListener onDeleteListener, OnDeleteListener onEditListener) {
            this.list = list;
            this.onDeleteListener = onDeleteListener;
            this.onEditListener = onEditListener;
        }

        @NonNull
        @Override
        public BannerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_banner_row, parent, false);
            return new BannerViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull BannerViewHolder holder, int position) {
            BannerItem item = list.get(position);
            holder.tvBannerUrl.setText(item.imageUrl);
            String effectiveLink = !TextUtils.isEmpty(item.linkUrl) ? item.linkUrl : item.link;
            String linkDesc = !TextUtils.isEmpty(effectiveLink) ? ("Link: " + effectiveLink) : "No link";
            holder.tvBannerLink.setText("Order #" + item.order + " • " + linkDesc);

            if (TextUtils.isEmpty(item.imageUrl)) holder.ivBannerPreview.setImageResource(R.drawable.ic_images);
            else ImageLoader.load(item.imageUrl, holder.ivBannerPreview, R.drawable.ic_images);

            holder.btnDeleteBanner.setOnClickListener(v -> onDeleteListener.onDelete(item));
            holder.btnEditBanner.setOnClickListener(v -> onEditListener.onDelete(item));
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        static class BannerViewHolder extends RecyclerView.ViewHolder {
            ImageView ivBannerPreview;
            TextView tvBannerUrl;
            TextView tvBannerLink;
            MaterialButton btnDeleteBanner;
            MaterialButton btnEditBanner;

            public BannerViewHolder(@NonNull View itemView) {
                super(itemView);
                ivBannerPreview = itemView.findViewById(R.id.ivBannerPreview);
                tvBannerUrl = itemView.findViewById(R.id.tvBannerUrl);
                tvBannerLink = itemView.findViewById(R.id.tvBannerLink);
                btnDeleteBanner = itemView.findViewById(R.id.btnDeleteBanner);
                btnEditBanner = itemView.findViewById(R.id.btnEditBanner);
            }
        }
    }
}
