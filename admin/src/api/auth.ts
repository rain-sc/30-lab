// 管理員登入（docs/admin.md「A2 管理員登入的契約」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AdminResponse = components["schemas"]["AdminResponse"];
export type AdminLoginRequest = components["schemas"]["AdminLoginRequest"];
export type AdminRole = AdminResponse["role"];

export const login = (body: AdminLoginRequest) =>
  request<AdminResponse>({ method: "POST", url: "/admin/auth/login", data: body, handleSessionLost: false });

export const logout = () => request<null>({ method: "POST", url: "/admin/auth/logout", handleSessionLost: false });

/** 查詢目前登入的管理員；沒登入是 40100，由呼叫端自己處理 */
export const me = () => request<AdminResponse>({ method: "GET", url: "/admin/auth/me", handleSessionLost: false });
