<script setup lang="ts">
// 維護模式、公告（OPERATOR 以上）
import { onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useI18n } from "vue-i18n";
import {
  createAnnouncement,
  deleteAnnouncement,
  getMaintenance,
  listAnnouncements,
  updateAnnouncement,
  updateMaintenance,
  type Announcement,
  type Maintenance,
} from "@/api/system";
import { useFieldErrors } from "@/composables/useFieldErrors";
import { apiErrorText } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";

const { t, locale } = useI18n();
const time = (iso: string | null | undefined) => (iso ? formatDateTime(iso, locale.value) : "—");

// ===== 維護模式 =====
const maintenance = ref<Maintenance | null>(null);
const mForm = reactive({ messageZh: "", messageEn: "" });
const mLoading = ref(false);
const mSaving = ref(false);
const mError = ref("");

async function loadMaintenance() {
  mLoading.value = true;
  mError.value = "";
  try {
    maintenance.value = await getMaintenance();
    mForm.messageZh = maintenance.value.messageZh ?? "";
    mForm.messageEn = maintenance.value.messageEn ?? "";
  } catch (e) {
    mError.value = apiErrorText(e);
  } finally {
    mLoading.value = false;
  }
}

/** enabled：要切到的狀態；不帶 = 只更新說明 */
async function saveMaintenance(enabled = maintenance.value?.enabled ?? false) {
  const turningOn = enabled && !maintenance.value?.enabled;
  const turningOff = !enabled && maintenance.value?.enabled;
  if (turningOn || turningOff) {
    try {
      await ElMessageBox.confirm(
        turningOn ? t("system.startConfirm") : t("system.endConfirm"),
        turningOn ? t("system.start") : t("system.end"),
        { type: turningOn ? "warning" : "info", confirmButtonText: t("players.confirm"), cancelButtonText: t("admins.cancel") },
      );
    } catch {
      return;
    }
  }
  mSaving.value = true;
  try {
    maintenance.value = await updateMaintenance({ enabled, messageZh: mForm.messageZh, messageEn: mForm.messageEn });
    ElMessage.success(turningOn ? t("system.started") : turningOff ? t("system.ended") : t("admins.saved"));
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  } finally {
    mSaving.value = false;
  }
}

// ===== 公告 =====
const rows = ref<Announcement[]>([]);
const total = ref(0);
const page = ref(1);
const size = 20;
const aLoading = ref(false);
const aError = ref("");

async function loadAnnouncements() {
  aLoading.value = true;
  aError.value = "";
  try {
    const data = await listAnnouncements(page.value, size);
    rows.value = data.list;
    total.value = data.total;
  } catch (e) {
    aError.value = apiErrorText(e);
  } finally {
    aLoading.value = false;
  }
}

type Phase = "active" | "scheduled" | "ended";
function phaseOf(a: Announcement): Phase {
  const now = Date.now();
  if (new Date(a.startAt).getTime() > now) return "scheduled";
  if (a.endAt && new Date(a.endAt).getTime() <= now) return "ended";
  return "active";
}
const PHASE_TAG: Record<Phase, "success" | "info" | "warning"> = { active: "success", scheduled: "warning", ended: "info" };

// 新增 / 編輯
const editingId = ref<string | null>(null);
const dialogOpen = ref(false);
const saving = ref(false);
const form = reactive({
  titleZh: "",
  titleEn: "",
  contentZh: "",
  contentEn: "",
  startAt: null as Date | null,
  endAt: null as Date | null,
  pinned: false,
});
const errors = useFieldErrors(["titleZh", "titleEn", "contentZh", "contentEn", "startAt", "endAt"] as const);

function openCreate() {
  editingId.value = null;
  Object.assign(form, { titleZh: "", titleEn: "", contentZh: "", contentEn: "", startAt: null, endAt: null, pinned: false });
  errors.reset();
  dialogOpen.value = true;
}

