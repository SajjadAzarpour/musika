$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
$compiler = (Get-Command kotlinc -ErrorAction Stop).Source
$home = Split-Path (Split-Path $compiler -Parent) -Parent
$coroutines = Join-Path $home "lib/kotlinx-coroutines-core-jvm.jar"
if (-not (Test-Path $coroutines)) { throw "Kotlin compiler distribution with coroutines jar is required." }
$src = Join-Path $root "android/engine/src/main/kotlin/ir/navaso/engine"
$temp = Join-Path ([IO.Path]::GetTempPath()) ("navaso-" + [guid]::NewGuid().ToString())
New-Item -ItemType Directory $temp | Out-Null
try {
    $names = "Models.kt","PersianText.kt","SearchCoordinator.kt","QuotaPolicy.kt","ResumePolicy.kt","SourceHealth.kt","RobotsRules.kt"
    $files = @($names | ForEach-Object { Join-Path $src $_ })
    $files += Join-Path $PSScriptRoot "CoreSmoke.kt"
    $jar = Join-Path $temp "core-tests.jar"
    & $compiler @files -cp $coroutines -include-runtime -d $jar
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed." }
    & java -cp "$jar;$coroutines" CoreSmokeKt
    if ($LASTEXITCODE -ne 0) { throw "Core tests failed." }
} finally { Remove-Item -Recurse -Force $temp }
