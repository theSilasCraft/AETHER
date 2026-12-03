# Build a self-contained, unsigned Windows portable app image and ZIP.
# Run from PowerShell 7+ on Windows with JDK 21 on PATH.
$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) {
    throw "jpackage was not found. Install JDK 21 and add its bin directory to PATH."
}

$Version = [regex]::Match((Get-Content "build.gradle" -Raw), "(?m)^\s*version\s*=\s*'([^']+)'").Groups[1].Value
if (-not $Version) { throw "Could not read the version from build.gradle" }

& .\gradlew.bat build :launcher:installDist --console=plain
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed with exit code $LASTEXITCODE" }

Remove-Item -Recurse -Force "dist\AETHER" -ErrorAction SilentlyContinue
Remove-Item -Force "dist\AETHER-$Version-windows-portable.zip" -ErrorAction SilentlyContinue

& jpackage `
    --type app-image `
    --name AETHER `
    --app-version $Version `
    --input "launcher\build\install\launcher\lib" `
    --main-jar "launcher-$Version.jar" `
    --main-class "dev.aether.launcher.AetherLauncher" `
    --dest "dist" `
    --java-options "-Xmx2G" `
    --java-options "-Dfile.encoding=UTF-8" `
    --vendor "AETHER" `
    --description "AETHER Minecraft Java launcher and client"
if ($LASTEXITCODE -ne 0) { throw "jpackage failed with exit code $LASTEXITCODE" }

Compress-Archive -Path "dist\AETHER" -DestinationPath "dist\AETHER-$Version-windows-portable.zip" -Force
Write-Host "Built:"
Get-ChildItem "dist\AETHER\AETHER.exe", "dist\AETHER-$Version-windows-portable.zip" |
    Format-Table Name, Length
Write-Host "The executable is unsigned. This script has not been run on Windows by the delivery host."
