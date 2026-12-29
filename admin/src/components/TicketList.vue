<script setup lang="ts">
// 注單列表：注單查詢頁（可篩選全部條件）和玩家詳情（固定 userId）共用；點一列看詳情
import { onMounted, reactive, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { searchTickets, type AdminTicket, type BetType, type TicketStatus } from "@/api/tickets";
import ExportButton from "@/components/ExportButton.vue";
import TicketDetailDrawer from "@/components/TicketDetailDrawer.vue";
import { apiErrorText, tc } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatInt } from "@/utils/number";

const props = defineProps<{
  /** 固定只看這個玩家（玩家詳情用）；有給就不顯示玩家欄位 */
  userId?: string;
  /** 一開始的期數條件（例如從網址 ?drawNo= 帶進來） */
  initialDrawNo?: string;
}>();

const STATUSES: TicketStatus[] = ["PENDING", "LOST", "WON", "PAID"];
const BET_TYPES: BetType[] = ["SINGLE", "MULTIPLE", "BANKER"];
const STATUS_TAG = { PENDING: "info", LOST: "info", WON: "warning", PAID: "success" } as const;

const { t, locale } = useI18n();
const int = (v: number) => formatInt(v, locale.value);
const time = (iso: string) => formatDateTime(iso, locale.value);

const filters = reactive({
  drawNo: props.initialDrawNo ?? "",
  status: "" as TicketStatus | "",
  betType: "" as BetType | "",
});
const rows = ref<AdminTicket[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const loadError = ref("");
const openTicketId = ref<string | null>(null);

async function load() {
  loading.value = true;
  loadError.value = "";
  try {
    const data = await searchTickets({
      userId: props.userId,
      drawNo: filters.drawNo.trim() || undefined,
      status: filters.status || undefined,
      betType: filters.betType || undefined,
      page: page.value,
      size: size.value,
    });
    rows.value = data.list;
    total.value = data.total;
  } catch (e) {
    loadError.value = apiErrorText(e);
  } finally {
    loading.value = false;
  }
}

function search() {
  page.value = 1;
  void load();
}

function reset() {
  Object.assign(filters, { drawNo: "", status: "", betType: "" });
  search();
}

watch(() => props.userId, search);
onMounted(load);

/** 匯出用：跟畫面上的篩選一樣 */
const exportParams = () => ({
  userId: props.userId,
  drawNo: filters.drawNo.trim() || undefined,
  status: filters.status || undefined,
  betType: filters.betType || undefined,
});

defineExpose({ reload: load });
</script>

<template>
  <div>
    <el-form inline class="ticket-filters" @submit.prevent="search">
      <el-form-item :label="t('draws.drawNo')">
        <el-input v-model="filters.drawNo" clearable :placeholder="t('tickets.drawNoHint')" style="width: 160px" />
      </el-form-item>
      <el-form-item :label="t('tickets.status')">
        <el-select v-model="filters.status" :placeholder="t('audit.all')" clearable style="width: 120px">
          <el-option v-for="s in STATUSES" :key="s" :label="t(`ticketStatus.${s}`)" :value="s" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('dashboard.betType')">
        <el-select v-model="filters.betType" :placeholder="t('audit.all')" clearable style="width: 110px">
          <el-option v-for="b in BET_TYPES" :key="b" :label="t(`betType.${b}`)" :value="b" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" native-type="submit">{{ t("audit.search") }}</el-button>
        <el-button @click="reset">{{ t("audit.reset") }}</el-button>
        <ExportButton url="/admin/exports/tickets" :params="exportParams" />
      </el-form-item>
    </el-form>

    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="ticket-alert">
      <el-button size="small" @click="load">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-table
      v-loading="loading"
      :data="rows"
      row-key="id"
      :empty-text="t('tickets.empty')"
      class="ticket-table"
      @row-click="(row: AdminTicket) => (openTicketId = row.id)"
    >
      <el-table-column :label="t('tickets.createdAt')" min-width="170">
        <template #default="{ row }">{{ time(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column v-if="!userId" :label="t('tickets.player')" min-width="140">
        <template #default="{ row }">
          <router-link v-if="row.username" :to="{ name: 'player', params: { id: row.userId } }" @click.stop>
            {{ row.username }}
          </router-link>
          <span v-else class="muted">{{ row.userId }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="drawNo" :label="t('draws.drawNo')" min-width="130" />
      <el-table-column :label="t('dashboard.betType')" min-width="80">
        <template #default="{ row }">{{ tc("betType", row.betType) }}</template>
      </el-table-column>
      <el-table-column :label="t('dashboard.lines')" align="right" min-width="70">
        <template #default="{ row }">{{ int(row.lineCount) }}</template>
      </el-table-column>
      <el-table-column :label="t('tickets.cost')" align="right" min-width="90">
        <template #default="{ row }">{{ int(row.cost) }}</template>
      </el-table-column>
      <el-table-column :label="t('tickets.status')" min-width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="STATUS_TAG[row.status as TicketStatus]" effect="plain">{{ tc("ticketStatus", row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('dashboard.payout')" align="right" min-width="90">
        <template #default="{ row }">{{ int(row.payout) }}</template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="total, prev, pager, next"
      class="ticket-pagination"
      @current-change="load"
    />

    <TicketDetailDrawer :ticket-id="openTicketId" @close="openTicketId = null" />
  </div>
</template>

<style scoped>
.ticket-filters {
  margin-bottom: 8px;
}
.ticket-alert {
  margin-bottom: 16px;
}
.ticket-table :deep(.el-table__row) {
  cursor: pointer;
}
.ticket-pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
.muted {
  color: var(--el-text-color-secondary);
}
</style>
