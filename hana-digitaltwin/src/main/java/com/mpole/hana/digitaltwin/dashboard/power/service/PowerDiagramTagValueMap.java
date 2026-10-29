package com.mpole.hana.digitaltwin.dashboard.power.service;

import com.mpole.hana.common.dto.XnPointData;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 계통도 runtime — 스냅샷 포인트를 tagName(논리 태그) 맵으로 변환.
 * point_key({device_key}_{tag})와 tagName이 다르거나 tagName이 비어 있어도 pointkey 접미사로 보강.
 */
final class PowerDiagramTagValueMap {

    private PowerDiagramTagValueMap() {
    }

    static Map<String, String> build(List<XnPointData> points, String deviceKey) {
        Map<String, String> map = new LinkedHashMap<>();
        Map<String, OffsetDateTime> latestAt = new LinkedHashMap<>();
        String keyPrefix = deviceKey == null ? "" : deviceKey.trim();

        for (XnPointData point : points) {
            if (point == null) {
                continue;
            }
            String raw = point.valueRaw() != null ? point.valueRaw().trim() : null;
            OffsetDateTime at = point.updateDatetime();

            putMerged(map, latestAt, resolveTagKey(point, keyPrefix), raw, at);
            String fromPointKey = tagFromPointKey(point.pointkey(), keyPrefix);
            if (fromPointKey != null && !fromPointKey.equals(resolveTagKey(point, keyPrefix))) {
                putMerged(map, latestAt, fromPointKey, raw, at);
            }
        }
        return map;
    }

    private static String resolveTagKey(XnPointData point, String deviceKeyPrefix) {
        if (point.tagName() != null && !point.tagName().isBlank()) {
            return point.tagName().trim();
        }
        return tagFromPointKey(point.pointkey(), deviceKeyPrefix);
    }

    static String tagFromPointKey(String pointkey, String deviceKey) {
        if (pointkey == null || pointkey.isBlank()) {
            return null;
        }
        String pk = pointkey.trim();
        if (deviceKey != null && !deviceKey.isBlank()) {
            String prefix = deviceKey.trim() + "_";
            if (pk.startsWith(prefix) && pk.length() > prefix.length()) {
                return pk.substring(prefix.length());
            }
        }
        int idx = pk.lastIndexOf('_');
        if (idx >= 0 && idx < pk.length() - 1) {
            return pk.substring(idx + 1);
        }
        return null;
    }

    private static void putMerged(
            Map<String, String> map,
            Map<String, OffsetDateTime> latestAt,
            String tag,
            String raw,
            OffsetDateTime at) {
        if (tag == null || tag.isBlank()) {
            return;
        }
        String existing = map.get(tag);
        if (existing == null) {
            map.put(tag, raw);
            if (at != null) {
                latestAt.put(tag, at);
            }
            return;
        }
        boolean existingBlank = existing.isBlank();
        boolean incomingBlank = raw == null || raw.isBlank();
        if (existingBlank && !incomingBlank) {
            map.put(tag, raw);
            if (at != null) {
                latestAt.put(tag, at);
            }
            return;
        }
        if (!existingBlank && incomingBlank) {
            return;
        }
        if (at != null) {
            OffsetDateTime prev = latestAt.get(tag);
            if (prev == null || at.isAfter(prev)) {
                map.put(tag, raw);
                latestAt.put(tag, at);
            }
        }
    }
}
