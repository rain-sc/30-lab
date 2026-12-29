// 注單查詢（OPERATOR 以上，唯讀；docs/admin.md「階段 C」）
import type { components } from "@/types/api";
import { request } from "./http";

export type AdminTicket = components["schemas"]["AdminTicketResponse"];
export type TicketStatus = AdminTicket["status"];
export type BetType = AdminTicket["betType"];
export type TicketPage = components["schemas"]["PageResultAdminTicketResponse"];

export type TicketQuery = {
  userId?: string;
  drawNo?: string;
  status?: TicketStatus;
  betType?: BetType;
  page: number;
  size: number;
};

/** 列表不含每一注的號碼（lines / results 是 null），要看就打 getTicket */
export const searchTickets = (query: TicketQuery) =>
  request<TicketPage>({ method: "GET", url: "/admin/tickets", params: query });

export const getTicket = (id: string) =>
  request<AdminTicket>({ method: "GET", url: `/admin/tickets/${encodeURIComponent(id)}` });
