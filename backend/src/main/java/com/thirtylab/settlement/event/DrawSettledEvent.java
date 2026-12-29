package com.thirtylab.settlement.event;

/** 一期結算完成（判獎、派彩都做完）時發出的 Spring 應用程式事件 */
public record DrawSettledEvent(String drawNo) {
}
