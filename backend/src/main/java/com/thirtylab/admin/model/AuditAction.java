package com.thirtylab.admin.model;

/** 審計動作的代碼；翻譯在後台前端的 i18n。新增動作時前端要加翻譯 */
public enum AuditAction {
    /** 管理員登入（成功、失敗都記） */
    ADMIN_LOGIN,
    ADMIN_CREATE,
    ADMIN_UPDATE,
    /** 停用 / 啟用玩家 */
    PLAYER_UPDATE,
    PLAYER_KICK,
    /** 手動調整玩家積分 */
    PLAYER_ADJUST_POINTS,
    /** 後台重設玩家密碼（detail 只記有重設，不記密碼） */
    PLAYER_RESET_PASSWORD,
    /** 遊戲設定存成新版本 */
    SETTINGS_UPDATE,
    /** 開獎權重存成新版本（detail 是整組權重，或 "uniform"） */
    DRAW_WEIGHTS_UPDATE,
    /** 指定某一期的開獎號碼（只有本機 / 測試環境） */
    DRAW_OVERRIDE_SET,
    DRAW_OVERRIDE_DELETE,
    MAINTENANCE_UPDATE,
    ANNOUNCEMENT_CREATE,
    ANNOUNCEMENT_UPDATE,
    ANNOUNCEMENT_DELETE,
    /** 匯出 CSV（含個資，所以要記） */
    EXPORT_CSV,
    /** 機器人的開關、數量 */
    BOTS_UPDATE,
    /** 資料清理的設定（自動清理開關、保留天數、門檻、容量） */
    CLEANUP_UPDATE,
    /** 手動執行資料清理（detail 是清理前預估的筆數） */
    CLEANUP_RUN,
}
