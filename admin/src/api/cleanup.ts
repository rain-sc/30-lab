// 資料清理（SUPER_ADMIN；docs/admin.md「資料清理」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AdminCleanup = components["schemas"]["AdminCleanupResponse"];
export type CleanupConfigBody = Omit<AdminCleanup["config"], "updatedAt" | "updatedBy">;

export const getCleanup = () => request<AdminCleanup>({ method: "GET", url: "/admin/cleanup" });

export const updateCleanup = (body: CleanupConfigBody) =>
  request<AdminCleanup>({ method: "PUT", url: "/admin/cleanup", data: body });

/** 在背景跑，回傳時 running = true；之後輪詢 getCleanup 直到 running = false。已經在跑時是 40907 */
export const runCleanup = () => request<AdminCleanup>({ method: "POST", url: "/admin/cleanup/run" });
