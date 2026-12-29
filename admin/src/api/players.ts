// 玩家管理（OPERATOR 以上；docs/admin.md「階段 C」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AdminPlayer = components["schemas"]["AdminPlayerResponse"];
export type AdminPlayerDetail = components["schemas"]["AdminPlayerDetailResponse"];
export type PlayerPage = components["schemas"]["PageResultAdminPlayerResponse"];
export type AdminWalletTransaction = components["schemas"]["AdminWalletTransactionResponse"];
export type WalletTransactionType = AdminWalletTransaction["type"];
export type TransactionPage = components["schemas"]["PageResultAdminWalletTransactionResponse"];
export type AdjustPointsResponse = components["schemas"]["AdjustPointsResponse"];

export const searchPlayers = (params: { keyword?: string; disabled?: boolean; bot?: boolean; page: number; size: number }) =>
  request<PlayerPage>({ method: "GET", url: "/admin/players", params });

export const getPlayer = (id: string) =>
  request<AdminPlayerDetail>({ method: "GET", url: `/admin/players/${encodeURIComponent(id)}` });

/** 停用會同時踢下線 */
export const setPlayerDisabled = (id: string, disabled: boolean) =>
  request<AdminPlayer>({ method: "PATCH", url: `/admin/players/${encodeURIComponent(id)}`, data: { disabled } });

/** 重設密碼並踢下線；kicked = 有沒有踢掉一個登入中的 session */
export const resetPlayerPassword = (id: string, password: string) =>
  request<{ kicked: boolean }>({ method: "POST", url: `/admin/players/${encodeURIComponent(id)}/password`, data: { password } });

export const kickPlayer = (id: string) =>
  request<{ kicked: boolean }>({ method: "POST", url: `/admin/players/${encodeURIComponent(id)}/kick` });

/** requestId：每次開啟調整視窗產生一個，重送同一個只會調整一次（第二次是 40906） */
export const adjustPoints = (id: string, body: { amount: number; reason: string; requestId: string }) =>
  request<AdjustPointsResponse>({ method: "POST", url: `/admin/players/${encodeURIComponent(id)}/adjustments`, data: body });

export const listTransactions = (id: string, page: number, size: number) =>
  request<TransactionPage>({ method: "GET", url: `/admin/players/${encodeURIComponent(id)}/transactions`, params: { page, size } });
