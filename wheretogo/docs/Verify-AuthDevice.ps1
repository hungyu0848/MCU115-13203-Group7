param(
    [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
    [string]$Serial = 'emulator-5554'
)

# User explicitly authorized creating and retaining one local qa_ account.
# Uses an already installed APK; never clears app data or deletes accounts.
# Starts and finishes signed out. Existing signed-in sessions cause a safe stop.
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new()
$package = 'com.example.wheretogo'
$account = 'qa_' + [Guid]::NewGuid().ToString('N').Substring(0, 12)
$testPassword = 'QaTest_2026'

function Invoke-Adb {
    $result = & $Adb -s $Serial @args
    if ($LASTEXITCODE -ne 0) { throw 'ADB command failed; app data retained' }
    return $result
}

function Read-Ui {
    for ($attempt = 0; $attempt -lt 3; $attempt++) {
        $dump = (Invoke-Adb shell uiautomator dump /data/local/tmp/wheretogo-auth-validation.xml) -join "`n"
        if ($dump -notmatch 'UI hierchary dumped to:') { continue }
        [xml]$tree = (Invoke-Adb exec-out cat /data/local/tmp/wheretogo-auth-validation.xml) -join "`n"
        if ($tree.SelectSingleNode("//node[@package='$package']")) { return $tree }
    }
    throw 'Fresh app UI unavailable; stopped without tapping another app or using stale XML'
}

function Find-View([string]$Id, [string]$Direction = 'down') {
    for ($attempt = 0; $attempt -lt 5; $attempt++) {
        $tree = Read-Ui
        $node = $tree.SelectSingleNode("//node[@resource-id='$($package):id/$Id']")
        if ($node -and $node.GetAttribute('enabled') -eq 'true') { return $node }
        if ($Direction -eq 'up') { Invoke-Adb shell input swipe 540 800 540 1850 250 | Out-Null }
        else { Invoke-Adb shell input swipe 540 1850 540 800 250 | Out-Null }
    }
    throw "View not available: $Id"
}

function Tap-View([string]$Id, [string]$Direction = 'down') {
    $node = Find-View $Id $Direction
    $bounds = [regex]::Match($node.GetAttribute('bounds'), '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
    if (!$bounds.Success) { throw "Invalid view bounds: $Id" }
    $x = [int](([int]$bounds.Groups[1].Value + [int]$bounds.Groups[3].Value) / 2)
    $y = [int](([int]$bounds.Groups[2].Value + [int]$bounds.Groups[4].Value) / 2)
    Invoke-Adb shell input tap $x $y | Out-Null
}

function Hide-Keyboard {
    $ime = (Invoke-Adb shell dumpsys input_method) -join "`n"
    if ($ime -match 'mInputShown=true|mIsInputViewShown=true') {
        Invoke-Adb shell input keyevent 4 | Out-Null
    }
}

function Fill-View([string]$Id, [string]$Value, [string]$Direction = 'down') {
    Tap-View $Id $Direction
    # Only empty fields are filled; submit clears passwords, page changes reset the form.
    Invoke-Adb shell input text $Value | Out-Null
    Hide-Keyboard
}

function Expect-Text([string]$Id, [string]$Expected) {
    $deadline = [DateTime]::UtcNow.AddSeconds(60)
    do {
        $tree = Read-Ui
        $node = $tree.SelectSingleNode("//node[@resource-id='$($package):id/$Id']")
        if ($node -and $node.GetAttribute('text') -eq $Expected) { return }
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "Expected $Id to display: $Expected"
}

function Restart-App {
    Invoke-Adb shell am force-stop $package | Out-Null
    Invoke-Adb shell am start -W -n "$package/.MainActivity" | Out-Null
}

Invoke-Adb shell am start -W -n "$package/.MainActivity" | Out-Null
$initial = Read-Ui
if ($initial.SelectSingleNode("//node[@resource-id='$($package):id/logout']")) {
    throw 'Existing signed-in session detected and retained. Run while signed out.'
}
Expect-Text form_title '歡迎回來'
Hide-Keyboard
Write-Output "QA_ACCOUNT=$account (retained in local database)"

Tap-View submit
Expect-Text message '帳號須為 4～20 個英文字母、數字或底線。'
Write-Output 'PASS: empty login submit does not crash'
Tap-View switch_page
Tap-View submit
Expect-Text message '帳號須為 4～20 個英文字母、數字或底線。'
Write-Output 'PASS: empty registration submit does not crash'

Fill-View account $account up
Fill-View password $testPassword
Fill-View confirmation 'Mismatch_2026'
Tap-View submit
Expect-Text message '兩次輸入的密碼不一致，請重新輸入。'
Write-Output 'PASS: mismatched confirmation rejected'
Fill-View password $testPassword up
Fill-View confirmation $testPassword
Tap-View submit
Expect-Text message '註冊成功，請使用新帳號登入。'
Write-Output 'PASS: new account created'

Tap-View switch_page
Fill-View account ($account.ToUpperInvariant()) up
Fill-View password $testPassword
Fill-View confirmation $testPassword
Tap-View submit
Expect-Text message '此帳號已註冊，請使用其他帳號或返回登入。'
Write-Output 'PASS: case-insensitive duplicate account rejected'

Tap-View switch_page
Fill-View account $account up
Fill-View password 'WrongPass_2026'
Tap-View submit
Expect-Text message '帳號或密碼錯誤，請重新輸入。'
Write-Output 'PASS: wrong password rejected'
Fill-View password $testPassword up
Tap-View submit
Expect-Text session_account "登入帳號：$account"
Write-Output 'PASS: correct password signs in original account'

Restart-App
Expect-Text session_account "登入帳號：$account"
Write-Output 'PASS: session retained after process restart'
Tap-View logout
Expect-Text form_title '歡迎回來'
Restart-App
Expect-Text form_title '歡迎回來'
Write-Output 'PASS: logout retained after process restart'
Hide-Keyboard
Fill-View account $account up
Fill-View password $testPassword
Tap-View submit
Expect-Text session_account "登入帳號：$account"
Tap-View logout
Expect-Text form_title '歡迎回來'
Write-Output 'PASS: original account remains usable after logout; finished signed out'
