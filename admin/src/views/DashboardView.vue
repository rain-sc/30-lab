<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { useAuthStore } from "@/stores/auth";
import { formatDateTime } from "@/utils/datetime";

const { t, locale } = useI18n();
const auth = useAuthStore();

const lastLoginAt = computed(() =>
  auth.admin?.lastLoginAt ? formatDateTime(auth.admin.lastLoginAt, locale.value) : "",
);
</script>

<template>
  <el-card v-if="auth.admin" shadow="never">
    <h2 class="dashboard-welcome">{{ t("dashboard.welcome", { name: auth.admin.displayName }) }}</h2>
    <p v-if="lastLoginAt" class="dashboard-meta">{{ t("dashboard.lastLoginAt", { time: lastLoginAt }) }}</p>
    <el-alert :title="t('dashboard.placeholder')" type="info" :closable="false" show-icon />
  </el-card>
</template>

<style scoped>
.dashboard-welcome {
  margin: 0 0 4px;
  font-size: 18px;
}
.dashboard-meta {
  margin: 0 0 16px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
</style>
