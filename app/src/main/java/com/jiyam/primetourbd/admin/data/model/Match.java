package com.jiyam.primetourbd.admin.data.model;

import com.google.firebase.database.IgnoreExtraProperties;

@IgnoreExtraProperties
public class Match {
    private String id;
    private String categoryId;
    private String categoryName;
    private String title;
    private String matchTime;
    private String status; // "upcoming", "ongoing", "finished"
    private String map;
    private String type;
    private String version = "TPP";
    private double entryFee;
    private double prizePool;
    private double perKill;
    private int maxSlots = 48;
    private int joinedSlots = 0;
    private String winnerPrizeMoney;
    private String extraNote;
    private String roomId;
    private String roomPassword;
    private long createdAt;
    private long matchNo;   // permanent serial given by admin (#37), same as the user app

    // Legacy fields
    private String scheduleTime;
    private double totalPrize;
    private int totalSlots = 48;
    private int joinedCount = 0;

    public Match() {}

    public long getMatchNo() { return matchNo; }
    public void setMatchNo(long matchNo) { this.matchNo = matchNo; }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCategoryId() { return categoryId != null ? categoryId : ""; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }

    public String getCategoryName() { return categoryName != null ? categoryName : ""; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public String getTitle() { return title != null && !title.trim().isEmpty() ? title : "Match Title"; }
    public void setTitle(String title) { this.title = title; }

    public String getMatchTime() {
        if (matchTime != null && !matchTime.trim().isEmpty()) return matchTime;
        if (scheduleTime != null && !scheduleTime.trim().isEmpty()) return scheduleTime;
        return "TBA";
    }
    public void setMatchTime(String matchTime) {
        this.matchTime = matchTime;
        this.scheduleTime = matchTime;
    }

    public String getScheduleTime() { return getMatchTime(); }
    public void setScheduleTime(String scheduleTime) { setMatchTime(scheduleTime); }

    public String getStatus() {
        if (status == null || status.trim().isEmpty()) return "upcoming";
        return status.toLowerCase();
    }
    public void setStatus(String status) { this.status = status; }

    public String getMap() { return map != null ? map : "Bermuda"; }
    public void setMap(String map) { this.map = map; }

    public String getType() { return type != null ? type : "Solo"; }
    public void setType(String type) { this.type = type; }

    public String getVersion() { return version != null ? version : "TPP"; }
    public void setVersion(String version) { this.version = version; }

    public double getEntryFee() { return entryFee; }
    public void setEntryFee(double entryFee) { this.entryFee = entryFee; }

    public double getPrizePool() {
        if (prizePool > 0) return prizePool;
        return totalPrize;
    }
    public void setPrizePool(double prizePool) {
        this.prizePool = prizePool;
        this.totalPrize = prizePool;
    }

    public double getTotalPrize() { return getPrizePool(); }
    public void setTotalPrize(double totalPrize) { setPrizePool(totalPrize); }

    public double getPerKill() { return perKill; }
    public void setPerKill(double perKill) { this.perKill = perKill; }

    public int getMaxSlots() {
        if (maxSlots > 0) return maxSlots;
        if (totalSlots > 0) return totalSlots;
        return 48;
    }
    public void setMaxSlots(int maxSlots) {
        this.maxSlots = maxSlots;
        this.totalSlots = maxSlots;
    }

    public int getTotalSlots() { return getMaxSlots(); }
    public void setTotalSlots(int totalSlots) { setMaxSlots(totalSlots); }

    public int getJoinedSlots() {
        if (joinedSlots > 0) return joinedSlots;
        return joinedCount;
    }
    public void setJoinedSlots(int joinedSlots) {
        this.joinedSlots = joinedSlots;
        this.joinedCount = joinedSlots;
    }

    public int getJoinedCount() { return getJoinedSlots(); }
    public void setJoinedCount(int joinedCount) { setJoinedSlots(joinedCount); }

    public String getWinnerPrizeMoney() { return winnerPrizeMoney != null ? winnerPrizeMoney : ""; }
    public void setWinnerPrizeMoney(String winnerPrizeMoney) { this.winnerPrizeMoney = winnerPrizeMoney; }

    public String getExtraNote() { return extraNote != null ? extraNote : ""; }
    public void setExtraNote(String extraNote) { this.extraNote = extraNote; }

    public String getRoomId() { return roomId != null ? roomId : ""; }
    public void setRoomId(String roomId) { this.roomId = roomId; }

    public String getRoomPassword() { return roomPassword != null ? roomPassword : ""; }
    public void setRoomPassword(String roomPassword) { this.roomPassword = roomPassword; }

    public String getCategory() { return getCategoryId(); }
    public void setCategory(String category) { setCategoryId(category); }

    public double getFee() { return getEntryFee(); }
    public void setFee(double fee) { setEntryFee(fee); }

    public double getPrize() { return getPrizePool(); }
    public void setPrize(double prize) { setPrizePool(prize); }

    public int getSlots() { return getMaxSlots(); }
    public void setSlots(int slots) { setMaxSlots(slots); }

    public int getJoined() { return getJoinedSlots(); }
    public void setJoined(int joined) { setJoinedSlots(joined); }

    public String getTime() { return getMatchTime(); }
    public void setTime(String time) { setMatchTime(time); }

    public String getDateTime() { return getMatchTime(); }
    public void setDateTime(String dateTime) { setMatchTime(dateTime); }

    public double getEntry() { return getEntryFee(); }
    public void setEntry(double entry) { setEntryFee(entry); }

    public double getTotal_prize() { return getPrizePool(); }
    public void setTotal_prize(double tp) { setPrizePool(tp); }

    public int getTotal() { return getMaxSlots(); }
    public void setTotal(int total) { setMaxSlots(total); }

    public String getRoom_id() { return getRoomId(); }
    public void setRoom_id(String roomId) { setRoomId(roomId); }

    public String getRoom_pass() { return getRoomPassword(); }
    public void setRoom_pass(String roomPass) { setRoomPassword(roomPass); }

    public String getNote() { return getExtraNote(); }
    public void setNote(String note) { setExtraNote(note); }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
