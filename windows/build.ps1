$ErrorActionPreference = 'Stop'
$buildDir = Join-Path $PSScriptRoot 'build'

if (-not $env:Qt6_DIR) {
    Write-Host 'Set Qt6_DIR to your Qt installation, for example:'
    Write-Host '  $env:Qt6_DIR = "C:\Qt\6.8.3\msvc2022_64\lib\cmake\Qt6"'
    exit 1
}

$qtPrefix = Split-Path (Split-Path (Split-Path $env:Qt6_DIR))
if (-not (Test-Path (Join-Path $env:Qt6_DIR 'Qt6Config.cmake'))) {
    throw "Qt6_DIR does not contain Qt6Config.cmake: $env:Qt6_DIR"
}

cmake -S $PSScriptRoot -B $buildDir "-DCMAKE_PREFIX_PATH=$qtPrefix" -DCMAKE_BUILD_TYPE=Release
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
cmake --build $buildDir --config Release
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$qtBin = Join-Path $qtPrefix 'bin'
$repoRoot = Split-Path -Parent $PSScriptRoot
$exe = Join-Path $buildDir 'Release\ame-webcam-widget.exe'
if (-not (Test-Path $exe)) {
    # Single-configuration generators (such as Ninja) place the executable
    # directly in the build directory even when --config Release is passed.
    $exe = Join-Path $buildDir 'ame-webcam-widget.exe'
}
if (-not (Test-Path $exe)) {
    throw "Build succeeded but the executable was not found in $buildDir."
}

$deployTool = Join-Path $qtBin 'windeployqt.exe'
if (-not (Test-Path $deployTool)) {
    throw "windeployqt.exe was not found at $deployTool. Check that Qt was installed with the MSVC 2022 x64 kit."
}
& $deployTool --release --compiler-runtime --qmldir (Join-Path $repoRoot 'qml') $exe
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "Built app: $exe"
