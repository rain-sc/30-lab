<script setup lang="ts">
// 遊戲設定：看（任何角色）、改（SUPER_ADMIN）。每次儲存是一個新版本；獎金、下注上限下一期才生效，獎勵立刻生效
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useI18n } from "vue-i18n";
import { getSettings, listSettingsHistory, updateSettings, type AdminSettings, type GameSettings } from "@/api/settings";
import { useFieldErrors } from "@/composables/useFieldErrors";
import { apiErrorText } from "@/i18n";
import { useAuthStore } from "@/stores/auth";
import DrawWeightsCard from "@/components/DrawWeightsCard.vue";
import { formatDateTime } from "@/utils/datetime";
import { formatInt } from "@/utils/number";

const { t, locale } = useI18n();
const auth = useAuthStore();
const int = (v: number) => formatInt(v, locale.value);
const time = (iso: string) => formatDateTime(iso, locale.value);
const canEdit = computed(() => auth.hasRole("SUPER_ADMIN"));

// 表單欄位：分組（group）+ 名稱（key）；40001 的 field 是「group.key」
const PRIZE_KEYS = ["jackpotFloor", "jackpotRatePercent", "second", "third", "fourth", "fifth", "sixth", "seventh"] as const;
const BETTING_KEYS = ["maxLines", "maxMultipleNumbers", "maxBankerLines"] as const;
const BONUS_KEYS = ["signupBonus", "dailyBonus"] as const;
const FIELDS = [
  ...PRIZE_KEYS.map((k) => `prizes.${k}` as const),
  ...BETTING_KEYS.map((k) => `betting.${k}` as const),
  ...BONUS_KEYS.map((k) => `bonuses.${k}` as const),
];
/** 跟後端 @Min / @Max 一樣，輸入框先擋一次 */
const LIMITS: Record<string, [number, number]> = {
  jackpotFloor: [1, 1_000_000_000],
  jackpotRatePercent: [1, 100],
  maxLines: [1, 500],
  maxMultipleNumbers: [7, 15],
  maxBankerLines: [1, 5000],
  signupBonus: [0, 1_000_000],
  dailyBonus: [0, 1_000_000],
};
const limit = (key: string): [number, number] => LIMITS[key] ?? [1, 100_000_000];

const data = ref<AdminSettings | null>(null);
const loading = ref(false);
const loadError = ref("");
const saving = ref(false);
const form = reactive({
  prizes: {} as Record<(typeof PRIZE_KEYS)[number], number>,
  betting: {} as Record<(typeof BETTING_KEYS)[number], number>,
  bonuses: {} as Record<(typeof BONUS_KEYS)[number], number>,
});
const errors = useFieldErrors(FIELDS);

function fillForm(s: GameSettings) {
  Object.assign(form.prizes, s.prizes);
  Object.assign(form.betting, s.betting);
  Object.assign(form.bonuses, s.bonuses);
  errors.reset();
}

async function load() {
  loading.value = true;
  loadError.value = "";
  try {
    data.value = await getSettings();
    fillForm(data.value.latest);
  } catch (e) {
    loadError.value = apiErrorText(e);
  } finally {
    loading.value = false;
  }
}

const pendingNextDraw = computed(() => data.value !== null && data.value.currentDraw.settingsVersion !== data.value.latest.version);

/** 跟目前版本比，改了哪些欄位（確認視窗列出來） */
const changes = computed(() => {
  const latest = data.value?.latest;
  if (!latest) return [];
  const out: { label: string; from: number; to: number }[] = [];
  for (const k of PRIZE_KEYS) if (form.prizes[k] !== latest.prizes[k]) out.push({ label: t(`settings.fields.${k}`), from: latest.prizes[k], to: form.prizes[k] });
  for (const k of BETTING_KEYS) if (form.betting[k] !== latest.betting[k]) out.push({ label: t(`settings.fields.${k}`), from: latest.betting[k], to: form.betting[k] });
  for (const k of BONUS_KEYS) if (form.bonuses[k] !== latest.bonuses[k]) out.push({ label: t(`settings.fields.${k}`), from: latest.bonuses[k], to: form.bonuses[k] });
  return out;
});

