<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import en from "element-plus/es/locale/lang/en";
import zhTw from "element-plus/es/locale/lang/zh-tw";
import { useAuthStore } from "@/stores/auth";

const { t, locale } = useI18n();
const auth = useAuthStore();

// Element Plus 元件內建的文字（分頁、日期選擇器…）跟著 vue-i18n 切換
const elementLocale = computed(() => (locale.value === "en" ? en : zhTw));

function retry() {
  window.location.reload();
}
</script>

<template>
  <el-config-provider :locale="elementLocale">
    <!-- 啟動時連不到後端：給錯誤說明和重試，不要停在空白或載入中 -->
    <div v-if="auth.bootError" class="boot-error">
      <el-result icon="error" :title="t('app.bootError')" :sub-title="t('app.bootErrorDetail')">
        <template #extra>
          <el-button type="primary" @click="retry">{{ t("app.retry") }}</el-button>
        </template>
      </el-result>
    </div>
    <RouterView v-else />
  </el-config-provider>
</template>

<style scoped>
.boot-error {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
