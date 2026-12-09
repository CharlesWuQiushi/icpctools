@echo off
setlocal
cd /d "%~dp0"
rem Put the newest build first so a newer JAR can be installed alongside an open copy.
set "balloonJar="
for /f "delims=" %%j in ('dir /b /a:-d /o:-d "custom-output\lib\balloonUtil*.jar" 2^>nul') do if not defined balloonJar set "balloonJar=%%j"
java --enable-native-access=ALL-UNNAMED -Dballoon.layout="%~dp0custom-label\layout.properties" -cp "%~dp0custom-output\lib\%balloonJar%;%~dp0custom-output\lib\*" org.icpc.tools.balloon.BalloonUtility %*
