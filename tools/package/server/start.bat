@echo off
rem Starts The Last Train server. The first start downloads what is missing.
cd /d "%~dp0"
set "JAVA_EXE=java"
if defined JAVA_HOME set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
"%JAVA_EXE%" -jar setup\setup.jar @NEOFORGE@
if errorlevel 1 (
  echo.
  echo The server was not started. Java 21 is needed: https://adoptium.net
  if not defined LASTTRAIN_NO_PAUSE pause
  exit /b 1
)
"%JAVA_EXE%" @user_jvm_args.txt @libraries/net/neoforged/neoforge/@NEOFORGE@/win_args.txt nogui
set "CODE=%ERRORLEVEL%"
if not defined LASTTRAIN_NO_PAUSE pause
exit /b %CODE%
