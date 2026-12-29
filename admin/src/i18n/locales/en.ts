import type zhTW from "./zh-TW";

// 型別跟 zh-TW 一致：少了或多了 key 會在 vue-tsc 報錯
const en: typeof zhTW = {
  app: {
    name: "30 Lab Admin",
    loading: "Loading…",
    bootError: "Can't reach the server",
    bootErrorDetail: "The backend may not be running or is temporarily unreachable.",
    retry: "Retry",
    language: "Language",
  },
  nav: {
    dashboard: "Dashboard",
    draws: "Draws",
    admins: "Admins",
    auditLogs: "Audit logs",
    comingSoon: "Coming soon",
  },
  login: {
    title: "Admin sign in",
    username: "Username",
    password: "Password",
    submit: "Sign in",
    reason: {
      expired: "Your session has expired. Please sign in again.",
      replaced: "Your account was signed in elsewhere, so you've been signed out here.",
      loggedOut: "Signed out",
    },
  },
  header: {
    logout: "Sign out",
  },
  role: {
    VIEWER: "Viewer",
    OPERATOR: "Operator",
    SUPER_ADMIN: "Super admin",
  },
  dashboard: {
    welcome: "Welcome, {name}",
    lastLoginAt: "Signed in at {time}",
    placeholder: "The dashboard (stage B) is still in progress.",
  },
  forbidden: {
    title: "No permission",
    detail: "Your role can't use this page.",
    back: "Back to dashboard",
  },
  notFound: {
    title: "Page not found",
    back: "Back to dashboard",
  },
  validation: {
    notBlank: "Required",
    notEmpty: "Required",
    notNull: "Required",
    size: "Invalid length",
    pattern: "Invalid format",
    default: "Invalid value",
  },
  apiErrors: {
    "0": "Can't reach the server. Check your connection and try again.",
    "40000": "Bad request. Refresh the page and try again.",
    "40001": "Some fields are invalid. Check them and try again.",
    "40100": "Please sign in first",
    "40101": "Incorrect username or password",
    "40102": "Your account was signed in elsewhere. Please sign in again.",
    "40103": "This account has been disabled",
    "40300": "You don't have permission to do that",
    "40400": "The requested data wasn't found",
    "50000": "The server is busy. Please try again later.",
    unknown: "Something went wrong ({code}). Please try again later.",
  },
};

export default en;
