<script setup lang="ts">
// 資料清理（SUPER_ADMIN）：資料庫用量、自動清理設定、立即清理（背景跑，清理中每 3 秒更新）
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useI18n } from "vue-i18n";
import { getCleanup, runCleanup, updateCleanup, type AdminCleanup, type CleanupConfigBody } from "@/api/cleanup";
import { apiErrorText } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatInt } from "@/utils/number";

const POLL_MS = 3000;

const { t, locale } = useI18n();
const int = (v: number) => formatInt(v, locale.value);
const time = (iso: string | null | undefined) => (iso ? formatDateTime(iso, locale.value) : "—");

/** bytes → 「395.9 MB」；小於 1 MB 用 KB */
function bytes(v: number | null | undefined): string {
  if (v == null) return "—";
  const mb = v / 1024 / 1024;
  if (mb >= 1) return `${mb.toLocaleString(locale.value, { maximumFractionDigits: 1 })} MB`;
  return `${(v / 1024).toLocaleString(locale.value, { maximumFractionDigits: 1 })} KB`;
}

const data = ref<AdminCleanup | null>(null);
const loadError = ref("");
const saving = ref(false);
const starting = ref(false);
const form = ref<CleanupConfigBody>({ autoEnabled: true, retentionDays: 14, thresholdPercent: 80, quotaMb: 512 });

async function load(syncForm = false) {
  try {
    data.value = await getCleanup();
    loadError.value = "";
    if (syncForm) form.value = pickForm(data.value);
  } catch (e) {
    loadError.value = apiErrorText(e);
  }
}

function pickForm(d: AdminCleanup): CleanupConfigBody {
  const { autoEnabled, retentionDays, thresholdPercent, quotaMb } = d.config;
  return { autoEnabled, retentionDays, thresholdPercent, quotaMb };
}

const dirty = computed(() => {
  if (!data.value) return false;
  const saved = pickForm(data.value);
  return (Object.keys(saved) as (keyof CleanupConfigBody)[]).some((k) => saved[k] !== form.value[k]);
});

const percent = computed(() => data.value?.usage.percent ?? 0);
const barStatus = computed(() => {
  const threshold = data.value?.config.thresholdPercent ?? 80;
  return percent.value >= threshold ? "exception" : percent.value >= threshold - 10 ? "warning" : "success";
});
const running = computed(() => data.value?.running ?? false);
const nothingToClean = computed(() => !!data.value && data.value.preview.tickets + data.value.preview.transactions === 0);

const lastRunText = computed(() => {
  const r = data.value?.lastRun;
  if (!r) return t("cleanup.never");
  return t("cleanup.lastRunText", {
    time: time(r.finishedAt),
    trigger: t(`cleanup.trigger.${r.trigger}`),
    by: r.by ? ` · ${r.by}` : "",
    tickets: int(r.tickets),
    transactions: int(r.transactions),
    before: bytes(r.usedBytesBefore),
    after: bytes(r.usedBytesAfter),
  });
});

async function save() {
  saving.value = true;
  try {
    data.value = await updateCleanup(form.value);
    form.value = pickForm(data.value);
    ElMessage.success(t("admins.saved"));
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    saving.value = false;
  }
}

async function run() {
  if (!data.value) return;
  try {
    await ElMessageBox.confirm(
      t("cleanup.runConfirm", { tickets: int(data.value.preview.tickets), transactions: int(data.value.preview.transactions) }),
      t("cleanup.run"),
      { type: "warning", confirmButtonText: t("players.confirm"), cancelButtonText: t("admins.cancel") },
    );
  } catch {
    return;
  }
  starting.value = true;
  try {
    data.value = await runCleanup();
    ElMessage.success(t("cleanup.started"));
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    starting.value = false;
  }
}

// 清理中才輪詢；跑完（running 變回 false）再讀一次就停
let timer: ReturnType<typeof setInterval> | undefined;
watch(running, (now) => {
  clearInterval(timer);
  if (now) timer = setInterval(() => void load(), POLL_MS);
});
onMounted(() => void load(true));
onBeforeUnmount(() => clearInterval(timer));
</script>

