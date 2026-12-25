package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class Category {
    private String id;
    private String name;
    private String section;
    private String logoUrl;
    private int order = 0;
    private String matchRules;
    private int maxJoinsPerUser = 1;
    private long createdAt;

    // Legacy fields for backward compatibility
    private String categoryName;
    private String groupName;
    private String imageUrl;

    public Category() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() {
        if (name != null && !name.trim().isEmpty()) return name;
        if (categoryName != null && !categoryName.trim().isEmpty()) return categoryName;
        return "Unnamed Category";
    }
    public void setName(String name) {
        this.name = name;
        this.categoryName = name;
    }

    public String getCategoryName() { return getName(); }
    public void setCategoryName(String categoryName) { setName(categoryName); }

    public String getTitle() { return getName(); }
    public void setTitle(String title) { setName(title); }

    public String getSection() {
        if (section != null && !section.trim().isEmpty()) return section;
        if (groupName != null && !groupName.trim().isEmpty()) return groupName;
        return "General";
    }
    public void setSection(String section) {
        this.section = section;
        this.groupName = section;
    }

    public String getGroupName() { return getSection(); }
    public void setGroupName(String groupName) { setSection(groupName); }

    public String getLogoUrl() {
        if (logoUrl != null && !logoUrl.trim().isEmpty()) return logoUrl;
        if (imageUrl != null && !imageUrl.trim().isEmpty()) return imageUrl;
        return "";
    }
    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
        this.imageUrl = logoUrl;
    }

    public String getImageUrl() { return getLogoUrl(); }
    public void setImageUrl(String imageUrl) { setLogoUrl(imageUrl); }

    public String getImage() { return getLogoUrl(); }
    public void setImage(String image) { setLogoUrl(image); }

    public String getIconUrl() { return getLogoUrl(); }
    public void setIconUrl(String iconUrl) { setLogoUrl(iconUrl); }

    public String getIcon() { return getLogoUrl(); }
    public void setIcon(String icon) { setLogoUrl(icon); }

    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }

    public String getMatchRules() { return matchRules != null ? matchRules : ""; }
    public void setMatchRules(String matchRules) { this.matchRules = matchRules; }

    public int getMaxJoinsPerUser() { return maxJoinsPerUser > 0 ? maxJoinsPerUser : 1; }
    public void setMaxJoinsPerUser(int maxJoinsPerUser) { this.maxJoinsPerUser = maxJoinsPerUser; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
