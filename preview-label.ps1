$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$balloonJar = Get-ChildItem 'custom-output/lib' -Filter 'balloonUtil*.jar' |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (!$balloonJar) { throw 'Build Balloon Utility before generating a preview.' }
& java -cp "$($balloonJar.FullName);custom-output/lib/*" org.icpc.tools.balloon.LabelLayout custom-label/layout.properties custom-output/label-preview.png
if ($LASTEXITCODE -ne 0) { throw 'Label preview failed' }
