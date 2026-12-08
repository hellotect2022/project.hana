@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

REM ============================================================
REM  HQS test - issue token + send toilet button alarm
REM  Pure batch + curl.exe (no PowerShell).
REM  Just double-click. Edit the settings below to change values.
REM
REM  BUTTON_TYPE : 0,1 = inspect request (left)
REM                2,3 = cleaning request (right)
REM  MODE        : login  = token only
REM                button = token + send button alarm
REM
REM  NOTE: comments are ASCII on purpose. cmd misreads UTF-8
REM        Korean inside .bat and prints bogus errors.
REM ============================================================

set "MODE=button"

set "BASE=http://10.167.136.155:18080"
set "LOGIN_PATH=/api/v1/login/external"
set "BUTTON_PATH=/inbound/device/api/v1/wcinfo/alarm"

set "CLIENT_ID=hqs-access-control"
set "CLIENT_VALUE=g2KCx0e4mSL2jv+rfl2+MHD4DWv/cHu08TBInQCAGhs="

set "BLDG_ID=1"
set "FLOR_ID=4F"
set "WC_ID=WC_4F_M01"
set "GENDER=M"
set "WC_BOOTH_ID=WC_4F_M01_B01"
set "BUTTON_TYPE=2"

set "TIMEOUT=10"

REM ---------- internals ----------
REM  QT holds a single double-quote, used by :jsonget.
REM  It MUST be written as ^" - a bare  set QT="  leaves an unbalanced
REM  quote and cmd then mis-parses the rest of the file, which shows up
REM  as "cannot find the batch label specified" on later calls.
set QT=^"
set "OUTDIR=%TEMP%\hqs-test"
if not exist "%OUTDIR%" mkdir "%OUTDIR%" >nul 2>&1
set "F_LOGIN=%OUTDIR%\login.json"
set "F_BTN=%OUTDIR%\button.json"

where curl.exe >nul 2>&1
if errorlevel 1 (
    echo [ERROR] curl.exe not found. Windows 10 1803+ required.
    goto :end
)

REM ISO-8601 timestamp. Korea fixed offset.
set "TS_D=%DATE:~0,10%"
set "TS_T=%TIME:~0,8%"
set "TS_T=%TS_T: =0%"
set "TIMESTAMP=%TS_D%T%TS_T%+09:00"

echo.
echo ======================================================================
echo  1) TOKEN   POST %BASE%%LOGIN_PATH%
echo ======================================================================

call :newtrx
echo   X-trxId : !TRXID!

REM  curl is kept on ONE line on purpose. With "^" continuations cmd
REM  loses its place in the file and the next "call :label" fails with
REM  "The system cannot find the batch label specified".
set "BODY={\"clientId\":\"%CLIENT_ID%\",\"clientValue\":\"%CLIENT_VALUE%\"}"
curl.exe -s -S -m %TIMEOUT% -X POST "%BASE%%LOGIN_PATH%" -H "Content-Type: application/json" -H "X-trxId: !TRXID!" -d "!BODY!" -o "%F_LOGIN%" -w "  HTTP    : %%{http_code}\n"

if errorlevel 1 (
    echo.
    echo   [FAIL] connection error. check network / firewall port.
    goto :end
)

set "RESP="
for /f "usebackq delims=" %%i in ("%F_LOGIN%") do set "RESP=!RESP!%%i"
echo.
echo   RAW     : !RESP!

call :jsonget code  CODE
call :jsonget data  TOKEN

echo.
echo   code    : !CODE!
if not "!CODE!"=="0" (
    call :jsonget message MSG
    echo   message : !MSG!
    echo.
    echo   [FAIL] token issue failed - stop.
    goto :end
)

if "!TOKEN!"=="" (
    echo.
    echo   [FAIL] code=0 but data^(JWT^) is empty. check response format.
    goto :end
)

echo.
echo   JWT     : !TOKEN!

if /i "%MODE%"=="login" (
    echo.
    echo   [OK] login only. set MODE=button to send the alarm.
    goto :end
)

echo.
echo ======================================================================
echo  2) BUTTON  POST %BASE%%BUTTON_PATH%
echo ======================================================================

set "LABEL=undefined"
if "%BUTTON_TYPE%"=="0" set "LABEL=inspect (upper-left)"
if "%BUTTON_TYPE%"=="1" set "LABEL=inspect (lower-left)"
if "%BUTTON_TYPE%"=="2" set "LABEL=clean (upper-right)"
if "%BUTTON_TYPE%"=="3" set "LABEL=clean (lower-right)"

call :newtrx
echo   X-trxId    : !TRXID!
echo   buttonType : %BUTTON_TYPE%  -^>  !LABEL!
echo   booth      : %WC_ID% / %WC_BOOTH_ID%  (%FLOR_ID%, %GENDER%)
echo   timestamp  : %TIMESTAMP%

set "BODY={\"bldgId\":\"%BLDG_ID%\",\"florId\":\"%FLOR_ID%\",\"wcId\":\"%WC_ID%\",\"gender\":\"%GENDER%\",\"wcBoothId\":\"%WC_BOOTH_ID%\",\"buttonType\":\"%BUTTON_TYPE%\",\"timestamp\":\"%TIMESTAMP%\"}"
curl.exe -s -S -m %TIMEOUT% -X POST "%BASE%%BUTTON_PATH%" -H "Content-Type: application/json" -H "X-trxId: !TRXID!" -H "Authorization: Bearer !TOKEN!" -d "!BODY!" -o "%F_BTN%" -w "  HTTP       : %%{http_code}\n"

if errorlevel 1 (
    echo.
    echo   [FAIL] connection error.
    goto :end
)

set "RESP="
for /f "usebackq delims=" %%i in ("%F_BTN%") do set "RESP=!RESP!%%i"
echo.
echo   RAW     : !RESP!

call :jsonget code    CODE
call :jsonget message MSG
call :jsonget result  RESULT

echo.
echo   code    : !CODE!
echo   message : !MSG!
if not "!RESULT!"=="" echo   result  : !RESULT!

echo.
if "!CODE!"=="0" (
    echo   [OK] sent.
) else (
    echo   [FAIL] not sent.
    echo      210/240/241/243 -^> token problem
    echo      110             -^> bad parameter. try FLOR_ID=4
)

goto :end


REM ============================================================
REM  subroutines
REM ============================================================

REM Build a trxId. Not a real UUID - cmd has no generator.
REM HQS only uses it for tracing, so a unique string is enough.
:newtrx
set "TRXID=%RANDOM%%RANDOM%-%RANDOM%-%RANDOM%-%RANDOM%-%RANDOM%%RANDOM%%RANDOM%"
goto :eof

REM  :jsonget <key> <outVar>
REM  Pulls a string value out of RESP.
REM   - spaces are stripped first so {"k": "v"} matches too
REM   - quotes are swapped to | so for/f can split on them
REM   - if the key is absent the cut leaves the text unchanged,
REM     which is how we detect "not found" and return empty
:jsonget
set "S=!RESP!"
set "S=!S: =!"
set "BEFORE=!S!"
set "S=!S:*%QT%%~1%QT%:%QT%=!"
if "!S!"=="!BEFORE!" (
    set "%~2="
    goto :eof
)
set "S=!S:%QT%=^|!"
for /f "tokens=1 delims=|" %%a in ("!S!") do set "%~2=%%a"
goto :eof


:end
echo.
echo ======================================================================
pause
endlocal
