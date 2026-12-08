# 작업 보고서 — enum CHECK 제약 자동생성 차단

- **일자**: 2026-09-07
- **담당**: spring-backend-agent (신규 소스) + devops-agent (application.yml, 승인 게이트)
- **승인**: 사용자 승인 완료 ("진행해줘")
- **상태**: 코드 적용 완료 / **DB DROP SQL 미실행 (사용자 직접 실행 예정)**

---

## 1. 문제

`tbl_device_category.property_type = 'TOILET_BOOTH'` INSERT 가 실패했다.

```
"tbl_device_category_property_type_check" 체크 제약 조건을 위반
```

### 원인

Hibernate 는 `@Enumerated(EnumType.STRING)` 컬럼에 대해 테이블 생성 시점의 enum 상수 목록으로
`check (property_type in ('CCTV','CHILLER','GATEWAY','GENERIC'))` 제약을 자동 생성한다.

이후 Java enum 에 `TOILET_BOOTH` 를 추가해도 `ddl-auto: update` 는 **기존 CHECK 제약을 갱신하지
않는다** (additive DDL 만 수행). 따라서 Java 와 DB 제약이 영구히 어긋난다.

이 결함은 `property_type` 만의 문제가 아니다. 현재 `@Enumerated(EnumType.STRING)` 을 쓰는
**엔티티 11개 / 컬럼 16개**가 모두 동일한 잠재 결함을 갖고 있다.

| 테이블 | enum 컬럼 |
|---|---|
| `tbl_log_access` | `log_type` |
| `tbl_device` | `operation_state`, `connection_state` |
| `tbl_device_category` | `property_type` |
| `tbl_event` | `effect` |
| `tbl_event_action` | `channel`, `status` |
| `tbl_event_rule` | `scope`, `condition_kind`, `operator`, `suppress_mode` |
| `tbl_event_rule_level` | `level`, `effect` |
| `tbl_device_infra` | `infra_type`, `network_state` |
| `tbl_device_current_value` | `connection_state` |
| `tbl_zone_display_policy` | `system_type` |
| `tbl_unity_3d_asset` | `asset_type` |

---

## 2. 검토한 대안

| 방안 | 클래스 수 | 채택 |
|---|---|---|
| Hibernate 설정으로 끄기 | 0 | **불가** — 6.6.4 에 해당 설정 없음 (`org/hibernate/cfg/` 전체 검색 결과 `check_constraint` 키 부재) |
| `AttributeConverter` | enum 당 1개 (약 15개) | 보류 — 공용 1개 불가. `convertToEntityAttribute(String)` 에 대상 enum 타입 정보가 전달되지 않아 제네릭 컨버터를 만들 수 없음 |
| **`Dialect` 오버라이드** | **1개** | **채택** |

### 채택 근거 (Hibernate 6.6.4 소스 확인)

`EnumJavaType#getCheckCondition` 이 제약 문자열을 만드는 지점:

```java
else if ( jdbcType.isString() ) {
    return dialect.getCheckCondition( columnName, getJavaTypeClass() );
}
```

`Dialect#getCheckCondition(String, Class<? extends Enum<?>>)` 은 `public` 이고 `final` 이 아니다
([Dialect.java:830](../../)). 이를 `null` 반환으로 재정의하면 프로젝트 전체 enum 의 CHECK 제약
생성이 중단된다.

`null` 반환이 안전한 근거: 동일 메서드 `EnumJavaType#getCheckCondition` 자신이
`converter != null` 분기와 마지막 `else` 분기에서 이미 `null` 을 반환한다. 즉 호출부는 `null` 을
정상 케이스로 처리하도록 되어 있다.

---

## 3. 변경 내용

### 3-1. 신규 — `NoEnumCheckPostgreSQLDialect.java`

`hana-digitaltwin/src/main/java/com/mpole/hana/digitaltwin/global/config/NoEnumCheckPostgreSQLDialect.java`

