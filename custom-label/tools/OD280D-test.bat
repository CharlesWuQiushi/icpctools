@echo off
setlocal
pushd "%~dp0..\.." || exit /b 1
chcp 65001 >nul
set "balloonJar="
for /f "delims=" %%j in ('dir /b /a:-d /o:-d "custom-output\lib\balloonUtil*.jar" 2^>nul') do if not defined balloonJar set "balloonJar=%%j"
if not defined balloonJar (
    echo Run build-custom.ps1 before starting the print test.
    popd
    pause
    exit /b 1
)
java -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp "custom-output\lib\%balloonJar%;custom-output\lib\*" "%~dp0OD280DTest.java"
set "result=%errorlevel%"
popd
pause
exit /b %result%
