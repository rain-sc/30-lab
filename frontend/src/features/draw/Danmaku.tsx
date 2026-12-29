"use client";

import { useEffect, useRef, useState, useSyncExternalStore } from "react";
import { useTranslations } from "next-intl";
import { drawAtOf } from "@/features/draw/schedule";
import { revealedAt } from "@/features/draw/stage/timeline";
import { feedNow } from "@/features/draw/feed";
import type { Tier } from "@/features/betting/api";
import { subscribeWs } from "@/lib/ws/client";
import { cn } from "@/lib/utils";

/** 後端 /topic/feed 推的一則（WebSocket 事件，不在 OpenAPI 裡，型別照 backend FeedEvent） */
type FeedEvent = {
  type: "BET" | "WIN";
  at: string;
  drawNo: string;
  nickname: string;
  betType: "SINGLE" | "MULTIPLE" | "BANKER" | null;
  /** BET：注數；WIN：中了幾注 */
  lines: number;
  /** BET：投注額；WIN：這期的總獎金 */
  amount: number;
  tier: Tier | null;
};

type Item = { id: number; lane: number; event: FeedEvent };

/** 彈幕每秒移動幾 px（寬度不同的容器速度一樣，看起來才一致） */
const SPEED_PX_PER_S = 110;
/** 同一行兩則之間至少隔多久才放下一則（避免疊在一起） */
const LANE_GAP_MS = 2200;
/** 排隊中的最多幾則；太多時丟掉最舊的下注（中獎的保留） */
const MAX_QUEUE = 30;
const STORAGE_KEY = "tl-danmaku";

/** 開關記在 localStorage；沒設定過時，系統開了「減少動態效果」就預設關閉 */
function readEnabled(): "on" | "off" {
  const saved = localStorage.getItem(STORAGE_KEY);
  if (saved === "on" || saved === "off") return saved;
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "off" : "on";
}

// 開關的外部狀態（localStorage）：用 useSyncExternalStore 讀，伺服器渲染時是 null（不顯示，避免 hydration 不一致）
const listeners = new Set<() => void>();
function subscribeEnabled(listener: () => void) {
  listeners.add(listener);
  window.addEventListener("storage", listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener("storage", listener);
  };
}
function writeEnabled(value: "on" | "off") {
  localStorage.setItem(STORAGE_KEY, value);
  listeners.forEach((l) => l());
}

/**
 * 彈幕：其他玩家的下注、中獎，從右往左飄過（疊在開獎舞台上，不擋操作）。
 * - 下注：收到就排隊顯示
 * - 中獎：後端一結算完就推，但開獎動畫還在播；等這期的動畫播完（revealedAt）才放出來，不然會劇透
 * - 可以開關（右上角），記在 localStorage
 * 用 Web Animations API 移動：距離 = 容器寬 + 自己的寬，時間依固定速度算。
 */
/**
 * lanes：幾行；className：彈幕區的位置（absolute，父層要 relative）；toggleClassName：開關的位置
 */
