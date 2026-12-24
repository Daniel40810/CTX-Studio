@echo off
rem CTX Studio Deluxe: Mitschnitt fuer die Erklaervideos.
rem Aufruf: tools\erklaervideos\mitschnitt.cmd      (Doppelklick genuegt)
rem Ablauf: 1 Programm und Mitschnitt nach build\erklaervideos\klassen uebersetzen (src bleibt, wie es ist)
rem         2 CTX Studio startet. Wie gewohnt mit CTX_DEMO verbinden; danach laeuft alles von selbst.
rem         3 Ergebnis: tools\erklaervideos\daten\mitschnitt.jsonl (Fragen an die Datenbank und ihre Antworten, kein Passwort)
rem         Mit dem Wort staffel3 dahinter (so ruft es mitschnitt_staffel3.cmd auf) die Fragen fuer E08 bis E10,
rem         Ergebnis dann tools\erklaervideos\daten\mitschnitt_staffel3.jsonl; der erste Mitschnitt bleibt, wie er ist.
rem Gelesen wird nur; allein CTXS_EXPLAIN wird beschrieben, wie bei jedem Explain im Query-Labor.
rem Gesucht wird das JDK wie in tools\abbild.cmd: %JDK%, %JAVA_HOME%, NetBeans-Plattform JDK_21, Suchpfad, %ProgramFiles%.
setlocal EnableExtensions
for %%i in ("%~dp0..\..") do set "PROJ=%%~fi"
set "KL=%PROJ%\build\erklaervideos\klassen"
set "VORLAGEN=com\dan\ctxstudio\templates\builtin"
set "ZIEL=%PROJ%\tools\erklaervideos\daten\mitschnitt.jsonl"
set "TEIL="
if /i "%~1"=="staffel3" (
  set "TEIL=staffel3"
  set "ZIEL=%PROJ%\tools\erklaervideos\daten\mitschnitt_staffel3.jsonl"
)
cd /d "%PROJ%"

call :jdk
if not defined JDKDIR (
  echo Kein JDK gefunden. Abhilfe: vor dem Aufruf  set JDK=C:\Pfad\zum\jdk-21  setzen.
  pause
  exit /b 3
)
echo JDK: %JDKDIR%

echo Uebersetzen ...
if exist "%KL%" rmdir /s /q "%KL%"
mkdir "%KL%"
"%JDKDIR%\bin\javac.exe" -encoding UTF-8 -nowarn -sourcepath "src;tools\erklaervideos\java" -cp "lib\*" -d "%KL%" "tools\erklaervideos\java\com\dan\ctxstudio\film\Mitschnitt.java"
if errorlevel 1 (
  echo Das Uebersetzen ist gescheitert.
  pause
  exit /b 1
)
xcopy "src\%VORLAGEN%" "%KL%\%VORLAGEN%\" /e /i /q /y >nul

echo CTX Studio startet. Bitte mit CTX_DEMO verbinden, der Rest laeuft von selbst.
echo Dieses Fenster offen lassen, bis im Studio "Fertig" steht und das Studio geschlossen ist.
rem Eigener Arbeitsordner, damit das Protokoll dieses Laufs nicht im Ordner logs des Projekts landet
pushd "%PROJ%\build\erklaervideos"
"%JDKDIR%\bin\java.exe" -cp "%KL%;%PROJ%\lib\*" com.dan.ctxstudio.film.Mitschnitt "%ZIEL%" %TEIL%
popd

echo.
if exist "%ZIEL%" (
  for %%f in ("%ZIEL%") do echo Mitschnitt: %%~ff, %%~zf Bytes
) else (
  echo Kein Mitschnitt entstanden: Es war kein CTX_DEMO verbunden.
)
pause
exit /b 0

:jdk
set "JDKDIR="
if defined JDK if exist "%JDK%\bin\javac.exe" set "JDKDIR=%JDK%"
if not defined JDKDIR if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JDKDIR=%JAVA_HOME%"
if not defined JDKDIR call :netbeans
if not defined JDKDIR for /f "delims=" %%p in ('where javac 2^>nul') do if not defined JDKDIR for %%q in ("%%~dpp..") do set "JDKDIR=%%~fq"
if not defined JDKDIR for /d %%d in ("%ProgramFiles%\Java\jdk-21*" "%ProgramFiles%\Eclipse Adoptium\jdk-21*" "%ProgramFiles%\Zulu\zulu-21*" "%ProgramFiles%\Microsoft\jdk-21*" "%ProgramFiles%\Java\jdk*") do if not defined JDKDIR if exist "%%~d\bin\javac.exe" set "JDKDIR=%%~d"
goto :eof

:netbeans
rem Die Plattform JDK_21 steht in der build.properties von NetBeans (Pfad in nbproject\private\private.properties)
set "NBP="
for /f "tokens=1,* delims==" %%a in ('findstr /b /c:"user.properties.file=" "%PROJ%\nbproject\private\private.properties" 2^>nul') do set "NBP=%%b"
if not defined NBP goto :eof
set "NBP=%NBP:\\=\%"
set "NBP=%NBP:\:=:%"
if not exist "%NBP%" goto :eof
set "NBJ="
for /f "tokens=1,* delims==" %%a in ('findstr /b /c:"platforms.JDK_21.home=" "%NBP%" 2^>nul') do set "NBJ=%%b"
if not defined NBJ goto :eof
set "NBJ=%NBJ:\\=\%"
set "NBJ=%NBJ:\:=:%"
if exist "%NBJ%\bin\javac.exe" set "JDKDIR=%NBJ%"
goto :eof