function openEdit(a: Announcement) {
  editingId.value = a.id;
  Object.assign(form, {
    titleZh: a.titleZh,
    titleEn: a.titleEn ?? "",
    contentZh: a.contentZh,
    contentEn: a.contentEn ?? "",
    startAt: new Date(a.startAt),
    endAt: a.endAt ? new Date(a.endAt) : null,
    pinned: a.pinned,
  });
  errors.reset();
  dialogOpen.value = true;
}

async function submit() {
  if (saving.value) return;
  saving.value = true;
  errors.reset();
  const body = {
    titleZh: form.titleZh,
    titleEn: form.titleEn || undefined,
    contentZh: form.contentZh,
    contentEn: form.contentEn || undefined,
    startAt: form.startAt?.toISOString(),
    endAt: form.endAt?.toISOString(),
    pinned: form.pinned,
  };
  try {
    if (editingId.value) await updateAnnouncement(editingId.value, body);
    else await createAnnouncement(body);
    dialogOpen.value = false;
    ElMessage.success(t("admins.saved"));
    await loadAnnouncements();
  } catch (e) {
    errors.show(e);
  } finally {
    saving.value = false;
  }
}

async function remove(a: Announcement) {
  try {
    await ElMessageBox.confirm(t("system.deleteConfirm", { title: a.titleZh }), t("system.delete"), {
      type: "warning",
      confirmButtonText: t("system.delete"),
      cancelButtonText: t("admins.cancel"),
    });
  } catch {
    return;
  }
  try {
    await deleteAnnouncement(a.id);
    ElMessage.success(t("system.deleted"));
    await loadAnnouncements();
  } catch (e) {
    ElMessage.error(apiErrorText(e));
  }
}

onMounted(() => {
  void loadMaintenance();
  void loadAnnouncements();
});
</script>

