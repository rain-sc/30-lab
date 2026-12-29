<script setup lang="ts">
// 期數監控（唯讀）：狀態篩選、卡住標示、每 10 秒自動更新；點一期看詳情（獎級、彩池、各玩法）
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { getDraw, listDraws, type AdminDraw, type AdminDrawDetail, type DrawStatus } from "@/api/draws";
import { apiErrorText, tc } from "@/i18n";
import { useAuthStore } from "@/stores/auth";
import DrawOverrideCard from "@/components/DrawOverrideCard.vue";
import { formatDateTime } from "@/utils/datetime";
import { formatInt } from "@/utils/number";

const auth = useAuthStore();
const STATUSES: DrawStatus[] = ["OPEN", "CLOSED", "DRAWN", "SETTLED"];
const REFRESH_MS = 10_000;

const { t, locale } = useI18n();
const int = (v: number) => formatInt(v, locale.value);
const time = (iso: string | null | undefined) => (iso ? formatDateTime(iso, locale.value) : "—");
/** 開出的順序 → 由小到大顯示 */
const sorted = (numbers: number[]) => [...numbers].sort((a, b) => a - b);

const STATUS_TAG: Record<DrawStatus, "primary" | "warning" | "info" | "success"> = {
  OPEN: "primary",
  CLOSED: "warning",
  DRAWN: "info",
  SETTLED: "success",
};

