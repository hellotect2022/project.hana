<#
.SYNOPSIS
  devices.tsv 목록을 읽어 POST /api/device 로 디바이스를 일괄 등록한다.

.DESCRIPTION
  TSV 컬럼: device_display_name <TAB> device_name <TAB> description
  요청 본문은 기존 수동 등록(01-1-1) 페이로드와 동일한 형태:
    { deviceName, deviceDisplayName, description, deviceKey,
      categoryId: 167, active: true, points: [], propertyInfo: null }

  ※ deviceKey 는 샘플(deviceName "1" -> "ICT_PG_Parking Area_1")을 근거로
    "<KeyPrefix><deviceName>" 규칙으로 생성한다. 규칙이 다르면 -KeyPrefix 를 바꾸거나
    아래 $deviceKey 생성부를 수정할 것.

.EXAMPLE
  # 먼저 dry-run 으로 페이로드 확인 (전송 안 함)
  .\Import-Devices.ps1 -DryRun

  # 실제 전송
  .\Import-Devices.ps1

  # 인증 토큰이 필요한 경우
  .\Import-Devices.ps1 -Token "eyJhbGciOi..."

  # 중간 실패 후 deviceName 500 부터 재개
  .\Import-Devices.ps1 -StartFrom 500
#>
param(
    [string]$BaseUrl   = "http://192.168.250.88/api/device",
    [string]$TsvPath   = (Join-Path $PSScriptRoot "devices.tsv"),
    [string]$KeyPrefix = "ICT_PG_Parking Area_",
    [int]$CategoryId   = 167,
    [string]$Token     = "",
    [int]$DelayMs      = 50,
    [int]$StartFrom    = 0,
    [switch]$DryRun
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $TsvPath)) {
    Write-Error "TSV 파일을 찾을 수 없습니다: $TsvPath"
    exit 1
}

$rows = Get-Content $TsvPath | Where-Object { $_.Trim() -ne "" } | ForEach-Object {
    $parts = $_ -split "`t"
    [pscustomobject]@{
        DisplayName = $parts[0].Trim()
        Name        = $parts[1].Trim()
        Description = $parts[2].Trim()
    }
}

Write-Host "총 $($rows.Count)건 로드됨 ($TsvPath)"

$headers = @{ "Content-Type" = "application/json; charset=utf-8" }
if ($Token -ne "") { $headers["Authorization"] = "Bearer $Token" }

$failLog = Join-Path $PSScriptRoot ("failed-{0:yyyyMMdd-HHmmss}.log" -f (Get-Date))
$ok = 0; $fail = 0; $skip = 0

foreach ($row in $rows) {
    if ([int]$row.Name -lt $StartFrom) { $skip++; continue }

    $deviceKey = "$KeyPrefix$($row.Name)"
    $body = @{
        deviceName        = $row.Name
        deviceDisplayName = $row.DisplayName
        description       = $row.Description
        deviceKey         = $deviceKey
        categoryId        = $CategoryId
        active            = $true
        points            = @()
        propertyInfo      = $null
    } | ConvertTo-Json -Depth 3

    if ($DryRun) {
        Write-Host "[DRY] $($row.DisplayName) (name=$($row.Name), key=$deviceKey, desc=$($row.Description))"
        continue
    }

    try {
        $null = Invoke-RestMethod -Uri $BaseUrl -Method Post -Headers $headers `
                    -Body ([System.Text.Encoding]::UTF8.GetBytes($body))
        $ok++
        Write-Host "[OK ] $($row.DisplayName) (name=$($row.Name))"
    }
    catch {
        $fail++
        $msg = $_.Exception.Message
        Write-Host "[FAIL] $($row.DisplayName) (name=$($row.Name)) : $msg" -ForegroundColor Red
        Add-Content -Path $failLog -Value "$($row.DisplayName)`t$($row.Name)`t$($row.Description)`t$msg"
    }

    if ($DelayMs -gt 0) { Start-Sleep -Milliseconds $DelayMs }
}

Write-Host ""
Write-Host "===== 완료: 성공 $ok / 실패 $fail / 건너뜀 $skip ====="
if ($fail -gt 0) { Write-Host "실패 목록: $failLog" -ForegroundColor Yellow }
