package com.thirtylab.admin.audit;

import com.thirtylab.admin.model.AuditAction;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 加在後台 Controller 的方法上：呼叫後（成功或失敗）由 {@link AuditAspect} 寫一筆審計紀錄。
 *
 * <p>三個字串屬性都是 SpEL，可以用：
 * <ul>
 *   <li>方法參數的名稱，例如 {@code #id}、{@code #req.username}</li>
 *   <li>{@code #data}：回應的 {@code Result.data}（失敗時是 null，記得用 {@code ?.}）</li>
 * </ul>
 * 例：{@code @Audited(action = ADMIN_UPDATE, target = "#id", detail = "#req.auditDetail()")}
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Audited {

    AuditAction action();

    /** 被操作的對象 id */
    String target() default "";

    /** 操作內容，要回傳 Map；不可以放密碼 */
    String detail() default "";

    /** 操作者的帳號。沒寫就用目前登入的管理員；登入 API 還沒登入，要寫成 "#req.username" */
    String actor() default "";
}
