package com.mpole.hana.hqsbuilding.domain.admin;

import com.mpole.hana.hqsbuilding.domain.admin.AdminDto.*;
import com.mpole.hana.hqsbuilding.global.sql.SqlLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class AdminRepository {

    private final JdbcClient jdbc;
    private final String selectFloorDisplays;
    private final String upsertFloorDisplay;
    private final String selectSpaceExt;
    private final String existsSpace;
    private final String upsertSpaceExt;
    private final String deleteSpaceExt;
    private final String upsertCode;

    public AdminRepository(JdbcClient jdbc, SqlLoader sql) {
        this.jdbc = jdbc;
        this.selectFloorDisplays = sql.get("admin/select-floor-displays");
        this.upsertFloorDisplay = sql.get("admin/upsert-floor-display");
        this.selectSpaceExt = sql.get("admin/select-space-ext");
        this.existsSpace = sql.get("admin/exists-space");
        this.upsertSpaceExt = sql.get("admin/upsert-space-ext");
        this.deleteSpaceExt = sql.get("admin/delete-space-ext");
        this.upsertCode = sql.get("admin/upsert-code");
    }

    public List<FloorDisplayResponse> findFloorDisplays() {
        return jdbc.sql(selectFloorDisplays).query(FloorDisplayResponse.class).list();
    }

    public void upsertFloorDisplay(String floorCode, FloorDisplayRequest r) {
        jdbc.sql(upsertFloorDisplay)
                .param("floorCode", floorCode)
                .param("displayName", r.displayName())
                .param("partnerFloorId", r.partnerFloorId())
                .param("sortOrder", r.sortOrder())
                .param("visible", r.visible() == null || r.visible())
                .param("unityFloorKey", r.unityFloorKey())
                .update();
    }

    public List<SpaceExtResponse> findSpaceExt(SpaceType type) {
        return jdbc.sql(selectSpaceExt).param("spaceType", type == null ? null : type.name())
                .query(SpaceExtResponse.class).list();
    }

    public boolean spaceExists(SpaceType type, long id) {
        return Boolean.TRUE.equals(jdbc.sql(existsSpace).param("spaceType", type.name()).param("spaceId", id)
                .query(Boolean.class).single());
    }

    public void upsertSpaceExt(SpaceType type, long id, SpaceExtRequest r) {
        jdbc.sql(upsertSpaceExt)
                .param("spaceType", type.name())
                .param("spaceId", id)
                .param("zoneName", r.zoneName())
                .param("usageName", r.usageName())
                .param("buildingName", r.buildingName())
                .param("capacity", r.capacity())
                .param("gridCols", r.gridCols())
                .param("unityObjectKey", r.unityObjectKey())
                .param("hidden", Boolean.TRUE.equals(r.hidden()))
                .param("memo", r.memo())
                .update();
    }

    public int deleteSpaceExt(SpaceType type, long id) {
        return jdbc.sql(deleteSpaceExt).param("spaceType", type.name()).param("spaceId", id).update();
    }

    public void upsertCode(String group, String code, CodeRequest r) {
        jdbc.sql(upsertCode)
                .param("codeGroup", group)
                .param("code", code)
                .param("codeName", r.codeName())
                .param("sortOrder", r.sortOrder() == null ? 0 : r.sortOrder())
                .update();
    }
}
