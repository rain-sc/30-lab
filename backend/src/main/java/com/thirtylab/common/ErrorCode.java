package com.thirtylab.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;



@Getter
public enum ErrorCode {

    // 通用（後兩碼 00 = 該 HTTP 狀態的通用錯誤）
    BAD_REQUEST(40000, "請求錯誤"),
    VALIDATION_FAILED(40001, "欄位格式不符"),
    UNAUTHORIZED(40100, "請先登入"),
    FORBIDDEN(40300, "沒有權限"),
    NOT_FOUND(40400, "資源不存在"),
    INTERNAL_ERROR(50000, "系統繁忙，請稍後再試"),

    // 帳戶
    BAD_CREDENTIALS(40101, "帳號或密碼錯誤"),
    SESSION_REPLACED(40102, "帳號已在其他地方登入"),
    ACCOUNT_DISABLED(40103, "帳號已停用"),
    USERNAME_TAKEN(40901, "帳號已被使用"),

    // 錢包
    INSUFFICIENT_POINTS(40902,"積分不足"),
    DAILY_BONUS_CLAIMED(40904,"今天已經簽到過了"),

    // 後台
    ADMIN_SELF_CHANGE(40905, "不能修改自己的角色、狀態或密碼"),
    ADJUSTMENT_DUPLICATED(40906, "這筆積分調整已經送出過"),
    CLEANUP_RUNNING(40907, "資料清理正在進行中"),

    // 下注
    TOO_MANY_LINES(40002, "注數超過上限"),
    TOO_MANY_NUMBERS(40003, "複式號碼超過上限"),

    // 遊戲設定、系統
    SETTINGS_INVALID(40004, "設定不合理"),
    MAINTENANCE(50301, "系統維護中，暫停下注"),

    BETTING_CLOSED(40903, "這一期已截止下注");


    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return HttpStatus.valueOf(code / 100);
    }

}
