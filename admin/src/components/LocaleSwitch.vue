<script setup lang="ts">
import { useI18n } from "vue-i18n";
import { LOCALES, setLocale, type Locale } from "@/i18n";

const { t, locale } = useI18n();

const LABELS: Record<Locale, string> = { "zh-TW": "繁體中文", en: "English" };
</script>

<template>
  <el-select
    :model-value="locale"
    :aria-label="t('app.language')"
    size="small"
    style="width: 110px"
    @update:model-value="(value: Locale) => setLocale(value)"
  >
    <el-option v-for="l in LOCALES" :key="l" :label="LABELS[l]" :value="l" />
  </el-select>
</template>
