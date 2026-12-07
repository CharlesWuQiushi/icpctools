@echo off
cd /d "%~dp0"
java --enable-native-access=ALL-UNNAMED -Dballoon.layout="%~dp0custom-label\layout.properties" -cp "%~dp0custom-output\lib\*" org.icpc.tools.balloon.BalloonUtility %*
