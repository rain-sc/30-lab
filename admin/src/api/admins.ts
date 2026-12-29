// 管理員帳號管理（SUPER_ADMIN；docs/admin.md「A3 角色權限與管理員帳號」）
import type { components } from "@/types/api";
import type { AdminResponse } from "./auth";
import { request } from "./http";

export type CreateAdminRequest = components["schemas"]["CreateAdminRequest"];
export type UpdateAdminRequest = components["schemas"]["UpdateAdminRequest"];
export type AdminPage = components["schemas"]["PageResultAdminResponse"];

export const listAdmins = (page: number, size: number) =>
  request<AdminPage>({ method: "GET", url: "/admin/admins", params: { page, size } });

export const createAdmin = (body: CreateAdminRequest) =>
  request<AdminResponse>({ method: "POST", url: "/admin/admins", data: body });

/** 只改有帶的欄位；改角色、停用、重設密碼會讓對方立刻登出 */
export const updateAdmin = (id: string, body: UpdateAdminRequest) =>
  request<AdminResponse>({ method: "PATCH", url: `/admin/admins/${encodeURIComponent(id)}`, data: body });
