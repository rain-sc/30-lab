<script setup lang="ts">
import { useI18n } from "vue-i18n";

const { t } = useI18n();
</script>

<template>
  <el-result icon="info" title="404" :sub-title="t('notFound.title')">
    <template #extra>
      <el-button type="primary" @click="$router.push({ name: 'dashboard' })">{{ t("notFound.back") }}</el-button>
    </template>
  </el-result>
</template>
