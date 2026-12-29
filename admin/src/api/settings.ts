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