<template>
  <div class="cleanup">
    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false">
      <el-button size="small" @click="load(true)">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-card v-loading="!data && !loadError" shadow="never">
      <template #header>
        <span class="cleanup-title">{{ t("cleanup.title") }}</span>
      </template>
      <template v-if="data">
        <div class="usage-row">
          <span class="usage-label">{{ t("cleanup.used") }}</span>
          <span class="usage-value">{{ t("cleanup.usedOf", { used: bytes(data.usage.usedBytes), quota: bytes(data.usage.quotaBytes) }) }}</span>
          <span class="usage-percent">{{ data.usage.percent }}%</span>
        </div>
        <el-progress :percentage="Math.min(percent, 100)" :status="barStatus" :stroke-width="14" :show-text="false" />
        <div class="usage-parts">
          <span>{{ t("cleanup.dataSize") }} {{ bytes(data.usage.dataSize) }}</span>
          <span>{{ t("cleanup.indexSize") }} {{ bytes(data.usage.indexSize) }}</span>
          <span>{{ t("cleanup.storageSize") }} {{ bytes(data.usage.storageSize) }}</span>
        </div>
        <div class="cleanup-meta">{{ t("cleanup.usageHint") }}</div>

        <el-table :data="data.usage.collections" size="small" max-height="360" class="cleanup-table">
          <el-table-column :label="t('cleanup.collection')" prop="name" min-width="180" />
          <el-table-column :label="t('cleanup.count')" align="right" width="120">
            <template #default="{ row }">{{ int(row.count) }}</template>
          </el-table-column>
          <el-table-column :label="t('cleanup.dataSize')" align="right" width="120">
            <template #default="{ row }">{{ bytes(row.size) }}</template>
          </el-table-column>
          <el-table-column :label="t('cleanup.indexSize')" align="right" width="120">
            <template #default="{ row }">{{ bytes(row.indexSize) }}</template>
          </el-table-column>
        </el-table>
      </template>
    </el-card>

    <el-card v-if="data" shadow="never">
      <template #header>
        <span class="cleanup-title">{{ t("cleanup.settings") }}</span>
      </template>
      <el-alert :title="t('cleanup.hint')" type="info" :closable="false" class="cleanup-alert" />

      <el-form label-width="110px" class="cleanup-form">
        <el-form-item :label="t('cleanup.autoEnabled')">
          <el-switch v-model="form.autoEnabled" />
          <span class="cleanup-meta cleanup-inline">{{ t("cleanup.autoHint") }}</span>
        </el-form-item>
        <el-form-item :label="t('cleanup.retentionDays')">
          <el-input-number v-model="form.retentionDays" :min="7" :max="365" :precision="0" />
          <span class="cleanup-inline">{{ t("cleanup.days") }}</span>
        </el-form-item>
        <el-form-item :label="t('cleanup.threshold')">
          <el-input-number v-model="form.thresholdPercent" :min="50" :max="95" :step="5" :precision="0" />
          <span class="cleanup-inline">%</span>
        </el-form-item>
        <el-form-item :label="t('cleanup.quota')">
          <el-input-number v-model="form.quotaMb" :min="100" :max="1000000" :step="64" :precision="0" />
          <span class="cleanup-inline">MB</span>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="saving" :disabled="!dirty" @click="save">{{ t("cleanup.save") }}</el-button>
          <span v-if="data.config.updatedAt" class="cleanup-meta cleanup-inline">
            {{ t("bots.updatedBy", { time: time(data.config.updatedAt), by: data.config.updatedBy ?? "—" }) }}
          </span>
        </el-form-item>
      </el-form>

      <el-divider />

      <div class="run-row">
        <span>{{ nothingToClean ? t("cleanup.nothing") : t("cleanup.preview", {
          time: time(data.preview.cutoff), tickets: int(data.preview.tickets), transactions: int(data.preview.transactions) }) }}</span>
        <el-button type="danger" plain :loading="starting || running" :disabled="nothingToClean && !running" @click="run">
          {{ running ? t("cleanup.running") : t("cleanup.run") }}
        </el-button>
      </div>
      <div class="cleanup-meta">{{ t("cleanup.lastRun") }}：{{ lastRunText }}</div>
      <el-alert v-if="data.lastRun?.error" :title="t('cleanup.lastRunError', { error: data.lastRun.error })" type="error"
        show-icon :closable="false" class="cleanup-alert-top" />
    </el-card>
  </div>
</template>

<style scoped>
.cleanup {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.cleanup-title {
  font-weight: 600;
}
.usage-row {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 8px;
}
.usage-label {
  color: var(--el-text-color-secondary);
}
.usage-value {
  font-size: 20px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.usage-percent {
  font-size: 14px;
  color: var(--el-text-color-secondary);
}
.usage-parts {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 8px;
  font-size: 13px;
}
.cleanup-meta {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.cleanup-inline {
  margin: 0 0 0 10px;
}
.cleanup-table {
  margin-top: 12px;
}
.cleanup-alert {
  margin-bottom: 16px;
}
.cleanup-alert-top {
  margin-top: 12px;
}
.cleanup-form {
  max-width: 640px;
}
.run-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}
</style>
