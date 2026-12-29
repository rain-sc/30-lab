// 遊戲設定（看：任何角色；改：SUPER_ADMIN；docs/admin.md「階段 D」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AdminSettings = components["schemas"]["AdminSettingsResponse"];
export type GameSettings = components["schemas"]["GameSettingsResponse"];
export type UpdateSettingsRequest = components["schemas"]["UpdateSettingsRequest"];
export type SettingsPage = components["schemas"]["PageResultGameSettingsResponse"];

export const getSettings = () => request<AdminSettings>({ method: "GET", url: "/admin/settings" });

export const listSettingsHistory = (page: number, size: number) =>
  request<SettingsPage>({ method: "GET", url: "/admin/settings/history", params: { page, size } });

/** 存成新的版本：獎金、下注上限下一期才生效，獎勵立刻生效 */
export const updateSettings = (body: UpdateSettingsRequest) =>
  request<GameSettings>({ method: "PUT", url: "/admin/settings", data: body });

/** 開獎權重存成新版本（其他設定沿用），下一期開始生效、公開在遊戲規則頁；null = 恢復等機率 */
export const updateDrawWeights = (weights: number[] | null) =>
  request<GameSettings>({ method: "PUT", url: "/admin/settings/draw-weights", data: { weights } });
