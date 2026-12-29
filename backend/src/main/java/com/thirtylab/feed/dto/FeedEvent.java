package com.thirtylab.feed.dto;

import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.PrizeTier;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * 彈幕：推到 /topic/feed 的一則（不存資料庫）。只放公開的資訊（暱稱本來就公開在排行榜），
 * 不放帳號、使用者 id、選的號碼。
 *
 * <ul>
 *   <li>BET：有人下注了（betType、lines、amount = 投注額）</li>
 *   <li>WIN：這期結算完，有人中獎（tier = 最高獎級、lines = 中了幾注、amount = 這期的總獎金）。
 *       後端一結算完就推，但遊戲端的開獎動畫還在播，<b>前端要等這期的動畫播完才顯示</b>，不然會劇透</li>
 * </ul>
 */
public record FeedEvent(
        @Schema(requiredMode = REQUIRED) Type type,
        @Schema(requiredMode = REQUIRED) Instant at,
        @Schema(requiredMode = REQUIRED) String drawNo,
        @Schema(description = "暱稱", requiredMode = REQUIRED) String nickname,
        @Schema(description = "BET：玩法", requiredMode = NOT_REQUIRED, nullable = true) BetType betType,
        @Schema(description = "BET：注數；WIN：中了幾注", requiredMode = REQUIRED) int lines,
        @Schema(description = "BET：投注額；WIN：這期的總獎金", requiredMode = REQUIRED) long amount,
        @Schema(description = "WIN：最高獎級", requiredMode = NOT_REQUIRED, nullable = true) PrizeTier tier) {

    public static final String TOPIC = "/topic/feed";

    public enum Type { BET, WIN }
}
