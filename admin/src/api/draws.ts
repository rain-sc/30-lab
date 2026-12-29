// 期數監控（任何角色，唯讀；docs/admin.md「階段 B」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AdminDraw = components["schemas"]["AdminDrawResponse"];
export type AdminDrawDetail = components["schemas"]["AdminDrawDetailResponse"];
export type DrawStatus = AdminDraw["status"];
export type DrawPage = components["schemas"]["PageResultAdminDrawResponse"];

export const listDraws = (params: { status?: DrawStatus; page: number; size: number }) =>
  request<DrawPage>({ method: "GET", url: "/admin/draws", params });

export const getDraw = (drawNo: string) =>
  request<AdminDrawDetail>({ method: "GET", url: `/admin/draws/${encodeURIComponent(drawNo)}` });
