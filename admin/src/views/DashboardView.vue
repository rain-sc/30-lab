<script setup lang="ts">
// 儀表板：一段時間的總覽（今天 / 7 天 / 30 天，依瀏覽器的本地日期）、玩法佔比、每天的趨勢
import { computed, onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import VChart from "vue-echarts";
import type { EChartsOption } from "echarts";
import { getSummary, getTrend, type DashboardSummary, type DashboardTrend } from "@/api/dashboard";
import { CHART_COLORS } from "@/components/charts/echarts";
import { useExcludeBots } from "@/composables/useExcludeBots";
import { apiErrorText, tc } from "@/i18n";
import { useAuthStore } from "@/stores/auth";
import { formatInt, formatPercent, formatSigned } from "@/utils/number";

const { t, locale } = useI18n();
const auth = useAuthStore();
const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
const excludeBots = useExcludeBots();

const int = (v: number) => formatInt(v, locale.value);

// ===== 總覽 =====
type Range = "today" | "7d" | "30d";
const RANGE_DAYS: Record<Range, number> = { today: 1, "7d": 7, "30d": 30 };
const range = ref<Range>("today");
const summary = ref<DashboardSummary | null>(null);
const summaryLoading = ref(false);
const summaryError = ref("");

/** 本地日期的 0 點：今天往前 n − 1 天 ～ 明天 0 點 */
function localRange(days: number) {
  const from = new Date();
  from.setHours(0, 0, 0, 0);
  from.setDate(from.getDate() - (days - 1));
  const to = new Date();
  to.setHours(0, 0, 0, 0);
  to.setDate(to.getDate() + 1);
  return { from: from.toISOString(), to: to.toISOString() };
}

async function loadSummary() {
  summaryLoading.value = true;
  summaryError.value = "";
  try {
    const { from, to } = localRange(RANGE_DAYS[range.value]);
    summary.value = await getSummary(from, to, excludeBots.value);
  } catch (e) {
    summaryError.value = apiErrorText(e);
  } finally {
    summaryLoading.value = false;
  }
}

watch(range, loadSummary);

type Tile = { key: string; label: string; value: string; hint?: string };
const tiles = computed<Tile[]>(() => {
  const s = summary.value;
  if (!s) return [];
  return [
    { key: "bet", label: t("dashboard.betAmount"), value: int(s.betAmount) },
    { key: "payout", label: t("dashboard.payout"), value: int(s.payout) },
    { key: "profit", label: t("dashboard.profit"), value: formatSigned(s.profit, locale.value), hint: t("dashboard.profitHint") },
    {
      key: "ratio",
      label: t("dashboard.payoutRatio"),
      value: s.payoutRatio == null ? "—" : formatPercent(s.payoutRatio, locale.value),
      hint: t("dashboard.payoutRatioHint"),
    },
    { key: "bettors", label: t("dashboard.bettors"), value: int(s.bettors) },
    { key: "tickets", label: t("dashboard.tickets"), value: int(s.tickets), hint: t("dashboard.linesHint", { lines: int(s.lines) }) },
    { key: "newUsers", label: t("dashboard.newUsers"), value: int(s.newUsers) },
    {
      key: "bonus",
      label: t("dashboard.bonus"),
      value: int(s.signupBonus + s.dailyBonus),
      hint: t("dashboard.bonusHint", { signup: int(s.signupBonus), daily: int(s.dailyBonus) }),
    },
  ];
});

const betTypeRows = computed(() => {
  const s = summary.value;
  if (!s) return [];
  const totalAmount = s.betTypes.reduce((sum, b) => sum + b.amount, 0);
  return s.betTypes.map((b) => ({ ...b, share: totalAmount === 0 ? 0 : b.amount / totalAmount }));
});

// ===== 趨勢 =====
const trendDays = ref(14);
const trend = ref<DashboardTrend | null>(null);
const trendLoading = ref(false);
const trendError = ref("");
const showTrendTable = ref(false);

async function loadTrend() {
  trendLoading.value = true;
  trendError.value = "";
  try {
    trend.value = await getTrend(trendDays.value, timeZone, excludeBots.value);
  } catch (e) {
    trendError.value = apiErrorText(e);
  } finally {
    trendLoading.value = false;
  }
}

watch(trendDays, loadTrend);
watch(excludeBots, () => {
  void loadSummary();
  void loadTrend();
});

/** x 軸只顯示 MM-DD */
const shortDate = (date: string) => date.slice(5);

function baseOption(): EChartsOption {
  return {
    grid: { left: 8, right: 16, top: 36, bottom: 8, containLabel: true },
    textStyle: { color: CHART_COLORS.text },
    xAxis: {
      type: "category",
      data: trend.value?.days.map((d) => shortDate(d.date)) ?? [],
      axisTick: { show: false },
      axisLine: { lineStyle: { color: CHART_COLORS.grid } },
      axisLabel: { color: CHART_COLORS.axis },
    },
    yAxis: {
      type: "value",
      splitLine: { lineStyle: { color: CHART_COLORS.grid } },
      axisLabel: { color: CHART_COLORS.axis, formatter: (v: number) => int(v) },
    },
  };
}

// 投注額、派彩同一個單位（積分），可以放在同一個軸上
const amountOption = computed<EChartsOption>(() => {
  const days = trend.value?.days ?? [];
  return {
    ...baseOption(),
    legend: { top: 0, left: 0, itemWidth: 10, itemHeight: 10, icon: "roundRect", textStyle: { color: CHART_COLORS.axis } },
    tooltip: {
      trigger: "axis",
      axisPointer: { type: "shadow" },
      valueFormatter: (v) => int(Number(v)),
    },
    series: [
      {
        name: t("dashboard.betAmount"),
        type: "bar",
        data: days.map((d) => d.betAmount),
        itemStyle: { color: CHART_COLORS.bet, borderRadius: [4, 4, 0, 0] },
        barMaxWidth: 14,
        barGap: "20%",
      },
      {
        name: t("dashboard.payout"),
        type: "bar",
        data: days.map((d) => d.payout),
        itemStyle: { color: CHART_COLORS.payout, borderRadius: [4, 4, 0, 0] },
        barMaxWidth: 14,
      },
    ],
  };
});

// 人數跟積分不同單位：另一張圖，不用雙軸
const bettorsOption = computed<EChartsOption>(() => {
  const days = trend.value?.days ?? [];
  return {
    ...baseOption(),
    tooltip: { trigger: "axis", valueFormatter: (v) => int(Number(v)) },
    series: [
      {
        name: t("dashboard.bettors"),
        type: "line",
        data: days.map((d) => d.bettors),
        lineStyle: { width: 2, color: CHART_COLORS.single },
        itemStyle: { color: CHART_COLORS.single },
        symbolSize: 8,
        showSymbol: days.length <= 14,
      },
    ],
  };
});

const reversedDays = computed(() => [...(trend.value?.days ?? [])].reverse());

onMounted(() => {
  void loadSummary();
  void loadTrend();
});
</script>

<template>
  <div class="dashboard">
    <!-- 總覽 -->
    <el-card shadow="never">
      <template #header>
        <div class="dashboard-head">
          <span class="dashboard-title">{{ t("dashboard.overview") }}</span>
          <div class="dashboard-controls">
            <el-radio-group v-model="range" size="small">
              <el-radio-button value="today">{{ t("dashboard.range.today") }}</el-radio-button>
              <el-radio-button value="7d">{{ t("dashboard.range.7d") }}</el-radio-button>
              <el-radio-button value="30d">{{ t("dashboard.range.30d") }}</el-radio-button>
            </el-radio-group>
            <el-switch v-model="excludeBots" size="small" :active-text="t('bots.exclude')" />
            <el-button size="small" :loading="summaryLoading" @click="loadSummary">{{ t("dashboard.refresh") }}</el-button>
          </div>
        </div>
      </template>

      <el-alert v-if="summaryError" :title="summaryError" type="error" show-icon :closable="false" class="dashboard-alert">
        <el-button size="small" @click="loadSummary">{{ t("app.retry") }}</el-button>
      </el-alert>

      <div v-loading="summaryLoading && !summary" class="dashboard-tiles">
        <div v-for="tile in tiles" :key="tile.key" class="tile">
          <div class="tile-label">{{ tile.label }}</div>
          <div class="tile-value">{{ tile.value }}</div>
          <div v-if="tile.hint" class="tile-hint">{{ tile.hint }}</div>
        </div>
      </div>
      <p class="dashboard-meta">
        {{ t("dashboard.timezoneNote", { tz: timeZone }) }}
        <template v-if="auth.admin">· {{ t("dashboard.welcome", { name: auth.admin.displayName }) }}</template>
      </p>
    </el-card>

    <div class="dashboard-row">
      <!-- 玩法佔比 -->
      <el-card shadow="never" class="dashboard-bettypes">
        <template #header>
          <span class="dashboard-title">{{ t("dashboard.betTypes") }}</span>
        </template>
        <el-table :data="betTypeRows" size="small">
          <el-table-column :label="t('dashboard.betType')" min-width="80">
            <template #default="{ row }">{{ tc("betType", row.betType) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.tickets')" align="right">
            <template #default="{ row }">{{ int(row.tickets) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.lines')" align="right">
            <template #default="{ row }">{{ int(row.lines) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.betAmount')" align="right">
            <template #default="{ row }">{{ int(row.amount) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.share')" min-width="130">
            <template #default="{ row }">
              <el-progress :percentage="Math.round(row.share * 1000) / 10" :stroke-width="6" :color="CHART_COLORS.single" />
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <!-- 頭獎彩池 -->
      <el-card shadow="never" class="dashboard-jackpot">
        <template #header>
          <span class="dashboard-title">{{ t("dashboard.jackpot") }}</span>
        </template>
        <template v-if="summary">
          <div class="jackpot-value">{{ int(summary.jackpot.amount) }}</div>
          <div class="tile-hint">{{ t("dashboard.jackpotHint", { drawNo: summary.jackpot.drawNo }) }}</div>
        </template>
      </el-card>
    </div>

    <!-- 趨勢 -->
    <el-card shadow="never">
      <template #header>
        <div class="dashboard-head">
          <span class="dashboard-title">{{ t("dashboard.trend") }}</span>
          <div class="dashboard-controls">
            <el-radio-group v-model="trendDays" size="small">
              <el-radio-button :value="7">{{ t("dashboard.days", { n: 7 }) }}</el-radio-button>
              <el-radio-button :value="14">{{ t("dashboard.days", { n: 14 }) }}</el-radio-button>
              <el-radio-button :value="30">{{ t("dashboard.days", { n: 30 }) }}</el-radio-button>
            </el-radio-group>
            <el-switch v-model="showTrendTable" :active-text="t('dashboard.tableView')" size="small" />
          </div>
        </div>
      </template>

      <el-alert v-if="trendError" :title="trendError" type="error" show-icon :closable="false" class="dashboard-alert">
        <el-button size="small" @click="loadTrend">{{ t("app.retry") }}</el-button>
      </el-alert>

      <template v-if="!showTrendTable">
        <div class="chart-title">{{ t("dashboard.amountChart") }}</div>
        <v-chart v-loading="trendLoading" class="chart" :option="amountOption" autoresize />
        <div class="chart-title">{{ t("dashboard.bettorsChart") }}</div>
        <v-chart v-loading="trendLoading" class="chart chart-small" :option="bettorsOption" autoresize />
      </template>
      <el-table v-else v-loading="trendLoading" :data="reversedDays" size="small" max-height="420">
        <el-table-column prop="date" :label="t('dashboard.date')" min-width="110" />
        <el-table-column :label="t('dashboard.betAmount')" align="right">
          <template #default="{ row }">{{ int(row.betAmount) }}</template>
        </el-table-column>
        <el-table-column :label="t('dashboard.payout')" align="right">
          <template #default="{ row }">{{ int(row.payout) }}</template>
        </el-table-column>
        <el-table-column :label="t('dashboard.profit')" align="right">
          <template #default="{ row }">{{ formatSigned(row.profit, locale) }}</template>
        </el-table-column>
        <el-table-column :label="t('dashboard.bonus')" align="right">
          <template #default="{ row }">{{ int(row.bonus) }}</template>
        </el-table-column>
        <el-table-column :label="t('dashboard.newUsers')" align="right">
          <template #default="{ row }">{{ int(row.newUsers) }}</template>
        </el-table-column>
        <el-table-column :label="t('dashboard.bettors')" align="right">
          <template #default="{ row }">{{ int(row.bettors) }}</template>
        </el-table-column>
        <el-table-column :label="t('dashboard.tickets')" align="right">
          <template #default="{ row }">{{ int(row.tickets) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.dashboard-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
}
.dashboard-title {
  font-weight: 600;
}
.dashboard-controls {
  display: flex;
  align-items: center;
  gap: 12px;
}
.dashboard-alert {
  margin-bottom: 16px;
}
.dashboard-tiles {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 12px;
  min-height: 80px;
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
  margin-top: 4px;
  font-size: 22px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.tile-hint {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.dashboard-meta {
  margin: 12px 0 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.dashboard-row {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  gap: 16px;
}
@media (max-width: 900px) {
  .dashboard-row {
    grid-template-columns: minmax(0, 1fr);
  }
}
.jackpot-value {
  font-size: 32px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.chart-title {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin: 4px 0;
}
.chart {
  height: 280px;
}
.chart-small {
  height: 200px;
}
</style>
