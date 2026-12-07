$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
& javac --release 17 -encoding UTF-8 -cp 'custom-output/lib/*' -d custom-output/test-classes BalloonUtility/test/org/icpc/tools/balloon/LabelLayoutTest.java BalloonUtility/test/org/icpc/tools/balloon/PrintSubmissionTest.java
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed' }
& java -cp 'custom-output/test-classes;custom-output/lib/*' org.icpc.tools.balloon.LabelLayoutTest custom-label/layout.properties
if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
& java --enable-native-access=ALL-UNNAMED -cp 'custom-output/test-classes;custom-output/lib/*' org.icpc.tools.balloon.PrintSubmissionTest
if ($LASTEXITCODE -ne 0) { throw 'Print submission tests failed' }