async function save() {
  if (!data.value || saving.value) return;
  if (changes.value.length === 0) {
    ElMessage.info(t("settings.noChanges"));
    return;
  }
  const lines = changes.value.map((c) => `${c.label}：${int(c.from)} → ${int(c.to)}`).join("\n");
  try {
    await ElMessageBox.confirm(`${lines}\n\n${t("settings.confirmHint")}`, t("settings.confirmTitle", { version: data.value.latest.version + 1 }), {
      confirmButtonText: t("players.confirm"),
      cancelButtonText: t("admins.cancel"),
      customStyle: { whiteSpace: "pre-line" },
    });
  } catch {
    return;
  }
  saving.value = true;
  errors.reset();
  try {
    const saved = await updateSettings({ prizes: { ...form.prizes }, betting: { ...form.betting }, bonuses: { ...form.bonuses } });
    ElMessage.success(t("settings.saved", { version: saved.version }));
    await Promise.all([load(), loadHistory()]);
  } catch (e) {
    errors.show(e);
  } finally {
    saving.value = false;
  }
}

// ===== 歷史 =====
const history = ref<GameSettings[]>([]);
const historyTotal = ref(0);
const historyPage = ref(1);
const historySize = 10;
const historyLoading = ref(false);

async function loadHistory() {
  historyLoading.value = true;
  try {
    const page = await listSettingsHistory(historyPage.value, historySize);
    history.value = page.list;
    historyTotal.value = page.total;
  } catch {
    // 歷史只是輔助，失敗不擋主畫面
  } finally {
    historyLoading.value = false;
  }
}

onMounted(() => {
  void load();
  void loadHistory();
});
</script>

