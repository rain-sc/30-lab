// 繁體中文（預設）。新增文字時 en.ts 要同時加（型別會檢查兩邊的 key 一致）
export default {
  app: {
    name: "30 Lab 後台",
    loading: "載入中…",
    bootError: "連不到伺服器",
    bootErrorDetail: "後端可能還沒啟動或暫時無法連線。",
    retry: "重試",
    language: "語言",
  },
  nav: {
    dashboard: "儀表板",
    draws: "期數監控",
    admins: "管理員帳號",
    auditLogs: "審計日誌",
    comingSoon: "即將推出",
  },
  login: {
    title: "管理員登入",
    username: "帳號",
    password: "密碼",
    submit: "登入",
    reason: {
      expired: "登入已過期，請重新登入",
      replaced: "你的帳號已在其他地方登入，這裡已經登出",
      loggedOut: "已登出",
    },
  },
  header: {
    logout: "登出",
  },
  role: {
    VIEWER: "檢視者",
    OPERATOR: "營運",
    SUPER_ADMIN: "超級管理員",
  },
  dashboard: {
    welcome: "歡迎，{name}",
    lastLoginAt: "這次登入時間：{time}",
    placeholder: "儀表板（階段 B）還在開發中。",
  },
  forbidden: {
    title: "沒有權限",
    detail: "你的角色不能使用這個頁面。",
    back: "回到儀表板",
  },
  notFound: {
    title: "找不到頁面",
    back: "回到儀表板",
  },
  validation: {
    notBlank: "必填",
    notEmpty: "必填",
    notNull: "必填",
    size: "長度不符",
    pattern: "格式不符",
    default: "格式不符",
  },
  apiErrors: {
    "0": "連不到伺服器，請檢查網路後再試一次",
    "40000": "請求有誤，請重新整理後再試",
    "40001": "有欄位格式不符，請檢查後再送出",
    "40100": "請先登入",
    "40101": "帳號或密碼錯誤",
    "40102": "帳號已在其他地方登入，請重新登入",
    "40103": "這個帳號已停用",
    "40300": "你沒有權限進行這個操作",
    "40400": "找不到要求的資料",
    "50000": "系統繁忙，請稍後再試",
    unknown: "發生錯誤（{code}），請稍後再試",
  },
};
