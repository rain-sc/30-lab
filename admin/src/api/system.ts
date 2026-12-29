// 維護模式、公告（OPERATOR 以上；docs/admin.md「階段 D」）
import type { components } from "@/types/api";
import { request } from "./http";

export type Maintenance = components["schemas"]["MaintenanceResponse"];
export type Announcement = components["schemas"]["AnnouncementResponse"];
export type AnnouncementRequest = components["schemas"]["AnnouncementRequest"];
export type AnnouncementPage = components["schemas"]["PageResultAnnouncementResponse"];

export const getMaintenance = () => request<Maintenance>({ method: "GET", url: "/admin/maintenance" });

export const updateMaintenance = (body: { enabled: boolean; messageZh?: string; messageEn?: string }) =>
  request<Maintenance>({ method: "PUT", url: "/admin/maintenance", data: body });

export const listAnnouncements = (page: number, size: number) =>
  request<AnnouncementPage>({ method: "GET", url: "/admin/announcements", params: { page, size } });

export const createAnnouncement = (body: AnnouncementRequest) =>
  request<Announcement>({ method: "POST", url: "/admin/announcements", data: body });

/** 整筆取代 */
export const updateAnnouncement = (id: string, body: AnnouncementRequest) =>
  request<Announcement>({ method: "PUT", url: `/admin/announcements/${encodeURIComponent(id)}`, data: body });

export const deleteAnnouncement = (id: string) =>
  request<null>({ method: "DELETE", url: `/admin/announcements/${encodeURIComponent(id)}` });
