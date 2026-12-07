$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
& java -cp 'custom-output/lib/*' org.icpc.tools.balloon.LabelLayout custom-label/layout.properties custom-output/label-preview.png
if ($LASTEXITCODE -ne 0) { throw 'Label preview failed' }
