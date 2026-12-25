package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class WithdrawRequest {
    private String id;
    private String userId;
    private String userName;
    private String userEmail;
    private String userPhone;
    private double amount = 0.0;
    private String method; // bKash, Nagad, Rocket
    private String number; // receiver mobile number
    private String status; // "pending", "approved", "rejected"
    private String date; // formatted date text e.g. "15 Oct 2026, 05:20 PM"
    private long timestamp;

    // Local-only (looked up from the users collection, not stored on the request)
    private String ptbId;
    public String getPtbId() { return ptbId != null ? ptbId : ""; }
    public void setPtbId(String ptbId) { this.ptbId = ptbId; }

    public WithdrawRequest() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId != null ? userId : ""; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getUserName() { return userName != null && !userName.trim().isEmpty() ? userName : "User"; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getUserEmail() { return userEmail != null ? userEmail : ""; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public String getUserPhone() { return userPhone != null ? userPhone : ""; }
    public void setUserPhone(String userPhone) { this.userPhone = userPhone; }

    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }

    public String getMethod() { return method != null && !method.trim().isEmpty() ? method : "bKash"; }
    public void setMethod(String method) { this.method = method; }

    public String getNumber() { return number != null ? number : "N/A"; }
    public void setNumber(String number) { this.number = number; }

    public String getStatus() {
        if (status == null || status.trim().isEmpty()) return "pending";
        return status.toLowerCase();
    }
    public void setStatus(String status) { this.status = status; }

    public String getDate() { return date != null ? date : "Just now"; }
    public void setDate(String date) { this.date = date; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
}
