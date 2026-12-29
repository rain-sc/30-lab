<script setup lang="ts">
// 機器人玩家（SUPER_ADMIN）：開始 / 停止、數量、這期進度、最近動態（每 3 秒更新）
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useI18n } from "vue-i18n";
import { getBots, updateBots, type AdminBots, type BotEvent } from "@/api/bots";
import { apiErrorText } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatInt } from "@/utils/number";

const REFRESH_MS = 3000;

const { t, te, locale } = useI18n();
const int = (v: number | null | undefined) => (v == null ? "—" : formatInt(v, locale.value));
const time = (iso: string | null | undefined) => (iso ? formatDateTime(iso, locale.value) : "—");

const data = ref<AdminBots | null>(null);
const loadError = ref("");
const saving = ref(false);
const count = ref(20);

async function load(silent = false) {
  try {
    data.value = await getBots();
    loadError.value = "";
    // 使用者正在改數量時不要被自動更新蓋掉：只有第一次載入才同步
    if (!silent) count.value = data.value.config.count;
  } catch (e) {
    loadError.value = apiErrorText(e);
  }
}

const enabled = computed(() => data.value?.config.enabled ?? false);
const progress = computed(() => data.value?.status.currentDraw ?? null);
const progressPercent = computed(() => {
  const p = progress.value;
  return p && p.planned > 0 ? Math.round(((p.planned - p.pending) / p.planned) * 100) : 0;
});

async function save(nextEnabled: boolean) {
  if (saving.value) return;
  const starting = nextEnabled && !enabled.value;
  const stopping = !nextEnabled && enabled.value;
  if (starting || stopping) {
    try {
      await ElMessageBox.confirm(
        starting ? t("bots.startConfirm", { count: count.value }) : t("bots.stopConfirm"),
        starting ? t("bots.start") : t("bots.stop"),
        { type: starting ? "info" : "warning", confirmButtonText: t("players.confirm"), cancelButtonText: t("admins.cancel") },
      );
    } catch {
      return;
    }
  }
  saving.value = true;
  try {
    data.value = await updateBots({ enabled: nextEnabled, count: count.value });
    count.value = data.value.config.count;
    ElMessage.success(starting ? t("bots.started") : stopping ? t("bots.stopped") : t("admins.saved"));
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    saving.value = false;
  }
}

/** 一則動態的文字（依 type 組，參數照後端給的欄位） */
function eventText(e: BotEvent): string {
  const who = e.nickname ? `${e.nickname}（${e.username}）` : (e.username ?? "");
  const params = {
    who,
    drawNo: e.drawNo ?? "",
    lines: int(e.lines),
    amount: int(e.amount),
    balance: int(e.balance),
    count: int(e.count),
    code: e.errorCode ?? "",
    betType: e.betType ? t("bots.betTypeSuffix", { type: t(`betType.${e.betType}`) }) : "",
    error: e.errorCode != null && te(`apiErrors.${e.errorCode}`) ? t(`apiErrors.${e.errorCode}`) : "",
  };
  return t(`bots.events.${e.type}`, params);
}

const EVENT_TAG: Partial<Record<BotEvent["type"], "success" | "warning" | "danger" | "info" | "primary">> = {
  BET: "success",
  DRAW_PLANNED: "primary",
  DRAW_DONE: "primary",
  SKIP_BALANCE: "warning",
  SKIP_CLOSED: "warning",
  SKIP_MAINTENANCE: "warning",
  SKIP_DISABLED: "warning",
  DRAW_TOO_LATE: "warning",
  FAIL: "danger",
  STOPPED: "info",
};

let timer: ReturnType<typeof setInterval> | undefined;
onMounted(() => {
  void load();
  timer = setInterval(() => {
    if (!document.hidden) void load(true);
  }, REFRESH_MS);
});
onBeforeUnmount(() => clearInterval(timer));
</script>

