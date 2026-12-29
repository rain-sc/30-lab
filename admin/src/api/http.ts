// API 請求封裝（axios）：所有後台 API 都透過這裡的 `request` 呼叫
// - 統一處理後端的 { code, msg, data }：code = 0 回傳 data；其他丟出 ApiError（5 位數業務錯誤碼，前 3 碼 = HTTP 狀態碼）
// - 逾時、連不到伺服器、回應格式不對，也統一轉成 ApiError（code = NETWORK_ERROR），畫面只需要處理一種錯誤
// - 40100 / 40102 交給 onSessionLost（由 router 註冊：清掉登入狀態、導去登入頁）
// 一律打相對路徑 /api：本機由 Vite proxy 轉發、上線由 Vercel rewrites 轉發，登入 cookie 才會被帶上
import axios, { AxiosError, type AxiosRequestConfig } from "axios";

/** 欄位驗證失敗（40001）時 data 的每一項 */
export type FieldViolation = { field: string; rule: string };

/** 前端自己用的錯誤碼：逾時、連不到後端、或回應不是預期的格式 */
export const NETWORK_ERROR = 0;
export const VALIDATION_FAILED = 40001;
export const UNAUTHORIZED = 40100;
export const SESSION_REPLACED = 40102;

/** 後端卡住或停在中斷點時，沒有逾時的話畫面會永遠停在載入中 */
const REQUEST_TIMEOUT_MS = 10000;

export class ApiError extends Error {
  /** 5 位數業務錯誤碼；逾時或連線失敗是 NETWORK_ERROR */
  readonly code: number;
  /** 後端的中文說明，給開發看，不直接顯示給使用者 */
  readonly backendMsg: string;
  readonly data: unknown;

  // tsconfig 開了 erasableSyntaxOnly，不能用建構子參數屬性（constructor(readonly code…)）
  constructor(code: number, backendMsg: string, data: unknown) {
    super(`[${code}] ${backendMsg}`);
    this.name = "ApiError";
    this.code = code;
    this.backendMsg = backendMsg;
    this.data = data;
  }

  /** 欄位錯誤（40001）的清單；其他錯誤回傳空陣列 */
  get fieldViolations(): FieldViolation[] {
    return this.code === VALIDATION_FAILED && Array.isArray(this.data) ? (this.data as FieldViolation[]) : [];
  }
}

declare module "axios" {
  interface AxiosRequestConfig {
    /**
     * 收到 40100 / 40102 時是否呼叫 onSessionLost（預設 true）。
     * 啟動時查詢登入狀態的 GET /me、登入本身要設成 false，自己處理。
     */
    handleSessionLost?: boolean;
  }
}

export type SessionLostReason = "expired" | "replaced";

let sessionLostHandler: ((reason: SessionLostReason) => void) | null = null;

/** 由 router 註冊（避免 http ↔ router ↔ store 互相 import） */
export function onSessionLost(handler: (reason: SessionLostReason) => void) {
  sessionLostHandler = handler;
}

type ApiResult<T = unknown> = { code: number; msg: string; data: T };

const isApiResult = (body: unknown): body is ApiResult =>
  typeof body === "object" && body !== null && typeof (body as ApiResult).code === "number";

const http = axios.create({ baseURL: "/api", timeout: REQUEST_TIMEOUT_MS });

function toApiError(body: unknown, config?: AxiosRequestConfig): ApiError {
  if (!isApiResult(body)) {
    return new ApiError(NETWORK_ERROR, "unexpected response", body);
  }
  const error = new ApiError(body.code, body.msg, body.data);
  if (config?.handleSessionLost !== false && (body.code === UNAUTHORIZED || body.code === SESSION_REPLACED)) {
    sessionLostHandler?.(body.code === SESSION_REPLACED ? "replaced" : "expired");
  }
  return error;
}

/** 送出請求，成功回傳 data，失敗丟出 ApiError */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    const res = await http.request<unknown>(config);
    if (isApiResult(res.data) && res.data.code === 0) {
      return res.data.data as T;
    }
    throw toApiError(res.data, config);
  } catch (e) {
    if (e instanceof ApiError) throw e;
    // 4xx / 5xx：後端仍然回 { code, msg, data }；沒有回應（逾時、斷線、proxy 連不到後端）就是 NETWORK_ERROR
    if (e instanceof AxiosError && e.response) {
      throw toApiError(e.response.data, config);
    }
    throw new ApiError(NETWORK_ERROR, e instanceof Error ? e.message : String(e), null);
  }
}
