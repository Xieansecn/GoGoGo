$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$res = Join-Path $root 'app\src\main\res'
$java = Join-Path $root 'app\src\main\java\com\yingsuo\gogogo'

$xmlFiles = @(
    'layout\main_map.xml',
    'layout\main_content.xml',
    'layout\activity_route.xml',
    'drawable\bg_map_overlay_rounded.xml',
    'drawable\bg_route_capsule_panel.xml',
    'drawable\bg_route_speed_item_ripple.xml',
    'drawable\bg_route_btn_primary.xml',
    'drawable\bg_route_btn_stop.xml',
    'values\styles.xml'
)

$hexOnlyFiles = @(
    'layout\joystick_map.xml'
)

$hexPattern = '#[0-9a-fA-F]{6,8}'
$dpPattern = '"[0-9.]+(dp|dip|sp)"'
$zeroDpPattern = '^"(0|0\.0)(dp|dip|sp)"$'

$failed = $false
Write-Host ('{0,-42} {1,8} {2,12}' -f 'file', 'hex', 'dp/sp(non-0)')
foreach ($rel in $xmlFiles) {
    $path = Join-Path $res $rel
    if (-not (Test-Path -LiteralPath $path)) {
        Write-Host ('{0,-42} MISSING' -f $rel)
        $failed = $true
        continue
    }
    $text = Get-Content -LiteralPath $path -Raw -Encoding UTF8
    $hexCount = ([regex]::Matches($text, $hexPattern)).Count
    $dpCount = 0
    foreach ($m in [regex]::Matches($text, $dpPattern)) {
        if ($m.Value -notmatch $zeroDpPattern) { $dpCount++ }
    }
    Write-Host ('{0,-42} {1,8} {2,12}' -f $rel, $hexCount, $dpCount)
    if ($hexCount -gt 0 -or $dpCount -gt 0) { $failed = $true }
}

foreach ($rel in $hexOnlyFiles) {
    $path = Join-Path $res $rel
    if (-not (Test-Path -LiteralPath $path)) { continue }
    $text = Get-Content -LiteralPath $path -Raw -Encoding UTF8
    $hexCount = ([regex]::Matches($text, $hexPattern)).Count
    Write-Host ('{0,-42} {1,8} {2,12}' -f $rel, $hexCount, 'hex-only')
    if ($hexCount -gt 0) { $failed = $true }
}

$javaFiles = @('MainActivity.java', 'RouteActivity.java')
foreach ($name in $javaFiles) {
    $path = Join-Path $java $name
    if (-not (Test-Path -LiteralPath $path)) { continue }
    $text = Get-Content -LiteralPath $path -Raw -Encoding UTF8
    $count = ([regex]::Matches($text, '0xFF[0-9A-Fa-f]{6}')).Count
    Write-Host ('{0,-42} {1,8}' -f $name, $count)
    if ($count -gt 0) { $failed = $true }
}

if ($failed) {
    Write-Host 'FAIL: 存在未收敛到 @color/@dimen 令牌的硬编码值。'
    exit 1
}
Write-Host 'OK: 全部收敛到设计令牌。'
exit 0
