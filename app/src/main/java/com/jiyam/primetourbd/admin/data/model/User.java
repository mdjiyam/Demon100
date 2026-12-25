package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class User {
    private String uid;
    private String name;
    private String email;
    private String phone;
    private String password;
    private String ptbId;
    private double depositBalance;
    private double winningBalance;
    private double topupBalance;
    private double totalEarnings;
    private String status; // "active", "banned", "deleted"
    private long createdAt;

    public User() {
        // Default constructor required for calls to DataSnapshot.getValue(User.class)
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getName() {
        return name != null && !name.trim().isEmpty() ? name : "Unknown User";
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email != null ? email : "No Email";
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone != null ? phone : "N/A";
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getPassword() {
        return password != null ? password : "N/A";
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getPtbId() {
        if (ptbId != null && !ptbId.isEmpty()) return ptbId;
        return numericIdFromUid(uid);
    }

    /** Stable 5-digit numeric PTB ID derived from the uid (same uid -> same number). */
    public static String numericIdFromUid(String uid) {
        if (uid == null || uid.isEmpty()) return "N/A";
        long h = 7;
        for (int i = 0; i < uid.length(); i++) h = (h * 31 + uid.charAt(i)) & 0x7fffffffL;
        return String.format(java.util.Locale.US, "%05d", 10000 + (h % 90000));
    }

    public void setPtbId(String ptbId) {
        this.ptbId = ptbId;
    }

    public double getDepositBalance() {
        return depositBalance;
    }

    public void setDepositBalance(double depositBalance) {
        this.depositBalance = depositBalance;
    }

    public double getWinningBalance() {
        return winningBalance;
    }

    public void setWinningBalance(double winningBalance) {
        this.winningBalance = winningBalance;
    }

    public double getTopupBalance() {
        return topupBalance;
    }

    public void setTopupBalance(double topupBalance) {
        this.topupBalance = topupBalance;
    }

    public String getStatus() {
        if (status == null || status.trim().isEmpty()) {
            return "active";
        }
        return status.toLowerCase();
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getId() { return getUid(); }
    public void setId(String id) { setUid(id); }

    public String getUsername() { return getName(); }
    public void setUsername(String username) { setName(username); }

    public String getDisplayName() { return getName(); }
    public void setDisplayName(String displayName) { setName(displayName); }

    public String getPhoneNumber() { return getPhone(); }
    public void setPhoneNumber(String phoneNumber) { setPhone(phoneNumber); }

    public double getTotalEarnings() { return totalEarnings; }
    public void setTotalEarnings(double v) { this.totalEarnings = v; }

    public double getBalance() { return getDepositBalance() + getWinningBalance() + getTopupBalance(); }
    public void setBalance(double balance) { setDepositBalance(balance); }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
