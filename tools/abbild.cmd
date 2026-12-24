@echo off
rem CTX Studio Deluxe: Exe mit eigener Java-Laufzeit (jpackage, Java 21) und Programmsymbol mit Goldkante.
rem Aufruf: tools\abbild.cmd [<Version>]       etwa: tools\abbild.cmd 1.0.0     (Doppelklick genuegt, Version dann 1.0.0)
rem Ablauf: 1 ant clean jar
rem         2 Programmsymbol aus dem Code: dev.IconExport malt AppIcon nach build\symbol\CTX_Studio.ico (16 bis 256)
rem         3 Eingabe: dist\CTX_Studio.jar mit dist\lib\FStyle.jar und der Oracle-Treiber lib\ojdbc11.jar (oder ojdbc8.jar) - im Abbild auf dem Classpath
rem         4 jpackage app-image: dist\abbild\CTX Studio Deluxe\CTX Studio Deluxe.exe (mit app\ und runtime\)
rem         5 mit WiX Toolset 3 (candle.exe) dazu ein Installationsprogramm dist\abbild\CTX Studio Deluxe-<Version>.exe
rem Module: java.se (alles, was ojdbc braucht) und jdk.localedata (deutsche Zahlen 2.695 - ohne das Modul stuende 2,695 da),
rem         die Sprachdaten auf de und en beschraenkt.
rem Protokoll: logs\abbild.log (ant clean loescht dist\, deshalb nicht dort).
rem Gesucht wird das JDK (mit jpackage) wie im Steuerhaus: %JDK%, %JAVA_HOME%, NetBeans-Plattform JDK_21, Suchpfad, %ProgramFiles%.
setlocal EnableExtensions
for %%i in ("%~dp0..") do set "PROJ=%%~fi"
set "VER=%~1"
if "%VER%"=="" set "VER=1.0.0"
set "NAME=CTX Studio Deluxe"
set "JAR=CTX_Studio.jar"
set "MAIN=com.dan.ctxstudio.app.CtxStudio"
set "AUS=%PROJ%\dist\abbild"
set "ICO=%PROJ%\build\symbol\CTX_Studio.ico"
set "MODULE=java.se,jdk.localedata,jdk.charsets,jdk.unsupported,jdk.zipfs,jdk.accessibility,jdk.crypto.cryptoki,jdk.net"
set "UPGRADE=756f0573-c2b3-4aea-8a4b-b8a88b13b37a"
set "LOG=%PROJ%\logs\abbild.log"
if /i "%~2"=="/intern" goto :main

rem ---------------------------------------------------------------- aeusserer Aufruf: alles ins Protokoll, dann anzeigen
set "KLICK="
echo "%cmdcmdline%" | findstr /i /c:" /c " >nul && set "KLICK=1"
if not exist "%PROJ%\logs" mkdir "%PROJ%\logs"
echo CTX Studio Deluxe %VER%: Exe wird gebaut, bitte 1 bis 3 Minuten warten ...
echo Protokoll: %LOG%
call "%~f0" "%VER%" /intern > "%LOG%" 2>&1
set "E=%ERRORLEVEL%"
type "%LOG%"
echo.
if "%E%"=="0" (echo OK) else (echo FEHLER %E% - Einzelheiten oben und in logs\abbild.log)
if defined KLICK pause
exit /b %E%

rem ---------------------------------------------------------------- eigentlicher Ablauf
:main
echo === CTX Studio Deluxe - Abbild %VER% - %DATE% %TIME%
echo Projekt: %PROJ%
call :jdk
if not defined JDKDIR (
  echo jpackage nicht gefunden: kein JDK unter JDK, JAVA_HOME, der NetBeans-Plattform JDK_21, dem Suchpfad oder ProgramFiles.
  echo Abhilfe: vor dem Aufruf  set JDK=C:\Pfad\zum\jdk-21  setzen.
  exit /b 3
)
echo JDK: %JDKDIR%  - gefunden ueber %WOHER%
"%JDKDIR%\bin\jpackage.exe" --version
set "JAVA_HOME=%JDKDIR%"
set "ANT="
for /f "delims=" %%a in ('where ant.bat 2^>nul') do if not defined ANT set "ANT=%%a"
if not defined ANT for /f "delims=" %%a in ('where ant.cmd 2^>nul') do if not defined ANT set "ANT=%%a"
if not defined ANT for /d %%d in ("%ProgramFiles%\Apache NetBeans" "%ProgramFiles%\NetBeans*" "%ProgramFiles%\Apache NetBeans*") do if not defined ANT if exist "%%~d\extide\ant\bin\ant.bat" set "ANT=%%~d\extide\ant\bin\ant.bat"
if not defined ANT (
  echo ant nicht gefunden: weder auf dem Suchpfad noch unter ProgramFiles\Apache NetBeans\extide\ant.
  exit /b 4
)
echo ant: %ANT%

echo.
echo --- 1 Bauen: ant clean jar
call "%ANT%" -q -f "%PROJ%\build.xml" clean jar
if errorlevel 1 exit /b 1
if not exist "%PROJ%\dist\%JAR%" (
  echo dist\%JAR% fehlt nach dem Bauen
  exit /b 1
)