export function Danmaku({
  lanes,
  className,
  toggleClassName = "top-3 right-3",
}: {
  lanes: number;
  className?: string;
  toggleClassName?: string;
}) {
  const t = useTranslations("Danmaku");
  const tt = useTranslations("Tier");
  const setting = useSyncExternalStore(subscribeEnabled, readEnabled, () => null);
  const enabled = setting === null ? null : setting === "on";
  const [items, setItems] = useState<Item[]>([]);
  const containerRef = useRef<HTMLDivElement>(null);
  const queue = useRef<FeedEvent[]>([]);
  const laneFreeAt = useRef<number[]>([]);
  const nextId = useRef(1);

  useEffect(() => {
    if (!enabled) return;
    const timers = new Set<ReturnType<typeof setTimeout>>();
    const enqueue = (event: FeedEvent) => {
      queue.current.push(event);
      if (queue.current.length > MAX_QUEUE) {
        const oldestBet = queue.current.findIndex((e) => e.type === "BET");
        queue.current.splice(oldestBet >= 0 ? oldestBet : 0, 1);
      }
    };
    const stop = subscribeWs("/topic/feed", (body) => {
      const event = body as FeedEvent | null;
      if (!event?.nickname || !event.drawNo) return;
      if (event.type === "WIN") {
        const wait = revealedAt(drawAtOf(event.drawNo)) - feedNow();
        if (wait > 0) {
          const timer = setTimeout(() => {
            timers.delete(timer);
            enqueue(event);
          }, wait);
          timers.add(timer);
          return;
        }
      }
      enqueue(event);
    });

    // 每 300ms 看有沒有空的行可以放下一則（中獎優先）
    laneFreeAt.current = Array.from({ length: lanes }, () => 0);
    const spawner = setInterval(() => {
      if (queue.current.length === 0 || document.hidden) return;
      const now = performance.now();
      const lane = laneFreeAt.current.findIndex((free) => free <= now);
      if (lane < 0) return;
      const winIndex = queue.current.findIndex((e) => e.type === "WIN");
      const [event] = queue.current.splice(winIndex >= 0 ? winIndex : 0, 1);
      laneFreeAt.current[lane] = now + LANE_GAP_MS;
      setItems((list) => [...list, { id: nextId.current++, lane, event }]);
    }, 300);

    return () => {
      stop();
      clearInterval(spawner);
      timers.forEach(clearTimeout);
      queue.current = [];
      setItems([]);
    };
  }, [enabled, lanes]);

  const toggle = () => writeEnabled(enabled ? "off" : "on");

  const remove = (id: number) => setItems((list) => list.filter((i) => i.id !== id));

  const text = (e: FeedEvent) =>
    e.type === "WIN" && e.tier
      ? t("win", { nickname: e.nickname, tier: tt(e.tier), amount: e.amount })
      : t("bet", { nickname: e.nickname, lines: e.lines, amount: e.amount });

  if (enabled === null) return null;

  return (
    <>
      <button
        type="button"
        onClick={toggle}
        aria-pressed={enabled}
        className={cn(
          "absolute z-10 rounded-full border px-2.5 py-0.5 text-xs font-medium backdrop-blur-sm transition-colors",
          enabled ? "border-gold/60 bg-stage/70 text-gold" : "border-line bg-stage/70 text-muted hover:text-fg-soft",
          toggleClassName,
        )}
      >
        {enabled ? t("on") : t("off")}
      </button>
      {enabled && (
        <div ref={containerRef} aria-hidden className={cn("pointer-events-none absolute inset-x-0 overflow-hidden", className)}>
          {items.map((item) => (
            <Bullet key={item.id} item={item} container={containerRef} onDone={remove} text={text(item.event)} />
          ))}
        </div>
      )}
    </>
  );
}

function Bullet({
  item,
  container,
  onDone,
  text,
}: {
  item: Item;
  container: React.RefObject<HTMLDivElement | null>;
  onDone: (id: number) => void;
  text: string;
}) {
  const ref = useRef<HTMLSpanElement>(null);
  const win = item.event.type === "WIN";

  useEffect(() => {
    const el = ref.current;
    const box = container.current;
    if (!el || !box) return;
    const distance = box.clientWidth + el.offsetWidth;
    const animation = el.animate([{ transform: "translateX(0)" }, { transform: `translateX(-${distance}px)` }], {
      duration: (distance / SPEED_PX_PER_S) * 1000,
      easing: "linear",
      fill: "forwards",
    });
    animation.onfinish = () => onDone(item.id);
    return () => animation.cancel();
    // 只在掛載時開始：之後重新渲染不能重來
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <span
      ref={ref}
      style={{ top: `${item.lane * 30}px` }}
      className={cn(
        "absolute left-full rounded-full px-2.5 py-0.5 text-[13px] whitespace-nowrap backdrop-blur-sm",
        win ? "border border-gold/70 bg-stage/80 font-medium text-gold" : "bg-stage/60 text-fg-soft",
      )}
    >
      {text}
    </span>
  );
}
