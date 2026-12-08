package com.mpole.hana.hqsbuilding.partner.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Partner API 응답 item 모델 — 필드명은 원본 그대로.
 * 기준 명세: 05-02.hanadream/docs/integration/hqs-building/06-partner-api-response-spec.md (2026-12-02 실측)
 * 모르는 필드가 추가돼도 깨지지 않도록 ignoreUnknown.
 */
public final class PartnerDto {

    private PartnerDto() {
    }

    /** 1. GET /hqs/floors */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FloorItem(Integer floorId, String floorName, Integer srtSeq, Boolean useYn, OffsetDateTime updDtm) {
    }

    /** 2.1 POST /hqs/seats */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SeatItem(Long seatId, String seatName, String seatTypeCode, Integer floorId,
                           @JsonProperty("isView") Boolean isView, OffsetDateTime updDtm) {
    }

    /** 2.2 POST /hqs/seats/usage — 시각 필드 없음, 같은 usageId 가 여러 행으로 올 수 있음 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SeatUsageItem(Long usageId, Long seatId, String seatName, Integer floorId, String seatUsage,
                                String departmentId, String departmentName) {
    }

    /** 3.1 POST /hqs/rooms */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RoomItem(Long roomId, String roomName, String roomTypeCode, Integer roomCapacity, Integer floorId,
                           @JsonProperty("isView") Boolean isView, OffsetDateTime updDtm) {
    }

    /** 4.1 POST /hqs/lockers */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LockerItem(Long lockerRowId, String rowName, Long lockerGroupId, String lockerGroupName,
                             String lockerTypeCode, Integer floorId, Boolean enabled, OffsetDateTime updDtm) {
    }

    /** 5.1 POST /hqs/facility/welfare/info — 수정일시 필드명이 updateDtm (다른 API 는 updDtm) */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WelfareItem(Long facilityId, String facilityName, Integer floorId, OffsetDateTime updateDtm,
                              List<OperatingHour> operatingHourList) {
    }

    /** startTime/endTime 은 미운영일이면 null */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OperatingHour(Integer weekday, Boolean operateStatus, LocalTime startTime, LocalTime endTime) {
    }

    /** 5.2 POST /hqs/facility/programs/info */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProgramGroupItem(Long facilityId, String facilityName, Integer floorId, List<ProgramItem> programList) {
    }

    /** programEndDtm 9999-12-31 = 상시 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProgramItem(Long programId, String programName, OffsetDateTime programStartDtm,
                              OffsetDateTime programEndDtm, Integer durationMaxPersons, OffsetDateTime updateDtm) {
    }

    /** 5.3 POST /hqs/facility/reservations/info */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReservationGroupItem(Long facilityId, Integer floorId, Long programId,
                                       List<ReservationItem> reservationList) {
    }

    /** canceledDtm 은 CANCL 일 때만 값 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReservationItem(Long reservationId, OffsetDateTime reservationStartDtm, OffsetDateTime reservationEndDtm,
                                  String reservationStatusCode, OffsetDateTime reservedDtm, OffsetDateTime canceledDtm,
                                  String departmentId, String departmentName, OffsetDateTime updateDtm) {
    }

    /** 6.1 POST /hqs/cctv/congestion */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CongestionItem(Long congestionPostInfoId, String congestionPostName, Integer floorId,
                                 Integer objectCountSum, BigDecimal shareRateSum, String congestionStatusName,
                                 Boolean parkYn, OffsetDateTime measurementDateTime) {
    }

    /** 구조 미정 API(rooms/usage, lockers/usage) — 원문 보관용 */
    public record RawPage(int totalCount, String body) {
    }
}
