package com.jiyam.primetourbd.admin.ui.matches;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.Category;
import com.jiyam.primetourbd.admin.utils.ImageLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Grid of categories grouped by section (same as user app home):
 * BR MATCH → BR Solo, BR Duo...
 * CS MATCH → CS 1v1, CS Squad...
 */
public class MatchCategoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnCategorySelectListener {
        void onSelectCategory(Category category, int matchCount);
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_CATEGORY = 1;

    private final Context context;
    private final OnCategorySelectListener listener;
    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Integer> matchCountMap = new java.util.HashMap<>();

    private static class Row {
        final int type;
        final String sectionTitle;
        final Category category;

        Row(String sectionTitle) {
            this.type = TYPE_HEADER;
            this.sectionTitle = sectionTitle;
            this.category = null;
        }

        Row(Category category) {
            this.type = TYPE_CATEGORY;
            this.sectionTitle = null;
            this.category = category;
        }
    }

    public MatchCategoryAdapter(Context context, OnCategorySelectListener listener) {
        this.context = context;
        this.listener = listener;
    }

    /** Build section → categories list like user app */
    public void setCategories(List<Category> categories, Map<String, Integer> matchCounts) {
        rows.clear();
        matchCountMap.clear();
        if (matchCounts != null) {
            matchCountMap.putAll(matchCounts);
        }
        if (categories == null || categories.isEmpty()) {
            notifyDataSetChanged();
            return;
        }

        // Sort by order then name
        List<Category> sorted = new ArrayList<>(categories);
        Collections.sort(sorted, new Comparator<Category>() {
            @Override
            public int compare(Category a, Category b) {
                int o = Integer.compare(a.getOrder(), b.getOrder());
                if (o != 0) return o;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });

        // Group by section, preserve first-seen order by min order
        Map<String, List<Category>> grouped = new LinkedHashMap<>();
        for (Category c : sorted) {
            String section = c.getSection();
            if (section == null || section.trim().isEmpty()) section = "General";
            if (!grouped.containsKey(section)) {
                grouped.put(section, new ArrayList<Category>());
            }
            grouped.get(section).add(c);
        }

        for (Map.Entry<String, List<Category>> e : grouped.entrySet()) {
            rows.add(new Row(e.getKey())); // section header
            for (Category c : e.getValue()) {
                rows.add(new Row(c));
            }
        }
        notifyDataSetChanged();
    }

    public boolean isHeader(int position) {
        return position >= 0 && position < rows.size() && rows.get(position).type == TYPE_HEADER;
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(context);
        if (viewType == TYPE_HEADER) {
            View v = inflater.inflate(R.layout.item_match_section_header, parent, false);
            return new HeaderVH(v);
        }
        View v = inflater.inflate(R.layout.item_match_category_grid, parent, false);
        return new CategoryVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (holder instanceof HeaderVH) {
            ((HeaderVH) holder).tv.setText(row.sectionTitle != null ? row.sectionTitle.toUpperCase() : "");
            return;
        }
        if (holder instanceof CategoryVH && row.category != null) {
            Category category = row.category;
            CategoryVH h = (CategoryVH) holder;
            h.tvCategoryName.setText(category.getCategoryName());
            if (h.tvGroupName != null) {
                h.tvGroupName.setVisibility(View.GONE); // section already shown as header
            }
            int count = matchCountMap.containsKey(category.getId()) ? matchCountMap.get(category.getId()) : 0;
            h.tvMatchCount.setText(count + " Active Matches");
            // Green when matches exist, red when none (same as user app)
            h.tvMatchCount.setTextColor(count > 0
                    ? android.graphics.Color.parseColor("#00E676")
                    : android.graphics.Color.parseColor("#FF1A40"));
            h.tvMatchCount.setTypeface(null, android.graphics.Typeface.BOLD);
            ImageLoader.load(category.getImageUrl(), h.ivCategoryImage, R.drawable.ic_image_placeholder);
            h.itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onSelectCategory(category, count);
                }
            });
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    /** Attach to GridLayoutManager so headers span full width (2 columns) */
    public void applySpanSizeLookup(GridLayoutManager glm) {
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return isHeader(position) ? glm.getSpanCount() : 1;
            }
        });
    }

    static class HeaderVH extends RecyclerView.ViewHolder {
        final TextView tv;
        HeaderVH(@NonNull View itemView) {
            super(itemView);
            tv = itemView.findViewById(R.id.tvSectionHeader);
        }
    }

    static class CategoryVH extends RecyclerView.ViewHolder {
        final ImageView ivCategoryImage;
        final TextView tvCategoryName;
        final TextView tvGroupName;
        final TextView tvMatchCount;

        CategoryVH(@NonNull View itemView) {
            super(itemView);
            ivCategoryImage = itemView.findViewById(R.id.ivGridCategoryImage);
            tvCategoryName = itemView.findViewById(R.id.tvGridCategoryName);
            tvGroupName = itemView.findViewById(R.id.tvGridGroupName);
            tvMatchCount = itemView.findViewById(R.id.tvGridMatchCount);
        }
    }
}
