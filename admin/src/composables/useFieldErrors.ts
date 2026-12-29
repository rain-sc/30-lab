// 表單的錯誤狀態：40001 的 [{ field, rule }] 對到各欄位（el-form-item 的 :error），其他錯誤顯示在表單上方
import { reactive, ref } from "vue";
import { ApiError } from "@/api/http";
import { apiErrorText, violationText } from "@/i18n";

export function useFieldErrors<F extends string>(fields: readonly F[]) {
  const fieldErrors = reactive(Object.fromEntries(fields.map((f) => [f, ""]))) as Record<F, string>;
  const formError = ref("");

  function reset() {
    formError.value = "";
    for (const f of fields) fieldErrors[f] = "";
  }

  /** 把 API 的錯誤放到對應的欄位；對不到欄位的就顯示在表單上方 */
  function show(e: unknown) {
    reset();
    const violations = e instanceof ApiError ? e.fieldViolations : [];
    let matched = false;
    for (const v of violations) {
      if ((fields as readonly string[]).includes(v.field)) {
        fieldErrors[v.field as F] = violationText(v.rule);
        matched = true;
      }
    }
    if (!matched) formError.value = apiErrorText(e);
  }

  return { fieldErrors, formError, reset, show };
}
