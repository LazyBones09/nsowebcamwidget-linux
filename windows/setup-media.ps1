$ErrorActionPreference = 'Stop'
$mediaDir = if ($args.Count -gt 0) { $args[0] } else { Join-Path $env:APPDATA 'ame-webcam-widget\media' }
$spritesDir = Join-Path $mediaDir 'ame_sprites'
if (Test-Path $spritesDir) { Write-Host "Media already exists: $mediaDir"; exit 0 }

$tempDir = Join-Path ([System.IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString())
$archive = Join-Path $tempDir 'upstream.zip'
try {
    New-Item -ItemType Directory -Force $tempDir | Out-Null
    Invoke-WebRequest -Uri 'https://github.com/incognitoman032/nsowebcamwidget/archive/refs/heads/main.zip' -OutFile $archive
    Expand-Archive -LiteralPath $archive -DestinationPath $tempDir
    $source = Get-ChildItem -Path $tempDir -Directory -Recurse | Where-Object { Test-Path (Join-Path $_.FullName 'contents\media\ame_sprites') } | Select-Object -First 1
    if (-not $source) { throw 'Could not find upstream media/ame_sprites in downloaded archive.' }
    $sourceMedia = Join-Path $source.FullName 'contents\media'
    New-Item -ItemType Directory -Force $mediaDir | Out-Null
    Copy-Item -Path (Join-Path $sourceMedia '*') -Destination $mediaDir -Recurse -Force
    Write-Host "Downloaded media to $mediaDir"
} finally {
    Remove-Item -LiteralPath $tempDir -Recurse -Force -ErrorAction SilentlyContinue
}
