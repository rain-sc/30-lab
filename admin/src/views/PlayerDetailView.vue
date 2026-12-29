<script setup lang="ts">
// 玩家詳情（OPERATOR 以上）：基本資料、累計、停用 / 啟用、踢下線、調整積分；分頁看積分流水、注單
import { computed, onMounted, reactive, ref, watch } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useI18n } from "vue-i18n";
import { useRoute } from "vue-router";
import {
  adjustPoints,
  getPlayer,
  kickPlayer,
  listTransactions,
  resetPlayerPassword,
  setPlayerDisabled,
  type AdminPlayerDetail,
  type AdminWalletTransaction,
} from "@/api/players";
import ExportButton from "@/components/ExportButton.vue";
import TicketList from "@/components/TicketList.vue";
import { useFieldErrors } from "@/composables/useFieldErrors";
import { apiErrorText, tc } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatInt, formatSigned } from "@/utils/number";

const { t, locale } = useI18n();
const route = useRoute();
const int = (v: number) => formatInt(v, locale.value);
const signed = (v: number) => formatSigned(v, locale.value);
const time = (iso: string | null | undefined) => (iso ? formatDateTime(iso, locale.value) : "—");

const playerId = computed(() => String(route.params.id));

// ===== 基本資料 =====
const detail = ref<AdminPlayerDetail | null>(null);
const loading = ref(false);
const loadError = ref("");

async function load() {
  loading.value = true;
  loadError.value = "";
  try {
    detail.value = await getPlayer(playerId.value);
  } catch (e) {
    loadError.value = apiErrorText(e);
  } finally {
    loading.value = false;
  }
}

// ===== 停用 / 啟用、踢下線（都先確認） =====
const acting = ref(false);

async function toggleDisabled() {
  const p = detail.value?.player;
  if (!p) return;
  const disabling = !p.disabled;
  try {
    await ElMessageBox.confirm(
      disabling ? t("players.disableConfirm", { name: p.username }) : t("players.enableConfirm", { name: p.username }),
      disabling ? t("players.disable") : t("players.enable"),
      { type: disabling ? "warning" : "info", confirmButtonText: t("players.confirm"), cancelButtonText: t("admins.cancel") },
    );
  } catch {
    return; // 取消
  }
  acting.value = true;
  try {
    await setPlayerDisabled(p.id, disabling);
    ElMessage.success(disabling ? t("players.disabledDone") : t("players.enabledDone"));
    await load();
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    acting.value = false;
  }
}

async function kick() {
  const p = detail.value?.player;
  if (!p) return;
  try {
    await ElMessageBox.confirm(t("players.kickConfirm", { name: p.username }), t("players.kick"), {
      type: "warning",
      confirmButtonText: t("players.confirm"),
      cancelButtonText: t("admins.cancel"),
    });
  } catch {
    return;
  }
  acting.value = true;
  try {
    const { kicked } = await kickPlayer(p.id);
    ElMessage[kicked ? "success" : "info"](kicked ? t("players.kicked") : t("players.notOnline"));
    await load();
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    acting.value = false;
  }
}

// ===== 重設密碼 =====
const passwordOpen = ref(false);
const resetting = ref(false);
const passwordForm = reactive({ password: "", confirm: "" });
const passwordErrors = useFieldErrors(["password", "confirm"] as const);

function openPassword() {
  Object.assign(passwordForm, { password: "", confirm: "" });
  passwordErrors.reset();
  passwordOpen.value = true;
}

async function submitPassword() {
  const p = detail.value?.player;
  if (!p || resetting.value) return;
  passwordErrors.reset();
  // 兩次不一樣是前端自己擋（後端只收一個密碼）
  if (passwordForm.password !== passwordForm.confirm) {
    passwordErrors.fieldErrors.confirm = t("players.passwordMismatch");
    return;
  }
  resetting.value = true;
  try {
    const { kicked } = await resetPlayerPassword(p.id, passwordForm.password);
    passwordOpen.value = false;
    ElMessage.success(kicked ? t("players.passwordResetKicked") : t("players.passwordReset"));
    await load();
  } catch (e) {
    passwordErrors.show(e);
  } finally {
    // 不管成功失敗都清掉，密碼不要留在記憶體的表單裡
    passwordForm.password = "";
    passwordForm.confirm = "";
    resetting.value = false;
  }
}

// ===== 調整積分 =====
const adjustOpen = ref(false);
const adjusting = ref(false);
const adjustForm = reactive({ direction: "credit" as "credit" | "debit", amount: 0, reason: "", requestId: "" });
const adjustErrors = useFieldErrors(["amount", "reason"] as const);
const signedAmount = computed(() => (adjustForm.direction === "credit" ? adjustForm.amount : -adjustForm.amount));
const balanceAfter = computed(() => (detail.value ? detail.value.player.balance + signedAmount.value : 0));

