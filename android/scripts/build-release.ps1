[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
$androidRoot = Split-Path -Parent $PSScriptRoot
$workspaceRoot = Split-Path -Parent $androidRoot
$gradleFile = Join-Path $androidRoot "app/build.gradle.kts"
$signingPropertiesFile = Join-Path $androidRoot "keystore/signing.properties"

if (-not (Test-Path -LiteralPath $signingPropertiesFile -PathType Leaf)) {
    throw "Release signing is not configured. Restore android/keystore/signing.properties and the existing Musika release key first."
}

$signingProperties = @{}
foreach ($line in [System.IO.File]::ReadAllLines($signingPropertiesFile)) {
    if ($line -match '^\s*([^#!][^=]*?)\s*=\s*(.*?)\s*$') {
        $signingProperties[$Matches[1].Trim()] = $Matches[2].Trim()
    }
}

foreach ($requiredProperty in @("storeFile", "storeType", "storePassword", "keyAlias", "keyPassword")) {
    if (-not $signingProperties.ContainsKey($requiredProperty) -or [string]::IsNullOrWhiteSpace($signingProperties[$requiredProperty])) {
        throw "Release signing properties are incomplete; missing '$requiredProperty'."
    }
}

$storeFile = [string]$signingProperties["storeFile"]
$storePath = if ([System.IO.Path]::IsPathRooted($storeFile)) { $storeFile } else { Join-Path $androidRoot $storeFile }
if (-not (Test-Path -LiteralPath $storePath -PathType Leaf)) {
    throw "The configured release key was not found at '$storePath'. No version was changed."
}
if (-not (Test-Path -LiteralPath $gradleFile -PathType Leaf)) {
    throw "Could not find app/build.gradle.kts at '$gradleFile'."
}

$originalContent = [System.IO.File]::ReadAllText($gradleFile)
$versionCodeMatches = [regex]::Matches($originalContent, '(?m)^([ \t]*versionCode[ \t]*=[ \t]*)(\d+)([ \t]*)$')
$versionNameMatches = [regex]::Matches($originalContent, '(?m)^([ \t]*versionName[ \t]*=[ \t]*)"([^"]+)"([ \t]*)$')
if ($versionCodeMatches.Count -ne 1 -or $versionNameMatches.Count -ne 1) {
    throw "Expected exactly one versionCode and versionName in app/build.gradle.kts. No version was changed."
}

$versionCodeMatch = $versionCodeMatches[0]
$versionNameMatch = $versionNameMatches[0]
$currentVersionCode = [int]$versionCodeMatch.Groups[2].Value
if ($currentVersionCode -ge 2147483647) {
    throw "versionCode reached the Android maximum value. No version was changed."
}
$nextVersionCode = $currentVersionCode + 1

$currentVersionName = $versionNameMatch.Groups[2].Value
$semanticVersion = [regex]::Match($currentVersionName, '^(?<major>\d+)\.(?<minor>\d+)\.(?<patch>\d+)(?<suffix>[-+][0-9A-Za-z.-]+)?$')
if (-not $semanticVersion.Success) {
    throw "versionName '$currentVersionName' is not a supported semantic version. No version was changed."
}
$nextPatch = ([int]$semanticVersion.Groups["patch"].Value) + 1
$nextVersionName = "{0}.{1}.{2}{3}" -f `
    $semanticVersion.Groups["major"].Value,
    $semanticVersion.Groups["minor"].Value,
    $nextPatch,
    $semanticVersion.Groups["suffix"].Value

$nextContent = $originalContent.Replace(
    $versionCodeMatch.Value,
    "$($versionCodeMatch.Groups[1].Value)$nextVersionCode$($versionCodeMatch.Groups[3].Value)"
)
$nextContent = $nextContent.Replace(
    $versionNameMatch.Value,
    "$($versionNameMatch.Groups[1].Value)`"$nextVersionName`"$($versionNameMatch.Groups[3].Value)"
)

$utf8WithoutBom = [System.Text.UTF8Encoding]::new($false)
[System.IO.File]::WriteAllText($gradleFile, $nextContent, $utf8WithoutBom)

$gradleWrapper = Join-Path $androidRoot "gradlew.bat"
$apkPath = Join-Path $androidRoot "app/build/outputs/apk/release/app-release.apk"
$bundlePath = Join-Path $androidRoot "app/build/outputs/bundle/release/app-release.aab"
$buildArguments = @(":app:assembleRelease", ":app:bundleRelease")
$localMirror = Join-Path $workspaceRoot "local-maven-repo"
if (Test-Path -LiteralPath $localMirror -PathType Container) {
    $buildArguments += "-PlocalMirror=$localMirror"
}

Push-Location $androidRoot
try {
    & $gradleWrapper @buildArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle release build failed with exit code $LASTEXITCODE."
    }
    foreach ($artifact in @($apkPath, $bundlePath)) {
        if (-not (Test-Path -LiteralPath $artifact -PathType Leaf) -or (Get-Item -LiteralPath $artifact).Length -eq 0) {
            throw "Expected release artifact was not produced: '$artifact'."
        }
    }
}
catch {
    [System.IO.File]::WriteAllText($gradleFile, $originalContent, $utf8WithoutBom)
    throw
}
finally {
    Pop-Location
}

Write-Host "Signed Musika release built: versionName=$nextVersionName, versionCode=$nextVersionCode"
Write-Host "APK: $apkPath"
Write-Host "AAB: $bundlePath"
