package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class Participant {
    private String participantKey;
    private String userId;
    private String ign;
    private String userName;
    private int slotNumber = 0;
    private int kills = 0;
    private double rewardAmount = 0.0;
    private double creditedAmount = 0.0;
    private boolean isPaid = false;
    private long joinedAt;

    public Participant() {}

    public String getParticipantKey() { return participantKey; }
    public void setParticipantKey(String participantKey) { this.participantKey = participantKey; }
    public String getUserId() { return userId != null ? userId : ""; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getIgn() {
        if (ign != null && !ign.trim().isEmpty()) return ign;
        if (userName != null && !userName.trim().isEmpty()) return userName;
        return "Player";
    }
    public void setIgn(String ign) { this.ign = ign; }
    public String getUserName() { return userName != null ? userName : ""; }
    public void setUserName(String userName) { this.userName = userName; }
    public int getSlotNumber() { return slotNumber; }
    public void setSlotNumber(int slotNumber) { this.slotNumber = slotNumber; }
    public int getKills() { return kills; }
    public void setKills(int kills) { this.kills = kills; }
    public double getRewardAmount() { return rewardAmount; }
    public void setRewardAmount(double rewardAmount) { this.rewardAmount = rewardAmount; }
    public double getCreditedAmount() { return creditedAmount; }
    public void setCreditedAmount(double creditedAmount) { this.creditedAmount = creditedAmount; }
    public boolean isPaid() { return isPaid; }
    public void setPaid(boolean paid) { isPaid = paid; }
    public long getJoinedAt() { return joinedAt; }
    public void setJoinedAt(long joinedAt) { this.joinedAt = joinedAt; }
}
