// 儀表板（任何角色；docs/admin.md「階段 B」）
import type { components } from "@/types/api";
import { request } from "./http";

export type DashboardSummary = components["schemas"]["DashboardSummaryResponse"];
export type DashboardTrend = components["schemas"]["DashboardTrendResponse"];
export type DashboardDay = DashboardTrend["days"][number];
export type BetTypeStat = DashboardSummary["betTypes"][number];

/** from 含、to 不含，都是 UTC ISO */
export const getSummary = (from: string, to: string, excludeBots = false) =>
  request<DashboardSummary>({ method: "GET", url: "/admin/dashboard/summary", params: { from, to, excludeBots } });

/** tz：瀏覽器的時區，後端依它分天 */
export const getTrend = (days: number, tz: string, excludeBots = false) =>
  request<DashboardTrend>({ method: "GET", url: "/admin/dashboard/trend", params: { days, tz, excludeBots } });