<template>
  <div class="settings">
    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false">
      <el-button size="small" @click="load">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-card v-loading="loading && !data" shadow="never">
      <template #header>
        <div class="settings-head">
          <span class="settings-title">{{ t("settings.title") }}<template v-if="data"> · v{{ data.latest.version }}</template></span>
          <div v-if="canEdit" class="settings-actions">
            <el-button :disabled="saving || changes.length === 0" @click="data && fillForm(data.latest)">{{ t("settings.reset") }}</el-button>
            <el-button type="primary" :loading="saving" :disabled="changes.length === 0" @click="save">{{ t("settings.save") }}</el-button>
          </div>
        </div>
      </template>

      <template v-if="data">
        <el-alert v-if="pendingNextDraw" type="warning" :closable="false" show-icon class="settings-alert"
          :title="t('settings.pending', { drawNo: data.currentDraw.drawNo, current: data.currentDraw.settingsVersion, latest: data.latest.version })" />
        <el-alert v-if="!canEdit" type="info" :closable="false" class="settings-alert" :title="t('settings.readOnly')" />
        <el-alert v-if="errors.formError.value" :title="errors.formError.value" type="error" show-icon :closable="false" class="settings-alert" />

        <el-form label-position="top" :disabled="!canEdit" @submit.prevent="save">
          <h4 class="settings-group">{{ t("settings.groups.prizes") }} <span class="settings-note">{{ t("settings.nextDraw") }}</span></h4>
          <div class="settings-grid">
            <el-form-item v-for="k in PRIZE_KEYS" :key="k" :label="t(`settings.fields.${k}`)" :error="errors.fieldErrors[`prizes.${k}`]">
              <el-input-number v-model="form.prizes[k]" :min="limit(k)[0]" :max="limit(k)[1]" :precision="0" :controls="false" style="width: 100%" />
            </el-form-item>
          </div>
          <h4 class="settings-group">{{ t("settings.groups.betting") }} <span class="settings-note">{{ t("settings.nextDraw") }}</span></h4>
          <div class="settings-grid">
            <el-form-item v-for="k in BETTING_KEYS" :key="k" :label="t(`settings.fields.${k}`)" :error="errors.fieldErrors[`betting.${k}`]">
              <el-input-number v-model="form.betting[k]" :min="limit(k)[0]" :max="limit(k)[1]" :precision="0" :controls="false" style="width: 100%" />
            </el-form-item>
          </div>
          <h4 class="settings-group">{{ t("settings.groups.bonuses") }} <span class="settings-note">{{ t("settings.immediate") }}</span></h4>
          <div class="settings-grid">
            <el-form-item v-for="k in BONUS_KEYS" :key="k" :label="t(`settings.fields.${k}`)" :error="errors.fieldErrors[`bonuses.${k}`]">
              <el-input-number v-model="form.bonuses[k]" :min="limit(k)[0]" :max="limit(k)[1]" :precision="0" :controls="false" style="width: 100%" />
            </el-form-item>
          </div>
        </el-form>
        <p class="settings-note">{{ t("settings.rulesHint") }}</p>

        <h4 class="settings-group">{{ t("settings.groups.structural") }} <span class="settings-note">{{ t("settings.structuralHint") }}</span></h4>
        <el-descriptions :column="4" size="small" border>
          <el-descriptions-item :label="t('settings.fields.maxNumber')">{{ data.structural.maxNumber }}</el-descriptions-item>
          <el-descriptions-item :label="t('settings.fields.pointsPerBet')">{{ data.structural.pointsPerBet }}</el-descriptions-item>
          <el-descriptions-item :label="t('settings.fields.drawInterval')">{{ t("settings.seconds", { n: data.structural.drawIntervalSeconds }) }}</el-descriptions-item>
          <el-descriptions-item :label="t('settings.fields.bettingCutoff')">{{ t("settings.seconds", { n: data.structural.bettingCutoffSeconds }) }}</el-descriptions-item>
        </el-descriptions>
      </template>
    </el-card>

    <DrawWeightsCard v-if="data" :settings="data" :can-edit="canEdit" @saved="load(); loadHistory()" />

    <el-card shadow="never">
      <template #header><span class="settings-title">{{ t("settings.history") }}</span></template>
      <el-table v-loading="historyLoading" :data="history" row-key="version" size="small">
        <el-table-column type="expand">
          <template #default="{ row }">
            <el-descriptions :column="4" size="small" border class="settings-history-detail">
              <el-descriptions-item v-for="k in PRIZE_KEYS" :key="k" :label="t(`settings.fields.${k}`)">{{ int(row.prizes[k]) }}</el-descriptions-item>
              <el-descriptions-item v-for="k in BETTING_KEYS" :key="k" :label="t(`settings.fields.${k}`)">{{ int(row.betting[k]) }}</el-descriptions-item>
              <el-descriptions-item v-for="k in BONUS_KEYS" :key="k" :label="t(`settings.fields.${k}`)">{{ int(row.bonuses[k]) }}</el-descriptions-item>
            </el-descriptions>
          </template>
        </el-table-column>
        <el-table-column :label="t('settings.version')" width="90">
          <template #default="{ row }">
            v{{ row.version }}
            <el-tag v-if="data && row.version === data.currentDraw.settingsVersion" size="small" type="success" effect="plain">{{ t("settings.inUse") }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('audit.time')" min-width="170">
          <template #default="{ row }">{{ time(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column :label="t('settings.createdBy')" min-width="120">
          <template #default="{ row }">{{ row.createdBy ?? t("settings.fromProperties") }}</template>
        </el-table-column>
        <el-table-column :label="t('settings.fields.second')" align="right">
          <template #default="{ row }">{{ int(row.prizes.second) }}</template>
        </el-table-column>
        <el-table-column :label="t('settings.fields.seventh')" align="right">
          <template #default="{ row }">{{ int(row.prizes.seventh) }}</template>
        </el-table-column>
        <el-table-column :label="t('settings.fields.dailyBonus')" align="right">
          <template #default="{ row }">{{ int(row.bonuses.dailyBonus) }}</template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-if="historyTotal > historySize"
        v-model:current-page="historyPage"
        :page-size="historySize"
        :total="historyTotal"
        layout="prev, pager, next"
        class="settings-pagination"
        @current-change="loadHistory"
      />
    </el-card>
  </div>
</template>

<style scoped>
.settings {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.settings-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.settings-title {
  font-weight: 600;
}
.settings-actions {
  display: flex;
  gap: 8px;
}
.settings-alert {
  margin-bottom: 12px;
}
.settings-group {
  margin: 16px 0 8px;
  font-size: 14px;
}
.settings-note {
  font-size: 12px;
  font-weight: normal;
  color: var(--el-text-color-secondary);
}
.settings-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  column-gap: 16px;
}
.settings-history-detail {
  padding: 4px 48px;
}
.settings-pagination {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