function openAdjust() {
  // 每次開啟視窗產生新的 requestId：同一次的重送（雙擊、網路重試）只會調整一次
  Object.assign(adjustForm, { direction: "credit", amount: 0, reason: "", requestId: crypto.randomUUID() });
  adjustErrors.reset();
  adjustOpen.value = true;
}

async function submitAdjust() {
  const p = detail.value?.player;
  if (!p || adjusting.value) return;
  if (!adjustForm.amount) {
    adjustErrors.fieldErrors.amount = t("players.amountRequired");
    return;
  }
  adjusting.value = true;
  adjustErrors.reset();
  try {
    const res = await adjustPoints(p.id, { amount: signedAmount.value, reason: adjustForm.reason, requestId: adjustForm.requestId });
    adjustOpen.value = false;
    ElMessage.success(t("players.adjusted", { balance: int(res.balance) }));
    await Promise.all([load(), loadTx()]);
  } catch (e) {
    adjustErrors.show(e);
  } finally {
    adjusting.value = false;
  }
}

// ===== 積分流水 =====
const txRows = ref<AdminWalletTransaction[]>([]);
const txTotal = ref(0);
const txPage = ref(1);
const txSize = 20;
const txLoading = ref(false);
const txError = ref("");

async function loadTx() {
  txLoading.value = true;
  txError.value = "";
  try {
    const data = await listTransactions(playerId.value, txPage.value, txSize);
    txRows.value = data.list;
    txTotal.value = data.total;
  } catch (e) {
    txError.value = apiErrorText(e);
  } finally {
    txLoading.value = false;
  }
}

const tab = ref<"transactions" | "tickets">("transactions");

watch(playerId, () => {
  txPage.value = 1;
  void load();
  void loadTx();
});

onMounted(() => {
  void load();
  void loadTx();
});
</script>

