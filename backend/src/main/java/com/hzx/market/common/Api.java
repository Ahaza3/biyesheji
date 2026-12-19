package com.hzx.market.common;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

public record Api<T>(T data, String requestId, OffsetDateTime serverTime) {
    public static <T> Api<T> ok(T data) {
        return new Api<>(data, UUID.randomUUID().toString(), OffsetDateTime.now(ZoneId.of("Asia/Shanghai")));
    }

    public static Failure error(int status, String code, String message) {
        return new Failure(status, code, message);
    }

    public static String required(String text, int limit, String label) {
        if (text == null || text.isBlank() || text.strip().length() > limit)
            throw error(400, "VALIDATION_FAILED", label + "不能为空且不得超过" + limit + "字");
        return text.strip();
    }

    public static class Failure extends RuntimeException {
        final int status;
        final String code;
        Failure(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    @RestControllerAdvice
    public static class Errors {
        record Problem(String code, String message, String requestId) {}

        @ExceptionHandler(Failure.class)
        ResponseEntity<Problem> handle(Failure e) {
            return ResponseEntity.status(e.status).body(new Problem(e.code, e.getMessage(), UUID.randomUUID().toString()));
        }

        @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.bind.ServletRequestBindingException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class})
        ResponseEntity<Problem> input(Exception e) {
            return handle(error(400,"VALIDATION_FAILED","请检查提交的内容"));
        }

        @ExceptionHandler(MaxUploadSizeExceededException.class)
        ResponseEntity<Problem> tooLarge() {
            return handle(error(413,"FILE_TOO_LARGE","图片不能超过 5 MB"));
        }
    }
}
