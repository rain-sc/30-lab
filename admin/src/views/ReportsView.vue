<script setup lang="ts">
// 報表（任何角色）：每日報表（最多 366 天、有合計）、每期報表（最多 31 天）；兩種都能匯出 CSV
import { onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { getDailyReport, getDrawReport, type DailyReport, type DrawReportRow } from "@/api/reports";
import ExportButton from "@/components/ExportButton.vue";
import { useExcludeBots } from "@/composables/useExcludeBots";
import NumberBalls from "@/components/NumberBalls.vue";
import { apiErrorText, tc } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatInt, formatPercent, formatSigned } from "@/utils/number";

const { t, locale } = useI18n();
const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
const excludeBots = useExcludeBots();
const int = (v: number) => formatInt(v, locale.value);
const signed = (v: number) => formatSigned(v, locale.value);
const ratio = (v: number | null | undefined) => (v == null ? "—" : formatPercent(v, locale.value));

/** 本地日期 yyyy-MM-dd（不要用 toISOString，那是 UTC 的日期） */
function localDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}
function daysAgo(n: number): string {
  const d = new Date();
  d.setDate(d.getDate() - n);
  return localDate(d);
}

const tab = ref<"daily" | "draws">("daily");

// ===== 每日報表 =====
const dailyRange = ref<[string, string]>([daysAgo(29), daysAgo(0)]);
const daily = ref<DailyReport | null>(null);
const dailyLoading = ref(false);
const dailyError = ref("");

async function loadDaily() {
  dailyLoading.value = true;
  dailyError.value = "";
  try {
    daily.value = await getDailyReport(dailyRange.value[0], dailyRange.value[1], tz, excludeBots.value);
  } catch (e) {
    dailyError.value = apiErrorText(e);
  } finally {
    dailyLoading.value = false;
  }
}

/** el-table 的合計列：用後端算好的 totals（下注人數是整段去重，不能把每天加起來） */
function dailySummary() {
  const s = daily.value?.totals;
  if (!s) return [];
  return [
    t("reports.total"),
    int(s.betAmount),
    int(s.payout),
    signed(s.profit),
    ratio(s.payoutRatio),
    int(s.signupBonus),
    int(s.dailyBonus),
    signed(s.adjustment),
    int(s.newUsers),
    int(s.bettors),
    int(s.tickets),
    int(s.lines),
  ];
}

// ===== 每期報表 =====
const drawRange = ref<[string, string]>([daysAgo(0), daysAgo(0)]);
const draws = ref<DrawReportRow[]>([]);
const drawTotal = ref(0);
const drawPage = ref(1);
const drawSize = 50;
const drawLoading = ref(false);
const drawError = ref("");

async function loadDraws() {
  drawLoading.value = true;
  drawError.value = "";
  try {
    const data = await getDrawReport({ from: drawRange.value[0], to: drawRange.value[1], tz, page: drawPage.value, size: drawSize });
    draws.value = data.list;
    drawTotal.value = data.total;
  } catch (e) {
    drawError.value = apiErrorText(e);
  } finally {
    drawLoading.value = false;
  }
}

function searchDraws() {
  drawPage.value = 1;
  void loadDraws();
}

onMounted(() => {
  void loadDaily();
  void loadDraws();
});
</script>

