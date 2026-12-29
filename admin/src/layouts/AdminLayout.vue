<script setup lang="ts">
import { computed, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRoute, useRouter } from "vue-router";
import LocaleSwitch from "@/components/LocaleSwitch.vue";
import { useAuthStore } from "@/stores/auth";

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const loggingOut = ref(false);
/** 子頁（/players/:id）也要亮「玩家管理」：用網址的第一段 */
const activeMenu = computed(() => "/" + (route.path.split("/")[1] ?? ""));

async function logout() {
  loggingOut.value = true;
  try {
    // 登出 API 失敗也照樣清掉前端狀態（store 的 finally）；cookie 8 小時後自己過期
    await auth.logout().catch(() => undefined);
    await router.replace({ name: "login", query: { reason: "loggedOut" } });
  } finally {
    loggingOut.value = false;
  }
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="200px" class="layout-aside">
      <div class="layout-brand">{{ t("app.name") }}</div>
      <el-menu router :default-active="activeMenu" class="layout-menu">
        <el-menu-item index="/dashboard">{{ t("nav.dashboard") }}</el-menu-item>
        <el-menu-item index="/draws">{{ t("nav.draws") }}</el-menu-item>
        <el-menu-item index="/reports">{{ t("nav.reports") }}</el-menu-item>
        <template v-if="auth.hasRole('OPERATOR')">
          <el-menu-item index="/players">{{ t("nav.players") }}</el-menu-item>
          <el-menu-item index="/tickets">{{ t("nav.tickets") }}</el-menu-item>
        </template>
        <el-menu-item index="/settings">{{ t("nav.settings") }}</el-menu-item>
        <el-menu-item v-if="auth.hasRole('OPERATOR')" index="/system">{{ t("nav.system") }}</el-menu-item>
        <template v-if="auth.hasRole('SUPER_ADMIN')">
          <el-menu-item index="/admins">{{ t("nav.admins") }}</el-menu-item>
          <el-menu-item index="/audit-logs">{{ t("nav.auditLogs") }}</el-menu-item>
          <el-menu-item index="/bots">{{ t("nav.bots") }}</el-menu-item>
          <el-menu-item index="/cleanup">{{ t("nav.cleanup") }}</el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="layout-header">
        <div class="layout-header-title">{{ route.meta.title ? t(route.meta.title) : "" }}</div>
        <div class="layout-header-right">
          <LocaleSwitch />
          <template v-if="auth.admin">
            <span class="layout-user">{{ auth.admin.displayName }}</span>
            <el-tag size="small" effect="plain">{{ t(`role.${auth.admin.role}`) }}</el-tag>
          </template>
          <el-button size="small" :loading="loggingOut" @click="logout">{{ t("header.logout") }}</el-button>
        </div>
      </el-header>
      <el-main class="layout-main">
        <RouterView />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  min-height: 100vh;
}
.layout-aside {
  border-right: 1px solid var(--el-border-color-light);
  background: var(--el-bg-color);
}
.layout-brand {
  height: 60px;
  display: flex;
  align-items: center;
  padding: 0 20px;
  font-weight: 600;
  border-bottom: 1px solid var(--el-border-color-light);
}
.layout-menu {
  border-right: none;
}
.layout-soon {
  margin-left: 8px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}
.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--el-border-color-light);
  background: var(--el-bg-color);
}
.layout-header-title {
  font-size: 16px;
  font-weight: 600;
}
.layout-header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.layout-user {
  font-size: 14px;
}
.layout-main {
  background: var(--el-bg-color-page);
}
</style>
