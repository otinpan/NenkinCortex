param(
    [string]$Adb = 'C:\Android\Sdk\platform-tools\adb.exe',
    [string]$Serial = 'emulator-5554'
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$captureDir = Join-Path $projectRoot 'captures\phase01'
New-Item -ItemType Directory -Force $captureDir | Out-Null
function Invoke-Adb {
    $result = & $Adb -s $Serial @args 2>&1
    if ($LASTEXITCODE -ne 0) { throw "ADB failed: $result" }
    return $result
}
if ($Serial -notlike 'emulator-*') { throw 'This check is for an emulator only.' }
if ((Invoke-Adb shell getprop ro.boot.qemu.avd_name).Trim() -ne 'RokidVirtual') {
    throw 'Expected the existing RokidVirtual AVD.'
}
$oldAuto = (Invoke-Adb shell settings get system accelerometer_rotation).Trim()
$oldRotation = (Invoke-Adb shell settings get system user_rotation).Trim()
$script:passed = 0
function Assert-Screen([string]$Name, [string]$Title, [string]$Selected) {
    Invoke-Adb shell uiautomator dump /sdcard/nenkin-phase01.xml | Out-Null
    $xmlPath = Join-Path $captureDir "$Name.xml"
    Invoke-Adb pull /sdcard/nenkin-phase01.xml $xmlPath | Out-Null
    [xml]$tree = Get-Content -Raw -Encoding UTF8 $xmlPath
    $heading = $tree.SelectSingleNode('//node[@resource-id="com.nenkincortex:id/screen_title"]')
    if (!$heading -or $heading.GetAttribute('text') -ne $Title) { throw "$Name : expected title $Title" }
    $selectedNode = @($tree.SelectNodes('//node')) | Where-Object {
        $_.GetAttribute('selected') -eq 'true' -and $_.GetAttribute('text').Contains($Selected)
    }
    if (!$selectedNode) { throw "$Name : expected selection $Selected" }
    Invoke-Adb shell screencap -p /sdcard/nenkin-phase01.png | Out-Null
    Invoke-Adb pull /sdcard/nenkin-phase01.png (Join-Path $captureDir "$Name.png") | Out-Null
    $script:passed++
    "PASS $Name"
}
try {
    Invoke-Adb shell settings put system accelerometer_rotation 0 | Out-Null
    Invoke-Adb shell settings put system user_rotation 0 | Out-Null
    Invoke-Adb shell am force-stop com.nenkincortex | Out-Null
    Invoke-Adb shell am start -W -n com.nenkincortex/.MainActivity | Out-Null
    Assert-Screen 'home' 'ホーム' 'アプリ'
    $labels = @('アプリ', 'アシスタント', '通知', '設定')
    $names = @('apps', 'assistant', 'notifications', 'settings')
    for ($i = 0; $i -lt 4; $i++) {
        Invoke-Adb shell input keyevent KEYCODE_ENTER | Out-Null
        Assert-Screen $names[$i] $labels[$i] 'ホームに戻る'
        Invoke-Adb shell input keyevent KEYCODE_BACK | Out-Null
        Assert-Screen "return-$i" 'ホーム' $labels[$i]
        Invoke-Adb shell input keyevent KEYCODE_DPAD_DOWN | Out-Null
    }
    Invoke-Adb shell input keyevent KEYCODE_DPAD_UP | Out-Null
    Assert-Screen 'previous-wrap' 'ホーム' '設定'
    Invoke-Adb shell input keyevent --longpress KEYCODE_ENTER | Out-Null
    Assert-Screen 'longpress-once' '設定' 'ホームに戻る'
    Invoke-Adb shell settings put system user_rotation 1 | Out-Null
    Assert-Screen 'rotation-landscape' '設定' 'ホームに戻る'
    Invoke-Adb shell settings put system user_rotation 0 | Out-Null
    Assert-Screen 'rotation-portrait' '設定' 'ホームに戻る'
    # Background process death must restore the child screen and the Home selection.
    $beforePid = (Invoke-Adb shell pidof com.nenkincortex).Trim()
    Invoke-Adb shell input keyevent KEYCODE_HOME | Out-Null
    Start-Sleep -Milliseconds 700
    Invoke-Adb shell am kill com.nenkincortex | Out-Null
    Start-Sleep -Milliseconds 400
    $remaining = & $Adb -s $Serial shell pidof com.nenkincortex
    if ($remaining) { throw 'Process did not terminate; restoration was not tested.' }
    Invoke-Adb shell am start -W -n com.nenkincortex/.MainActivity | Out-Null
    $afterPid = (Invoke-Adb shell pidof com.nenkincortex).Trim()
    if ($beforePid -eq $afterPid) { throw 'Process PID did not change.' }
    Assert-Screen 'process-restored' '設定' 'ホームに戻る'
    Invoke-Adb shell input keyevent KEYCODE_ESCAPE | Out-Null
    Assert-Screen 'selection-restored' 'ホーム' '設定'
    Invoke-Adb shell input keyevent KEYCODE_DPAD_CENTER | Out-Null
    Invoke-Adb shell input keyevent KEYCODE_ENTER | Out-Null
    Assert-Screen 'select-return' 'ホーム' '設定'
    Invoke-Adb shell input keyevent KEYCODE_BACK | Out-Null
    $top = Invoke-Adb shell dumpsys activity activities
    if ($top | Select-String 'topResumedActivity=.*com.nenkincortex') { throw 'Root BACK did not exit.' }
    $script:passed++
    'PASS root-back-exits'
    Invoke-Adb shell am start -W -n com.nenkincortex/.MainActivity | Out-Null
    Assert-Screen 'fresh-home' 'ホーム' 'アプリ'
    "PASS total=$script:passed"
} finally {
    foreach ($setting in @(@('accelerometer_rotation', $oldAuto), @('user_rotation', $oldRotation))) {
        if ($setting[1] -eq 'null') {
            Invoke-Adb shell settings delete system $setting[0] | Out-Null
        } else {
            Invoke-Adb shell settings put system $setting[0] $setting[1] | Out-Null
        }
    }
    Invoke-Adb logcat -d -v threadtime 'NenkinCortex:D' 'AndroidRuntime:E' '*:S' |
        Set-Content -Encoding UTF8 (Join-Path $captureDir 'logcat.txt')
    Invoke-Adb shell rm -f /sdcard/nenkin-phase01.xml /sdcard/nenkin-phase01.png | Out-Null
}
