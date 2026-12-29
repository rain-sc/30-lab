// 報表（任何角色；docs/admin.md「階段 E」）
import type { components } from "@/types/api";
import { request } from "./http";

export type DailyReport = components["schemas"]["DailyReportResponse"];
export type DailyReportDay = DailyReport["days"][number];
export type DrawReportRow = components["schemas"]["DrawReportRow"];
export type DrawReportPage = components["schemas"]["PageResultDrawReportRow"];

/** from、to：本地日期 yyyy-MM-dd（含頭尾）；tz：瀏覽器時區 */
export const getDailyReport = (from: string, to: string, tz: string, excludeBots = false) =>
  request<DailyReport>({ method: "GET", url: "/admin/reports/daily", params: { from, to, tz, excludeBots } });

export const getDrawReport = (params: { from: string; to: string; tz: string; page: number; size: number }) =>
  request<DrawReportPage>({ method: "GET", url: "/admin/reports/draws", params });
