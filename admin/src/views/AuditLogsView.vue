<script setup lang="ts">
// 審計日誌（SUPER_ADMIN，唯讀）：篩選動作、結果、操作者、時間範圍；展開一列看內容、IP、User-Agent
import { onMounted, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { listAdmins } from "@/api/admins";
import { searchAuditLogs, type AuditAction, type AuditLogResponse } from "@/api/auditLogs";
import ExportButton from "@/components/ExportButton.vue";
import { apiErrorText, tc } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatSigned } from "@/utils/number";

const ACTIONS: AuditAction[] = [
  "ADMIN_LOGIN",
  "ADMIN_CREATE",
  "ADMIN_UPDATE",
  "PLAYER_UPDATE",
  "PLAYER_KICK",
  "PLAYER_ADJUST_POINTS",
  "PLAYER_RESET_PASSWORD",
  "SETTINGS_UPDATE",
  "MAINTENANCE_UPDATE",
  "ANNOUNCEMENT_CREATE",
  "ANNOUNCEMENT_UPDATE",
  "ANNOUNCEMENT_DELETE",
  "EXPORT_CSV",
  "BOTS_UPDATE",
];

const { t, te, locale } = useI18n();

// ===== 篩選 =====
const filters = reactive({
  action: "" as AuditAction | "",
  result: "" as "" | "success" | "failure",
  actorId: "",
  /** el-date-picker 的 datetimerange：[起, 迄]（Date） */
  range: null as [Date, Date] | null,
});

