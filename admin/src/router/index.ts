// 路由與守衛
// - 每次導航前確認登入狀態（第一次會打 GET /api/admin/auth/me）
// - 沒登入 → /login?redirect=原本的路徑；已登入還去 /login → 導回去
// - meta.role：至少要這個角色才能進（只是體驗，真正的權限檢查在後端）
import { createRouter, createWebHistory } from "vue-router";
import type { AdminRole } from "@/api/auth";
import { onSessionLost } from "@/api/http";
import { i18n } from "@/i18n";
import { pinia } from "@/stores";
import { useAuthStore } from "@/stores/auth";

declare module "vue-router" {
  interface RouteMeta {
    /** 不用登入就能看（登入頁） */
    public?: boolean;
    /** 至少要這個角色 */
    role?: AdminRole;
    /** i18n key，用在 document.title */
    title?: string;
  }
}

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: "/login",
      name: "login",
      component: () => import("@/views/LoginView.vue"),
      meta: { public: true, title: "login.title" },
    },
    {
      path: "/",
      component: () => import("@/layouts/AdminLayout.vue"),
      children: [
        { path: "", redirect: { name: "dashboard" } },
        {
          path: "dashboard",
          name: "dashboard",
          component: () => import("@/views/DashboardView.vue"),
          meta: { title: "nav.dashboard" },
        },
        {
          path: "draws",
          name: "draws",
          component: () => import("@/views/DrawsView.vue"),
          meta: { title: "nav.draws" },
        },
        {
          path: "players",
          name: "players",
          component: () => import("@/views/PlayersView.vue"),
          meta: { title: "nav.players", role: "OPERATOR" },
        },
        {
          path: "players/:id",
          name: "player",
          component: () => import("@/views/PlayerDetailView.vue"),
          meta: { title: "nav.players", role: "OPERATOR" },
        },
        {
          path: "tickets",
          name: "tickets",
          component: () => import("@/views/TicketsView.vue"),
          meta: { title: "nav.tickets", role: "OPERATOR" },
        },
        {
          path: "reports",
          name: "reports",
          component: () => import("@/views/ReportsView.vue"),
          meta: { title: "nav.reports" },
        },
        {
          path: "settings",
          name: "settings",
          component: () => import("@/views/SettingsView.vue"),
          meta: { title: "nav.settings" },
        },
        {
          path: "system",
          name: "system",
          component: () => import("@/views/SystemView.vue"),
          meta: { title: "nav.system", role: "OPERATOR" },
        },
        {
          path: "bots",
          name: "bots",
          component: () => import("@/views/BotsView.vue"),
          meta: { title: "nav.bots", role: "SUPER_ADMIN" },
        },
        {
          path: "cleanup",
          name: "cleanup",
          component: () => import("@/views/CleanupView.vue"),
          meta: { title: "nav.cleanup", role: "SUPER_ADMIN" },
        },
        {
          path: "admins",
          name: "admins",
          component: () => import("@/views/AdminsView.vue"),
          meta: { title: "nav.admins", role: "SUPER_ADMIN" },
        },
        {
          path: "audit-logs",
          name: "audit-logs",
          component: () => import("@/views/AuditLogsView.vue"),
          meta: { title: "nav.auditLogs", role: "SUPER_ADMIN" },
        },
        {
          path: "forbidden",
          name: "forbidden",
          component: () => import("@/views/ForbiddenView.vue"),
          meta: { title: "forbidden.title" },
        },
        {
          path: ":pathMatch(.*)*",
          name: "not-found",
          component: () => import("@/views/NotFoundView.vue"),
          meta: { title: "notFound.title" },
        },
      ],
    },
  ],
});

/** 只接受站內路徑，避免 /login?redirect=https://… 被拿來導到外站 */
export function safeRedirect(value: unknown): string {
  return typeof value === "string" && value.startsWith("/") && !value.startsWith("//") ? value : "/";
}

router.beforeEach(async (to) => {
  const auth = useAuthStore(pinia);
  try {
    await auth.ensureLoaded();
  } catch {
    // 連不到後端：App.vue 會蓋上「重試」的畫面
    auth.bootError = true;
    return true;
  }

  if (to.meta.public) {
    return auth.isLoggedIn ? safeRedirect(to.query.redirect) : true;
  }
  if (!auth.isLoggedIn) {
    return { name: "login", query: { redirect: to.fullPath } };
  }
  if (to.meta.role && !auth.hasRole(to.meta.role)) {
    return { name: "forbidden" };
  }
  return true;
});

router.afterEach((to) => {
  const { t } = i18n.global;
  document.title = to.meta.title ? `${t(to.meta.title)} · ${t("app.name")}` : t("app.name");
});

// 任何 API 收到 40100 / 40102：清掉登入狀態、導去登入頁並說明原因
onSessionLost((reason) => {
  useAuthStore(pinia).clear();
  const current = router.currentRoute.value;
  if (current.name === "login") return;
  void router.replace({ name: "login", query: { reason, redirect: current.fullPath } });
});