```java
public class NoEnumCheckPostgreSQLDialect extends PostgreSQLDialect {
    public NoEnumCheckPostgreSQLDialect() { super(); }
    public NoEnumCheckPostgreSQLDialect(DialectResolutionInfo info) { super(info); }

    @Override
    public String getCheckCondition(String columnName, Class<? extends Enum<?>> enumType) {
        return null;
    }
}
```

**생성자 2개를 명시한 이유**: Java 는 생성자를 상속하지 않는다. `DialectResolutionInfo` 생성자를
누락하면 Hibernate 가 no-arg 생성자로 폴백하고, `PostgreSQLDialect()` 는 `this(MINIMUM_VERSION)`
= **PostgreSQL 12 고정**이다. 실제 서버 버전 감지(`info.makeCopyOrDefault`)와
키워드 등록(`registerKeywords(info)`), 드라이버 종류 판별(`PostgreSQLDriverKind.determineKind`)이
모두 생략되어 버전별 SQL 최적화를 잃는다.

Spring 빈이 아니다. Hibernate 가 FQCN 으로 리플렉션 생성하므로 `@Configuration`/`@Component` 를
붙이면 안 된다.

### 3-2. 수정 — `application.yml` (승인 게이트)

`hana-digitaltwin/src/main/resources/application.yml:49`

```diff
         # PostgreSQL에 최적화된 쿼리를 생성하도록 방언 설정
-        dialect: org.hibernate.dialect.PostgreSQLDialect
+        # PostgreSQLDialect 를 상속해 enum CHECK 제약 생성만 차단한 커스텀 방언.
+        # (global/config/NoEnumCheckPostgreSQLDialect.java 참고)
+        dialect: com.mpole.hana.digitaltwin.global.config.NoEnumCheckPostgreSQLDialect
```

---

## 4. 영향 범위 확인

| 확인 항목 | 결과 |
|---|---|
| `MainDbConfig` 가 dialect 를 코드로 덮어쓰는가 | **아니오.** `EntityManagerFactoryBuilder` 만 사용 → `spring.jpa.properties.*` 그대로 적용 |
| `ExternalDbConfig` 의 `hibernate.dialect` 직접 지정 | 전체 주석 처리 상태 — 영향 없음 |
| 타 모듈 조치 필요 여부 | **불필요.** `ddl-auto` 는 `hana-digitaltwin` 한 곳뿐. `hana-event`/`hana-gateway` 는 R2DBC 로 DDL 미생성 |
| 다른 yml 의 dialect 설정 | 없음. 전체 검색 결과 line 49 단 하나 |
| 쿼리 생성 동작 변경 | 없음. `getCheckCondition(String, Class)` 는 스키마 DDL 생성 전용. DML/쿼리 경로와 무관 |

---

## 5. 검증

```
./gradlew :hana-digitaltwin:compileJava   →  EXIT=0
```

```
javap NoEnumCheckPostgreSQLDialect
  public NoEnumCheckPostgreSQLDialect();
  public NoEnumCheckPostgreSQLDialect(org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo);
  public java.lang.String getCheckCondition(java.lang.String, java.lang.Class<? extends java.lang.Enum<?>>);
```

`@Override` 가 컴파일을 통과했다는 것은 부모 메서드 시그니처와 정확히 일치함을 뜻한다.
생성자 2개도 바이트코드에 존재한다.

### 기동 후 확인 방법

- 기동 로그: `HHH000400: Using dialect: com.mpole...NoEnumCheckPostgreSQLDialect`
- `logging.level.org.hibernate.tool.schema: debug` 를 임시로 켜고 **빈 DB** 로 기동 시
  `create table` 문에 `check (... in (...))` 이 없으면 성공

---

## 6. 남은 조치 — DB 기존 제약 제거 (미실행)

**방언 변경은 앞으로 생성될 테이블에만 작용한다.** 이미 만들어진 제약은 `ddl-auto: update` 가
건드리지 않으므로 SQL 로 직접 제거해야 한다.

### 6-1. 미리보기 (읽기 전용)

