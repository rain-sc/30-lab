package com.thirtylab.feed.service;

import com.thirtylab.account.service.UserService;
import com.thirtylab.betting.event.TicketPlacedEvent;
import com.thirtylab.feed.dto.FeedEvent;
import com.thirtylab.settlement.event.DrawSettledEvent;
import com.thirtylab.stats.dto.DrawWinner;
import com.thirtylab.stats.service.DrawWinnersService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 彈幕：把「下注成功」「一期結算完」轉成 /topic/feed 的推播。
 *
 * <p>類比前端：像 EventEmitter 的 listener。下注、結算的程式只負責 publishEvent，不知道有彈幕這件事；
 * 拿掉這個類別，彈幕就沒了，其他功能不受影響。
 *
 * <p>@EventListener 預設是同步的（在發事件的那條執行緒、同一個呼叫裡跑），所以這裡任何例外都要自己接住：
 * 彈幕失敗不能讓下注或結算跟著失敗。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeedPublisher {

    /** 一期最多推幾則中獎（依獎金由高到低）；中獎的人很多時，彈幕也看不完 */
    static final int MAX_WINS = 20;

    private final SimpMessagingTemplate messagingTemplate;
    private final UserService userService;
    private final DrawWinnersService drawWinnersService;

    @EventListener
    public void onTicketPlaced(TicketPlacedEvent e) {
        try {
            String nickname = userService.nicknames(List.of(e.userId())).get(e.userId());
            if (nickname == null) {
                return;
            }
            send(new FeedEvent(FeedEvent.Type.BET, e.at(), e.drawNo(), nickname, e.betType(), e.lines(), e.cost(), null));
        } catch (RuntimeException ex) {
            log.warn("下注彈幕推播失敗 {}", e.ticketId(), ex);
        }
    }

    @EventListener
    public void onDrawSettled(DrawSettledEvent e) {
        try {
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            // 中獎名單已經依獎金由高到低排好（同一個人多注合併成一筆）
            List<DrawWinner> winners = drawWinnersService.winners(e.drawNo(), null).winners();
            for (DrawWinner w : winners.stream().limit(MAX_WINS).toList()) {
                send(new FeedEvent(FeedEvent.Type.WIN, now, e.drawNo(), w.nickname(), null, w.winningLines(), w.payout(), w.bestTier()));
            }
        } catch (RuntimeException ex) {
            log.warn("中獎彈幕推播失敗 {}", e.drawNo(), ex);
        }
    }

    private void send(FeedEvent event) {
        messagingTemplate.convertAndSend(FeedEvent.TOPIC, event);
    }
}
