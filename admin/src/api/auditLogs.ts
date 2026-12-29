// 審計日誌（SUPER_ADMIN，唯讀；docs/admin.md「A4 審計日誌」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AuditLogResponse = components["schemas"]["AuditLogResponse"];
export type AuditAction = AuditLogResponse["action"];
export type AuditLogPage = components["schemas"]["PageResultAuditLogResponse"];

export type AuditLogQuery = {
  action?: AuditAction;
  actorId?: string;
  success?: boolean;
  /** UTC ISO，含 */
  from?: string;
  /** UTC ISO，不含 */
  to?: string;
  page: number;
  size: number;
};

export const searchAuditLogs = (query: AuditLogQuery) =>
  request<AuditLogPage>({ method: "GET", url: "/admin/audit-logs", params: query });
