package com.jiyam.primetourbd.admin.ui.topup;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.model.TopupPackage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TopupPackageAdapter extends RecyclerView.Adapter<TopupPackageAdapter.TopupPackageViewHolder> {

    public interface OnTopupPackageActionListener {
        void onEditPackage(TopupPackage pack);
        void onDeletePackage(TopupPackage pack);
    }

    private final Context context;
    private final List<TopupPackage> packageList = new ArrayList<>();
    private final OnTopupPackageActionListener listener;

    public TopupPackageAdapter(Context context, OnTopupPackageActionListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setPackages(List<TopupPackage> packages) {
        this.packageList.clear();
        if (packages != null) {
            this.packageList.addAll(packages);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TopupPackageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_topup_package, parent, false);
        return new TopupPackageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TopupPackageViewHolder holder, int position) {
        TopupPackage pack = packageList.get(position);

        holder.tvDiamonds.setText(pack.getDiamonds() + " Diamonds");
        holder.tvPrice.setText(String.format(Locale.US, "৳ %.0f", pack.getPrice()));
        holder.tvCategoryName.setText(pack.getCategoryName());
        holder.tvName.setText("• " + pack.getName());

        holder.btnEdit.setOnClickListener(v -> {
            if (listener != null) listener.onEditPackage(pack);
        });

        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDeletePackage(pack);
        });
    }

    @Override
    public int getItemCount() {
        return packageList.size();
    }

    static class TopupPackageViewHolder extends RecyclerView.ViewHolder {
        TextView tvDiamonds, tvPrice, tvCategoryName, tvName;
        View btnEdit, btnDelete;

        public TopupPackageViewHolder(@NonNull View itemView) {
            super(itemView);
            tvDiamonds = itemView.findViewById(R.id.tvPackageDiamonds);
            tvPrice = itemView.findViewById(R.id.tvPackagePrice);
            tvCategoryName = itemView.findViewById(R.id.tvPackageCategoryName);
            tvName = itemView.findViewById(R.id.tvPackageName);
            btnEdit = itemView.findViewById(R.id.btnEditTopupPackage);
            btnDelete = itemView.findViewById(R.id.btnDeleteTopupPackage);
        }
    }
}
