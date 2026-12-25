package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;
import java.util.ArrayList;
import java.util.List;

@IgnoreExtraProperties
public class AdminModel {
    private String uid;
    private String email;
    private String displayName;
    private String role = "ADMIN"; // "OWNER" or "ADMIN"
    private String status = "active"; // "active" or "suspended"
    private List<String> permissions = new ArrayList<>();
    private String categoryScope = "ALL"; // "ALL" or "SPECIFIC"
    private List<String> assignedCategories = new ArrayList<>();
    private long createdAt;
    private long updatedAt;

    public AdminModel() {}

    public String getUid() {
        return uid != null ? uid : "";
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getEmail() {
        return email != null ? email : "";
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDisplayName() {
        return displayName != null && !displayName.trim().isEmpty() ? displayName : "Admin";
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getRole() {
        return role != null ? role.toUpperCase() : "ADMIN";
    }

    public void setRole(String role) {
        this.role = role;
    }

    public boolean isOwner() {
        String r = getRole();
        return "OWNER".equalsIgnoreCase(r) || "SUPER_ADMIN".equalsIgnoreCase(r)
                || "SUPERADMIN".equalsIgnoreCase(r);
    }

    public String getStatus() {
        return status != null ? status.toLowerCase() : "active";
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isActive() {
        return "active".equalsIgnoreCase(getStatus());
    }

    public List<String> getPermissions() {
        return permissions != null ? permissions : new ArrayList<>();
    }

    public void setPermissions(List<String> permissions) {
        this.permissions = permissions;
    }

    public boolean hasPermission(String permKey) {
        // Only OWNER / SUPER_ADMIN bypass permission checks
        if (isOwner()) return true;
        if (permKey == null || permKey.isEmpty()) return false;
        if (permissions == null || permissions.isEmpty()) return false;
        for (String p : permissions) {
            if (p == null) continue;
            String x = p.trim();
            if (x.equalsIgnoreCase("all") || x.equals("*") || x.equalsIgnoreCase("ALL_PERMISSIONS")) {
                return true;
            }
            if (x.equals(permKey)) return true;
        }
        return false;
    }

    public String getCategoryScope() {
        return categoryScope != null ? categoryScope : "ALL";
    }

    public void setCategoryScope(String categoryScope) {
        this.categoryScope = categoryScope;
    }

    public boolean isAllCategoriesScope() {
        return "ALL".equalsIgnoreCase(getCategoryScope()) || isOwner();
    }

    public List<String> getAssignedCategories() {
        return assignedCategories != null ? assignedCategories : new ArrayList<>();
    }

    public void setAssignedCategories(List<String> assignedCategories) {
        this.assignedCategories = assignedCategories;
    }

    public boolean canManageCategory(String categoryId) {
        if (isAllCategoriesScope()) return true;
        return assignedCategories != null && assignedCategories.contains(categoryId);
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}
