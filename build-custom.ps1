$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$release = Join-Path $PSScriptRoot 'v2.7.1470/lib'
if (-not (Test-Path "$release/contestModel.jar")) { throw 'Extract Balloon Utility v2.7.1470 into v2.7.1470 first.' }
$out = Join-Path $PSScriptRoot 'custom-output'
New-Item -ItemType Directory -Force "$out/classes", "$out/lib" | Out-Null
# Use the supplied release libraries; exclude SWT binaries for other operating systems.
$jars = Get-ChildItem $release -Filter *.jar | Where-Object { $_.Name -notmatch '^swt-(cocoa|gtk)' -and $_.Name -ne 'balloonUtil.jar' }
$cp = ($jars.FullName -join ';')
$sources = Get-ChildItem "$PSScriptRoot/BalloonUtility/src" -Filter *.java -Recurse
$argsFile = Join-Path $out 'sources.txt'
$sourceLines = $sources.FullName | ForEach-Object { '"' + $_.Replace('\', '/') + '"' }
[System.IO.File]::WriteAllLines($argsFile, $sourceLines, [System.Text.UTF8Encoding]::new($false))
& javac --release 17 -encoding UTF-8 -cp $cp -d "$out/classes" "@$argsFile"
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }
Copy-Item "$PSScriptRoot/BalloonUtility/src/images" "$out/classes" -Recurse -Force
Copy-Item "$PSScriptRoot/BalloonUtility/src/sample" "$out/classes" -Recurse -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$jarFile = Join-Path $out 'lib/balloonUtil.jar'
if (Test-Path -LiteralPath $jarFile) { Remove-Item -LiteralPath $jarFile }
$archive = [System.IO.Compression.ZipFile]::Open($jarFile, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    Get-ChildItem "$out/classes" -Recurse -File | ForEach-Object {
        $entry = $_.FullName.Substring(("$out/classes").Length + 1).Replace('\', '/')
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $_.FullName, $entry) | Out-Null
    }
} finally { $archive.Dispose() }
$jars | Copy-Item -Destination "$out/lib" -Force
Write-Host 'Built custom-output/lib/balloonUtil.jar. Run preview-label.ps1 or run-custom.bat.'
