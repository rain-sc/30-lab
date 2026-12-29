package com.thirtylab.system.dto;

/**
 * 推到 /topic/system 的事件：
 * MAINTENANCE（維護模式開關或說明改了，遊戲端重新抓 GET /api/system/status）、
 * ANNOUNCEMENTS（公告有新增 / 修改 / 刪除，遊戲端重新抓 GET /api/announcements）
 */
public record SystemEvent(String type) {
    public static final String TOPIC = "/topic/system";
    public static final SystemEvent MAINTENANCE = new SystemEvent("MAINTENANCE");
    public static final SystemEvent ANNOUNCEMENTS = new SystemEvent("ANNOUNCEMENTS");
}
