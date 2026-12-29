<script setup lang="ts">
// 指定開獎號碼（期數監控頁，SUPER_ADMIN）：只有本機 / 測試環境有這組 API；線上是 40400，整個區塊不顯示
import { computed, onMounted, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useI18n } from "vue-i18n";
import { deleteDrawOverride, listDrawOverrides, setDrawOverride, type DrawOverrides } from "@/api/drawOverrides";
import { ApiError } from "@/api/http";
import { apiErrorText } from "@/i18n";
import NumberBalls from "@/components/NumberBalls.vue";

const emit = defineEmits<{ changed: [] }>();
const { t } = useI18n();

const available = ref(false);
const data = ref<DrawOverrides | null>(null);
const drawNo = ref("");
const numbers = ref<(number | undefined)[]>(Array(6).fill(undefined));
const special = ref<number | undefined>(undefined);
const saving = ref(false);

async function load() {
  try {
    data.value = await listDrawOverrides();
    available.value = true;
    if (!drawNo.value || !data.value.upcoming.includes(drawNo.value)) drawNo.value = data.value.upcoming[0] ?? "";
  } catch (e) {
    // 線上沒有這組 API：不顯示，也不報錯
    available.value = false;
    if (!(e instanceof ApiError && e.code === 40400)) ElMessage.error(apiErrorText(e));
  }
}

const picked = computed(() => [...numbers.value, special.value].filter((n): n is number => n != null));
const valid = computed(() => picked.value.length === 7 && new Set(picked.value).size === 7);

function randomFill() {
  const pool = Array.from({ length: data.value?.maxNumber ?? 0 }, (_, i) => i + 1);
  for (let i = pool.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [pool[i], pool[j]] = [pool[j]!, pool[i]!];
  }
  numbers.value = pool.slice(0, 6).sort((a, b) => a - b);
  special.value = pool[6];
}

async function save() {
  if (!valid.value) return;
  saving.value = true;
  try {
    await setDrawOverride(drawNo.value, numbers.value as number[], special.value!);
    ElMessage.success(t("drawOverride.saved", { drawNo: drawNo.value }));
    await load();
    emit("changed");
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    saving.value = false;
  }
}

async function remove(no: string) {
  try {
    await ElMessageBox.confirm(t("drawOverride.deleteConfirm", { drawNo: no }), t("drawOverride.title"), {
      type: "warning",
      confirmButtonText: t("players.confirm"),
      cancelButtonText: t("admins.cancel"),
    });
  } catch {
    return;
  }
  try {
    await deleteDrawOverride(no);
    await load();
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  }
}

onMounted(load);
</script>

<template>
  <el-card v-if="available && data" shadow="never" class="ov-card">
    <template #header>
      <div class="ov-head">
        <span class="ov-title">{{ t("drawOverride.title") }}</span>
        <el-tag type="warning" effect="dark">{{ t("drawOverride.localOnly") }}</el-tag>
      </div>
    </template>
    <el-alert :title="t('drawOverride.hint')" type="warning" :closable="false" class="ov-alert" />

    <div class="ov-form">
      <el-select v-model="drawNo" class="ov-draw" :placeholder="t('drawOverride.drawNo')">
        <el-option v-for="no in data.upcoming" :key="no" :label="no" :value="no" />
      </el-select>
      <el-input-number v-for="i in 6" :key="i" v-model="numbers[i - 1]" :min="1" :max="data.maxNumber" :precision="0"
        size="small" controls-position="right" class="ov-num" />
      <span class="ov-plus">+</span>
      <el-input-number v-model="special" :min="1" :max="data.maxNumber" :precision="0" size="small" controls-position="right"
        class="ov-num ov-special" />
      <el-button size="small" @click="randomFill">{{ t("drawOverride.random") }}</el-button>
      <el-button size="small" type="primary" :disabled="!valid || !drawNo" :loading="saving" @click="save">{{ t("drawOverride.save") }}</el-button>
    </div>
    <div v-if="picked.length === 7 && !valid" class="ov-error">{{ t("drawOverride.duplicate") }}</div>

    <el-table :data="data.overrides" size="small" :empty-text="t('drawOverride.none')" class="ov-table">
      <el-table-column :label="t('drawOverride.drawNo')" prop="drawNo" width="160" />
      <el-table-column :label="t('draws.numbers')">
        <template #default="{ row }"><NumberBalls :numbers="row.numbers" :special="row.specialNumber" /></template>
      </el-table-column>
      <el-table-column width="100" align="right">
        <template #default="{ row }">
          <el-button link type="danger" @click="remove(row.drawNo)">{{ t("drawOverride.delete") }}</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>
</template>

<style scoped>
.ov-card {
  margin-top: 16px;
}
.ov-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.ov-title {
  font-weight: 600;
}
.ov-alert {
  margin-bottom: 12px;
}
.ov-form {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.ov-draw {
  width: 170px;
}
.ov-num {
  width: 78px;
}
.ov-special :deep(input) {
  color: var(--el-color-danger);
  font-weight: 600;
}
.ov-plus {
  color: var(--el-text-color-secondary);
}
.ov-error {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-color-danger);
}
.ov-table {
  margin-top: 12px;
}
</style>
