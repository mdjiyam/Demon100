package com.jiyam.primetourbd.admin.ui.categories;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ProgressBar;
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
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.AdminModel;
import com.jiyam.primetourbd.admin.data.model.Category;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import com.google.firebase.firestore.WriteBatch;
import java.util.List;
import java.util.Map;

public class CategoriesFragment extends Fragment implements CategoryAdapter.OnCategoryActionListener {

    private RecyclerView recyclerViewCategories;
    private CategoryAdapter categoryAdapter;
    private ProgressBar progressBarCategories;
    private View layoutEmptyCategories;
    private TextView tvCategoriesSubtitle;
    private ExtendedFloatingActionButton fabAddCategory;

    private final List<Category> categoryList = new ArrayList<>();
    private final List<CategoryAdapter.GroupInfo> groupDocs = new ArrayList<>();
    private ListenerRegistration categoriesListener;
    private ListenerRegistration groupsListener;
    private boolean categoriesLoaded = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_categories, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        fetchGroupsFromFirestore();
        fetchCategoriesFromFirestore();

        return view;
    }

    private void initViews(View view) {
        recyclerViewCategories = view.findViewById(R.id.recyclerViewCategories);
        progressBarCategories = view.findViewById(R.id.progressBarCategories);
        layoutEmptyCategories = view.findViewById(R.id.layoutEmptyCategories);
        tvCategoriesSubtitle = view.findViewById(R.id.tvCategoriesSubtitle);
        fabAddCategory = view.findViewById(R.id.fabAddCategory);
    }

    private void setupRecyclerView() {
        categoryAdapter = new CategoryAdapter(requireContext(), this);
        recyclerViewCategories.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerViewCategories.setAdapter(categoryAdapter);
    }

    private void setupListeners(View view) {
        // Back Button
        view.findViewById(R.id.btnBackCategory).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        // FAB: Add New Category
        AdminModel sessionAdmin = AdminSession.getSession(requireContext());
        boolean canManage = sessionAdmin == null || sessionAdmin.isAllCategoriesScope();
        fabAddCategory.setVisibility(canManage ? View.VISIBLE : View.GONE);
        fabAddCategory.setOnClickListener(v -> showAddOrEditGroupDialog(null));
    }

    private void fetchCategoriesFromFirestore() {
        progressBarCategories.setVisibility(View.VISIBLE);

        categoriesListener = FirebaseHelper.getCategoriesFirestoreRef()
                .addSnapshotListener((value, error) -> {
                    if (error != null) {
                        if (isAdded()) {
                            progressBarCategories.setVisibility(View.GONE);
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed to load categories: " + error.getMessage());
                        }
                        return;
                    }

                    categoryList.clear();
                    AdminModel admin = AdminSession.getSession(requireContext());
                    if (value != null) {
                        for (DocumentSnapshot doc : value.getDocuments()) {
                            Category category = doc.toObject(Category.class);
                            if (category == null) {
                                category = new Category();
                            }
                            category.setId(doc.getId());

                            // Only assigned categories for SPECIFIC scope admins
                            if (admin != null && !admin.isAllCategoriesScope()) {
                                if (!admin.canManageCategory(category.getId())) {
                                    continue;
                                }
                            }

                            // Check explicit fields for resilience
                            String n = doc.getString("name");
                            if (n != null) category.setName(n);
                            String s = doc.getString("section");
                            if (s != null) category.setSection(s);
                            String l = doc.getString("logoUrl");
                            if (l != null) category.setLogoUrl(l);
                            Long o = doc.getLong("order");
                            if (o != null) category.setOrder(o.intValue());

                            categoryList.add(category);
                        }

                        // Sort by order ascending
                        categoryList.sort((c1, c2) -> Integer.compare(c1.getOrder(), c2.getOrder()));
                    }

                    categoriesLoaded = true;
                    if (isAdded()) {
                        progressBarCategories.setVisibility(View.GONE);
                        rebuildRows();
                    }
                });
    }

    private void fetchGroupsFromFirestore() {
        groupsListener = FirebaseHelper.getCategoryGroupsFirestoreRef()
                .addSnapshotListener((value, error) -> {
                    if (error != null) {
                        // Groups collection not readable (check Firestore rules) — fall back to category-derived groups
                        return;
                    }
                    groupDocs.clear();
                    if (value != null) {
                        for (DocumentSnapshot doc : value.getDocuments()) {
                            String n = doc.getString("name");
                            if (n == null || n.trim().isEmpty()) continue;
                            CategoryAdapter.GroupInfo g = new CategoryAdapter.GroupInfo();
                            g.docId = doc.getId();
                            g.name = n.trim();
                            String img = doc.getString("imageUrl");
                            g.imageUrl = img != null ? img : "";
                            Long o = doc.getLong("order");
                            g.order = o != null ? o.intValue() : 0;
                            g.hasDoc = true;
                            groupDocs.add(g);
                        }
                    }
                    if (isAdded() && categoriesLoaded) rebuildRows();
                });
    }

    /** Builds: GROUP header → its categories, for every group (group docs + groups found only on categories). */
    private void rebuildRows() {
        AdminModel admin = AdminSession.getSession(requireContext());
        boolean canManage = admin == null || admin.isAllCategoriesScope();

        Map<String, CategoryAdapter.GroupInfo> groups = new LinkedHashMap<>();
        if (canManage) {
            for (CategoryAdapter.GroupInfo g : groupDocs) groups.put(g.name, g);
        }
        // legacy / undeclared groups coming only from categories
        Map<String, Integer> minOrder = new HashMap<>();
        for (Category c : categoryList) {
            String sec = c.getSection().trim();
            if (!groups.containsKey(sec)) {
                CategoryAdapter.GroupInfo g = null;
                for (CategoryAdapter.GroupInfo d : groupDocs) {
                    if (d.name.equals(sec)) { g = d; break; }
                }
                if (g == null) {
                    g = new CategoryAdapter.GroupInfo();
                    g.name = sec;
                    g.hasDoc = false;
                }
                groups.put(sec, g);
            }
            Integer cur = minOrder.get(sec);
            if (cur == null || c.getOrder() < cur) minOrder.put(sec, c.getOrder());
        }
        for (CategoryAdapter.GroupInfo g : groups.values()) {
            if (!g.hasDoc) {
                Integer mo = minOrder.get(g.name);
                g.order = mo != null ? mo : 0;
            }
        }

        List<CategoryAdapter.GroupInfo> sortedGroups = new ArrayList<>(groups.values());
        sortedGroups.sort((a, b) -> Integer.compare(a.order, b.order));

        List<CategoryAdapter.Row> rows = new ArrayList<>();
        for (CategoryAdapter.GroupInfo g : sortedGroups) {
            List<Category> inGroup = new ArrayList<>();
            for (Category c : categoryList) {
                if (c.getSection().trim().equals(g.name)) inGroup.add(c);
            }
            inGroup.sort((c1, c2) -> Integer.compare(c1.getOrder(), c2.getOrder()));

            CategoryAdapter.Row header = new CategoryAdapter.Row();
            header.type = CategoryAdapter.Row.TYPE_GROUP;
            header.group = g;
            header.categoryCount = inGroup.size();
            rows.add(header);

            for (Category c : inGroup) {
                CategoryAdapter.Row r = new CategoryAdapter.Row();
                r.type = CategoryAdapter.Row.TYPE_CATEGORY;
                r.category = c;
                r.group = g;
                rows.add(r);
            }
        }

        tvCategoriesSubtitle.setText(sortedGroups.size() + " Groups • " + categoryList.size() + " Categories");
        categoryAdapter.setRows(rows, canManage);
        layoutEmptyCategories.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private List<String> allGroupNames() {
        List<String> names = new ArrayList<>();
        List<CategoryAdapter.GroupInfo> tmp = new ArrayList<>(groupDocs);
        tmp.sort((a, b) -> Integer.compare(a.order, b.order));
        for (CategoryAdapter.GroupInfo g : tmp) {
            if (!names.contains(g.name)) names.add(g.name);
        }
        for (Category c : categoryList) {
            String sec = c.getSection().trim();
            if (!names.contains(sec)) names.add(sec);
        }
        return names;
    }

    // ==========================================
    // ADD / EDIT DIALOG
    // ==========================================

    private void showAddOrEditCategoryDialog(@Nullable Category existingCategory) {
        showAddOrEditCategoryDialog(existingCategory, null);
    }

    private void showAddOrEditCategoryDialog(@Nullable Category existingCategory, @Nullable String presetGroup) {
        boolean isEditMode = (existingCategory != null);

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_category);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = dialog.findViewById(R.id.tvDialogCategoryTitle);
        TextView tvSubtitle = dialog.findViewById(R.id.tvDialogCategorySubtitle);
        TextInputEditText etGroup = dialog.findViewById(R.id.etGroupName);
        TextInputEditText etName = dialog.findViewById(R.id.etCategoryName);
        TextInputEditText etImage = dialog.findViewById(R.id.etCategoryImageUrl);
        TextInputEditText etOrder = dialog.findViewById(R.id.etCategoryOrder);
        TextInputEditText etMaxJoins = dialog.findViewById(R.id.etMaxJoins);
        TextInputEditText etRules = dialog.findViewById(R.id.etMatchRules);
        MaterialButton btnCancel = dialog.findViewById(R.id.btnCancelCategory);
        MaterialButton btnSave = dialog.findViewById(R.id.btnSaveCategory);

        if (isEditMode) {
            tvTitle.setText("Edit Category");
            tvSubtitle.setText("Update category details");
            btnSave.setText("Update Category");

            etGroup.setText(existingCategory.getGroupName());
            etName.setText(existingCategory.getName());
            etImage.setText(existingCategory.getLogoUrl());
            if (etOrder != null) etOrder.setText(String.valueOf(existingCategory.getOrder()));
            etMaxJoins.setText(String.valueOf(existingCategory.getMaxJoinsPerUser()));
            etRules.setText(existingCategory.getMatchRules());
        } else {
            tvTitle.setText("Add New Category");
            tvSubtitle.setText("Create a new tournament category");
            btnSave.setText("Add Category");
            if (etOrder != null) etOrder.setText(String.valueOf(categoryList.size() + 1));
            etMaxJoins.setText("1");
            if (presetGroup != null) etGroup.setText(presetGroup);
        }

        // Group is chosen from the existing groups (no typing → no spelling mistakes)
        View.OnClickListener chooseGroup = v -> {
            final List<String> names = allGroupNames();
            if (names.isEmpty()) {
                com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Create a group first (tap \"Add Group\")");
                return;
            }
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Choose Group")
                    .setItems(names.toArray(new String[0]), (d, which) -> {
                        etGroup.setText(names.get(which));
                        etGroup.setError(null);
                    })
                    .show();
        };
        etGroup.setOnClickListener(chooseGroup);

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String groupName = etGroup.getText() != null ? etGroup.getText().toString().trim() : "";
            String categoryName = etName.getText() != null ? etName.getText().toString().trim() : "";
            String imageUrl = etImage.getText() != null ? etImage.getText().toString().trim() : "";
            String orderStr = (etOrder != null && etOrder.getText() != null) ? etOrder.getText().toString().trim() : "1";
            String maxJoinsStr = etMaxJoins.getText() != null ? etMaxJoins.getText().toString().trim() : "1";
            String matchRules = etRules.getText() != null ? etRules.getText().toString().trim() : "";

            if (groupName.isEmpty()) {
                etGroup.setError("Please choose a group");
                etGroup.requestFocus();
                return;
            }

            if (categoryName.isEmpty()) {
                etName.setError("Category Name is required");
                etName.requestFocus();
                return;
            }

            int order = 1;
            try {
                order = Integer.parseInt(orderStr);
            } catch (Exception ignored) {}

            int maxJoins = 1;
            try {
                maxJoins = Integer.parseInt(maxJoinsStr);
            } catch (Exception ignored) {}

            Map<String, Object> map = new HashMap<>();
            // EXACT FIELDS USER APP EXPECTS:
            map.put("name", categoryName);
            map.put("section", groupName);
            map.put("logoUrl", imageUrl);
            map.put("order", order);
            map.put("matchRules", matchRules);
            map.put("maxJoinsPerUser", maxJoins);
            // Backward compatibility fields
            map.put("groupName", groupName);
            map.put("group_name", groupName);
            map.put("categoryName", categoryName);
            map.put("category_name", categoryName);
            map.put("imageUrl", imageUrl);
            map.put("image_url", imageUrl);

            if (isEditMode) {
                FirebaseHelper.getCategoriesFirestoreRef().document(existingCategory.getId()).update(map)
                        .addOnSuccessListener(aVoid -> {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Category updated successfully!");
                            dialog.dismiss();
                        })
                        .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed to update: " + e.getMessage()));
            } else {
                DocumentReference newRef = FirebaseHelper.getCategoriesFirestoreRef().document();
                map.put("id", newRef.getId());
                map.put("createdAt", System.currentTimeMillis());

                newRef.set(map)
                        .addOnSuccessListener(aVoid -> {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Category added successfully!");
                            dialog.dismiss();
                        })
                        .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed to add: " + e.getMessage()));
            }
        });

        dialog.show();
    }

    // ==========================================
    // GROUP ADD / EDIT / DELETE
    // ==========================================

    private void showAddOrEditGroupDialog(@Nullable CategoryAdapter.GroupInfo existing) {
        boolean isEdit = existing != null;

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_group);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = dialog.findViewById(R.id.tvGroupDialogTitle);
        TextInputEditText etName = dialog.findViewById(R.id.etGroupNameInput);
        TextInputEditText etImage = dialog.findViewById(R.id.etGroupImageUrl);
        TextInputEditText etOrder = dialog.findViewById(R.id.etGroupOrder);
        MaterialButton btnCancel = dialog.findViewById(R.id.btnCancelGroup);
        MaterialButton btnSave = dialog.findViewById(R.id.btnSaveGroup);

        final String oldName = isEdit ? existing.name : null;
        if (isEdit) {
            tvTitle.setText("Edit Group");
            btnSave.setText("Update Group");
            etName.setText(existing.name);
            etImage.setText(existing.imageUrl);
            etOrder.setText(String.valueOf(existing.order));
        } else {
            etOrder.setText(String.valueOf(allGroupNames().size() + 1));
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String name = etName.getText() != null ? etName.getText().toString().trim() : "";
            String image = etImage.getText() != null ? etImage.getText().toString().trim() : "";
            int order = 1;
            try { order = Integer.parseInt(etOrder.getText() != null ? etOrder.getText().toString().trim() : "1"); } catch (Exception ignored) {}

            if (name.isEmpty()) {
                etName.setError("Group name is required");
                etName.requestFocus();
                return;
            }
            // Name must be unique
            for (String n : allGroupNames()) {
                if (n.equalsIgnoreCase(name) && (!isEdit || !n.equals(oldName))) {
                    etName.setError("This group already exists");
                    etName.requestFocus();
                    return;
                }
            }

            Map<String, Object> map = new HashMap<>();
            map.put("name", name);
            map.put("imageUrl", image);
            map.put("order", order);

            DocumentReference ref;
            if (isEdit && existing.hasDoc && existing.docId != null) {
                ref = FirebaseHelper.getCategoryGroupsFirestoreRef().document(existing.docId);
            } else {
                ref = FirebaseHelper.getCategoryGroupsFirestoreRef().document();
                map.put("id", ref.getId());
                map.put("createdAt", System.currentTimeMillis());
            }

            WriteBatch batch = FirebaseHelper.getFirestore().batch();
            batch.set(ref, map, com.google.firebase.firestore.SetOptions.merge());

            // Renaming a group → move all its categories to the new name
            if (isEdit && oldName != null && !oldName.equals(name)) {
                for (Category c : categoryList) {
                    if (c.getSection().trim().equals(oldName) && c.getId() != null) {
                        Map<String, Object> up = new HashMap<>();
                        up.put("section", name);
                        up.put("groupName", name);
                        up.put("group_name", name);
                        batch.update(FirebaseHelper.getCategoriesFirestoreRef().document(c.getId()), up);
                    }
                }
            }

            btnSave.setEnabled(false);
            batch.commit()
                    .addOnSuccessListener(a -> {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), isEdit ? "Group updated!" : "Group added!");
                        dialog.dismiss();
                    })
                    .addOnFailureListener(e -> {
                        btnSave.setEnabled(true);
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Failed: " + e.getMessage());
                    });
        });

        dialog.show();
    }

    // ==========================================
    // ACTION LISTENERS IMPLEMENTATION
    // ==========================================

    @Override
    public void onEditCategory(Category category) {
        showAddOrEditCategoryDialog(category);
    }

    @Override
    public void onEditGroup(CategoryAdapter.GroupInfo group) {
        showAddOrEditGroupDialog(group);
    }

    @Override
    public void onAddCategoryToGroup(CategoryAdapter.GroupInfo group) {
        showAddOrEditCategoryDialog(null, group.name);
    }

    @Override
    public void onDeleteGroup(CategoryAdapter.GroupInfo group, int categoryCount) {
        if (categoryCount > 0) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "This group still has " + categoryCount + " categories. Delete or move them first.");
            return;
        }
        if (!group.hasDoc || group.docId == null) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete group?")
                .setMessage("Delete group \"" + group.name + "\"? This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) ->
                        FirebaseHelper.getCategoryGroupsFirestoreRef().document(group.docId).delete()
                                .addOnSuccessListener(a -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Group deleted"))
                                .addOnFailureListener(e -> com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + e.getMessage())))
                .show();
    }

    @Override
    public void onDeleteCategory(Category category) {
        if (category == null || category.getId() == null) return;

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

        tvSubtitle.setText("Are you sure you want to delete category \"" + category.getCategoryName() + "\"? This action cannot be undone.");
        btnRefundAndDelete.setText("CONFIRM DELETE");
        btnDeleteDirectly.setVisibility(View.GONE);

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnRefundAndDelete.setOnClickListener(v -> {
            btnRefundAndDelete.setEnabled(false);
            FirebaseHelper.getCategoriesFirestoreRef().document(category.getId()).delete()
                    .addOnSuccessListener(aVoid -> {
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Category deleted successfully!");
                        dialog.dismiss();
                    })
                    .addOnFailureListener(e -> {
                        btnRefundAndDelete.setEnabled(true);
                        com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + e.getMessage());
                    });
        });

        dialog.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (categoriesListener != null) {
            categoriesListener.remove();
        }
        if (groupsListener != null) {
            groupsListener.remove();
        }
    }
}
