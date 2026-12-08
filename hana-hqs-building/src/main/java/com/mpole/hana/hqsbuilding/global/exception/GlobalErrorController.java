package com.mpole.hana.hqsbuilding.global.exception;

import com.mpole.hana.hqsbuilding.global.response.ApiResponse;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 컨트롤러 밖(필터 · 서블릿 컨테이너)에서 난 에러도 {@link ApiResponse} 형식으로 돌려준다.
 * Spring 기본 "Whitelabel Error Page" 를 대체한다.
 * 컨트롤러 안의 예외는 {@link GlobalExceptionHandler} 가 먼저 처리하므로 여기까지 오지 않는다.
 */
@Hidden
@RestController
public class GlobalErrorController implements ErrorController {

    @RequestMapping("${server.error.path:/error}")
    public ResponseEntity<ApiResponse<Void>> error(HttpServletRequest request) {
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int code = status instanceof Integer i ? i : 500;
        ErrorCode errorCode = switch (code) {
            case 400 -> CommonErrorCode.INVALID_REQUEST;
            case 401 -> CommonErrorCode.UNAUTHORIZED;
            case 403 -> CommonErrorCode.ACCESS_DENIED;
            case 404 -> CommonErrorCode.NOT_FOUND;
            case 405 -> CommonErrorCode.METHOD_NOT_ALLOWED;
            case 415 -> CommonErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default -> CommonErrorCode.INTERNAL_ERROR;
        };
        return ResponseEntity.status(errorCode.status()).body(ApiResponse.fail(errorCode));
    }
}