<template>
  <div class="bots">
    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false">
      <el-button size="small" @click="load()">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-card v-loading="!data && !loadError" shadow="never">
      <template #header>
        <div class="bots-head">
          <span class="bots-title">{{ t("bots.title") }}</span>
          <el-tag v-if="data" :type="enabled ? 'success' : 'info'" effect="dark">{{ enabled ? t("bots.running") : t("bots.idle") }}</el-tag>
        </div>
      </template>
      <template v-if="data">
        <el-alert :title="t('bots.hint')" type="info" :closable="false" class="bots-alert" />
        <el-alert v-if="enabled && !data.status.alive" :title="t('bots.notAlive')" type="warning" show-icon :closable="false" class="bots-alert" />

        <div class="bots-controls">
          <span>{{ t("bots.count") }}</span>
          <el-input-number v-model="count" :min="1" :max="100" :step="5" :precision="0" />
          <el-button v-if="!enabled" type="primary" :loading="saving" @click="save(true)">{{ t("bots.start") }}</el-button>
          <template v-else>
            <el-button :loading="saving" :disabled="count === data.config.count" @click="save(true)">{{ t("bots.applyCount") }}</el-button>
            <el-button type="danger" plain :loading="saving" @click="save(false)">{{ t("bots.stop") }}</el-button>
          </template>
          <span v-if="data.config.updatedAt" class="bots-meta">
            {{ t("bots.updatedBy", { time: time(data.config.updatedAt), by: data.config.updatedBy ?? "—" }) }}
          </span>
        </div>

        <div class="bots-tiles">
          <div class="tile">
            <div class="tile-label">{{ t("bots.roster") }}</div>
            <div class="tile-value">{{ int(data.status.rosterSize) }}</div>
          </div>
          <div class="tile">
            <div class="tile-label">{{ t("bots.drawNo") }}</div>
            <div class="tile-value tile-value-sm">{{ progress?.drawNo ?? "—" }}</div>
          </div>
          <div class="tile">
            <div class="tile-label">{{ t("bots.placed") }}</div>
            <div class="tile-value">{{ progress ? `${int(progress.placed)} / ${int(progress.planned)}` : "—" }}</div>
            <el-progress v-if="progress" :percentage="progressPercent" :stroke-width="4" :show-text="false" />
          </div>
          <div class="tile">
            <div class="tile-label">{{ t("bots.skipped") }}</div>
            <div class="tile-value">{{ progress ? int(progress.skipped + progress.failed) : "—" }}</div>
            <div v-if="progress && progress.failed > 0" class="tile-hint tile-hint-danger">{{ t("bots.failed", { n: progress.failed }) }}</div>
          </div>
          <div class="tile">
            <div class="tile-label">{{ t("bots.amount") }}</div>
            <div class="tile-value">{{ progress ? int(progress.amount) : "—" }}</div>
            <div v-if="progress" class="tile-hint">{{ t("bots.lines", { n: int(progress.lines) }) }}</div>
          </div>
        </div>
      </template>
    </el-card>

    <el-card v-if="data" shadow="never">
      <template #header>
        <div class="bots-head">
          <span class="bots-title">{{ t("bots.recent") }}</span>
          <span class="bots-meta">{{ t("bots.lastTick", { time: time(data.status.lastTickAt) }) }}</span>
        </div>
      </template>
      <el-table :data="data.status.events" size="small" max-height="520" :empty-text="t('bots.noEvents')">
        <el-table-column :label="t('audit.time')" width="190">
          <template #default="{ row }">{{ time(row.at) }}</template>
        </el-table-column>
        <el-table-column width="40">
          <template #default="{ row }">
            <span v-if="row.type" class="bots-dot" :class="`bots-dot-${EVENT_TAG[row.type as BotEvent['type']] ?? 'info'}`" />
          </template>
        </el-table-column>
        <el-table-column :label="t('bots.event')" min-width="400">
          <template #default="{ row }">{{ row.type ? eventText(row) : "" }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.bots {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.bots-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.bots-title {
  font-weight: 600;
}
.bots-alert {
  margin-bottom: 12px;
}
.bots-controls {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 16px;
}
.bots-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.bots-tiles {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 12px;
}
.tile {
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.tile-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.tile-value {
  margin: 4px 0;
  font-size: 22px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.tile-value-sm {
  font-size: 16px;
}
.tile-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.tile-hint-danger {
  color: var(--el-color-danger);
}
.bots-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.bots-dot-success { background: var(--el-color-success); }
.bots-dot-primary { background: var(--el-color-primary); }
.bots-dot-warning { background: var(--el-color-warning); }
.bots-dot-danger { background: var(--el-color-danger); }
.bots-dot-info { background: var(--el-color-info); }
</style>
