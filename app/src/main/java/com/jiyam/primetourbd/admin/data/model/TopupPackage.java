package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class TopupPackage {
    private String id;
    private String categoryId;
    private String categoryName;
    private String name;
    private int diamonds = 0;
    private double price = 0.0;
    private int order = 0;
    private long createdAt;

    public TopupPackage() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCategoryId() { return categoryId != null ? categoryId : ""; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }

    public String getCategoryName() { return categoryName != null ? categoryName : "Topup"; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public String getName() { return name != null && !name.trim().isEmpty() ? name : "Diamonds"; }
    public void setName(String name) { this.name = name; }

    public int getDiamonds() { return diamonds; }
    public void setDiamonds(int diamonds) { this.diamonds = diamonds; }

    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }

    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