<template>
  <el-card shadow="never">
    <el-tabs v-model="tab">
      <!-- 每日報表 -->
      <el-tab-pane :label="t('reports.daily')" name="daily">
        <div class="reports-toolbar">
          <el-date-picker
            v-model="dailyRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            :clearable="false"
            :start-placeholder="t('audit.from')"
            :end-placeholder="t('audit.to')"
          />
          <el-button type="primary" :loading="dailyLoading" @click="loadDaily">{{ t("audit.search") }}</el-button>
          <el-switch v-model="excludeBots" :active-text="t('bots.exclude')" @change="loadDaily" />
          <ExportButton url="/admin/exports/daily-report" :params="() => ({ from: dailyRange[0], to: dailyRange[1], excludeBots })" />
          <span class="reports-note">{{ t("reports.dailyHint", { tz }) }}</span>
        </div>
        <el-alert v-if="dailyError" :title="dailyError" type="error" show-icon :closable="false" class="reports-alert" />
        <el-table
          v-loading="dailyLoading"
          :data="daily?.days ?? []"
          size="small"
          show-summary
          :summary-method="dailySummary"
          max-height="560"
          :empty-text="t('reports.empty')"
        >
          <el-table-column prop="date" :label="t('dashboard.date')" min-width="110" fixed />
          <el-table-column :label="t('dashboard.betAmount')" align="right" min-width="100">
            <template #default="{ row }">{{ int(row.betAmount) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.payout')" align="right" min-width="100">
            <template #default="{ row }">{{ int(row.payout) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.profit')" align="right" min-width="100">
            <template #default="{ row }">{{ signed(row.profit) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.payoutRatio')" align="right" min-width="90">
            <template #default="{ row }">{{ ratio(row.payoutRatio) }}</template>
          </el-table-column>
          <el-table-column :label="t('settings.fields.signupBonus')" align="right" min-width="100">
            <template #default="{ row }">{{ int(row.signupBonus) }}</template>
          </el-table-column>
          <el-table-column :label="t('settings.fields.dailyBonus')" align="right" min-width="100">
            <template #default="{ row }">{{ int(row.dailyBonus) }}</template>
          </el-table-column>
          <el-table-column :label="t('reports.adjustment')" align="right" min-width="100">
            <template #default="{ row }">{{ signed(row.adjustment) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.newUsers')" align="right" min-width="80">
            <template #default="{ row }">{{ int(row.newUsers) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.bettors')" align="right" min-width="90">
            <template #default="{ row }">{{ int(row.bettors) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.tickets')" align="right" min-width="80">
            <template #default="{ row }">{{ int(row.tickets) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.lines')" align="right" min-width="80">
            <template #default="{ row }">{{ int(row.lines) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- 每期報表 -->
      <el-tab-pane :label="t('reports.draws')" name="draws" lazy>
        <div class="reports-toolbar">
          <el-date-picker
            v-model="drawRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            :clearable="false"
            :start-placeholder="t('audit.from')"
            :end-placeholder="t('audit.to')"
          />
          <el-button type="primary" :loading="drawLoading" @click="searchDraws">{{ t("audit.search") }}</el-button>
          <ExportButton url="/admin/exports/draw-report" :params="() => ({ from: drawRange[0], to: drawRange[1] })" />
          <span class="reports-note">{{ t("reports.drawsHint") }}</span>
        </div>
        <el-alert v-if="drawError" :title="drawError" type="error" show-icon :closable="false" class="reports-alert" />
        <el-table v-loading="drawLoading" :data="draws" size="small" row-key="drawNo" :empty-text="t('reports.empty')">
          <el-table-column prop="drawNo" :label="t('draws.drawNo')" min-width="130" fixed />
          <el-table-column :label="t('draws.drawAt')" min-width="160">
            <template #default="{ row }">{{ formatDateTime(row.drawAt, locale) }}</template>
          </el-table-column>
          <el-table-column :label="t('draws.status')" min-width="90">
            <template #default="{ row }">{{ tc("drawStatus", row.status) }}</template>
          </el-table-column>
          <el-table-column :label="t('draws.numbers')" min-width="230">
            <template #default="{ row }">
              <NumberBalls v-if="row.numbers" :numbers="row.numbers" :special="row.specialNumber" />
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('dashboard.tickets')" align="right" min-width="70">
            <template #default="{ row }">{{ int(row.tickets) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.betAmount')" align="right" min-width="90">
            <template #default="{ row }">{{ int(row.betAmount) }}</template>
          </el-table-column>
          <el-table-column :label="t('dashboard.payout')" align="right" min-width="90">
            <template #default="{ row }">{{ int(row.payout) }}</template>
          </el-table-column>
          <el-table-column :label="t('reports.profit')" align="right" min-width="90">
            <template #default="{ row }">{{ signed(row.profit) }}</template>
          </el-table-column>
          <el-table-column :label="t('draws.winners')" align="right" min-width="80">
            <template #default="{ row }">{{ row.winnerCount == null ? "—" : int(row.winnerCount) }}</template>
          </el-table-column>
          <el-table-column :label="t('draws.pool')" align="right" min-width="100">
            <template #default="{ row }">{{ row.poolAmount == null ? "—" : int(row.poolAmount) }}</template>
          </el-table-column>
          <el-table-column :label="t('draws.rollover')" align="right" min-width="100">
            <template #default="{ row }">{{ row.jackpotRollover == null ? "—" : int(row.jackpotRollover) }}</template>
          </el-table-column>
          <el-table-column :label="t('settings.version')" align="right" min-width="70">
            <template #default="{ row }">v{{ row.settingsVersion }}</template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-if="drawTotal > drawSize"
          v-model:current-page="drawPage"
          :page-size="drawSize"
          :total="drawTotal"
          layout="total, prev, pager, next"
          class="reports-pagination"
          @current-change="loadDraws"
        />
      </el-tab-pane>
    </el-tabs>
  </el-card>
</template>

<style scoped>
.reports-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}
.reports-note {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.reports-alert {
  margin-bottom: 12px;
}
.reports-pagination {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
