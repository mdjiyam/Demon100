package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class TopupOrder {
    private String id;
    private String userId;
    private String userName;
    private String playerUid; // Free Fire Player UID
    private String packageName;
    private int diamonds = 0;
    private double amount = 0.0;
    private String categoryName;
    private String status; // "pending", "approved", "rejected"
    private String date;
    private long timestamp;

    public TopupOrder() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId != null ? userId : ""; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getUserName() { return userName != null && !userName.trim().isEmpty() ? userName : "User"; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getPlayerUid() { return playerUid != null ? playerUid : "N/A"; }
    public void setPlayerUid(String playerUid) { this.playerUid = playerUid; }

    public String getPackageName() { return packageName != null ? packageName : "Diamond Pack"; }
    public void setPackageName(String packageName) { this.packageName = packageName; }

    public int getDiamonds() { return diamonds; }
    public void setDiamonds(int diamonds) { this.diamonds = diamonds; }

    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }

    public String getCategoryName() { return categoryName != null ? categoryName : "Top-up"; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public String getStatus() {
        if (status == null || status.trim().isEmpty()) return "pending";
        return status.toLowerCase();
    }
    public void setStatus(String status) { this.status = status; }

    public String getDate() { return date != null && !date.isEmpty() ? date : "—"; }
    public void setDate(String date) { this.date = date; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
}
