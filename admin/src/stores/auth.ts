// 登入的管理員（Pinia）
// 啟動時由路由守衛呼叫 ensureLoaded()：打一次 GET /me，之後就看 admin 是不是 null
import { defineStore } from "pinia";
import { computed, ref } from "vue";
import * as authApi from "@/api/auth";
import type { AdminResponse, AdminRole } from "@/api/auth";
import { ApiError, SESSION_REPLACED, UNAUTHORIZED } from "@/api/http";

const ROLE_LEVEL: Record<AdminRole, number> = { VIEWER: 1, OPERATOR: 2, SUPER_ADMIN: 3 };

export const useAuthStore = defineStore("auth", () => {
  const admin = ref<AdminResponse | null>(null);
  /** 已經向後端確認過登入狀態（不論有沒有登入） */
  const loaded = ref(false);
  /** 啟動時查詢登入狀態失敗（連不到後端），App.vue 顯示重試 */
  const bootError = ref(false);
  let loading: Promise<void> | null = null;

  const isLoggedIn = computed(() => admin.value !== null);

  /** 至少要有某個角色（真正的權限檢查在後端，這裡只是決定選單、路由要不要顯示） */
  function hasRole(role: AdminRole) {
    return admin.value !== null && ROLE_LEVEL[admin.value.role] >= ROLE_LEVEL[role];
  }

  /** 沒登入不算錯誤；連不到後端會丟出 ApiError（NETWORK_ERROR），讓畫面顯示重試 */
  function ensureLoaded(): Promise<void> {
    if (loaded.value) return Promise.resolve();
    loading ??= authApi
      .me()
      .then((data) => {
        admin.value = data;
        loaded.value = true;
      })
      .catch((e: unknown) => {
        if (e instanceof ApiError && (e.code === UNAUTHORIZED || e.code === SESSION_REPLACED)) {
          admin.value = null;
          loaded.value = true;
          return;
        }
        throw e;
      })
      .finally(() => {
        loading = null;
      });
    return loading;
  }

  async function login(username: string, password: string) {
    admin.value = await authApi.login({ username, password });
    loaded.value = true;
  }

  async function logout() {
    try {
      await authApi.logout();
    } finally {
      clear();
    }
  }

  /** 被登出（過期、被別處登入踢掉）時清掉狀態，不打 API */
  function clear() {
    admin.value = null;
    loaded.value = true;
  }

  return { admin, loaded, bootError, isLoggedIn, hasRole, ensureLoaded, login, logout, clear };
});
