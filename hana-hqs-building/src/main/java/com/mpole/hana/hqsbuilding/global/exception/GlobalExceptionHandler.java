package com.mpole.hana.hqsbuilding.global.exception;

import com.mpole.hana.hqsbuilding.global.response.ApiResponse;
import com.mpole.hana.hqsbuilding.global.response.ApiResponse.FieldErrorDetail;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * 모든 컨트롤러 예외를 {@link ApiResponse} 실패 형식으로 바꾼다.
 *
 * <p>로그 규칙: 4xx 는 WARN 한 줄(스택 없음), 5xx 는 ERROR + 스택.
 * 5xx 응답에는 내부 메시지를 싣지 않는다 — requestId 로 로그를 찾는다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ── 비즈니스 ──
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException e, HttpServletRequest req) {
        ErrorCode code = e.getErrorCode();
        if (code.status().is5xxServerError()) {
            log.error("[{}] {} {} - {}", code.code(), req.getMethod(), req.getRequestURI(), e.getMessage(), e);
            return respond(code, code.message());
        }
        log.warn("[{}] {} {} - {}", code.code(), req.getMethod(), req.getRequestURI(), e.getMessage());
        return respond(code, e.getMessage());
    }

    // ── 입력 검증 ──
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleBodyValidation(MethodArgumentNotValidException e, HttpServletRequest req) {
        List<FieldErrorDetail> fields = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new FieldErrorDetail(f.getField(), f.getDefaultMessage()))
                .toList();
        return warn(CommonErrorCode.VALIDATION_ERROR, req, fields);
    }

    /** @RequestParam · @PathVariable 에 붙은 제약(@Min 등) 위반. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodValidation(HandlerMethodValidationException e, HttpServletRequest req) {
        List<FieldErrorDetail> fields = e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(err -> new FieldErrorDetail(r.getMethodParameter().getParameterName(), err.getDefaultMessage())))
                .toList();
        return warn(CommonErrorCode.VALIDATION_ERROR, req, fields);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraint(ConstraintViolationException e, HttpServletRequest req) {
        List<FieldErrorDetail> fields = e.getConstraintViolations().stream()
                .map(v -> new FieldErrorDetail(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return warn(CommonErrorCode.VALIDATION_ERROR, req, fields);
    }

    // ── 요청 형식 ──
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadable(HttpMessageNotReadableException e, HttpServletRequest req) {
        return warn(CommonErrorCode.MALFORMED_REQUEST, req, List.of());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(MissingServletRequestParameterException e, HttpServletRequest req) {
        return warn(CommonErrorCode.MISSING_PARAMETER, req,
                List.of(new FieldErrorDetail(e.getParameterName(), "필수 파라미터입니다.")));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest req) {
        return warn(CommonErrorCode.TYPE_MISMATCH, req,
                List.of(new FieldErrorDetail(e.getName(), "형식이 올바르지 않습니다.")));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethod(HttpRequestMethodNotSupportedException e, HttpServletRequest req) {
        return warn(CommonErrorCode.METHOD_NOT_ALLOWED, req, List.of());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaType(HttpMediaTypeNotSupportedException e, HttpServletRequest req) {
        return warn(CommonErrorCode.UNSUPPORTED_MEDIA_TYPE, req, List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException e, HttpServletRequest req) {
        return warn(CommonErrorCode.NOT_FOUND, req, List.of());
    }

    // ── DB ──
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicate(DuplicateKeyException e, HttpServletRequest req) {
        log.warn("[{}] {} {} - {}", CommonErrorCode.DUPLICATE_RESOURCE.code(), req.getMethod(), req.getRequestURI(),
                e.getMostSpecificCause().getMessage());
        return respond(CommonErrorCode.DUPLICATE_RESOURCE, CommonErrorCode.DUPLICATE_RESOURCE.message());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleIntegrity(DataIntegrityViolationException e, HttpServletRequest req) {
        log.warn("[{}] {} {} - {}", CommonErrorCode.DATA_INTEGRITY_VIOLATION.code(), req.getMethod(), req.getRequestURI(),
                e.getMostSpecificCause().getMessage());
        return respond(CommonErrorCode.DATA_INTEGRITY_VIOLATION, CommonErrorCode.DATA_INTEGRITY_VIOLATION.message());
    }

    @ExceptionHandler(CannotGetJdbcConnectionException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoConnection(CannotGetJdbcConnectionException e, HttpServletRequest req) {
        return error(CommonErrorCode.DB_UNAVAILABLE, req, e);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataAccess(DataAccessException e, HttpServletRequest req) {
        return error(CommonErrorCode.DATABASE_ERROR, req, e);
    }

    // ── 그 밖의 모든 예외 ──
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnknown(Exception e, HttpServletRequest req) {
        return error(CommonErrorCode.INTERNAL_ERROR, req, e);
    }

    // ── helpers ──
    private ResponseEntity<ApiResponse<Void>> warn(ErrorCode code, HttpServletRequest req, List<FieldErrorDetail> fields) {
        log.warn("[{}] {} {}{}", code.code(), req.getMethod(), req.getRequestURI(), fields.isEmpty() ? "" : " " + fields);
        return ResponseEntity.status(code.status()).body(ApiResponse.fail(code, code.message(), fields));
    }

    private ResponseEntity<ApiResponse<Void>> error(ErrorCode code, HttpServletRequest req, Exception e) {
        log.error("[{}] {} {}", code.code(), req.getMethod(), req.getRequestURI(), e);
        return respond(code, code.message());
    }

    private static ResponseEntity<ApiResponse<Void>> respond(ErrorCode code, String message) {
        return ResponseEntity.status(code.status()).body(ApiResponse.fail(code, message));
    }
}
