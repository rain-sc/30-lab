<script setup lang="ts">
// 「匯出 CSV」按鈕：自動帶 tz（瀏覽器時區）和 lang（目前語系），下載完提示筆數；被截斷時提醒
import { ref } from "vue";
import { ElMessage } from "element-plus";
import { useI18n } from "vue-i18n";
import { download } from "@/api/http";
import { apiErrorText } from "@/i18n";
import { formatInt } from "@/utils/number";

const props = defineProps<{
  /** 相對於 /api，例如 "/admin/exports/tickets" */
  url: string;
  /** 匯出的條件（通常跟畫面上的篩選一樣）；按下去時才讀，所以傳函式 */
  params?: () => Record<string, unknown>;
}>();

const { t, locale } = useI18n();
const loading = ref(false);

async function run() {
  if (loading.value) return;
  loading.value = true;
  try {
    const result = await download(props.url, {
      ...(props.params?.() ?? {}),
      tz: Intl.DateTimeFormat().resolvedOptions().timeZone,
      lang: locale.value,
    });
    if (result.truncated) {
      ElMessage.warning({
        message: t("export.truncated", { rows: formatInt(result.rows, locale.value), total: formatInt(result.total, locale.value) }),
        duration: 6000,
      });
    } else {
      ElMessage.success(t("export.done", { rows: formatInt(result.rows, locale.value) }));
    }
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <el-button :loading="loading" @click="run">{{ t("export.button") }}</el-button>
</template>