<template>
  <div class="player">
    <el-page-header :title="t('players.back')" @back="$router.push({ name: 'players' })">
      <template #content>
        <span v-if="detail">{{ detail.player.username }}（{{ detail.player.nickname }}）</span>
      </template>
    </el-page-header>

    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false">
      <el-button size="small" @click="load">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-card v-loading="loading && !detail" shadow="never">
      <template v-if="detail">
        <div class="player-head">
          <div class="player-tags">
            <el-tag :type="detail.player.disabled ? 'danger' : 'success'" effect="plain">
              {{ detail.player.disabled ? t("admins.disabled") : t("admins.enabled") }}
            </el-tag>
            <el-tag v-if="detail.player.bot" type="info">{{ t("players.bot") }}</el-tag>
            <el-tag :type="detail.online ? 'primary' : 'info'" effect="plain">
              {{ detail.online ? t("players.online") : t("players.offline") }}
            </el-tag>
          </div>
          <div class="player-actions">
            <el-button type="primary" :disabled="acting" @click="openAdjust">{{ t("players.adjust") }}</el-button>
            <el-button :disabled="acting" @click="openPassword">{{ t("players.resetPassword") }}</el-button>
            <el-button :disabled="acting || !detail.online" @click="kick">{{ t("players.kick") }}</el-button>
            <el-button :type="detail.player.disabled ? 'success' : 'danger'" plain :loading="acting" @click="toggleDisabled">
              {{ detail.player.disabled ? t("players.enable") : t("players.disable") }}
            </el-button>
          </div>
        </div>

        <div class="player-tiles">
          <div class="tile">
            <div class="tile-label">{{ t("players.balance") }}</div>
            <div class="tile-value">{{ int(detail.player.balance) }}</div>
          </div>
          <div class="tile">
            <div class="tile-label">{{ t("dashboard.tickets") }}</div>
            <div class="tile-value">{{ int(detail.tickets) }}</div>
          </div>
          <div class="tile">
            <div class="tile-label">{{ t("players.totalBet") }}</div>
            <div class="tile-value">{{ int(detail.betAmount) }}</div>
          </div>
          <div class="tile">
            <div class="tile-label">{{ t("players.totalPayout") }}</div>
            <div class="tile-value">{{ int(detail.payout) }}</div>
          </div>
        </div>

        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item :label="t('players.id')">{{ detail.player.id }}</el-descriptions-item>
          <el-descriptions-item :label="t('players.createdAt')">{{ time(detail.player.createdAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('players.lastBetAt')">{{ time(detail.lastBetAt) }}</el-descriptions-item>
          <el-descriptions-item :label="t('players.disabledAt')">{{ time(detail.player.disabledAt) }}</el-descriptions-item>
        </el-descriptions>
      </template>
    </el-card>

    <el-card shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane :label="t('players.transactions')" name="transactions">
          <div class="player-tx-toolbar">
            <ExportButton :url="`/admin/exports/players/${encodeURIComponent(playerId)}/transactions`" />
          </div>
          <el-alert v-if="txError" :title="txError" type="error" show-icon :closable="false" class="player-alert">
            <el-button size="small" @click="loadTx">{{ t("app.retry") }}</el-button>
          </el-alert>
          <el-table v-loading="txLoading" :data="txRows" row-key="id" :empty-text="t('players.noTransactions')">
            <el-table-column :label="t('audit.time')" min-width="170">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column :label="t('players.txType')" min-width="100">
              <template #default="{ row }">{{ tc("txType", row.type) }}</template>
            </el-table-column>
            <el-table-column :label="t('players.amount')" align="right" min-width="100">
              <template #default="{ row }">{{ signed(row.amount) }}</template>
            </el-table-column>
            <el-table-column :label="t('players.balanceAfter')" align="right" min-width="110">
              <template #default="{ row }">{{ int(row.balanceAfter) }}</template>
            </el-table-column>
            <el-table-column :label="t('players.note')" min-width="160">
              <template #default="{ row }">{{ row.note ?? "" }}</template>
            </el-table-column>
          </el-table>
          <el-pagination
            v-if="txTotal > txSize"
            v-model:current-page="txPage"
            :page-size="txSize"
            :total="txTotal"
            layout="total, prev, pager, next"
            class="player-pagination"
            @current-change="loadTx"
          />
        </el-tab-pane>
        <el-tab-pane :label="t('nav.tickets')" name="tickets" lazy>
          <TicketList :user-id="playerId" />
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>

  <!-- 調整積分 -->
  <el-dialog v-model="adjustOpen" :title="t('players.adjust')" width="420px" :close-on-click-modal="false">
    <el-alert :title="t('players.adjustHint')" type="info" :closable="false" class="player-alert" />
    <el-alert v-if="adjustErrors.formError.value" :title="adjustErrors.formError.value" type="error" show-icon :closable="false" class="player-alert" />
    <el-form id="adjust-form" method="post" label-position="top" @submit.prevent="submitAdjust">
      <el-form-item :label="t('players.direction')">
        <el-radio-group v-model="adjustForm.direction">
          <el-radio-button value="credit">{{ t("players.credit") }}</el-radio-button>
          <el-radio-button value="debit">{{ t("players.debit") }}</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item :label="t('players.amount')" :error="adjustErrors.fieldErrors.amount">
        <el-input-number v-model="adjustForm.amount" :min="0" :max="1000000" :step="100" :precision="0" style="width: 100%" />
      </el-form-item>
      <el-form-item :label="t('players.reason')" :error="adjustErrors.fieldErrors.reason">
        <el-input v-model="adjustForm.reason" maxlength="100" show-word-limit :placeholder="t('players.reasonHint')" />
      </el-form-item>
      <p v-if="detail" class="player-preview">
        {{ t("players.preview", { before: int(detail.player.balance), change: signed(signedAmount), after: int(balanceAfter) }) }}
      </p>
    </el-form>
    <template #footer>
      <el-button @click="adjustOpen = false">{{ t("admins.cancel") }}</el-button>
      <el-button type="primary" native-type="submit" form="adjust-form" :loading="adjusting">{{ t("players.confirm") }}</el-button>
    </template>
  </el-dialog>

  <!-- 重設密碼 -->
  <el-dialog
    v-model="passwordOpen"
    :title="detail ? t('players.resetPasswordTitle', { name: detail.player.username }) : ''"
    width="420px"
    :close-on-click-modal="false"
  >
    <el-alert :title="t('players.resetPasswordHint')" type="warning" :closable="false" class="player-alert" />
    <el-alert v-if="passwordErrors.formError.value" :title="passwordErrors.formError.value" type="error" show-icon :closable="false" class="player-alert" />
    <el-form id="password-form" method="post" label-position="top" @submit.prevent="submitPassword">
      <el-form-item :label="t('players.newPassword')" :error="passwordErrors.fieldErrors.password">
        <el-input v-model="passwordForm.password" type="password" show-password autocomplete="new-password" maxlength="64" :placeholder="t('players.passwordRule')" />
      </el-form-item>
      <el-form-item :label="t('players.confirmPassword')" :error="passwordErrors.fieldErrors.confirm">
        <el-input v-model="passwordForm.confirm" type="password" show-password autocomplete="new-password" maxlength="64" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="passwordOpen = false">{{ t("admins.cancel") }}</el-button>
      <el-button type="primary" native-type="submit" form="password-form" :loading="resetting">{{ t("players.resetPassword") }}</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.player {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.player-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}
.player-tags,
.player-actions {
  display: flex;
  gap: 8px;
}
.player-tiles {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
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
.player-alert {
  margin-bottom: 16px;
}
.player-tx-toolbar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 8px;
}
.player-pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
.player-preview {
  margin: 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
