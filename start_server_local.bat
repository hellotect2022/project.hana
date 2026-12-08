@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

:: ==========================================
:: 1. 고정할 기본 파일 이름 정의
:: ==========================================
:: JAR 파일명에는 빌드마다 바뀌는 버전(예: 1.0.71+aafea07)이 들어가므로 이름을 고정하지 않는다.
:: 접두사로 찾고, 여러 개면 가장 최근 파일을 실행한다(-plain.jar 는 제외).
set "JAR_PREFIX=hana-event-"
set "LOG_CONFIG=logback-spring.xml"
set "CONFIG_NAME=event-application"
set "SERVICE_NAME=이벤트 서버"

:loop
cls
echo ===================================================
echo  [정보] 서버 실행 환경 검증 및 준비 중...
echo ===================================================

:: 자바 실행 옵션을 누적할 변수 초기화
set "JAVA_OPTS=-Dfile.encoding=UTF-8 -Dconsole.encoding=UTF-8"

:: ==========================================
:: JVM 메모리 옵션 (nssm 스크립트와 동일하게 유지할 것)
:: ==========================================
:: 상한 미지정이면 물리 RAM의 1/4 까지 커진다(85GB 장비면 약 21GB). 그러면 문제가
:: 한참 뒤에, 열지도 못할 크기의 덤프로 터진다. 빨리·작게 터지는 편이 원인 파악에 낫다.
:: Xms 를 낮게 두는 건 작업관리자에서 증가 여부를 눈으로 보려는 것.
set "HEAP_MIN=512m"
set "HEAP_MAX=4g"
set "DIRECT_MAX=512m"
set "DUMP_PATH=.\dump"
if not exist "%DUMP_PATH%" mkdir "%DUMP_PATH%"

set "JAVA_OPTS=%JAVA_OPTS% -Xms%HEAP_MIN% -Xmx%HEAP_MAX% -XX:MaxDirectMemorySize=%DIRECT_MAX%"
set "JAVA_OPTS=%JAVA_OPTS% -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=%DUMP_PATH%"
set "JAVA_OPTS=%JAVA_OPTS% -Xlog:gc*:file=%DUMP_PATH%\gc.log:time,uptime:filecount=5,filesize=10M"
set "JAVA_OPTS=%JAVA_OPTS% -XX:NativeMemoryTracking=summary"
set "APP_ARGS="

:: 1. JAR 파일 찾기 (재시작 때마다 다시 찾으므로 새로 복사한 jar 도 반영된다)
set "JAR_NAME="
set "JAR_COUNT=0"
for /f "delims=" %%F in ('dir /b /o-d "%JAR_PREFIX%*.jar" 2^>nul ^| findstr /v /i /c:"-plain.jar"') do (
    set /a JAR_COUNT+=1
    if not defined JAR_NAME set "JAR_NAME=%%F"
)

if defined JAR_NAME (
    echo [확인] JAR 파일 발견: !JAR_NAME!
    if !JAR_COUNT! gtr 1 echo [주의] %JAR_PREFIX%*.jar 가 !JAR_COUNT!개 있습니다. 가장 최근 파일을 실행합니다.
) else (
    echo ===================================================
    echo [에러] 실행할 필수 JAR 파일이 없습니다: %JAR_PREFIX%*.jar
    echo [안내] 파일을 확인한 후 다시 실행해 주세요.
    echo ===================================================
    pause
    exit /b 1
)

:: 2. Logback 파일 체크 (^ 특수문자로 괄호 안전하게 처리)
if exist "%LOG_CONFIG%" (
    echo [확인] Logback 설정 파일 발견: %LOG_CONFIG% (적용 완료^)
    set "JAVA_OPTS=%JAVA_OPTS% -Dlogging.config=./%LOG_CONFIG%"
) else (
    echo [알림] 외부 Logback 파일이 없습니다. (JAR 내부 설정 사용^)
)

:: 3. 스프링 설정 파일 체크 (properties, yml, yaml 순차 확인)
set "CONFIG_FOUND=fallback"
if exist "%CONFIG_NAME%.properties" set "CONFIG_FOUND=%CONFIG_NAME%.properties"
if exist "%CONFIG_NAME%.yml" set "CONFIG_FOUND=%CONFIG_NAME%.yml"
if exist "%CONFIG_NAME%.yaml" set "CONFIG_FOUND=%CONFIG_NAME%.yaml"

if not "!CONFIG_FOUND!"=="fallback" (
    echo [확인] 스프링 설정 파일 발견: !CONFIG_FOUND! (적용 완료^)
    set "APP_ARGS=%APP_ARGS% --spring.config.name=%CONFIG_NAME%"
) else (
    echo [알림] 외부 스프링 설정 파일이 없습니다. (JAR 내부 설정 사용^)
)

echo ===================================================
echo [정보] %SERVICE_NAME%를 시작합니다...
echo [명령] java %JAVA_OPTS% -jar "%JAR_NAME%"%APP_ARGS%
echo ===================================================

:: 최종 완성된 명령어 동적 실행
call java %JAVA_OPTS% -jar "%JAR_NAME%"%APP_ARGS%

:: 실행 결과(ErrorLevel)가 0이 아니면 에러가 발생한 것으로 간주
if %ERRORLEVEL% neq 0 (
    echo.
    echo [경고] 에러가 발생하여 5초 후 다시 실행합니다...
    timeout /t 5
    goto loop
)

echo.
echo [정보] 서버가 정상적으로 종료되었습니다.
pause