// ===== 列表 =====
const status = ref<DrawStatus | "">("");
const rows = ref<AdminDraw[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const loadError = ref("");
const autoRefresh = ref(true);
const lastUpdated = ref<Date | null>(null);

/** silent：自動更新時不蓋上 loading，畫面不會一直閃 */
async function load(silent = false) {
  if (!silent) loading.value = true;
  try {
    const data = await listDraws({ status: status.value || undefined, page: page.value, size: size.value });
    rows.value = data.list;
    total.value = data.total;
    loadError.value = "";
    lastUpdated.value = new Date();
  } catch (e) {
    loadError.value = apiErrorText(e);
  } finally {
    loading.value = false;
  }
}

watch(status, () => {
  page.value = 1;
  void load();
});

const stuckCount = computed(() => rows.value.filter((r) => r.stuck).length);
const rowClass = ({ row }: { row: AdminDraw }) => (row.stuck ? "row-stuck" : "");

let timer: ReturnType<typeof setInterval> | undefined;
function startTimer() {
  stopTimer();
  // 只在第 1 頁自動更新：翻到後面的頁看舊資料時，新期數會把列表往後推
  timer = setInterval(() => {
    if (autoRefresh.value && page.value === 1 && !document.hidden) void load(true);
  }, REFRESH_MS);
}
function stopTimer() {
  if (timer) clearInterval(timer);
}

onMounted(() => {
  void load();
  startTimer();
});
onBeforeUnmount(stopTimer);

// ===== 詳情 =====
const detail = ref<AdminDrawDetail | null>(null);
const detailOpen = ref(false);
const detailLoading = ref(false);
const detailError = ref("");

async function openDetail(row: AdminDraw) {
  detailOpen.value = true;
  detail.value = null;
  detailError.value = "";
  detailLoading.value = true;
  try {
    detail.value = await getDraw(row.drawNo);
  } catch (e) {
    detailError.value = apiErrorText(e);
  } finally {
    detailLoading.value = false;
  }
}
</script>

<template>
  <el-card shadow="never">
    <div class="draws-toolbar">
      <div class="draws-filters">
        <el-select v-model="status" :placeholder="t('draws.allStatus')" clearable style="width: 140px">
          <el-option v-for="s in STATUSES" :key="s" :label="t(`drawStatus.${s}`)" :value="s" />
        </el-select>
        <el-tag v-if="stuckCount > 0" type="danger" effect="dark">⚠ {{ t("draws.stuckCount", { n: stuckCount }) }}</el-tag>
      </div>
      <div class="draws-filters">
        <span v-if="lastUpdated" class="draws-updated">{{ t("draws.updatedAt", { time: time(lastUpdated.toISOString()) }) }}</span>
        <el-switch v-model="autoRefresh" :active-text="t('draws.autoRefresh')" />
        <el-button :loading="loading" @click="load()">{{ t("dashboard.refresh") }}</el-button>
      </div>
    </div>

    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="draws-alert">
      <el-button size="small" @click="load()">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-table
      v-loading="loading"
      :data="rows"
      row-key="drawNo"
      :row-class-name="rowClass"
      :empty-text="t('draws.empty')"
      @row-click="openDetail"
    >
      <el-table-column prop="drawNo" :label="t('draws.drawNo')" min-width="130" />
      <el-table-column :label="t('draws.status')" min-width="120">
        <template #default="{ row }">
          <el-tag size="small" :type="STATUS_TAG[row.status as DrawStatus]" effect="plain">{{ tc("drawStatus", row.status) }}</el-tag>
          <el-tooltip v-if="row.stuck" :content="t('draws.stuckHint')">
            <el-tag size="small" type="danger" class="draws-stuck">⚠ {{ t("draws.stuck") }}</el-tag>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column :label="t('draws.drawAt')" min-width="170">
        <template #default="{ row }">{{ time(row.drawAt) }}</template>
      </el-table-column>
      <el-table-column :label="t('draws.numbers')" min-width="230">
        <template #default="{ row }">
          <span v-if="row.numbers" class="balls">
            <span v-for="n in sorted(row.numbers)" :key="n" class="ball">{{ n }}</span>
            <span class="ball-plus">+</span>
            <span class="ball ball-special">{{ row.specialNumber }}</span>
          </span>
          <span v-else class="muted">—</span>
          <el-tag v-if="row.manualNumbers" size="small" type="warning" class="draws-manual">{{ t("drawOverride.tag") }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('dashboard.tickets')" align="right" min-width="80">
        <template #default="{ row }">{{ int(row.tickets) }}</template>
      </el-table-column>
      <el-table-column :label="t('dashboard.lines')" align="right" min-width="80">
        <template #default="{ row }">{{ int(row.lines) }}</template>
      </el-table-column>
      <el-table-column :label="t('dashboard.betAmount')" align="right" min-width="100">
        <template #default="{ row }">{{ int(row.betAmount) }}</template>
      </el-table-column>
      <el-table-column :label="t('dashboard.payout')" align="right" min-width="100">
        <template #default="{ row }">{{ int(row.payout) }}</template>
      </el-table-column>
      <el-table-column :label="t('draws.winners')" align="right" min-width="90">
        <template #default="{ row }">{{ row.winnerCount == null ? "—" : int(row.winnerCount) }}</template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="total, prev, pager, next"
      class="draws-pagination"
      @current-change="load()"
    />
  </el-card>
  <DrawOverrideCard v-if="auth.hasRole('SUPER_ADMIN')" @changed="load(true)" />

  <!-- 單期詳情 -->
  <el-drawer v-model="detailOpen" :title="detail ? t('draws.detailTitle', { drawNo: detail.draw.drawNo }) : ''" size="480px">
    <el-alert v-if="detailError" :title="detailError" type="error" show-icon :closable="false" />
    <div v-loading="detailLoading" class="detail">
      <template v-if="detail">
        <el-alert v-if="detail.draw.stuck" :title="t('draws.stuckHint')" type="error" show-icon :closable="false" />
        <!-- 注單查詢要 OPERATOR 以上 -->
        <router-link
          v-if="auth.hasRole('OPERATOR') && detail.draw.tickets > 0"
          :to="{ name: 'tickets', query: { drawNo: detail.draw.drawNo } }"
          class="detail-link"
        >{{ t("draws.viewTickets", { n: int(detail.draw.tickets) }) }} →</router-link>

        <el-descriptions :column="1" size="small" border>
          <el-descriptions-item :label="t('draws.status')">{{ t(`drawStatus.${detail.draw.status}`) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.openAt')">{{ time(detail.draw.openAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.closeAt')">{{ time(detail.draw.closeAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.drawAt')">{{ time(detail.draw.drawAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.drawnAt')">{{ time(detail.draw.drawnAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.settledAt')">{{ time(detail.draw.settledAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.numbers')">
            <span v-if="detail.draw.numbers" class="balls">
              <span v-for="n in sorted(detail.draw.numbers)" :key="n" class="ball">{{ n }}</span>
              <span class="ball-plus">+</span>
              <span class="ball ball-special">{{ detail.draw.specialNumber }}</span>
            </span>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item :label="t('draws.pool')">{{ detail.poolAmount == null ? "—" : int(detail.poolAmount) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.jackpotWinners')">{{ detail.jackpotWinners ?? "—" }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.rollover')">{{ detail.jackpotRollover == null ? "—" : int(detail.jackpotRollover) }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="detail-title">{{ t("draws.totals") }}</h4>
        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item :label="t('dashboard.tickets')">{{ int(detail.draw.tickets) }}</el-descriptions-item>
          <el-descriptions-item :label="t('dashboard.lines')">{{ int(detail.draw.lines) }}</el-descriptions-item>
          <el-descriptions-item :label="t('dashboard.betAmount')">{{ int(detail.draw.betAmount) }}</el-descriptions-item>
          <el-descriptions-item :label="t('dashboard.payout')">{{ int(detail.draw.payout) }}</el-descriptions-item>
          <el-descriptions-item :label="t('draws.winners')">{{ detail.draw.winnerCount ?? "—" }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="detail-title">{{ t("draws.tiers") }}</h4>
        <el-table v-if="detail.tiers.length" :data="detail.tiers" size="small">
          <el-table-column :label="t('draws.tier')">
            <template #default="{ row }">{{ tc("tier", row.tier) }}</template>
          </el-table-column>
          <el-table-column :label="t('draws.tierLines')" align="right">
            <template #default="{ row }">{{ int(row.lines) }}</template>
          </el-table-column>
          <el-table-column :label="t('draws.prize')" align="right">
            <template #default="{ row }">{{ int(row.prize) }}</template>
          </el-table-column>
        </el-table>
        <p v-else class="muted">{{ t("draws.notSettled") }}</p>

        <h4 class="detail-title">{{ t("dashboard.betTypes") }}</h4>
        <el-table :data="detail.betTypes" size="small">
          <el-table-column :label="t('dashboard.betType')">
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
        </el-table>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
.draws-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}
.draws-filters {
  display: flex;
  align-items: center;
  gap: 12px;
}
.draws-updated {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.draws-alert {
  margin-bottom: 16px;
}
.draws-stuck {
  margin-left: 6px;
}
.draws-pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
:deep(.row-stuck) {
  --el-table-tr-bg-color: var(--el-color-danger-light-9);
}
:deep(.el-table__row) {
  cursor: pointer;
}
.balls {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.ball {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 1px solid var(--el-border-color);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.ball-special {
  border-color: var(--el-color-warning);
  font-weight: 600;
}
.ball-plus {
  color: var(--el-text-color-secondary);
}
.muted {
  color: var(--el-text-color-secondary);
}
.detail {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
}
.detail-link {
  font-size: 13px;
  color: var(--el-color-primary);
}
.detail-title {
  margin: 8px 0 0;
  font-size: 14px;
}
</style>
