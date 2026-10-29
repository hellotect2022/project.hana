package com.mpole.hana.digitaltwin.realtime.dto;

import com.mpole.hana.common.dto.XnPointData;
import com.mpole.hana.digitaltwin.realtime.entity.DeviceValueHistory;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 디바이스 실시간 값 이력 1건(= 특정 시각의 장비 현재값 스냅샷).
 * triggerType PERIODIC(5분) / CHANGE(태그 값 변화) / EVENT(이벤트 발생, eventId 있음).
 */
public record DeviceValueHistoryResponse(
        Long deviceId,
        String deviceKey,
        OffsetDateTime createdAt,
        OffsetDateTime sourceUpdatedAt,
        String triggerType,
        UUID eventId,
        List<XnPointData> points
) {
    public static DeviceValueHistoryResponse from(DeviceValueHistory h) {
        return new DeviceValueHistoryResponse(
                h.getDeviceId(), h.getDeviceKey(), h.getCreatedAt(), h.getSourceUpdatedAt(),
                h.getTriggerType(), h.getEventId(), h.getPoints());
    }
}
