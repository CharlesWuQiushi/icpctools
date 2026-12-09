$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$balloonJar = Get-ChildItem 'custom-output/lib' -Filter 'balloonUtil*.jar' |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (!$balloonJar) { throw 'Build Balloon Utility before running tests.' }
$libraryPath = "$($balloonJar.FullName);custom-output/lib/*"
$testPath = "custom-output/test-classes;$libraryPath"
& javac --release 17 -encoding UTF-8 -cp $libraryPath -d custom-output/test-classes BalloonUtility/test/org/icpc/tools/balloon/LabelLayoutTest.java BalloonUtility/test/org/icpc/tools/balloon/PrintSubmissionTest.java BalloonUtility/test/org/icpc/tools/balloon/BalloonTableTest.java
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed' }
& java -cp $testPath org.icpc.tools.balloon.LabelLayoutTest custom-label/layout.properties
if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
& java --enable-native-access=ALL-UNNAMED -cp $testPath org.icpc.tools.balloon.PrintSubmissionTest
if ($LASTEXITCODE -ne 0) { throw 'Print submission tests failed' }
& java --enable-native-access=ALL-UNNAMED -cp $testPath org.icpc.tools.balloon.BalloonTableTest
if ($LASTEXITCODE -ne 0) { throw 'Balloon table tests failed' }
