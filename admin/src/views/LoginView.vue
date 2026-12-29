<script setup lang="ts">
import { computed, reactive, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRoute, useRouter } from "vue-router";
import { ApiError } from "@/api/http";
import LocaleSwitch from "@/components/LocaleSwitch.vue";
import { apiErrorText, violationText } from "@/i18n";
import { safeRedirect } from "@/router";
import { useAuthStore } from "@/stores/auth";

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const form = reactive({ username: "", password: "" });
const fieldErrors = reactive({ username: "", password: "" });
const errorText = ref("");
const submitting = ref(false);

/** 被導來登入頁的原因（?reason=expired / replaced / loggedOut） */
const reasonText = computed(() => {
  const reason = route.query.reason;
  return reason === "expired" || reason === "replaced" || reason === "loggedOut" ? t(`login.reason.${reason}`) : "";
});

function resetErrors() {
  errorText.value = "";
  fieldErrors.username = "";
  fieldErrors.password = "";
}

async function submit() {
  if (submitting.value) return;
  resetErrors();
  submitting.value = true;
  try {
    await auth.login(form.username, form.password);
    await router.replace(safeRedirect(route.query.redirect));
  } catch (e) {
    const violations = e instanceof ApiError ? e.fieldViolations : [];
    for (const v of violations) {
      if (v.field === "username" || v.field === "password") {
        fieldErrors[v.field] = violationText(v.rule);
      }
    }
    if (violations.length === 0) {
      errorText.value = apiErrorText(e);
    }
    form.password = "";
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-locale">
      <LocaleSwitch />
    </div>
    <el-card class="login-card" shadow="always">
      <template #header>
        <div class="login-header">
          <div class="login-brand">{{ t("app.name") }}</div>
          <h1 class="login-title">{{ t("login.title") }}</h1>
        </div>
      </template>

      <el-alert v-if="reasonText" :title="reasonText" type="info" show-icon :closable="false" class="login-alert" />
      <el-alert v-if="errorText" :title="errorText" type="error" show-icon :closable="false" class="login-alert" />

      <!-- method="post"：JS 沒載入時原生送出也不會把密碼放進網址 -->
      <el-form method="post" label-position="top" :model="form" @submit.prevent="submit">
        <el-form-item :label="t('login.username')" :error="fieldErrors.username">
          <el-input v-model="form.username" name="username" autocomplete="username" autofocus />
        </el-form-item>
        <el-form-item :label="t('login.password')" :error="fieldErrors.password">
          <el-input
            v-model="form.password"
            name="password"
            type="password"
            autocomplete="current-password"
            show-password
          />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="submitting" class="login-submit">
          {{ t("login.submit") }}
        </el-button>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: var(--el-bg-color-page);
  position: relative;
}
.login-locale {
  position: absolute;
  top: 16px;
  right: 16px;
}
.login-card {
  width: 100%;
  max-width: 380px;
}
.login-brand {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.login-title {
  margin: 4px 0 0;
  font-size: 20px;
  font-weight: 600;
}
.login-alert {
  margin-bottom: 16px;
}
.login-submit {
  width: 100%;
  margin-top: 8px;
}
</style>
