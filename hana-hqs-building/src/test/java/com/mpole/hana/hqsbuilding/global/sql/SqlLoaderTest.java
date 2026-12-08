package com.mpole.hana.hqsbuilding.global.sql;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqlLoaderTest {

    private final SqlLoader loader = new SqlLoader();

    @Test
    void 경로가_키가_된다() {
        assertThat(loader.get("system/select-db-info"))
                .startsWith("-- DB 접속 확인용")
                .contains("current_database()");
    }

    @Test
    void 없는_키는_예외() {
        assertThatThrownBy(() -> loader.get("system/none"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sql/system/none.sql");
    }
}
