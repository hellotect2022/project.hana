<#
.SYNOPSIS
    HQS 연동 수동 테스트 — 토큰 발급 + 화장실 물리버튼 알림 전송.

.DESCRIPTION
    통합SI -> HQS 방향 호출 2개를 손으로 쏴보는 스크립트다.
    서버를 띄우지 않고 HQS 쪽 응답만 먼저 확인할 때 쓴다.

      1) POST {BaseUrl}/api/v1/login/external          → data 에 JWT
      2) POST {BaseUrl}/inbound/device/api/v1/wcinfo/alarm
         Authorization: Bearer <JWT>

    HQS 는 HTTP 200 을 주면서 본문 code 로 성패를 알린다("0" 이 정상).
    그래서 상태코드가 아니라 code 를 보고 판정한다.

.PARAMETER Mode
    login  : 토큰만 발급하고 출력
    button : 토큰 발급 후 버튼 알림까지 전송 (기본값)

.EXAMPLE
    # 토큰만 받아보기
    .\hqs-test.ps1 -Mode login

.EXAMPLE
    # 기본값(4F 남자화장실01 부스01, 청소요청)으로 버튼 전송
    .\hqs-test.ps1

.EXAMPLE
    # 부스와 버튼을 지정해서 전송
    .\hqs-test.ps1 -WcId WC_4F_W02 -WcBoothId WC_4F_W02_B03 -Gender F -ButtonType 0

.NOTES
    · HQS 서버는 사내망에서만 접근된다. 외부망에서는 연결 자체가 안 된다.
    · ButtonType 은 눌린 switch_number 원본값이다.
        0(좌상) 1(좌하) = 점검요청 / 2(우상) 3(우하) = 청소요청
    · clientValue 는 자격증명이다. 로그·캡처를 공유할 때 주의할 것.
#>

[CmdletBinding()]
param(
    [ValidateSet('login', 'button')]
    [string]$Mode = 'button',

    [string]$BaseUrl = 'http://10.167.136.155:18080',

    [string]$ClientId = 'hqs-access-control',
    [string]$ClientValue = 'g2KCx0e4mSL2jv+rfl2+MHD4DWv/cHu08TBInQCAGhs=',

    [string]$LoginPath = '/api/v1/login/external',
    [string]$ButtonPath = '/inbound/device/api/v1/wcinfo/alarm',

    # 버튼 알림 본문 (HQS 명세 7개 항목)
    [string]$BldgId = '1',
    [string]$FlorId = '4F',
    [string]$WcId = 'WC_4F_M01',
    [string]$Gender = 'M',
    [string]$WcBoothId = 'WC_4F_M01_B01',
    [string]$ButtonType = '2',

    # 이미 받아둔 토큰이 있으면 로그인을 건너뛴다
    [string]$Token,

    [int]$TimeoutSec = 10
)

$ErrorActionPreference = 'Stop'

# ── 출력 헬퍼 ────────────────────────────────────────────────────────────────
function Write-Section {
    param([string]$Text)
    Write-Host ''
    Write-Host ('─' * 70) -ForegroundColor DarkGray
    Write-Host $Text -ForegroundColor Cyan
    Write-Host ('─' * 70) -ForegroundColor DarkGray
}

function Write-Kv {
    param([string]$Key, $Value, [string]$Color = 'Gray')
    Write-Host ('  {0,-14}' -f $Key) -NoNewline -ForegroundColor DarkGray
    Write-Host $Value -ForegroundColor $Color
}

<#
    HQS 호출 공통.
    200 이 아닌 응답도 본문에 code/message 가 실려오므로, 예외로 흘리지 않고
    본문을 그대로 읽어서 돌려준다 — 그래야 원인을 볼 수 있다.
