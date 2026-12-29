package com.thirtylab.betting.event;

import com.thirtylab.betting.model.BetType;

import java.time.Instant;

/**
 * 下注成功（已扣積分、交易已提交）時發出的 Spring 應用程式事件。
 * 只有新的注單會發；同一個 idempotencyKey 重送回原本那張時不發。
 * 誰要用就自己 @EventListener（例如彈幕 feed 模組），下注的程式不用知道有誰在聽。
 */
public record TicketPlacedEvent(String ticketId, String userId, String drawNo, BetType betType, int lines, long cost, Instant at) {
}
