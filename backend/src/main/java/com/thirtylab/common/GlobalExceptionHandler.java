package com.thirtylab.common;


import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusiness(BusinessException ex){
        ErrorCode ec = ex.getErrorCode();
        log.warn("業務錯誤 {}: {}", ec.getCode(), ex.getMessage());
        return ResponseEntity.status(ec.getStatus())
                .body(Result.fail(ec.getCode(), ex.getMessage()));
    }

    // @PreAuthorize 擋下的請求：例外是在 Controller 方法被呼叫時丟出的，
    // 不會經過 filter chain 的 accessDeniedHandler，要在這裡轉成 40300（不然會被下面的 Exception 當成 50000）
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<Void>> handleAccessDenied(AccessDeniedException ex) {
        ErrorCode ec = ErrorCode.FORBIDDEN;
        log.warn("沒有權限: {}", ex.getMessage());
        return ResponseEntity.status(ec.getStatus())
                .body(Result.fail(ec.getCode(), ec.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<List<FieldViolation>>> handleValidation(MethodArgumentNotValidException ex) {
        List<FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldViolation(e.getField(), toRule(e.getCode())))
                .toList();
        log.warn("參數驗證失敗: {}", violations);
        ErrorCode ec = ErrorCode.VALIDATION_FAILED;
        return ResponseEntity.status(ec.getStatus())
                .body(Result.fail(ec.getCode(), ec.getMessage(), violations));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<List<FieldViolation>>> handleTypeMismatch(MethodArgumentTypeMismatchException ex){
        List<FieldViolation> violations = List.of(new FieldViolation(ex.getName(),"typeMismatch"));
        log.warn("參數型別錯誤: {}", violations);
        ErrorCode ec = ErrorCode.VALIDATION_FAILED;
        return ResponseEntity.status(ec.getStatus())
                .body(Result.fail(ec.getCode(),ec.getMessage(),violations));
    }

    // body 不是合法的 JSON、型別對不上（例如 betType 不是已知的玩法）
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleUnreadable(HttpMessageNotReadableException ex) {
        log.warn("請求內容無法解析: {}", ex.getMessage());
        ErrorCode ec = ErrorCode.BAD_REQUEST;
        return ResponseEntity.status(ec.getStatus())
                .body(Result.fail(ec.getCode(), ec.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleOther(Exception ex) {
        if (ex instanceof ErrorResponse er) {
            int status = er.getStatusCode().value();
            String detail = er.getBody().getDetail();
            return ResponseEntity.status(status)
                    .body(Result.fail(status * 100, detail != null ? detail : "請求錯誤"));
        }
        log.error("未預期的錯誤", ex);
        ErrorCode ec = ErrorCode.INTERNAL_ERROR;
        return ResponseEntity.status(ec.getStatus())
                .body(Result.fail(ec.getCode(), ec.getMessage()));
    }

    private static String toRule(String constraint) {
        return Character.toLowerCase(constraint.charAt(0)) + constraint.substring(1);
    }
}
