package com.mpole.hana.digitaltwin.dataSearch.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/**
 * 데이터 검색 — SOP 이벤트 조회 조건 (2026-11-30).
 *
 * <p>고정 조건: SOP 이벤트만({@code sop_enabled=true}). 모의(훈련) 이벤트도 포함한다 — 응답 {@code simulated} 로 구분.
 * 기간은 날짜(yyyy-MM-dd)로 받아 서버가 KST 하루 시작·끝으로 바꾼다.</p>
 *
 * <p>예시값은 개발 DB(.88) 실제 값 기준 — 정전/복전(5)·화재감지(1), 2026-11-01~26 에 SOP 이벤트 있음.
 * 요청 본문 예시는 클래스 {@code example} 로 준다(배열 필드 예시만 두면 Swagger UI 가 int64 최댓값을 넣는다).</p>
 */
@Schema(
        description = "SOP 이벤트 조회 조건 — 모의 이벤트 포함, 기간은 날짜(yyyy-MM-dd)",
        example = """
                {
                  "templateIds": [5, 1],
                  "floorId": null,
                  "keyword": "",
                  "from": "2026-11-01",
                  "to": "2026-11-26",
                  "completed": null,
                  "page": 0,
                  "size": 50
                }
                """
)
public record DataSearchSopEventRequest(

        @ArraySchema(
                arraySchema = @Schema(description = "SOP 상황(tbl_sop_template) ID. 생략·빈 배열이면 전체", example = "[5, 1]",
                        nullable = true),
                schema = @Schema(type = "integer", format = "int64", example = "5"))
        List<Long> templateIds,

        @Schema(description = "위치(층, tbl_unity_loc_floor) ID. 생략하면 전체", example = "18", nullable = true)
        Long floorId,

        @Schema(description = "검색어 — 장비명·표시명·층·존(발생 위치) 부분일치, 대소문자 무시", example = "화재", nullable = true)
        String keyword,

        @Schema(description = "시작일(yyyy-MM-dd). 그 날 00:00:00(KST)부터", example = "2026-11-01",
                type = "string", format = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull LocalDate from,

        @Schema(description = "종료일(yyyy-MM-dd). 그 날 23:59:59.999(KST)까지", example = "2026-11-26",
                type = "string", format = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull LocalDate to,

        @Schema(description = "완료 상태 — true=완료(SOP 끝까지 완료 = acked_at 있음), false=미완료, 생략=전체",
                example = "false", nullable = true)
        Boolean completed,

        @Schema(description = "페이지(0부터). 생략 시 0", example = "0", nullable = true)
        Integer page,

        @Schema(description = "페이지 크기. 생략 시 50, 최대 500", example = "50", nullable = true)
        Integer size
) {
}