<template>
  <div class="system">
    <!-- 維護模式 -->
    <el-card v-loading="mLoading && !maintenance" shadow="never">
      <template #header>
        <div class="system-head">
          <span class="system-title">{{ t("system.maintenance") }}</span>
          <el-tag v-if="maintenance" :type="maintenance.enabled ? 'danger' : 'success'" effect="dark">
            {{ maintenance.enabled ? t("system.on") : t("system.off") }}
          </el-tag>
        </div>
      </template>
      <el-alert v-if="mError" :title="mError" type="error" show-icon :closable="false" class="system-alert">
        <el-button size="small" @click="loadMaintenance">{{ t("app.retry") }}</el-button>
      </el-alert>
      <template v-if="maintenance">
        <el-alert :title="t('system.maintenanceHint')" type="info" :closable="false" class="system-alert" />
        <el-form label-position="top" @submit.prevent="saveMaintenance()">
          <el-form-item :label="t('system.messageZh')">
            <el-input v-model="mForm.messageZh" maxlength="200" show-word-limit :placeholder="t('system.messagePlaceholderZh')" />
          </el-form-item>
          <el-form-item :label="t('system.messageEn')">
            <el-input v-model="mForm.messageEn" maxlength="200" show-word-limit :placeholder="t('system.messagePlaceholderEn')" />
          </el-form-item>
        </el-form>
        <div class="system-actions">
          <el-button v-if="!maintenance.enabled" type="danger" :loading="mSaving" @click="saveMaintenance(true)">{{ t("system.start") }}</el-button>
          <el-button v-else type="success" :loading="mSaving" @click="saveMaintenance(false)">{{ t("system.end") }}</el-button>
          <el-button :loading="mSaving" @click="saveMaintenance()">{{ t("system.saveMessage") }}</el-button>
          <span v-if="maintenance.updatedAt" class="system-meta">{{ t("system.updatedAt", { time: time(maintenance.updatedAt) }) }}</span>
        </div>
      </template>
    </el-card>

    <!-- 公告 -->
    <el-card shadow="never">
      <template #header>
        <div class="system-head">
          <span class="system-title">{{ t("system.announcements") }}</span>
          <el-button type="primary" @click="openCreate">{{ t("system.create") }}</el-button>
        </div>
      </template>
      <el-alert v-if="aError" :title="aError" type="error" show-icon :closable="false" class="system-alert">
        <el-button size="small" @click="loadAnnouncements">{{ t("app.retry") }}</el-button>
      </el-alert>
      <el-table v-loading="aLoading" :data="rows" row-key="id" :empty-text="t('system.empty')">
        <el-table-column :label="t('system.titleZh')" min-width="200">
          <template #default="{ row }">
            <el-tag v-if="row.pinned" size="small" type="danger" effect="plain" class="system-pin">{{ t("system.pinned") }}</el-tag>
            {{ row.titleZh }}
            <div v-if="row.titleEn" class="system-meta">{{ row.titleEn }}</div>
          </template>
        </el-table-column>
        <el-table-column :label="t('admins.status')" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="PHASE_TAG[phaseOf(row)]" effect="plain">{{ t(`system.phase.${phaseOf(row)}`) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('system.startAt')" min-width="170">
          <template #default="{ row }">{{ time(row.startAt) }}</template>
        </el-table-column>
        <el-table-column :label="t('system.endAt')" min-width="170">
          <template #default="{ row }">{{ row.endAt ? time(row.endAt) : t("system.noEnd") }}</template>
        </el-table-column>
        <el-table-column :label="t('admins.actions')" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">{{ t("admins.edit") }}</el-button>
            <el-button link type="danger" @click="remove(row)">{{ t("system.delete") }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-if="total > size"
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        class="system-pagination"
        @current-change="loadAnnouncements"
      />
    </el-card>
  </div>

  <el-dialog v-model="dialogOpen" :title="editingId ? t('system.editTitle') : t('system.create')" width="560px" :close-on-click-modal="false">
    <el-alert v-if="errors.formError.value" :title="errors.formError.value" type="error" show-icon :closable="false" class="system-alert" />
    <el-form id="announcement-form" method="post" label-position="top" @submit.prevent="submit">
      <el-form-item :label="t('system.titleZh')" :error="errors.fieldErrors.titleZh">
        <el-input v-model="form.titleZh" maxlength="60" show-word-limit />
      </el-form-item>
      <el-form-item :label="t('system.titleEn')" :error="errors.fieldErrors.titleEn">
        <el-input v-model="form.titleEn" maxlength="60" show-word-limit :placeholder="t('system.enOptional')" />
      </el-form-item>
      <el-form-item :label="t('system.contentZh')" :error="errors.fieldErrors.contentZh">
        <el-input v-model="form.contentZh" type="textarea" :rows="4" maxlength="1000" show-word-limit />
      </el-form-item>
      <el-form-item :label="t('system.contentEn')" :error="errors.fieldErrors.contentEn">
        <el-input v-model="form.contentEn" type="textarea" :rows="3" maxlength="1000" show-word-limit :placeholder="t('system.enOptional')" />
      </el-form-item>
      <div class="system-dates">
        <el-form-item :label="t('system.startAt')" :error="errors.fieldErrors.startAt">
          <el-date-picker v-model="form.startAt" type="datetime" :placeholder="t('system.startNow')" style="width: 100%" />
        </el-form-item>
        <el-form-item :label="t('system.endAt')" :error="errors.fieldErrors.endAt">
          <el-date-picker v-model="form.endAt" type="datetime" :placeholder="t('system.noEnd')" style="width: 100%" />
        </el-form-item>
      </div>
      <el-form-item :label="t('system.pinned')">
        <el-switch v-model="form.pinned" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogOpen = false">{{ t("admins.cancel") }}</el-button>
      <el-button type="primary" native-type="submit" form="announcement-form" :loading="saving">{{ t("admins.save") }}</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.system {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.system-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.system-title {
  font-weight: 600;
}
.system-alert {
  margin-bottom: 12px;
}
.system-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.system-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.system-pin {
  margin-right: 4px;
}
.system-dates {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.system-pagination {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
