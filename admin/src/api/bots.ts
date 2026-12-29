// 機器人玩家（SUPER_ADMIN；docs/admin.md「機器人玩家」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AdminBots = components["schemas"]["AdminBotResponse"];
export type BotEvent = components["schemas"]["BotEvent"];
export type BotEventType = BotEvent["type"];

export const getBots = () => request<AdminBots>({ method: "GET", url: "/admin/bots" });

/** 後端每秒讀一次設定，最晚 1 秒生效；停止時還沒送出的下注會取消 */
export const updateBots = (body: { enabled: boolean; count: number }) =>
  request<AdminBots>({ method: "PUT", url: "/admin/bots", data: body });
