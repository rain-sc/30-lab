package com.thirtylab.betting.dto;

/** 某一期的注單加總；payout 是已判獎的獎金（含還沒派彩的 WON） */
public record DrawTicketStat(String drawNo, long tickets, long lines, long betAmount, long payout) {

    public static DrawTicketStat empty(String drawNo) {
        return new DrawTicketStat(drawNo, 0, 0, 0, 0);
    }
}
