// 指定開獎號碼（只有本機 / 測試環境；線上這組 API 不存在，回 40400）
import type { components } from "@/types/api";
import { request } from "./http";

export type DrawOverrides = components["schemas"]["OverridesResponse"];
export type DrawOverride = components["schemas"]["Override"];

export const listDrawOverrides = () => request<DrawOverrides>({ method: "GET", url: "/admin/draw-overrides" });

export const setDrawOverride = (drawNo: string, numbers: number[], specialNumber: number) =>
  request<DrawOverride>({ method: "PUT", url: `/admin/draw-overrides/${drawNo}`, data: { numbers, specialNumber } });

export const deleteDrawOverride = (drawNo: string) =>
  request<boolean>({ method: "DELETE", url: `/admin/draw-overrides/${drawNo}` });
