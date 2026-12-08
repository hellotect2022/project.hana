package com.mpole.hana.hqsbuilding.partner;

import com.mpole.hana.hqsbuilding.global.exception.BusinessException;
import lombok.Getter;

/** Partner API 호출 실패. {@link #httpStatus} 는 Partner 가 돌려준 HTTP 상태 (연결 실패면 null). */
@Getter
public class PartnerException extends BusinessException {

    private final Integer httpStatus;

    public PartnerException(PartnerErrorCode code, String message, Integer httpStatus) {
        super(code, message);
        this.httpStatus = httpStatus;
    }

    public PartnerException(PartnerErrorCode code, String message, Throwable cause) {
        super(code, message, cause);
        this.httpStatus = null;
    }
}
