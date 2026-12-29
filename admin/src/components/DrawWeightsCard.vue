<script setup lang="ts">
// 開獎權重（遊戲設定頁）：看：任何角色；改：SUPER_ADMIN。存成新版本、下一期生效，會公開在遊戲端的規則頁
import { computed, ref, watch } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useI18n } from "vue-i18n";
import { updateDrawWeights, type AdminSettings } from "@/api/settings";
import { apiErrorText } from "@/i18n";

const props = defineProps<{ settings: AdminSettings; canEdit: boolean }>();
const emit = defineEmits<{ saved: [] }>();
const { t } = useI18n();

const DEFAULT_WEIGHT = 10;
const MAX_WEIGHT = 100;
const SIMULATIONS = 20_000;

const maxNumber = computed(() => props.settings.structural.maxNumber);
const savedWeights = computed(() => props.settings.latest.drawWeights ?? null);
const weighted = computed(() => savedWeights.value !== null);

const editing = ref(false);
const form = ref<number[]>([]);
const saving = ref(false);

function startEdit() {
  form.value = savedWeights.value ? [...savedWeights.value] : Array(maxNumber.value).fill(DEFAULT_WEIGHT);
  editing.value = true;
}
watch(savedWeights, () => (editing.value = false));

const positive = computed(() => form.value.filter((w) => w > 0).length);
const valid = computed(() => form.value.length === maxNumber.value && positive.value >= 7);

const uniformChance = computed(() => 6 / maxNumber.value);

/**
 * 每個號碼開成正碼的機率（估算）：跟後端一樣依權重不放回地抽 7 個、前 6 個是正碼，模擬 2 萬次。
 * 只是給管理員預覽；存檔後遊戲端顯示的是後端模擬 20 萬次的值，會差一點點。
 */
function estimate(weights: number[]): number[] {
  const hits = new Array(weights.length).fill(0);
  for (let s = 0; s < SIMULATIONS; s++) {
    const w = [...weights];
    let total = w.reduce((a, b) => a + b, 0);
    for (let k = 0; k < 7; k++) {
      let r = Math.random() * total;
      let i = 0;
      while (r >= w[i]!) {
        r -= w[i]!;
        i++;
      }
      if (k < 6) hits[i]++;
      total -= w[i]!;
      w[i] = 0;
    }
  }
  // 權重一樣的號碼機率一定一樣：同一個權重的取平均，消掉模擬的隨機誤差
  const sum = new Map<number, number>();
  const count = new Map<number, number>();
  weights.forEach((w, i) => {
    sum.set(w, (sum.get(w) ?? 0) + hits[i]);
    count.set(w, (count.get(w) ?? 0) + 1);
  });
  return weights.map((w) => sum.get(w)! / count.get(w)! / SIMULATIONS);
}

const shownWeights = computed(() => (editing.value ? form.value : savedWeights.value) ?? Array(maxNumber.value).fill(DEFAULT_WEIGHT));
const chances = ref<number[]>([]);
let timer: ReturnType<typeof setTimeout> | undefined;
watch(
  shownWeights,
  (w) => {
    clearTimeout(timer);
    // 輸入時不要每打一個字就算一次
    timer = setTimeout(() => {
      // 全部一樣 = 等機率，直接是 6 / 球數（不用模擬）
      if (new Set(w).size === 1) chances.value = w.map(() => uniformChance.value);
      else chances.value = w.filter((x) => x > 0).length >= 7 ? estimate(w) : [];
    }, 250);
  },
  { deep: true, immediate: true },
);
const pct = (v: number | undefined) => (v == null ? "—" : `${(v * 100).toFixed(1)}%`);

async function save(weights: number[] | null) {
  try {
    await ElMessageBox.confirm(weights ? t("drawWeights.saveConfirm") : t("drawWeights.resetConfirm"), t("drawWeights.title"), {
      type: "warning",
      confirmButtonText: t("players.confirm"),
      cancelButtonText: t("admins.cancel"),
    });
  } catch {
    return;
  }
  saving.value = true;
  try {
    await updateDrawWeights(weights);
    ElMessage.success(t("drawWeights.saved"));
    emit("saved");
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <el-card shadow="never">
    <template #header>
      <div class="dw-head">
        <span class="dw-title">{{ t("drawWeights.title") }}</span>
        <el-tag :type="weighted ? 'warning' : 'success'" effect="plain">{{ weighted ? t("drawWeights.weighted") : t("drawWeights.uniform") }}</el-tag>
      </div>
    </template>
    <el-alert :title="t('drawWeights.hint')" type="info" :closable="false" class="dw-alert" />

    <div class="dw-grid">
      <div v-for="(w, i) in shownWeights" :key="i" class="dw-cell" :class="{ 'dw-zero': w === 0 }">
        <span class="dw-ball">{{ i + 1 }}</span>
        <el-input-number v-if="editing" v-model="form[i]" :min="0" :max="MAX_WEIGHT" :precision="0" size="small" controls-position="right" />
        <span v-else class="dw-weight">{{ w }}</span>
        <span class="dw-chance" :class="{ 'dw-up': (chances[i] ?? 0) > uniformChance + 0.01, 'dw-down': (chances[i] ?? 0) < uniformChance - 0.01 }">
          {{ pct(chances[i]) }}
        </span>
      </div>
    </div>
    <div class="dw-meta">{{ t("drawWeights.chanceHint", { uniform: pct(uniformChance) }) }}</div>

    <div v-if="canEdit" class="dw-actions">
      <template v-if="!editing">
        <el-button type="primary" plain @click="startEdit">{{ t("drawWeights.edit") }}</el-button>
        <el-button v-if="weighted" :loading="saving" @click="save(null)">{{ t("drawWeights.reset") }}</el-button>
      </template>
      <template v-else>
        <span v-if="!valid" class="dw-error">{{ t("drawWeights.needSeven") }}</span>
        <el-button @click="form = Array(maxNumber).fill(DEFAULT_WEIGHT)">{{ t("drawWeights.fillDefault") }}</el-button>
        <el-button @click="editing = false">{{ t("admins.cancel") }}</el-button>
        <el-button type="primary" :loading="saving" :disabled="!valid" @click="save(form)">{{ t("drawWeights.save") }}</el-button>
      </template>
    </div>
  </el-card>
</template>

<style scoped>
.dw-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.dw-title {
  font-weight: 600;
}
.dw-alert {
  margin-bottom: 12px;
}
.dw-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(120px, 1fr));
  gap: 8px;
}
.dw-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 4px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.dw-zero {
  opacity: 0.45;
}
.dw-ball {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--el-color-primary-light-8);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.dw-weight {
  font-size: 16px;
  font-weight: 600;
}
.dw-chance {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}
.dw-up {
  color: var(--el-color-danger);
}
.dw-down {
  color: var(--el-color-primary);
}
.dw-meta {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.dw-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
}
.dw-error {
  font-size: 12px;
  color: var(--el-color-danger);
}
.dw-cell :deep(.el-input-number) {
  width: 96px;
}
</style>
