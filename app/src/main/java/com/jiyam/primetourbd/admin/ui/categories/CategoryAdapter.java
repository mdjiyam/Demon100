package com.jiyam.primetourbd.admin.ui.categories;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.Category;
import com.jiyam.primetourbd.admin.utils.ImageLoader;
import java.util.ArrayList;
import java.util.List;

/**
 * Grouped list: a GROUP header card followed by all categories of that group.
 */
public class CategoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    /** A category group (matches Firestore collection "categoryGroups"; legacy groups have hasDoc=false). */
    public static class GroupInfo {
        public String docId;
        public String name;
        public String imageUrl = "";
        public int order = 0;
        public boolean hasDoc = false;
    }

    /** One row of the list: either a group header or a category. */
    public static class Row {
        public static final int TYPE_GROUP = 0;
        public static final int TYPE_CATEGORY = 1;
        public int type;
        public GroupInfo group;
        public int categoryCount;
        public Category category;
    }

    public interface OnCategoryActionListener {
        void onEditCategory(Category category);
        void onDeleteCategory(Category category);
        void onEditGroup(GroupInfo group);
        void onDeleteGroup(GroupInfo group, int categoryCount);
        void onAddCategoryToGroup(GroupInfo group);
    }

    private final Context context;
    private final List<Row> rows = new ArrayList<>();
    private final OnCategoryActionListener listener;
    private boolean canManageGroups = true;

    public CategoryAdapter(Context context, OnCategoryActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setRows(List<Row> newRows, boolean canManageGroups) {
        this.rows.clear();
        if (newRows != null) this.rows.addAll(newRows);
        this.canManageGroups = canManageGroups;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(context);
        if (viewType == Row.TYPE_GROUP) {
            return new GroupViewHolder(inflater.inflate(R.layout.item_category_group_header, parent, false));
        }
        return new CategoryViewHolder(inflater.inflate(R.layout.item_category_row, parent, false));
    }

    private int dp(int v) {
        return Math.round(v * context.getResources().getDisplayMetrics().density);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder viewHolder, int position) {
        Row row = rows.get(position);

        if (viewHolder instanceof GroupViewHolder) {
            GroupViewHolder h = (GroupViewHolder) viewHolder;
            GroupInfo g = row.group;
            h.tvGroupTitle.setText(g.name);
            h.tvGroupMeta.setText(row.categoryCount + (row.categoryCount == 1 ? " category" : " categories")
                    + " • Order #" + g.order);
            ImageLoader.load(g.imageUrl, h.ivGroupImage, R.drawable.ic_image_placeholder);

            h.btnEditGroup.setVisibility(canManageGroups ? View.VISIBLE : View.GONE);
            h.btnDeleteGroup.setVisibility(canManageGroups ? View.VISIBLE : View.GONE);
            h.btnAddCategoryInGroup.setVisibility(canManageGroups ? View.VISIBLE : View.GONE);

            h.btnEditGroup.setOnClickListener(v -> { if (listener != null) listener.onEditGroup(g); });
            h.btnDeleteGroup.setOnClickListener(v -> { if (listener != null) listener.onDeleteGroup(g, row.categoryCount); });
            h.btnAddCategoryInGroup.setOnClickListener(v -> { if (listener != null) listener.onAddCategoryToGroup(g); });
            return;
        }

        CategoryViewHolder holder = (CategoryViewHolder) viewHolder;
        Category category = row.category;

        // Indent categories so they sit "inside" their group
        ViewGroup.LayoutParams lp = holder.itemView.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).setMargins(dp(32), dp(4), dp(16), dp(4));
            holder.itemView.setLayoutParams(lp);
        }

        holder.tvCategoryName.setText(category.getName());
        holder.tvGroupName.setText("Order #" + category.getOrder());
        holder.tvCategoryId.setText("ID: " + (category.getId() != null ? category.getId() : "N/A"));

        ImageLoader.load(category.getLogoUrl(), holder.ivCategoryImage, R.drawable.ic_image_placeholder);

        holder.btnEditCategory.setOnClickListener(v -> {
            if (listener != null) listener.onEditCategory(category);
        });
        holder.btnDeleteCategory.setOnClickListener(v -> {
            if (listener != null) listener.onDeleteCategory(category);
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class GroupViewHolder extends RecyclerView.ViewHolder {
        ImageView ivGroupImage;
        TextView tvGroupTitle;
        TextView tvGroupMeta;
        View btnEditGroup;
        View btnDeleteGroup;
        View btnAddCategoryInGroup;

        GroupViewHolder(@NonNull View itemView) {
            super(itemView);
            ivGroupImage = itemView.findViewById(R.id.ivGroupImage);
            tvGroupTitle = itemView.findViewById(R.id.tvGroupTitle);
            tvGroupMeta = itemView.findViewById(R.id.tvGroupMeta);
            btnEditGroup = itemView.findViewById(R.id.btnEditGroup);
            btnDeleteGroup = itemView.findViewById(R.id.btnDeleteGroup);
            btnAddCategoryInGroup = itemView.findViewById(R.id.btnAddCategoryInGroup);
        }
    }

    static class CategoryViewHolder extends RecyclerView.ViewHolder {
        ImageView ivCategoryImage;
        TextView tvCategoryName;
        TextView tvGroupName;
        TextView tvCategoryId;
        View btnEditCategory;
        View btnDeleteCategory;

        CategoryViewHolder(@NonNull View itemView) {
            super(itemView);
            ivCategoryImage = itemView.findViewById(R.id.ivCategoryImage);
            tvCategoryName = itemView.findViewById(R.id.tvCategoryName);
            tvGroupName = itemView.findViewById(R.id.tvGroupName);
            tvCategoryId = itemView.findViewById(R.id.tvCategoryId);
            btnEditCategory = itemView.findViewById(R.id.btnEditCategory);
            btnDeleteCategory = itemView.findViewById(R.id.btnDeleteCategory);
        }
    }
}
