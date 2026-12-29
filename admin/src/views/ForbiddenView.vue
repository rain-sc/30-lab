<script setup lang="ts">
import { useI18n } from "vue-i18n";

const { t } = useI18n();
</script>

<template>
  <el-result icon="warning" :title="t('forbidden.title')" :sub-title="t('forbidden.detail')">
    <template #extra>
      <el-button type="primary" @click="$router.push({ name: 'dashboard' })">{{ t("forbidden.back") }}</el-button>
    </template>
  </el-result>
</template>
