// vue-i18n（Composition API 模式）。語系存在 localStorage，Element Plus 的語系在 App.vue 跟著切換
import { createI18n } from "vue-i18n";
import { ApiError } from "@/api/http";
import en from "./locales/en";
import zhTW from "./locales/zh-TW";

export const LOCALES = ["zh-TW", "en"] as const;
export type Locale = (typeof LOCALES)[number];

const STORAGE_KEY = "tl-admin-locale";

function initialLocale(): Locale {
  const saved = localStorage.getItem(STORAGE_KEY);
  return (LOCALES as readonly string[]).includes(saved ?? "") ? (saved as Locale) : "zh-TW";
}

export const i18n = createI18n({
  legacy: false,
  locale: initialLocale(),
  fallbackLocale: "zh-TW",
  messages: { "zh-TW": zhTW, en },
});

export function setLocale(locale: Locale) {
  i18n.global.locale.value = locale;
  localStorage.setItem(STORAGE_KEY, locale);
  document.documentElement.lang = locale;
}

document.documentElement.lang = i18n.global.locale.value;

/** 錯誤依 code 翻譯（後端的 msg 只是給開發看的） */
export function apiErrorText(e: unknown): string {
  const { t, te } = i18n.global;
  const code = e instanceof ApiError ? e.code : 0;
  const key = `apiErrors.${code}`;
  return te(key) ? t(key) : t("apiErrors.unknown", { code });
}

/** 40001 的單一欄位錯誤（rule 是後端的驗證規則名稱） */
export function violationText(rule: string): string {
  const { t, te } = i18n.global;
  return te(`validation.${rule}`) ? t(`validation.${rule}`) : t("validation.default");
}

/**
 * 翻譯「代碼」（betType、status、role…）：code 是 null / undefined 時回空字串，不去查 key。
 * Element Plus 的 el-table 註冊欄位時會用空的 row 先跑一次欄位的模板，直接寫 t(`betType.${row.betType}`)
 * 會查 'betType.undefined'，console 一直跳 [intlify] Not found 的警告。
 */
export function tc(prefix: string, code: string | null | undefined): string {
  return code == null ? "" : i18n.global.t(`${prefix}.${code}`);
}
