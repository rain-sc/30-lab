import { createPinia } from "pinia";

/** 同一個 pinia 實例，讓路由守衛等元件外的程式也能用 store */
export const pinia = createPinia();
