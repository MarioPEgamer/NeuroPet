@echo off
rem Builds Neurolings.jar. Needs a JDK 8 (set JAVA_HOME, or have javac on the PATH).
setlocal
cd /d "%~dp0"
set "J="
if defined JAVA_HOME set "J=%JAVA_HOME%\bin\"
if exist build rmdir /s /q build
mkdir build\java build\classes
rem The engine as it was, and our files over it
xcopy /e /q /y engine\src build\java >nul || goto bad
xcopy /e /q /y src build\java >nul || goto bad
xcopy /e /q /y resources build\classes >nul || goto bad
cd build\java
(for /f "delims=" %%f in ('dir /s /b /a-d *.java') do @call :add "%%f") > ..\files.txt
cd ..\..
"%J%javac" -encoding UTF-8 -nowarn -source 8 -target 8 -cp "lib\AbsoluteLayout.jar;lib\jna.jar;lib\jna-platform.jar;lib\nimrodlf.jar" -d build\classes @build\files.txt || goto bad
"%J%jar" cfm Neurolings.jar MANIFEST.MF -C build\classes . || goto bad
echo Done: Neurolings.jar
exit /b 0
:add
set "F=%~1"
setlocal enabledelayedexpansion
set "F=!F:%CD%\=build\java\!"
echo !F:\=/!
endlocal
exit /b 0
:bad
echo The build did not work.
exit /b 1