// ===== 列表 =====
const rows = ref<AuditLogResponse[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const loadError = ref("");

async function load() {
  loading.value = true;
  loadError.value = "";
  try {
    const data = await searchAuditLogs({
      action: filters.action || undefined,
      success: filters.result === "" ? undefined : filters.result === "success",
      actorId: filters.actorId || undefined,
      // Date → UTC ISO；後端的 to 不含，選到的「迄」那一秒也要包含，所以 +1 秒
      from: filters.range ? filters.range[0].toISOString() : undefined,
      to: filters.range ? new Date(filters.range[1].getTime() + 1000).toISOString() : undefined,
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

/** 匯出用：跟查詢一樣的條件 */
const exportParams = () => ({
  action: filters.action || undefined,
  success: filters.result === "" ? undefined : filters.result === "success",
  actorId: filters.actorId || undefined,
  from: filters.range ? filters.range[0].toISOString() : undefined,
  to: filters.range ? new Date(filters.range[1].getTime() + 1000).toISOString() : undefined,
});

function search() {
  page.value = 1;
  void load();
}

function resetFilters() {
  Object.assign(filters, { action: "", result: "", actorId: "", range: null });
  search();
}

// ===== 管理員名稱（篩選的下拉、把 targetId 顯示成帳號） =====
const adminOptions = ref<{ id: string; username: string }[]>([]);
const usernameById = ref(new Map<string, string>());

async function loadAdmins() {
  try {
    const data = await listAdmins(1, 100);
    adminOptions.value = data.list.map((a) => ({ id: a.id, username: a.username }));
    usernameById.value = new Map(data.list.map((a) => [a.id, a.username]));
  } catch {
    // 只是輔助顯示，失敗就顯示 id
  }
}

onMounted(() => {
  void load();
  void loadAdmins();
});

// ===== 顯示 =====
const time = (iso: string) => formatDateTime(iso, locale.value);
const targetText = (row: AuditLogResponse) => (row.targetId ? (usernameById.value.get(row.targetId) ?? row.targetId) : "—");

function errorText(code: number | null | undefined) {
  if (code == null) return "";
  const key = `apiErrors.${code}`;
  return te(key) ? `${code} ${t(key)}` : String(code);
}

function detailKey(key: string) {
  return te(`audit.detailKey.${key}`) ? t(`audit.detailKey.${key}`) : key;
}

function detailValue(key: string, value: unknown) {
  if (key === "role" && typeof value === "string" && te(`role.${value}`)) return t(`role.${value}`);
  if (key === "enabled" && typeof value === "boolean") return value ? t("admins.enabled") : t("admins.disabled");
  if (key === "passwordReset") return t("audit.yes");
  if ((key === "disabled" || key === "kicked" || key === "enabled" || key === "pinned") && typeof value === "boolean") return value ? t("audit.yes") : t("audit.no");
  if (key === "amount" && typeof value === "number") return formatSigned(value, locale.value);
  return typeof value === "string" ? value : JSON.stringify(value);
}

const detailEntries = (row: AuditLogResponse) => Object.entries(row.detail ?? {});
</script>

<template>
  <el-card shadow="never">
    <el-form inline class="audit-filters" @submit.prevent="search">
      <el-form-item :label="t('audit.action')">
        <el-select v-model="filters.action" :placeholder="t('audit.all')" clearable style="width: 180px">
          <el-option v-for="a in ACTIONS" :key="a" :label="t(`audit.actions.${a}`)" :value="a" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('audit.result')">
        <el-select v-model="filters.result" :placeholder="t('audit.all')" clearable style="width: 110px">
          <el-option :label="t('audit.success')" value="success" />
          <el-option :label="t('audit.failure')" value="failure" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('audit.actor')">
        <el-select v-model="filters.actorId" :placeholder="t('audit.all')" clearable filterable style="width: 150px">
          <el-option v-for="a in adminOptions" :key="a.id" :label="a.username" :value="a.id" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('audit.time')">
        <el-date-picker
          v-model="filters.range"
          type="datetimerange"
          :start-placeholder="t('audit.from')"
          :end-placeholder="t('audit.to')"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" native-type="submit">{{ t("audit.search") }}</el-button>
        <el-button @click="resetFilters">{{ t("audit.reset") }}</el-button>
        <ExportButton url="/admin/exports/audit-logs" :params="exportParams" />
      </el-form-item>
    </el-form>

    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="audit-alert">
      <el-button size="small" @click="load">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-table v-loading="loading" :data="rows" row-key="id" :empty-text="t('audit.empty')">
      <el-table-column type="expand">
        <template #default="{ row }">
          <el-descriptions :column="1" size="small" border class="audit-detail">
            <el-descriptions-item v-for="[k, v] in detailEntries(row)" :key="k" :label="detailKey(k)">
              {{ detailValue(k, v) }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('audit.actorId')">{{ row.actorId ?? "—" }}</el-descriptions-item>
            <el-descriptions-item :label="t('audit.targetId')">{{ row.targetId ?? "—" }}</el-descriptions-item>
            <el-descriptions-item label="IP">{{ row.ip ?? "—" }}</el-descriptions-item>
            <el-descriptions-item label="User-Agent">{{ row.userAgent ?? "—" }}</el-descriptions-item>
          </el-descriptions>
        </template>
      </el-table-column>
      <el-table-column :label="t('audit.time')" min-width="170">
        <template #default="{ row }">{{ time(row.at) }}</template>
      </el-table-column>
      <el-table-column :label="t('audit.action')" min-width="130">
        <template #default="{ row }">{{ tc("audit.actions", row.action) }}</template>
      </el-table-column>
      <el-table-column :label="t('audit.result')" min-width="200">
        <template #default="{ row }">
          <el-tag v-if="row.success" size="small" type="success" effect="plain">{{ t("audit.success") }}</el-tag>
          <template v-else>
            <el-tag size="small" type="danger" effect="plain">{{ t("audit.failure") }}</el-tag>
            <span class="audit-error">{{ errorText(row.errorCode) }}</span>
          </template>
        </template>
      </el-table-column>
      <el-table-column :label="t('audit.actor')" min-width="130">
        <template #default="{ row }">
          {{ row.actorUsername ?? "—" }}
          <el-tooltip v-if="!row.actorId" :content="t('audit.noActorId')">
            <el-tag size="small" type="info" class="audit-unknown">?</el-tag>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column :label="t('audit.target')" min-width="130">
        <template #default="{ row }">{{ targetText(row) }}</template>
      </el-table-column>
      <el-table-column prop="ip" label="IP" min-width="130" />
    </el-table>

    <el-pagination
      v-if="total > size"
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="total, prev, pager, next"
      class="audit-pagination"
      @current-change="load"
    />
  </el-card>
</template>

<style scoped>
.audit-filters {
  margin-bottom: 8px;
}
.audit-alert {
  margin-bottom: 16px;
}
.audit-error {
  margin-left: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.audit-unknown {
  margin-left: 4px;
}
.audit-detail {
  padding: 4px 48px;
}
.audit-pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
