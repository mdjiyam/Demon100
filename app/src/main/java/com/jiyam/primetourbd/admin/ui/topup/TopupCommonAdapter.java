package com.jiyam.primetourbd.admin.ui.topup;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.TopupBanner;
import com.jiyam.primetourbd.admin.data.model.TopupCategory;
import com.jiyam.primetourbd.admin.utils.ImageLoader;
import java.util.ArrayList;
import java.util.List;

public class TopupCommonAdapter extends RecyclerView.Adapter<TopupCommonAdapter.CommonViewHolder> {

    public interface OnCommonActionListener {
        void onEdit(Object item);
        void onDelete(Object item);
    }

    private final Context context;
    private final List<Object> itemList = new ArrayList<>();
    private final OnCommonActionListener listener;

    public TopupCommonAdapter(Context context, OnCommonActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setItems(List<?> items) {
        this.itemList.clear();
        if (items != null) {
            this.itemList.addAll(items);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CommonViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_topup_common, parent, false);
        return new CommonViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CommonViewHolder holder, int position) {
        Object item = itemList.get(position);

        if (item instanceof TopupBanner) {
            TopupBanner banner = (TopupBanner) item;
            holder.tvTitle.setText("Banner #" + (position + 1));
            holder.tvSubtitle.setText("Display Order: " + banner.getOrder());
            ImageLoader.load(banner.getImageUrl(), holder.ivThumb, R.drawable.ic_image_placeholder);

            holder.btnEdit.setOnClickListener(v -> { if (listener != null) listener.onEdit(banner); });
            holder.btnDelete.setOnClickListener(v -> { if (listener != null) listener.onDelete(banner); });

        } else if (item instanceof TopupCategory) {
            TopupCategory cat = (TopupCategory) item;
            holder.tvTitle.setText(cat.getName());
            holder.tvSubtitle.setText("Display Order: " + cat.getOrder());
            ImageLoader.load(cat.getImageUrl(), holder.ivThumb, R.drawable.ic_image_placeholder);

            holder.btnEdit.setOnClickListener(v -> { if (listener != null) listener.onEdit(cat); });
            holder.btnDelete.setOnClickListener(v -> { if (listener != null) listener.onDelete(cat); });
        }
    }

    @Override
    public int getItemCount() {
        return itemList.size();
    }

    static class CommonViewHolder extends RecyclerView.ViewHolder {
        ImageView ivThumb;
        TextView tvTitle, tvSubtitle;
        View btnEdit, btnDelete;

        public CommonViewHolder(@NonNull View itemView) {
            super(itemView);
            ivThumb = itemView.findViewById(R.id.ivItemThumb);
            tvTitle = itemView.findViewById(R.id.tvItemTitle);
            tvSubtitle = itemView.findViewById(R.id.tvItemSubtitle);
            btnEdit = itemView.findViewById(R.id.btnCommonEdit);
            btnDelete = itemView.findViewById(R.id.btnCommonDelete);
        }
    }
}