#>
function Invoke-Hqs {
    param(
        [string]$Uri,
        [hashtable]$Body,
        [string]$TrxId,
        [string]$BearerToken
    )

    $headers = @{ 'X-trxId' = $TrxId }
    if ($BearerToken) {
        $headers['Authorization'] = "Bearer $BearerToken"
    }

    $json = $Body | ConvertTo-Json -Compress

    Write-Kv 'URL' $Uri White
    Write-Kv 'X-trxId' $TrxId
    if ($BearerToken) {
        $shown = $BearerToken.Substring(0, [Math]::Min(24, $BearerToken.Length))
        Write-Kv 'Authorization' "Bearer $shown..."
    }
    Write-Kv 'Body' $json

    try {
        $res = Invoke-RestMethod -Method Post -Uri $Uri -Headers $headers `
            -ContentType 'application/json; charset=utf-8' `
            -Body ([System.Text.Encoding]::UTF8.GetBytes($json)) `
            -TimeoutSec $TimeoutSec
        return $res
    }
    catch [System.Net.WebException] {
        # HTTP 오류여도 본문에 code/message 가 있을 수 있다
        $resp = $_.Exception.Response
        if ($null -ne $resp) {
            $reader = New-Object System.IO.StreamReader($resp.GetResponseStream())
            $raw = $reader.ReadToEnd()
            $reader.Close()
            Write-Host "  HTTP $([int]$resp.StatusCode) $($resp.StatusDescription)" -ForegroundColor Yellow
            if ($raw) {
                Write-Host "  응답 본문: $raw" -ForegroundColor Yellow
                try { return ($raw | ConvertFrom-Json) } catch { }
            }
        }
        else {
            Write-Host "  연결 실패: $($_.Exception.Message)" -ForegroundColor Red
            Write-Host '  → 사내망인지, 방화벽이 18080 을 막고 있지 않은지 확인' -ForegroundColor DarkYellow
        }
        return $null
    }
    catch {
        Write-Host "  호출 오류: $($_.Exception.Message)" -ForegroundColor Red
        return $null
    }
}

# 본문 code 로 성패를 판정한다. HTTP 200 이어도 "0" 이 아니면 실패다.
function Test-HqsSuccess {
    param($Response)
    return ($null -ne $Response -and $Response.code -eq '0')
}

function Show-HqsResult {
    param($Response)
    if ($null -eq $Response) { return }
    $ok = Test-HqsSuccess $Response
    Write-Host ''
    Write-Kv 'code' $Response.code $(if ($ok) { 'Green' } else { 'Red' })
    Write-Kv 'message' $Response.message
    Write-Kv 'timestamp' $Response.timestamp
    if ($null -ne $Response.result) { Write-Kv 'result' $Response.result }
}

# ── 1) 로그인 ────────────────────────────────────────────────────────────────
if (-not $Token) {
    Write-Section '1) 토큰 발급  POST /api/v1/login/external'

    $loginRes = Invoke-Hqs -Uri ($BaseUrl + $LoginPath) `
        -Body @{ clientId = $ClientId; clientValue = $ClientValue } `
        -TrxId ([guid]::NewGuid().ToString())

    Show-HqsResult $loginRes

    if (-not (Test-HqsSuccess $loginRes)) {
        Write-Host ''
        Write-Host '토큰 발급 실패 — 중단한다.' -ForegroundColor Red
        exit 1
    }

    # 명세상 JWT 는 result 가 아니라 data 에 담긴다
    $Token = $loginRes.data
    if (-not $Token) {
        Write-Host ''
        Write-Host 'code 는 0 인데 data(JWT) 가 비어 있다 — 응답 형식 확인 필요.' -ForegroundColor Red
        exit 1
    }

    Write-Host ''
    Write-Host '  발급된 JWT:' -ForegroundColor DarkGray
    Write-Host "  $Token" -ForegroundColor Green
}
else {
    Write-Section '1) 토큰 발급 — 건너뜀 (-Token 으로 전달받음)'
}

if ($Mode -eq 'login') {
    Write-Host ''
    Write-Host '로그인만 수행하고 종료한다. 버튼도 보내려면 -Mode button' -ForegroundColor DarkGray
    exit 0
}

# ── 2) 물리버튼 알림 ─────────────────────────────────────────────────────────
Write-Section '2) 물리버튼 알림  POST /inbound/device/api/v1/wcinfo/alarm'

$buttonLabel = switch ($ButtonType) {
    '0' { '점검요청 (좌상)' }
    '1' { '점검요청 (좌하)' }
    '2' { '청소요청 (우상)' }
    '3' { '청소요청 (우하)' }
    default { '정의되지 않은 버튼' }
}
Write-Kv 'buttonType' "$ButtonType  →  $buttonLabel" White

$buttonRes = Invoke-Hqs -Uri ($BaseUrl + $ButtonPath) `
    -Body @{
        bldgId     = $BldgId
        florId     = $FlorId
        wcId       = $WcId
        gender     = $Gender
        wcBoothId  = $WcBoothId
        buttonType = $ButtonType
        timestamp  = (Get-Date).ToString('yyyy-MM-ddTHH:mm:sszzz')
    } `
    -TrxId ([guid]::NewGuid().ToString()) `
    -BearerToken $Token

Show-HqsResult $buttonRes

Write-Host ''
if (Test-HqsSuccess $buttonRes) {
    Write-Host '전송 성공.' -ForegroundColor Green
    exit 0
}
else {
    Write-Host '전송 실패.' -ForegroundColor Red
    Write-Host '  code 210/240/241/243 → 토큰 문제. -Token 없이 다시 실행해 새로 발급받을 것' -ForegroundColor DarkYellow
    Write-Host '  code 110            → 필수 파라미터 누락·형식 오류' -ForegroundColor DarkYellow
    exit 1
}
