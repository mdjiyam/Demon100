package com.jiyam.primetourbd.admin.ui.matches;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.data.model.AdminModel;
import com.jiyam.primetourbd.admin.data.model.Category;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MatchCategoryFragment extends Fragment implements MatchCategoryAdapter.OnCategorySelectListener {

    private RecyclerView recyclerViewMatchCategory;
    private MatchCategoryAdapter adapter;
    private ProgressBar progressBar;
    private View layoutEmpty;
    private TextView tvSubtitle;

    private final List<Category> categoryList = new ArrayList<>();
    private final Map<String, Integer> matchCountMap = new HashMap<>();

    private ListenerRegistration categoriesListener;
    private ListenerRegistration matchesCountListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_matches_category, container, false);

        initViews(view);
        setupRecyclerView();
        setupListeners(view);
        fetchCategoriesAndMatchCounts();

        return view;
    }

    private void initViews(View view) {
        recyclerViewMatchCategory = view.findViewById(R.id.recyclerViewMatchCategory);
        progressBar = view.findViewById(R.id.progressBarMatchCategory);
        layoutEmpty = view.findViewById(R.id.layoutEmptyMatchCategory);
        tvSubtitle = view.findViewById(R.id.tvMatchCategorySubtitle);
    }

    private void setupRecyclerView() {
        adapter = new MatchCategoryAdapter(requireContext(), this);
        GridLayoutManager glm = new GridLayoutManager(requireContext(), 2);
        // Section headers full width; category cards 2-column — same as user app
        adapter.applySpanSizeLookup(glm);
        recyclerViewMatchCategory.setLayoutManager(glm);
        recyclerViewMatchCategory.setAdapter(adapter);
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnBackMatchCategory).setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });
    }

    private void fetchCategoriesAndMatchCounts() {
        progressBar.setVisibility(View.VISIBLE);

        // Listen to match counts from Firestore matches collection
        matchesCountListener = FirebaseHelper.getMatchesFirestoreRef()
                .addSnapshotListener((value, error) -> {
                    if (error != null) return;
                    matchCountMap.clear();
                    if (value != null) {
                        for (DocumentSnapshot ds : value.getDocuments()) {
                            // Only active/upcoming/live — skip finished, completed, deleted, cancelled
                            String status = ds.getString("status");
                            if (status == null) status = "";
                            status = status.trim().toLowerCase();
                            if (status.equals("finished")
                                    || status.equals("completed")
                                    || status.equals("deleted")
                                    || status.equals("cancelled")
                                    || status.equals("canceled")
                                    || status.equals("closed")) {
                                continue;
                            }
                            String catId = ds.getString("category");
                            if (catId == null || catId.isEmpty()) {
                                catId = ds.getString("categoryId");
                            }
                            if (catId == null || catId.isEmpty()) {
                                catId = ds.getString("category_id");
                            }
                            if (catId != null && !catId.isEmpty()) {
                                int current = matchCountMap.containsKey(catId) ? matchCountMap.get(catId) : 0;
                                matchCountMap.put(catId, current + 1);
                            }
                        }
                    }
                    if (isAdded()) {
                        adapter.setCategories(categoryList, matchCountMap);
                    }
                });

        // Listen to categories from Firestore categories collection
        categoriesListener = FirebaseHelper.getCategoriesFirestoreRef()
                .addSnapshotListener((value, error) -> {
                    if (error != null) {
                        if (isAdded()) {
                            progressBar.setVisibility(View.GONE);
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "Error: " + error.getMessage());
                        }
                        return;
                    }

                    categoryList.clear();
                    AdminModel admin = AdminSession.getSession(requireContext());
                    if (value != null) {
                        for (DocumentSnapshot ds : value.getDocuments()) {
                            Category cat = ds.toObject(Category.class);
                            if (cat == null) cat = new Category();
                            cat.setId(ds.getId());

                            // Only show categories this admin is allowed to manage
                            // OWNER / ALL scope → all; SPECIFIC → only assigned ones
                            if (admin != null && !admin.isAllCategoriesScope()) {
                                if (!admin.canManageCategory(cat.getId())) {
                                    continue;
                                }
                            }
                            categoryList.add(cat);
                        }
                    }

                    if (isAdded()) {
                        progressBar.setVisibility(View.GONE);
                        tvSubtitle.setText("Select category • " + categoryList.size() + " Categories");
                        adapter.setCategories(categoryList, matchCountMap);

                        if (categoryList.isEmpty()) {
                            layoutEmpty.setVisibility(View.VISIBLE);
                        } else {
                            layoutEmpty.setVisibility(View.GONE);
                        }
                    }
                });
    }

    @Override
    public void onSelectCategory(Category category, int matchCount) {
        MatchListFragment fragment = MatchListFragment.newInstance(
                category.getId(),
                category.getCategoryName(),
                category.getGroupName(),
                category.getImageUrl()
        );

        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (categoriesListener != null) {
            categoriesListener.remove();
        }
        if (matchesCountListener != null) {
            matchesCountListener.remove();
        }
    }
}
