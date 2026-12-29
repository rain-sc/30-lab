package com.thirtylab.bots.service;

import com.thirtylab.account.model.User;
import com.thirtylab.account.service.AuthService;
import com.thirtylab.account.service.UserService;
import com.thirtylab.betting.dto.PlaceBetRequest;
import com.thirtylab.betting.dto.PlaceBetResponse;
import com.thirtylab.betting.service.BettingService;
import com.thirtylab.bots.dto.BotEvent;
import com.thirtylab.settings.model.BettingLimits;
import com.thirtylab.bots.dto.BotEvent.Type;
import com.thirtylab.bots.dto.BotStatus;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.service.DrawService;
import com.thirtylab.draw.service.DrawSlot;
import com.thirtylab.wallet.service.DailyBonusService;
import com.thirtylab.wallet.service.WalletService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * 機器人的邏輯（行為照 tools/bot-players/bots.mjs）。不管執行緒：由 BotRunner 每秒呼叫 {@link #tick}，測試直接呼叫並傳入時間。
 *
 * <ul>
 *   <li>新的一期開放時，決定這期誰要下注（依玩家類型的機率），下注時間隨機分散在「開放後 3 秒 ～ 截止前 5 秒」</li>
 *   <li>時間到就下注：注數照玩家類型隨機，積分不夠就少下，超過這期的單式上限就照上限</li>
 *   <li>跨 UTC 日時，所有機器人簽到一次</li>
 * </ul>
 * 機器人直接呼叫 Service 下注（不經過 HTTP、不登入），跟玩家一樣受維護模式、截止時間、下注上限、餘額限制。
 * 狀態都在記憶體：只適合單台後端（多台時每台都會跑一份）。
 */
@Slf4j
@Service
public class BotEngine {

    private static final Duration START_DELAY = Duration.ofSeconds(3);
    private static final Duration END_MARGIN = Duration.ofSeconds(5);
    private static final int MAX_EVENTS = 200;
    private static final int PICK = 6;

    private final AuthService authService;
    private final UserService userService;
    private final WalletService walletService;
    private final DailyBonusService dailyBonusService;
    private final BettingService bettingService;
    private final DrawService drawService;
    private final GameProperties gameProperties;
    private final Random random;

    private final List<Bot> roster = new ArrayList<>();
    private final PriorityQueue<PlannedBet> queue = new PriorityQueue<>(Comparator.comparing(PlannedBet::at));
    private final Deque<BotEvent> events = new ArrayDeque<>();
    private String plannedDrawNo;
    private Progress progress;
    private LocalDate bonusDay;
    private Instant lastTickAt;

    private record Bot(BotProfile profile, String userId) {
    }

    private record PlannedBet(Instant at, Bot bot, String drawNo) {
    }

    /** 這一期的進度（可變，只在 synchronized 裡改） */
    private static final class Progress {
        final String drawNo;
        final int planned;
        int pending;
        int placed;
        int skipped;
        int failed;
        long lines;
        long amount;

        Progress(String drawNo, int planned) {
            this.drawNo = drawNo;
            this.planned = planned;
            this.pending = planned;
        }
    }

    /** 有兩個建構子時，Spring 要靠 @Autowired 知道用哪一個 */
    @Autowired
    public BotEngine(AuthService authService, UserService userService, WalletService walletService,
                     DailyBonusService dailyBonusService, BettingService bettingService, DrawService drawService,
                     GameProperties gameProperties) {
        this(authService, userService, walletService, dailyBonusService, bettingService, drawService, gameProperties, new Random());
    }

    /** 測試用：傳固定種子的 Random，結果可以重現 */
    BotEngine(AuthService authService, UserService userService, WalletService walletService,
              DailyBonusService dailyBonusService, BettingService bettingService, DrawService drawService,
              GameProperties gameProperties, Random random) {
        this.authService = authService;
        this.userService = userService;
        this.walletService = walletService;
        this.dailyBonusService = dailyBonusService;
        this.bettingService = bettingService;
        this.drawService = drawService;
        this.gameProperties = gameProperties;
        this.random = random;
    }

    public synchronized void tick(Instant now, boolean enabled, int count) {
        lastTickAt = now;
        if (!enabled) {
            stopIfRunning(now);
            return;
        }
        ensureRoster(now, count);
        claimDailyBonusesIfNewDay(now);

        DrawSlot slot = drawService.slotAt(now);
        if (!slot.drawNo().equals(plannedDrawNo)) {
            plan(slot, now);
        }
        runDue(now);
    }

    public synchronized BotStatus status(Instant now) {
        boolean alive = lastTickAt != null && Duration.between(lastTickAt, now).compareTo(Duration.ofSeconds(5)) <= 0;
        BotStatus.DrawProgress current = progress == null ? null : new BotStatus.DrawProgress(progress.drawNo,
                progress.planned, progress.pending, progress.placed, progress.skipped, progress.failed, progress.lines, progress.amount);
        return new BotStatus(alive, lastTickAt, roster.size(), current, List.copyOf(events));
    }

    // ===== 帳號 =====

    /** 數量改了就重建：bot_001 ～ bot_{count}，沒有的帳號建起來（舊腳本建的沿用） */
    private void ensureRoster(Instant now, int count) {
        if (roster.size() == count) {
            return;
        }
        if (roster.size() > count) {
            roster.subList(count, roster.size()).clear();
            // 被拿掉的機器人，還沒送出的下注也取消
            Set<String> kept = new HashSet<>(roster.stream().map(Bot::userId).toList());
            queue.removeIf(p -> !kept.contains(p.bot().userId()));
        } else {
            int maxNumber = gameProperties.maxNumber();
            for (int i = roster.size() + 1; i <= count; i++) {
                BotProfile profile = BotProfile.of(i, maxNumber);
                roster.add(new Bot(profile, authService.ensureBotAccount(profile.username(), profile.nickname())));
            }
        }
        event(now, Type.ROSTER, null, null, null, null, roster.size(), null);
    }

    private void claimDailyBonusesIfNewDay(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        if (today.equals(bonusDay)) {
            return;
        }
        bonusDay = today;
        int claimed = 0;
        for (Bot bot : roster) {
            try {
                dailyBonusService.claim(bot.userId(), now);
                claimed++;
            } catch (BusinessException e) {
                // 今天已經領過（重啟後再跑一次）：正常
            } catch (RuntimeException e) {
                log.warn("機器人 {} 簽到失敗", bot.profile().username(), e);
            }
        }
        event(now, Type.DAILY_BONUS, null, null, null, null, claimed, null);
    }

    // ===== 下注 =====

    private void plan(DrawSlot slot, Instant now) {
        plannedDrawNo = slot.drawNo();
        queue.clear();
        Instant earliest = now.plus(START_DELAY);
        Instant latest = slot.closeAt().minus(END_MARGIN);
        if (!latest.isAfter(earliest)) {
            progress = new Progress(slot.drawNo(), 0);
            event(now, Type.DRAW_TOO_LATE, slot.drawNo(), null, null, null, null, null);
            return;
        }
        long window = Duration.between(earliest, latest).toMillis();
        int planned = 0;
        for (Bot bot : roster) {
            if (random.nextDouble() < bot.profile().persona().playChance) {
                queue.add(new PlannedBet(earliest.plusMillis((long) (random.nextDouble() * window)), bot, slot.drawNo()));
                planned++;
            }
        }
        progress = new Progress(slot.drawNo(), planned);
        event(now, Type.DRAW_PLANNED, slot.drawNo(), null, null, null, planned, null);
    }

    private void runDue(Instant now) {
        if (queue.isEmpty() || queue.peek().at().isAfter(now)) {
            return;
        }
        // 這一批要下注的人裡，被後台停用的跳過（停用的帳號不該再下注）
        List<PlannedBet> due = new ArrayList<>();
        while (!queue.isEmpty() && !queue.peek().at().isAfter(now)) {
            due.add(queue.poll());
        }
        Map<String, User> users = userService.byIds(due.stream().map(p -> p.bot().userId()).toList());
        for (PlannedBet bet : due) {
            User user = users.get(bet.bot().userId());
            if (user == null || user.isDisabled()) {
                skip(now, bet, Type.SKIP_DISABLED, null);
            } else {
                placeBet(now, bet);
            }
            if (--progress.pending == 0) {
                event(now, Type.DRAW_DONE, progress.drawNo, null, progress.lines, progress.amount, progress.placed, null);
            }
        }
    }

    private void placeBet(Instant now, PlannedBet bet) {
        Bot bot = bet.bot();
        BotProfile.Persona persona = bot.profile().persona();
        int wanted = persona.minLines + random.nextInt(persona.maxLines - persona.minLines + 1);
        long balance = walletService.balance(bot.userId()).balance();
        BettingLimits limits = drawService.settingsFor(bet.drawNo()).getBetting();
        long affordable = balance / gameProperties.pointsPerBet();
        String key = UUID.randomUUID().toString();
        // 先依玩家類型抽玩法；複式、膽拖湊不出來（積分不夠最小的組合）就改下單式
        double r = random.nextDouble();
        PlaceBetRequest req = null;
        if (r < persona.multipleChance) {
            req = multiple(bet.drawNo(), key, bot.profile(), wanted, affordable, limits);
        } else if (r < persona.multipleChance + persona.bankerChance) {
            req = banker(bet.drawNo(), key, bot.profile(), wanted, affordable, limits);
        }
        if (req == null) {
            int count = (int) Math.min(Math.min(wanted, affordable), limits.maxLines());
            if (count < 1) {
                skip(now, bet, Type.SKIP_BALANCE, balance);
                return;
            }
            req = PlaceBetRequest.single(bet.drawNo(), key, IntStream.range(0, count).mapToObj(i -> pickLine(bot.profile())).toList());
        }
        try {
            PlaceBetResponse res = bettingService.place(bot.userId(), req, now);
            long lines = res.ticket().lines().size();
            progress.placed++;
            progress.lines += lines;
            progress.amount += res.ticket().cost();
            events.addFirst(new BotEvent(now, Type.BET, bet.drawNo(), bot.profile().username(), bot.profile().nickname(),
                    lines, res.ticket().cost(), res.balance(), null, null, res.ticket().betType()));
            trimEvents();
        } catch (BusinessException e) {
            ErrorCode code = e.getErrorCode();
            switch (code) {
                case INSUFFICIENT_POINTS -> skip(now, bet, Type.SKIP_BALANCE, balance);
                case BETTING_CLOSED -> skip(now, bet, Type.SKIP_CLOSED, null);
                case MAINTENANCE -> skip(now, bet, Type.SKIP_MAINTENANCE, null);
                default -> fail(now, bet, code.getCode());
            }
        } catch (RuntimeException e) {
            log.warn("機器人 {} 下注失敗", bot.profile().username(), e);
            fail(now, bet, ErrorCode.INTERNAL_ERROR.getCode());
        }
    }

    /**
     * 複式：選 n 個號碼（7 ～ 上限），展開 C(n, 6) 注。取「不超過想下的注數、積分夠、不超過上限」裡最大的 n；
     * 最小的 7 個號碼（7 注）都下不起就回 null（改下單式）。想下的注數少於 7 時還是下 7 個號碼。
     */
    PlaceBetRequest multiple(String drawNo, String key, BotProfile profile, int wanted, long affordable, BettingLimits limits) {
        int maxN = Math.min(limits.maxMultipleNumbers(), poolSize(profile));
        int best = 0;
        for (int n = PICK + 1; n <= maxN; n++) {
            long lines = choose(n, PICK);
            if (lines > affordable || (n > PICK + 1 && lines > wanted)) {
                break;
            }
            best = n;
        }
        if (best == 0) {
            return null;
        }
        return PlaceBetRequest.multiple(drawNo, key, pickNumbers(profile, best).stream().sorted().toList());
    }

    /**
     * 膽拖：膽 1～4 個、拖 m 個（膽 + 拖 至少 7 個），展開 C(m, 6 − 膽) 注。跟複式一樣取不超過想下的注數、積分、上限裡最大的 m；
     * 幸運號碼型的膽會優先用幸運號碼。最小的組合都下不起就回 null。
     */
    PlaceBetRequest banker(String drawNo, String key, BotProfile profile, int wanted, long affordable, BettingLimits limits) {
        int bankers = 1 + random.nextInt(4);
        int k = PICK - bankers;
        int maxLegs = poolSize(profile) - bankers;
        int best = 0;
        for (int m = PICK + 1 - bankers; m <= maxLegs; m++) {
            long lines = choose(m, k);
            if (lines > affordable || lines > limits.maxBankerLines() || (m > PICK + 1 - bankers && lines > wanted)) {
                break;
            }
            best = m;
        }
        if (best == 0) {
            return null;
        }
        // pickNumbers 的前面是幸運號碼（幸運型），其他類型本來就是亂序：前 bankers 個當膽
        List<Integer> picked = pickNumbers(profile, bankers + best);
        return PlaceBetRequest.banker(drawNo, key, picked.subList(0, bankers).stream().sorted().toList(),
                picked.subList(bankers, picked.size()).stream().sorted().toList());
    }

    /** 選一注 6 個號碼（由小到大） */
    List<Integer> pickLine(BotProfile profile) {
        return pickNumbers(profile, PICK).stream().sorted().toList();
    }

    /** 依選號習慣選 count 個不重複的號碼（沒排序；幸運型的幸運號碼在前面） */
    private List<Integer> pickNumbers(BotProfile profile, int count) {
        int maxNumber = gameProperties.maxNumber();
        return switch (profile.style()) {
            case LUCKY -> {
                // 幸運號碼留 3~4 個，其他從剩下的號碼隨機補
                List<Integer> keep = shuffled(new ArrayList<>(profile.luckyNumbers())).subList(0, Math.min(count, 3 + random.nextInt(2)));
                List<Integer> rest = shuffled(new ArrayList<>(IntStream.rangeClosed(1, maxNumber).boxed()
                        .filter(n -> !keep.contains(n)).toList()));
                List<Integer> picked = new ArrayList<>(keep);
                picked.addAll(rest.subList(0, count - keep.size()));
                yield picked;
            }
            // 只選 1~31（生日、紀念日）；球數比 31 少就到最大號碼
            case BIRTHDAY -> new ArrayList<>(shuffled(range(Math.min(31, maxNumber))).subList(0, count));
            case RANDOM -> new ArrayList<>(shuffled(range(maxNumber)).subList(0, count));
        };
    }

    /** 這種選號習慣能選的號碼有幾個 */
    private int poolSize(BotProfile profile) {
        int maxNumber = gameProperties.maxNumber();
        return profile.style() == BotProfile.Style.BIRTHDAY ? Math.min(31, maxNumber) : maxNumber;
    }

    /** C(n, k) */
    static long choose(int n, int k) {
        long result = 1;
        for (int i = 1; i <= k; i++) {
            result = result * (n - k + i) / i;
        }
        return result;
    }

    private void stopIfRunning(Instant now) {
        if (plannedDrawNo == null && queue.isEmpty()) {
            return;
        }
        queue.clear();
        plannedDrawNo = null;
        progress = null;
        event(now, Type.STOPPED, null, null, null, null, null, null);
    }

    private void skip(Instant now, PlannedBet bet, Type type, Long balance) {
        progress.skipped++;
        event(now, type, bet.drawNo(), bet.bot(), null, null, null, balance);
    }

    private void fail(Instant now, PlannedBet bet, int errorCode) {
        progress.failed++;
        events.addFirst(new BotEvent(now, Type.FAIL, bet.drawNo(), bet.bot().profile().username(),
                bet.bot().profile().nickname(), null, null, null, null, errorCode, null));
        trimEvents();
    }

    private void event(Instant now, Type type, String drawNo, Bot bot, Long lines, Long amount, Integer count, Long balance) {
        events.addFirst(new BotEvent(now, type, drawNo, bot == null ? null : bot.profile().username(),
                bot == null ? null : bot.profile().nickname(), lines, amount, balance, count, null, null));
        trimEvents();
    }

    private void trimEvents() {
        while (events.size() > MAX_EVENTS) {
            events.removeLast();
        }
    }

    private List<Integer> shuffled(List<Integer> list) {
        java.util.Collections.shuffle(list, random);
        return list;
    }

    private static List<Integer> range(int max) {
        return new ArrayList<>(IntStream.rangeClosed(1, max).boxed().toList());
    }
}
