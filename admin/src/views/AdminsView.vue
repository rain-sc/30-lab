<script setup lang="ts">
// 管理員帳號（SUPER_ADMIN）：列表、建立、編輯（名稱、角色、啟用、重設密碼）
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage } from "element-plus";
import { useI18n } from "vue-i18n";
import { createAdmin, listAdmins, updateAdmin, type UpdateAdminRequest } from "@/api/admins";
import type { AdminResponse, AdminRole } from "@/api/auth";
import { useFieldErrors } from "@/composables/useFieldErrors";
import { apiErrorText, tc } from "@/i18n";
import { useAuthStore } from "@/stores/auth";
import { formatDateTime } from "@/utils/datetime";

const ROLES: AdminRole[] = ["VIEWER", "OPERATOR", "SUPER_ADMIN"];

const { t, locale } = useI18n();
const auth = useAuthStore();

// ===== 列表 =====
const rows = ref<AdminResponse[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const loadError = ref("");

async function load() {
  loading.value = true;
  loadError.value = "";
  try {
    const data = await listAdmins(page.value, size.value);
    rows.value = data.list;
    total.value = data.total;
  } catch (e) {
    loadError.value = apiErrorText(e);
  } finally {
    loading.value = false;
  }
}

onMounted(load);

const isSelf = (row: AdminResponse) => row.id === auth.admin?.id;
const time = (iso: string | null | undefined) => (iso ? formatDateTime(iso, locale.value) : t("admins.never"));

// ===== 建立 =====
const createOpen = ref(false);
const creating = ref(false);
const createForm = reactive({ username: "", displayName: "", password: "", role: "VIEWER" as AdminRole });
const createErrors = useFieldErrors(["username", "displayName", "password", "role"] as const);

function openCreate() {
  Object.assign(createForm, { username: "", displayName: "", password: "", role: "VIEWER" });
  createErrors.reset();
  createOpen.value = true;
}

async function submitCreate() {
  if (creating.value) return;
  creating.value = true;
  createErrors.reset();
  try {
    await createAdmin({ ...createForm });
    createOpen.value = false;
    ElMessage.success(t("admins.created"));
    await load();
  } catch (e) {
    createErrors.show(e);
  } finally {
    creating.value = false;
  }
}

// ===== 編輯 =====
const editing = ref<AdminResponse | null>(null);
const saving = ref(false);
const editForm = reactive({ displayName: "", role: "VIEWER" as AdminRole, enabled: true, password: "" });
const editErrors = useFieldErrors(["displayName", "role", "enabled", "password"] as const);
const editingSelf = computed(() => editing.value !== null && isSelf(editing.value));

function openEdit(row: AdminResponse) {
  editing.value = row;
  Object.assign(editForm, { displayName: row.displayName, role: row.role, enabled: row.enabled, password: "" });
  editErrors.reset();
}

/** 只送有改的欄位（PATCH） */
function changes(row: AdminResponse): UpdateAdminRequest {
  const body: UpdateAdminRequest = {};
  if (editForm.displayName.trim() !== row.displayName) body.displayName = editForm.displayName;
  if (editForm.role !== row.role) body.role = editForm.role;
  if (editForm.enabled !== row.enabled) body.enabled = editForm.enabled;
  if (editForm.password !== "") body.password = editForm.password;
  return body;
}

async function submitEdit() {
  const row = editing.value;
  if (!row || saving.value) return;
  const body = changes(row);
  if (Object.keys(body).length === 0) {
    editing.value = null;
    return;
  }
  saving.value = true;
  editErrors.reset();
  try {
    const updated = await updateAdmin(row.id, body);
    // 改了自己的名稱：頂欄跟著更新
    if (isSelf(updated)) auth.admin = updated;
    editing.value = null;
    ElMessage.success(t("admins.saved"));
    await load();
  } catch (e) {
    editErrors.show(e);
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <el-card shadow="never">
    <div class="admins-toolbar">
      <span class="admins-total">{{ t("admins.total", { total }) }}</span>
      <el-button type="primary" @click="openCreate">{{ t("admins.create") }}</el-button>
    </div>

    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="admins-alert">
      <el-button size="small" @click="load">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-table v-loading="loading" :data="rows" row-key="id" :empty-text="t('admins.empty')">
      <el-table-column :label="t('admins.username')" min-width="140">
        <template #default="{ row }">
          {{ row.username }}
          <el-tag v-if="isSelf(row)" size="small" type="info" class="admins-you">{{ t("admins.you") }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="displayName" :label="t('admins.displayName')" min-width="140" />
      <el-table-column :label="t('admins.role')" width="130">
        <template #default="{ row }">
          <el-tag size="small" :type="row.role === 'SUPER_ADMIN' ? 'danger' : row.role === 'OPERATOR' ? 'warning' : 'info'">
            {{ tc("role", row.role) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('admins.status')" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="row.enabled ? 'success' : 'info'" effect="plain">
            {{ row.enabled ? t("admins.enabled") : t("admins.disabled") }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('admins.lastLoginAt')" min-width="170">
        <template #default="{ row }">{{ time(row.lastLoginAt) }}</template>
      </el-table-column>
      <el-table-column :label="t('admins.createdAt')" min-width="170">
        <template #default="{ row }">{{ time(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column :label="t('admins.actions')" width="90" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">{{ t("admins.edit") }}</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="prev, pager, next"
      class="admins-pagination"
      @current-change="load"
    />
  </el-card>

  <!-- 建立 -->
  <el-dialog v-model="createOpen" :title="t('admins.create')" width="440px" :close-on-click-modal="false">
    <el-alert v-if="createErrors.formError.value" :title="createErrors.formError.value" type="error" show-icon :closable="false" class="admins-alert" />
    <el-form id="admin-create-form" method="post" label-position="top" @submit.prevent="submitCreate">
      <el-form-item :label="t('admins.username')" :error="createErrors.fieldErrors.username">
        <el-input v-model="createForm.username" autocomplete="off" :placeholder="t('admins.usernameHint')" />
      </el-form-item>
      <el-form-item :label="t('admins.displayName')" :error="createErrors.fieldErrors.displayName">
        <el-input v-model="createForm.displayName" autocomplete="off" maxlength="20" />
      </el-form-item>
      <el-form-item :label="t('admins.password')" :error="createErrors.fieldErrors.password">
        <el-input v-model="createForm.password" type="password" show-password autocomplete="new-password" :placeholder="t('admins.passwordHint')" />
      </el-form-item>
      <el-form-item :label="t('admins.role')" :error="createErrors.fieldErrors.role">
        <el-select v-model="createForm.role">
          <el-option v-for="r in ROLES" :key="r" :label="t(`role.${r}`)" :value="r" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="createOpen = false">{{ t("admins.cancel") }}</el-button>
      <el-button type="primary" native-type="submit" form="admin-create-form" :loading="creating">{{ t("admins.create") }}</el-button>
    </template>
  </el-dialog>

  <!-- 編輯 -->
  <el-dialog
    :model-value="editing !== null"
    :title="editing ? t('admins.editTitle', { username: editing.username }) : ''"
    width="440px"
    :close-on-click-modal="false"
    @update:model-value="(open: boolean) => { if (!open) editing = null; }"
  >
    <el-alert
      :title="editingSelf ? t('admins.selfHint') : t('admins.revokeHint')"
      :type="editingSelf ? 'info' : 'warning'"
      :closable="false"
      class="admins-alert"
    />
    <el-alert v-if="editErrors.formError.value" :title="editErrors.formError.value" type="error" show-icon :closable="false" class="admins-alert" />
    <el-form id="admin-edit-form" method="post" label-position="top" @submit.prevent="submitEdit">
      <el-form-item :label="t('admins.displayName')" :error="editErrors.fieldErrors.displayName">
        <el-input v-model="editForm.displayName" autocomplete="off" maxlength="20" />
      </el-form-item>
      <el-form-item :label="t('admins.role')" :error="editErrors.fieldErrors.role">
        <el-select v-model="editForm.role" :disabled="editingSelf">
          <el-option v-for="r in ROLES" :key="r" :label="t(`role.${r}`)" :value="r" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('admins.status')" :error="editErrors.fieldErrors.enabled">
        <el-switch v-model="editForm.enabled" :disabled="editingSelf" :active-text="t('admins.enabled')" :inactive-text="t('admins.disabled')" />
      </el-form-item>
      <el-form-item :label="t('admins.newPassword')" :error="editErrors.fieldErrors.password">
        <el-input
          v-model="editForm.password"
          type="password"
          show-password
          autocomplete="new-password"
          :disabled="editingSelf"
          :placeholder="t('admins.newPasswordHint')"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="editing = null">{{ t("admins.cancel") }}</el-button>
      <el-button type="primary" native-type="submit" form="admin-edit-form" :loading="saving">{{ t("admins.save") }}</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.admins-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.admins-total {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.admins-alert {
  margin-bottom: 16px;
}
.admins-you {
  margin-left: 6px;
}
.admins-pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
