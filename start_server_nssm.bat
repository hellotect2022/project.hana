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

echo ===================================================
echo  [정보] 서버 실행 환경 검증 및 준비 중...
echo ===================================================

:: 자바 실행 옵션을 누적할 변수 초기화
set "JAVA_OPTS=-Dfile.encoding=UTF-8 -Dconsole.encoding=UTF-8"
set "APP_ARGS="

:: ==========================================
:: JVM 메모리 옵션
:: ==========================================
:: 상한을 "넉넉하게" 잡지 않는다. 미지정이면 JVM 기본값인 물리 RAM의 1/4 까지 커지는데,
:: 85GB 장비면 약 21GB 다 — 문제가 한참 뒤에, 열지도 못할 크기의 덤프로 터진다.
:: 평소 사용량보다 조금 넉넉한 선에서 묶어야 빨리·작게 터져서 원인을 볼 수 있다.
::
:: HEAP_MIN 을 낮게 두는 건 의도적이다. Xms=Xmx 로 두면 기동 즉시 전체를 잡아
:: 작업관리자에서 "늘어나는 중인지"를 눈으로 볼 수 없다.
set "HEAP_MIN=512m"
set "HEAP_MAX=4g"

:: 힙 밖(netty direct buffer 등)도 따로 묶는다. 이게 있어야 OOM 이 났을 때
:: "Java heap space" 인지 "Direct buffer memory" 인지로 원인이 바로 갈린다.
set "DIRECT_MAX=512m"

set "DUMP_PATH=.\dump"
if not exist "%DUMP_PATH%" mkdir "%DUMP_PATH%"

set "JAVA_OPTS=%JAVA_OPTS% -Xms%HEAP_MIN% -Xmx%HEAP_MAX% -XX:MaxDirectMemorySize=%DIRECT_MAX%"
set "JAVA_OPTS=%JAVA_OPTS% -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=%DUMP_PATH%"

:: GC 로그 — 메모리가 "안 치워지는 것"인지 "진짜 새는 것"인지 사후에 가릴 근거.
set "JAVA_OPTS=%JAVA_OPTS% -Xlog:gc*:file=%DUMP_PATH%\gc.log:time,uptime:filecount=5,filesize=10M"

:: 힙이 아니라 native 가 의심될 때 jcmd VM.native_memory 를 쓰려면 필요하다.
:: 상시 5~10%% 오버헤드가 있으므로 원인을 잡은 뒤에는 지운다.
set "JAVA_OPTS=%JAVA_OPTS% -XX:NativeMemoryTracking=summary"

:: 1. JAR 파일 찾기 (없으면 즉시 에러 종료하여 NSSM에 알림)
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
    echo [에러] 실행할 필수 JAR 파일이 없습니다: %JAR_PREFIX%*.jar
    exit /b 1
)

:: 2. Logback 파일 체크
if exist "%LOG_CONFIG%" (
    echo [확인] Logback 설정 파일 발견: %LOG_CONFIG% (적용 완료)
    set "JAVA_OPTS=%JAVA_OPTS% -Dlogging.config=./%LOG_CONFIG%"
) else (
    echo [알림] 외부 Logback 파일이 없습니다. (JAR 내부 설정 사용)
)

:: 3. 스프링 설정 파일 체크 (properties, yml, yaml 순차 확인)
set "CONFIG_FOUND=fallback"
if exist "%CONFIG_NAME%.properties" set "CONFIG_FOUND=%CONFIG_NAME%.properties"
if exist "%CONFIG_NAME%.yml" set "CONFIG_FOUND=%CONFIG_NAME%.yml"
if exist "%CONFIG_NAME%.yaml" set "CONFIG_FOUND=%CONFIG_NAME%.yaml"

if not "!CONFIG_FOUND!"=="fallback" (
    echo [확인] 스프링 설정 파일 발견: !CONFIG_FOUND! (적용 완료)
    set "APP_ARGS=%APP_ARGS% --spring.config.name=%CONFIG_NAME%"
) else (
    echo [알림] 외부 스프링 설정 파일이 없습니다. (JAR 내부 설정 사용)
)

echo ===================================================
echo [정보] %SERVICE_NAME%를 시작합니다...
echo [명령] java %JAVA_OPTS% -jar "%JAR_NAME%"%APP_ARGS%
echo ===================================================

:: 최종 완성된 명령어 동적 실행 (call 제거하고 바로 java 실행)
java %JAVA_OPTS% -jar "%JAR_NAME%"%APP_ARGS%

:: 자바가 종료되면 그 에러코드를 그대로 윈도우(NSSM)에 반환합니다.
:: 만약 에러(비정상 종료)가 나면 NSSM이 이를 감지하고 설정된 주기에 따라 안전하게 재시작해 줍니다.
exit /b %ERRORLEVEL%