# Run after the first Android build. Requires a JDK 17+ on PATH.
param([ValidateSet("verify", "generate")][string]$Mode = "verify")

$ErrorActionPreference = 'Stop'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $sdk = $env:ANDROID_HOME
    if (!$sdk) { $sdk = $env:ANDROID_SDK_ROOT }
    if (!$sdk) { $sdk = "$env:LOCALAPPDATA/Android/Sdk" }
    $cache = $env:GRADLE_USER_HOME
    if (!$cache) { $cache = "$env:USERPROFILE/.gradle" }
    $source = 'app/src/main/java/com/paddy/ropeescape'
    $classes = 'build/campaign'
    $gson = Get-ChildItem "$cache/caches/modules-2/files-2.1/com.google.code.gson/gson" -Recurse -Filter 'gson-2.13.2.jar' |
        Select-Object -First 1 -ExpandProperty FullName
    $android = "$sdk/platforms/android-36/android.jar"
    if (!$gson -or !(Test-Path $android)) { throw 'Build the app first and check ANDROID_HOME.' }
    $files = Get-ChildItem "$source/physics/*.java","$source/game/*.java" -Exclude BoardTheme.java,CordFinish.java |
        Select-Object -ExpandProperty FullName
    javac -encoding UTF-8 -cp "$android;$gson" -d $classes $files tools/CampaignGenerator.java
    if ($LASTEXITCODE -ne 0) { throw 'Campaign compiler failed.' }
    java -Xmx768m -cp "$classes;$android;$gson" com.paddy.ropeescape.game.CampaignGenerator $Mode
    if ($LASTEXITCODE -ne 0) { throw 'Campaign validation failed.' }
} finally {
    Pop-Location
}
