// 「排除機器人」的開關：儀表板、報表共用同一個值，記在 localStorage（重新整理後還在）
import { ref, watch } from "vue";

const KEY = "tl-admin-exclude-bots";
const excludeBots = ref(localStorage.getItem(KEY) === "true");
watch(excludeBots, (v) => localStorage.setItem(KEY, String(v)));

export function useExcludeBots() {
  return excludeBots;
}
