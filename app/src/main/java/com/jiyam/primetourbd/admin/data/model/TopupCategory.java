package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class TopupCategory {
    private String id;
    private String name;
    private String imageUrl;
    private int order = 0;
    private long createdAt;

    public TopupCategory() {}

    public TopupCategory(String id, String name, String imageUrl, int order) {
        this.id = id;
        this.name = name;
        this.imageUrl = imageUrl;
        this.order = order;
        this.createdAt = System.currentTimeMillis();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name != null && !name.trim().isEmpty() ? name : "Category"; }
    public void setName(String name) { this.name = name; }

    public String getImageUrl() { return imageUrl != null ? imageUrl : ""; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
