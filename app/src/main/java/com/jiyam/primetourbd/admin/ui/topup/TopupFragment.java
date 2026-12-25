package com.jiyam.primetourbd.admin.ui.topup;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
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
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.PaymentModeHelper;
import com.jiyam.primetourbd.admin.data.model.TopupBanner;
import com.jiyam.primetourbd.admin.data.model.TopupCategory;
import com.jiyam.primetourbd.admin.data.model.TopupPackage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TopupFragment extends Fragment implements
        TopupCommonAdapter.OnCommonActionListener,
        TopupPackageAdapter.OnTopupPackageActionListener {

    private RecyclerView recyclerViewTopup;
    private ProgressBar progressBarTopup;
    private View layoutEmptyTopup;
    private TextView tvEmptyTopupText;
    private TextView tvTopupSubtitle;
    private TabLayout tabLayoutTopup;
    private ExtendedFloatingActionButton fabAddTopupItem;

    private TopupCommonAdapter commonAdapter;
    private TopupPackageAdapter packageAdapter;

    private final List<TopupBanner> bannerList = new ArrayList<>();
    private final List<TopupCategory> categoryList = new ArrayList<>();
    private final List<TopupPackage> packageList = new ArrayList<>();

    private ListenerRegistration bannerListener;
    private ListenerRegistration categoryListener;
    private ListenerRegistration packageListener;

    private int currentTab = 0; // 0 = Sliders, 1 = Categories, 2 = Packages

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_topup, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        fetchFirestoreData();

        PaymentModeHelper.startListening(requireContext());
        return view;
    }

    private void initViews(View view) {
        recyclerViewTopup = view.findViewById(R.id.recyclerViewTopup);
        progressBarTopup = view.findViewById(R.id.progressBarTopup);
        layoutEmptyTopup = view.findViewById(R.id.layoutEmptyTopup);
        tvEmptyTopupText = view.findViewById(R.id.tvEmptyTopupText);
        tvTopupSubtitle = view.findViewById(R.id.tvTopupSubtitle);
        tabLayoutTopup = view.findViewById(R.id.tabLayoutTopup);
        fabAddTopupItem = view.findViewById(R.id.fabAddTopupItem);
    }

    private void setupRecyclerView() {
        commonAdapter = new TopupCommonAdapter(requireContext(), this);
        packageAdapter = new TopupPackageAdapter(requireContext(), this);
        recyclerViewTopup.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerViewTopup.setAdapter(commonAdapter);
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnBackTopup).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        tabLayoutTopup.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                updateTabContent();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        fabAddTopupItem.setOnClickListener(v -> {
            if (currentTab == 0) {
                showAddOrEditBannerDialog(null);
            } else if (currentTab == 1) {
                showAddOrEditCategoryDialog(null);
            } else {
                showAddOrEditPackageDialog(null);
            }
        });
    }

    private void fetchFirestoreData() {
        progressBarTopup.setVisibility(View.VISIBLE);

        // 1. Sliders / Banners
        bannerListener = FirebaseHelper.getTopupBannersFirestoreRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded() || snapshot == null) return;
            bannerList.clear();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                TopupBanner b = doc.toObject(TopupBanner.class);
                if (b == null) b = new TopupBanner();
                b.setId(doc.getId());
                bannerList.add(b);
            }
            if (currentTab == 0) updateTabContent();
        });

        // 2. Categories
        categoryListener = FirebaseHelper.getTopupCategoriesFirestoreRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded() || snapshot == null) return;
            categoryList.clear();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                TopupCategory c = doc.toObject(TopupCategory.class);
                if (c == null) c = new TopupCategory();
                c.setId(doc.getId());
                categoryList.add(c);
            }
            if (currentTab == 1) updateTabContent();
        });

        // 3. Diamond Packages
        packageListener = FirebaseHelper.getTopupPackagesFirestoreRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded()) return;
            progressBarTopup.setVisibility(View.GONE);
            if (snapshot == null) return;
            packageList.clear();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                TopupPackage p = doc.toObject(TopupPackage.class);
                if (p == null) p = new TopupPackage();
                p.setId(doc.getId());
                packageList.add(p);
            }
            if (currentTab == 2) updateTabContent();
        });
    }

    private void updateTabContent() {
        if (!isAdded()) return;

        if (currentTab == 0) {
            recyclerViewTopup.setAdapter(commonAdapter);
            commonAdapter.setItems(bannerList);
            fabAddTopupItem.setText("Add Slider Banner");
            tvTopupSubtitle.setText("Total " + bannerList.size() + " Slider Banners");
            checkEmpty(bannerList.isEmpty(), "No banners added yet");

        } else if (currentTab == 1) {
            recyclerViewTopup.setAdapter(commonAdapter);
            commonAdapter.setItems(categoryList);
            fabAddTopupItem.setText("Add Topup Category");
            tvTopupSubtitle.setText("Total " + categoryList.size() + " Topup Categories");
            checkEmpty(categoryList.isEmpty(), "No topup categories added yet");

        } else {
            recyclerViewTopup.setAdapter(packageAdapter);
            packageAdapter.setPackages(packageList);
            fabAddTopupItem.setText("Add Diamond Package");
            tvTopupSubtitle.setText("Total " + packageList.size() + " Diamond Packages");
            checkEmpty(packageList.isEmpty(), "No diamond packages added yet");
        }
    }

    private void checkEmpty(boolean isEmpty, String emptyMsg) {
        if (isEmpty) {
            layoutEmptyTopup.setVisibility(View.VISIBLE);
            tvEmptyTopupText.setText(emptyMsg);
        } else {
            layoutEmptyTopup.setVisibility(View.GONE);
        }
    }

    private void showAddOrEditBannerDialog(@Nullable TopupBanner existing) {
        boolean isEdit = (existing != null);
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_topup_simple);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = dialog.findViewById(R.id.tvDialogSimpleTitle);
        TextInputLayout layoutName = dialog.findViewById(R.id.inputLayoutSimpleName);
        layoutName.setVisibility(View.VISIBLE);
        TextView nameLabel = dialog.findViewById(R.id.tvDialogSimpleNameLabel);
        nameLabel.setVisibility(View.VISIBLE);
        nameLabel.setText("Click Link (Website / Telegram / WhatsApp)");
        TextInputEditText etLink = dialog.findViewById(R.id.etSimpleName);
        etLink.setHint("https://t.me/... or https://wa.me/... or website");
        etLink.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);

        TextInputEditText etImg = dialog.findViewById(R.id.etSimpleImageUrl);
        TextInputEditText etOrder = dialog.findViewById(R.id.etSimpleOrder);
        MaterialButton btnCancel = dialog.findViewById(R.id.btnCancelSimpleDialog);
        MaterialButton btnSave = dialog.findViewById(R.id.btnSaveSimpleDialog);

        tvTitle.setText(isEdit ? "Edit Slider Banner" : "Add Slider Banner");
        if (isEdit) {
            etImg.setText(existing.getImageUrl());
            etOrder.setText(String.valueOf(existing.getOrder()));
            etLink.setText(existing.getLinkUrl());
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String url = etImg.getText() != null ? etImg.getText().toString().trim() : "";
            String link = etLink.getText() != null ? etLink.getText().toString().trim() : "";
            int order = 1;
            try { order = Integer.parseInt(etOrder.getText().toString().trim()); } catch (Exception ignored) {}

            Map<String, Object> map = new HashMap<>();
            map.put("imageUrl", url);
            map.put("image_url", url);
            map.put("linkUrl", link);
            map.put("link", link);
            map.put("order", order);

            if (isEdit) {
                FirebaseHelper.getTopupBannersFirestoreRef().document(existing.getId()).update(map)
                        .addOnSuccessListener(aVoid -> { com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Banner updated!"); dialog.dismiss(); });
            } else {
                DocumentReference ref = FirebaseHelper.getTopupBannersFirestoreRef().document();
                map.put("id", ref.getId());
                map.put("createdAt", System.currentTimeMillis());
                ref.set(map)
                        .addOnSuccessListener(aVoid -> { com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Banner added!"); dialog.dismiss(); });
            }
        });
        dialog.show();
    }

    private void showAddOrEditCategoryDialog(@Nullable TopupCategory existing) {
        boolean isEdit = (existing != null);
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_topup_simple);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = dialog.findViewById(R.id.tvDialogSimpleTitle);
        TextInputEditText etName = dialog.findViewById(R.id.etSimpleName);
        TextInputEditText etImg = dialog.findViewById(R.id.etSimpleImageUrl);
        TextInputEditText etOrder = dialog.findViewById(R.id.etSimpleOrder);
        MaterialButton btnCancel = dialog.findViewById(R.id.btnCancelSimpleDialog);
        MaterialButton btnSave = dialog.findViewById(R.id.btnSaveSimpleDialog);

        tvTitle.setText(isEdit ? "Edit Topup Category" : "Add Topup Category");
        if (isEdit) {
            etName.setText(existing.getName());
            etImg.setText(existing.getImageUrl());
            etOrder.setText(String.valueOf(existing.getOrder()));
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String name = etName.getText() != null ? etName.getText().toString().trim() : "";
            String url = etImg.getText() != null ? etImg.getText().toString().trim() : "";
            int order = 1;
            try { order = Integer.parseInt(etOrder.getText().toString().trim()); } catch (Exception ignored) {}

            if (name.isEmpty()) { etName.setError("Category Name required"); return; }

            Map<String, Object> map = new HashMap<>();
            map.put("name", name);
            map.put("imageUrl", url);
            map.put("image_url", url);
            map.put("order", order);

            if (isEdit) {
                FirebaseHelper.getTopupCategoriesFirestoreRef().document(existing.getId()).update(map)
                        .addOnSuccessListener(aVoid -> { com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Category updated!"); dialog.dismiss(); });
            } else {
                DocumentReference ref = FirebaseHelper.getTopupCategoriesFirestoreRef().document();
                map.put("id", ref.getId());
                map.put("createdAt", System.currentTimeMillis());
                ref.set(map)
                        .addOnSuccessListener(aVoid -> { com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Category added!"); dialog.dismiss(); });
            }
        });
        dialog.show();
    }

    private void showAddOrEditPackageDialog(@Nullable TopupPackage existing) {
        boolean isEdit = (existing != null);
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_topup_package);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = dialog.findViewById(R.id.tvDialogPackageTitle);
        Spinner spinner = dialog.findViewById(R.id.spinnerPackageCategory);
        TextInputEditText etName = dialog.findViewById(R.id.etPackageName);
        TextInputEditText etDiamonds = dialog.findViewById(R.id.etPackageDiamonds);
        TextInputEditText etPrice = dialog.findViewById(R.id.etPackagePrice);
        TextInputEditText etOrder = dialog.findViewById(R.id.etPackageOrder);
        MaterialButton btnCancel = dialog.findViewById(R.id.btnCancelPackageDialog);
        MaterialButton btnSave = dialog.findViewById(R.id.btnSavePackageDialog);

        tvTitle.setText(isEdit ? "Edit Diamond Package" : "Add Diamond Package");

        List<String> catNames = new ArrayList<>();
        final List<TopupCategory> cats = new ArrayList<>(categoryList);
        if (cats.isEmpty()) {
            catNames.add("Default Category");
        } else {
            for (TopupCategory c : cats) catNames.add(c.getName());
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, catNames);
        spinner.setAdapter(adapter);

        if (isEdit) {
            etName.setText(existing.getName());
            etDiamonds.setText(String.valueOf(existing.getDiamonds()));
            etPrice.setText(String.valueOf(existing.getPrice()));
            etOrder.setText(String.valueOf(existing.getOrder()));

            for (int i = 0; i < cats.size(); i++) {
                if (cats.get(i).getId().equals(existing.getCategoryId())) {
                    spinner.setSelection(i);
                    break;
                }
            }
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String name = etName.getText() != null ? etName.getText().toString().trim() : "";
            int dia = 0, ord = 1;
            double pr = 0.0;
            try { dia = Integer.parseInt(etDiamonds.getText().toString().trim()); } catch (Exception ignored) {}
            try { pr = Double.parseDouble(etPrice.getText().toString().trim()); } catch (Exception ignored) {}
            try { ord = Integer.parseInt(etOrder.getText().toString().trim()); } catch (Exception ignored) {}

            String selectedCatId = "";
            String selectedCatName = "Topup";
            int selectedIdx = spinner.getSelectedItemPosition();
            if (selectedIdx >= 0 && selectedIdx < cats.size()) {
                selectedCatId = cats.get(selectedIdx).getId();
                selectedCatName = cats.get(selectedIdx).getName();
            }

            Map<String, Object> map = new HashMap<>();
            map.put("name", name);
            map.put("diamonds", dia);
            map.put("price", pr);
            map.put("order", ord);
            map.put("categoryId", selectedCatId);
            map.put("category_id", selectedCatId);
            map.put("categoryName", selectedCatName);
            map.put("category_name", selectedCatName);

            if (isEdit) {
                FirebaseHelper.getTopupPackagesFirestoreRef().document(existing.getId()).update(map)
                        .addOnSuccessListener(aVoid -> { com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Package updated!"); dialog.dismiss(); });
            } else {
                DocumentReference ref = FirebaseHelper.getTopupPackagesFirestoreRef().document();
                map.put("id", ref.getId());
                map.put("createdAt", System.currentTimeMillis());
                ref.set(map)
                        .addOnSuccessListener(aVoid -> { com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Package added!"); dialog.dismiss(); });
            }
        });
        dialog.show();
    }

    @Override
    public void onEdit(Object item) {
        if (item instanceof TopupBanner) showAddOrEditBannerDialog((TopupBanner) item);
        else if (item instanceof TopupCategory) showAddOrEditCategoryDialog((TopupCategory) item);
    }

    @Override
    public void onDelete(Object item) {
        String msg = "Delete this item?";
        DocumentReference targetRef = null;
        if (item instanceof TopupBanner) {
            msg = "Delete this Banner?";
            targetRef = FirebaseHelper.getTopupBannersFirestoreRef().document(((TopupBanner) item).getId());
        } else if (item instanceof TopupCategory) {
            msg = "Delete category \"" + ((TopupCategory) item).getName() + "\"?";
            targetRef = FirebaseHelper.getTopupCategoriesFirestoreRef().document(((TopupCategory) item).getId());
        }

        if (targetRef == null) return;
        DocumentReference finalRef = targetRef;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Confirm Delete")
                .setMessage(msg)
                .setPositiveButton("Delete", (dialog, which) -> finalRef.delete()
                        .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Deleted")))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onEditPackage(TopupPackage pack) {
        showAddOrEditPackageDialog(pack);
    }

    @Override
    public void onDeletePackage(TopupPackage pack) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Package")
                .setMessage("Delete " + pack.getDiamonds() + " Diamonds (" + pack.getName() + ")?")
                .setPositiveButton("Delete", (dialog, which) -> FirebaseHelper.getTopupPackagesFirestoreRef().document(pack.getId()).delete()
                        .addOnSuccessListener(aVoid -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Package deleted")))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (bannerListener != null) bannerListener.remove();
        if (categoryListener != null) categoryListener.remove();
        if (packageListener != null) packageListener.remove();
    }
}
