package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class TopupBanner {
    private String id;
    private String imageUrl;
    private String linkUrl;
    private int order = 0;
    private long createdAt;

    public TopupBanner() {}

    public TopupBanner(String id, String imageUrl, int order) {
        this.id = id;
        this.imageUrl = imageUrl;
        this.order = order;
        this.createdAt = System.currentTimeMillis();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getImageUrl() { return imageUrl != null ? imageUrl : ""; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public String getLinkUrl() { return linkUrl != null ? linkUrl : ""; }
    public void setLinkUrl(String linkUrl) { this.linkUrl = linkUrl; }

    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
