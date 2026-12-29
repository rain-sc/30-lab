<script setup lang="ts">
// 玩家列表（OPERATOR 以上）：搜尋帳號 / 暱稱 / id、篩選停用；點一列進詳情
import { onMounted, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { searchPlayers, type AdminPlayer } from "@/api/players";
import ExportButton from "@/components/ExportButton.vue";
import { apiErrorText } from "@/i18n";
import { formatDateTime } from "@/utils/datetime";
import { formatInt } from "@/utils/number";

const { t, locale } = useI18n();
const router = useRouter();
const int = (v: number) => formatInt(v, locale.value);
const time = (iso: string) => formatDateTime(iso, locale.value);

const filters = reactive({ keyword: "", status: "" as "" | "enabled" | "disabled", kind: "" as "" | "human" | "bot" });
/** 篩選的 bot 參數：不選 = 全部 */
const botParam = () => (filters.kind === "" ? undefined : filters.kind === "bot");
const rows = ref<AdminPlayer[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const loadError = ref("");

async function load() {
  loading.value = true;
  loadError.value = "";
  try {
    const data = await searchPlayers({
      keyword: filters.keyword.trim() || undefined,
      disabled: filters.status === "" ? undefined : filters.status === "disabled",
      bot: botParam(),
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

onMounted(load);
</script>

<template>
  <el-card shadow="never">
    <el-form inline class="players-filters" @submit.prevent="search">
      <el-form-item :label="t('players.keyword')">
        <el-input v-model="filters.keyword" clearable :placeholder="t('players.keywordHint')" style="width: 240px" />
      </el-form-item>
      <el-form-item :label="t('admins.status')">
        <el-select v-model="filters.status" :placeholder="t('audit.all')" clearable style="width: 110px">
          <el-option :label="t('admins.enabled')" value="enabled" />
          <el-option :label="t('admins.disabled')" value="disabled" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('players.kind')">
        <el-select v-model="filters.kind" :placeholder="t('audit.all')" clearable style="width: 110px">
          <el-option :label="t('players.human')" value="human" />
          <el-option :label="t('players.bot')" value="bot" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" native-type="submit">{{ t("audit.search") }}</el-button>
        <ExportButton
          url="/admin/exports/players"
          :params="() => ({ keyword: filters.keyword.trim() || undefined, disabled: filters.status === '' ? undefined : filters.status === 'disabled', bot: botParam() })"
        />
      </el-form-item>
    </el-form>

    <el-alert v-if="loadError" :title="loadError" type="error" show-icon :closable="false" class="players-alert">
      <el-button size="small" @click="load">{{ t("app.retry") }}</el-button>
    </el-alert>

    <el-table
      v-loading="loading"
      :data="rows"
      row-key="id"
      :empty-text="t('players.empty')"
      class="players-table"
      @row-click="(row: AdminPlayer) => router.push({ name: 'player', params: { id: row.id } })"
    >
      <el-table-column :label="t('admins.username')" min-width="150">
        <template #default="{ row }">
          {{ row.username }}
          <el-tag v-if="row.bot" size="small" type="info" class="players-bot">{{ t("players.bot") }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="nickname" :label="t('players.nickname')" min-width="130" />
      <el-table-column :label="t('players.balance')" align="right" min-width="110">
        <template #default="{ row }">{{ int(row.balance) }}</template>
      </el-table-column>
      <el-table-column :label="t('admins.status')" min-width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.disabled ? 'danger' : 'success'" effect="plain">
            {{ row.disabled ? t("admins.disabled") : t("admins.enabled") }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('players.createdAt')" min-width="170">
        <template #default="{ row }">{{ time(row.createdAt) }}</template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="total, prev, pager, next"
      class="players-pagination"
      @current-change="load"
    />
  </el-card>
</template>

<style scoped>
.players-filters {
  margin-bottom: 8px;
}
.players-bot {
  margin-left: 6px;
}
.players-alert {
  margin-bottom: 16px;
}
.players-table :deep(.el-table__row) {
  cursor: pointer;
}
.players-pagination {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