echo.
echo --- 2 Programmsymbol aus dem Code
"%JDKDIR%\bin\java.exe" -Djava.awt.headless=true -cp "%PROJ%\dist\%JAR%" com.dan.ctxstudio.dev.IconExport "%PROJ%\build\symbol" CTX_Studio
if errorlevel 1 exit /b 1

echo.
echo --- 3 Eingabe zusammenstellen
set "IN=%TEMP%\ctxstudio_abbild"
if exist "%IN%" rmdir /s /q "%IN%"
mkdir "%IN%"
copy /y "%PROJ%\dist\%JAR%" "%IN%\" >nul
if errorlevel 1 exit /b 1
if not exist "%PROJ%\dist\lib\FStyle.jar" (
  echo dist\lib\FStyle.jar fehlt nach dem Bauen: FStyle.jar muss in den Projekteigenschaften unter Libraries stehen.
  exit /b 1
)
mkdir "%IN%\lib"
copy /y "%PROJ%\dist\lib\*.jar" "%IN%\lib\" >nul
if errorlevel 1 exit /b 1
echo Bibliothek: %PROJ%\dist\lib\FStyle.jar
set "TREIBER="
for %%f in ("%PROJ%\lib\ojdbc11.jar" "%PROJ%\lib\ojdbc8.jar") do if not defined TREIBER if exist "%%~f" set "TREIBER=%%~f"
if not defined TREIBER echo Kein ojdbc*.jar in lib - im Abbild den Treiber dann im Verbindungsprofil angeben.
if defined TREIBER copy /y "%TREIBER%" "%IN%\" >nul
if defined TREIBER echo Treiber: %TREIBER%

echo.
echo --- 4 jpackage app-image
if not exist "%AUS%" mkdir "%AUS%"
if exist "%AUS%\%NAME%" rmdir /s /q "%AUS%\%NAME%"
"%JDKDIR%\bin\jpackage.exe" --type app-image --name "%NAME%" --input "%IN%" --main-jar %JAR% --main-class %MAIN% ^
  --dest "%AUS%" --app-version %VER% --vendor "Dan" --description "CTX Studio Deluxe - Oracle Text Laboratory" ^
  --icon "%ICO%" --add-modules %MODULE% ^
  --jlink-options "--strip-debug --no-header-files --no-man-pages --strip-native-commands --include-locales=de,en"
if errorlevel 1 exit /b 1
if not exist "%AUS%\%NAME%\%NAME%.exe" (
  echo Keine Exe entstanden: %AUS%\%NAME%\%NAME%.exe
  exit /b 2
)
echo Exe: %AUS%\%NAME%\%NAME%.exe

echo.
echo --- 5 Installationsprogramm
where candle >nul 2>nul
if errorlevel 1 (
  echo WiX Toolset 3 nicht gefunden - nur das Abbild, kein Installationsprogramm.
  goto :fertig
)
"%JDKDIR%\bin\jpackage.exe" --type exe --app-image "%AUS%\%NAME%" --name "%NAME%" --app-version %VER% --vendor "Dan" ^
  --description "CTX Studio Deluxe - Oracle Text Laboratory" --dest "%AUS%" --icon "%ICO%" ^
  --win-menu --win-menu-group "CTX Studio" --win-shortcut --win-dir-chooser --win-upgrade-uuid %UPGRADE%
if errorlevel 1 exit /b 1
echo Installationsprogramm: %AUS%\%NAME%-%VER%.exe

:fertig
echo.
echo Fertig: %AUS%\%NAME%\%NAME%.exe
exit /b 0

rem ---------------------------------------------------------------- JDK mit jpackage suchen (wie Steuerhaus abbild.cmd)
:jdk
set "JDKDIR="
if defined JDK if exist "%JDK%\bin\jpackage.exe" set "JDKDIR=%JDK%" & set "WOHER=JDK"
if not defined JDKDIR if defined JAVA_HOME if exist "%JAVA_HOME%\bin\jpackage.exe" set "JDKDIR=%JAVA_HOME%" & set "WOHER=JAVA_HOME"
if not defined JDKDIR call :netbeans
if not defined JDKDIR for /f "delims=" %%p in ('where jpackage 2^>nul') do if not defined JDKDIR for %%q in ("%%~dpp..") do set "JDKDIR=%%~fq" & set "WOHER=Suchpfad"
if not defined JDKDIR for /d %%d in ("%ProgramFiles%\Java\jdk-21*" "%ProgramFiles%\Eclipse Adoptium\jdk-21*" "%ProgramFiles%\Zulu\zulu-21*" "%ProgramFiles%\Microsoft\jdk-21*" "%ProgramFiles%\Amazon Corretto\jdk21*" "%ProgramFiles%\BellSoft\LibericaJDK-21*" "%ProgramFiles%\Java\jdk*" "%ProgramFiles%\Eclipse Adoptium\jdk*") do if not defined JDKDIR if exist "%%~d\bin\jpackage.exe" set "JDKDIR=%%~d" & set "WOHER=%%~d"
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
if exist "%NBJ%\bin\jpackage.exe" set "JDKDIR=%NBJ%" & set "WOHER=NetBeans-Plattform JDK_21"
goto :eof
