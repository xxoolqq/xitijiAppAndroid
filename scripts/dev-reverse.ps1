$ErrorActionPreference = "Stop"

$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) {
    $adb = "adb"
}

& $adb reverse tcp:7088 tcp:7088
if ($LASTEXITCODE -ne 0) {
    Write-Error "adb reverse 失败：请确认设备已连接，且 adb 可用。"
    exit 1
}

Write-Host "已建立端口映射："
& $adb reverse --list
