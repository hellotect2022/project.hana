package com.mpole.hana.digitaltwin.external.hqs.wc.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * 화장실 물리버튼 조치 결과 수신 — {@code POST /api/v1/hqs/wcButtonAction} (2026-10-30).
 *
 * <p>HQS 가 버튼 눌림을 처리하면서 상태가 바뀔 때마다 보낸다. 장비당 마지막 값만 남는다.
 * 조치대기 때는 조치일시·관계사·부서·조치자가 비어 올 수 있다.</p>
 *
 * @param deviceName    버튼 장비명 — 우리 {@code tbl_device.device_name}
 * @param actionStatus  조치현황 — 받은 값 그대로 저장(예: 조치대기, 진행완료)
 * @param actionAt      조치일시 — {@code 2026-10-22T10:46:00+09:00} 형식만(초·오프셋 필수). 비면 조치대기.
 *                      패턴을 고정한 이유: 기본 ISO 해석은 숫자만 온 값({@code "2026"})을 에포크 초로 읽어
 *                      1970년으로 저장한다. 패턴을 지정하면 그 경로를 타지 않고 IF110 으로 거부된다
 * @param actionCompany 조치관계사
 * @param actionDept    조치부서
 * @param actionUser    조치자
 */
public record HqsWcButtonActionRequest(
        @NotBlank @Size(max = 255) String deviceName,
        @NotBlank @Size(max = 32) String actionStatus,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ssXXX")
        OffsetDateTime actionAt,
        @Size(max = 100) String actionCompany,
        @Size(max = 100) String actionDept,
        @Size(max = 100) String actionUser
) {
}