```sql
SELECT n.nspname                    AS schema_name,
       t.relname                    AS table_name,
       c.conname                    AS constraint_name,
       pg_get_constraintdef(c.oid)  AS definition
FROM   pg_constraint  c
JOIN   pg_class       t ON t.oid = c.conrelid
JOIN   pg_namespace   n ON n.oid = t.relnamespace
WHERE  c.contype = 'c'
  AND  n.nspname = 'core'
  AND  pg_get_constraintdef(c.oid) LIKE '%= ANY %ARRAY[%'
ORDER  BY t.relname, c.conname;
```

`LIKE '%= ANY %ARRAY[%'` 가 핵심 안전장치다. PostgreSQL 은 `x in ('A','B')` 를
`((x)::text = ANY ((ARRAY['A'::varchar,'B'::varchar])::text[]))` 로 저장하므로
**enum IN-리스트 제약만** 걸리고 업무 규칙 CHECK(범위·부등호류)는 걸리지 않는다.

### 6-2. 실행 (미리보기 확인 후)

```sql
DO $$
DECLARE
    rec record;
    cnt int := 0;
BEGIN
    FOR rec IN
        SELECT n.nspname AS sch, t.relname AS tbl, c.conname AS con
        FROM   pg_constraint  c
        JOIN   pg_class       t ON t.oid = c.conrelid
        JOIN   pg_namespace   n ON n.oid = t.relnamespace
        WHERE  c.contype = 'c'
          AND  n.nspname = 'core'
          AND  pg_get_constraintdef(c.oid) LIKE '%= ANY %ARRAY[%'
    LOOP
        EXECUTE format('ALTER TABLE %I.%I DROP CONSTRAINT %I',
                       rec.sch, rec.tbl, rec.con);
        RAISE NOTICE 'dropped: %.% -> %', rec.sch, rec.tbl, rec.con;
        cnt := cnt + 1;
    END LOOP;
    RAISE NOTICE '총 % 건 삭제', cnt;
END $$;
```

DO 블록은 단일 트랜잭션이므로 중간 실패 시 전부 롤백된다.

### 6-3. 급할 때 — 지금 막힌 것만

```sql
ALTER TABLE core.tbl_device_category
  DROP CONSTRAINT IF EXISTS tbl_device_category_property_type_check;
```

---

## 7. 후속 확인 항목 (WARNING)

`DevicePropertyType` 에서 `CHILLER` / `GATEWAY` 가 주석 처리되어 있다.

```java
CCTV("CCTV"),
TOILET_BOOTH("TOILET_BOOTH"),
//CHILLER("CHILLER"),
//GATEWAY("GATEWAY"),
GENERIC("GENERIC");
```

DB 에 해당 값이 남아 있으면 **제약을 제거해도** JPA 조회 시점에 터진다.
CHECK 제약은 쓰기를 막을 뿐이고, 읽기는 `Enum.valueOf` 가 처리하기 때문이다
(`@JsonCreator fromJson` 의 GENERIC 폴백은 Jackson 역직렬화에만 적용되고 JPA 하이드레이션에는
적용되지 않는다).

```
IllegalArgumentException: No enum constant ...DevicePropertyType.CHILLER
```

**실행할 확인 쿼리**:

```sql
SELECT property_type, count(*)
FROM   core.tbl_device_category
GROUP  BY 1
ORDER  BY 2 DESC;
```

- 결과에 `CHILLER`/`GATEWAY` **없음** → 이번 변경만으로 종결
- **있음** → `DevicePropertyType` 전용 `AttributeConverter` 추가 필요 (미등록 값 → `GENERIC` 폴백).
  이 경우 `@Convert` 와 `@Enumerated` 는 같은 필드에 공존할 수 없으므로 `@Enumerated` 를 제거해야 한다.

동일 점검이 필요한 다른 enum: 상수를 **제거하거나 이름을 바꾼 적이 있는** enum 전부.

---

## 8. QA 요청 사항

- [ ] 6-1 미리보기 결과 확인 후 6-2 실행
- [ ] 7절 확인 쿼리 실행 → 고아 값 유무 판정
- [ ] 재기동 후 `Using dialect:` 로그 확인
- [ ] `TOILET_BOOTH` INSERT 재시도
