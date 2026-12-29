<script setup lang="ts">
// 注單詳情：基本資料 + 每一注的號碼和結果；已開獎的期會把中了的號碼標出來
import { ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { getDraw } from "@/api/draws";
import { getTicket, type AdminTicket } from "@/api/tickets";
import NumberBalls from "@/components/NumberBalls.vue";
import { apiErrorText } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatInt } from "@/utils/number";

const props = defineProps<{ ticketId: string | null }>();
const emit = defineEmits<{ close: [] }>();

const { t, locale } = useI18n();
const int = (v: number) => formatInt(v, locale.value);
const time = (iso: string | null | undefined) => (iso ? formatDateTime(iso, locale.value) : "—");

const ticket = ref<AdminTicket | null>(null);
const drawNumbers = ref<number[] | null>(null);
const drawSpecial = ref<number | null>(null);
const loading = ref(false);
const error = ref("");

watch(
  () => props.ticketId,
  async (id) => {
    ticket.value = null;
    drawNumbers.value = null;
    drawSpecial.value = null;
    error.value = "";
    if (!id) return;
    loading.value = true;
    try {
      ticket.value = await getTicket(id);
      // 開獎號碼只是用來標出中了哪幾個，失敗就不標
      const draw = await getDraw(ticket.value.drawNo).catch(() => null);
      drawNumbers.value = draw?.draw.numbers ?? null;
      drawSpecial.value = draw?.draw.specialNumber ?? null;
    } catch (e) {
      error.value = apiErrorText(e);
    } finally {
      loading.value = false;
    }
  },
  { immediate: true },
);

const STATUS_TAG = { PENDING: "info", LOST: "info", WON: "warning", PAID: "success" } as const;
</script>

<template>
  <el-drawer
    :model-value="ticketId !== null"
    :title="ticket ? t('tickets.detailTitle', { drawNo: ticket.drawNo }) : ''"
    size="520px"
    @update:model-value="(open: boolean) => { if (!open) emit('close'); }"
  >
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />
    <div v-loading="loading" class="ticket-detail">
      <template v-if="ticket">
        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item :label="t('tickets.player')" :span="2">
            {{ ticket.username ?? ticket.userId }}<template v-if="ticket.nickname">（{{ ticket.nickname }}）</template>
          </el-descriptions-item>
          <el-descriptions-item :label="t('dashboard.betType')">{{ t(`betType.${ticket.betType}`) }}</el-descriptions-item>
          <el-descriptions-item :label="t('tickets.status')">
            <el-tag size="small" :type="STATUS_TAG[ticket.status]" effect="plain">{{ t(`ticketStatus.${ticket.status}`) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item :label="t('dashboard.lines')">{{ int(ticket.lineCount) }}</el-descriptions-item>
          <el-descriptions-item :label="t('tickets.cost')">{{ int(ticket.cost) }}</el-descriptions-item>
          <el-descriptions-item :label="t('dashboard.payout')">{{ int(ticket.payout) }}</el-descriptions-item>
          <el-descriptions-item :label="t('tickets.createdAt')">{{ time(ticket.createdAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('tickets.settledAt')" :span="2">{{ time(ticket.settledAt) }}</el-descriptions-item>
          <el-descriptions-item v-if="ticket.numbers" :label="t('tickets.multipleNumbers')" :span="2">
            <NumberBalls :numbers="ticket.numbers" />
          </el-descriptions-item>
          <el-descriptions-item v-if="ticket.bankers" :label="t('tickets.bankers')" :span="2">
            <NumberBalls :numbers="ticket.bankers" />
          </el-descriptions-item>
          <el-descriptions-item v-if="ticket.legs" :label="t('tickets.legs')" :span="2">
            <NumberBalls :numbers="ticket.legs" />
          </el-descriptions-item>
          <el-descriptions-item :label="t('draws.numbers')" :span="2">
            <NumberBalls v-if="drawNumbers" :numbers="drawNumbers" :special="drawSpecial" />
            <span v-else>{{ t("tickets.notDrawn") }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <h4 class="ticket-detail-title">{{ t("tickets.lineList", { n: ticket.lineCount }) }}</h4>
        <el-table :data="ticket.lines ?? []" size="small" max-height="460">
          <el-table-column type="index" width="50" />
          <el-table-column :label="t('tickets.line')" min-width="200">
            <template #default="{ row, $index }">
              <NumberBalls
                :numbers="row"
                :hits="drawNumbers"
                :special-hits="ticket.results?.[$index]?.specialHit ? drawSpecial : null"
              />
            </template>
          </el-table-column>
          <el-table-column :label="t('tickets.result')" min-width="110">
            <template #default="{ $index }">
              <template v-if="ticket.results?.[$index]">
                <span v-if="ticket.results[$index].tier">{{ t(`tier.${ticket.results[$index].tier}`) }}</span>
                <span v-else class="muted">{{ t("tickets.matched", { n: ticket.results[$index].matched }) }}</span>
              </template>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('draws.prize')" align="right" width="80">
            <template #default="{ $index }">{{ ticket.results?.[$index] ? int(ticket.results[$index].prize) : "—" }}</template>
          </el-table-column>
        </el-table>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
.ticket-detail {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
}
.ticket-detail-title {
  margin: 8px 0 0;
  font-size: 14px;
}
.muted {
  color: var(--el-text-color-secondary);
}
</style>
