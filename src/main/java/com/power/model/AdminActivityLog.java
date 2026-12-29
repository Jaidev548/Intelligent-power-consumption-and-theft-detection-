package com.power.model;

import java.sql.Timestamp;

public class AdminActivityLog {
    private int id;
    private Integer adminUserId;
    private String adminName;
    private String actionType;
    private String targetEntity;
    private String details;
    private Timestamp createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public Integer getAdminUserId() { return adminUserId; }
    public void setAdminUserId(Integer adminUserId) { this.adminUserId = adminUserId; }

    public String getAdminName() { return adminName; }
    public void setAdminName(String adminName) { this.adminName = adminName; }

    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }

    public String getTargetEntity() { return targetEntity; }
    public void setTargetEntity(String targetEntity) { this.targetEntity = targetEntity; }

    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
