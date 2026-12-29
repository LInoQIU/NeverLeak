# Dot-source from a development PowerShell. This script sets this process's environment only.
$env:JAVA_HOME='D:\Java\jdk17'
$env:ANDROID_HOME='D:\Android\Sdk'
$env:ANDROID_NDK_HOME=Join-Path $env:ANDROID_HOME 'ndk\27.2.12479018'
$env:ANDROID_USER_HOME='D:\Android\.android'
$env:ANDROID_AVD_HOME=Join-Path $env:ANDROID_USER_HOME 'avd'
$env:GRADLE_USER_HOME='D:\Android\NeverLeakDev\gradle'
$env:CARGO_HOME='D:\Android\NeverLeakDev\cargo'
$env:RUSTUP_HOME='D:\Android\NeverLeakDev\rustup'
$env:TEMP='D:\Android\NeverLeakDev\tmp';$env:TMP=$env:TEMP
$env:CARGO_BUILD_JOBS='1'
$tools=@("$env:JAVA_HOME\bin", "$env:ANDROID_HOME\platform-tools", "$env:CARGO_HOME\bin")
$env:Path=(($tools+($env:Path -split ';')|Select-Object -Unique)-join ';')
