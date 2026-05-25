@echo off
set DEFAULT_JVM_OPTS="-Xmx64m" "-Xms64m"
set DIRNAME=%~dp0
set APP_BASE_NAME=%~n0
set APP_HOME=%DIRNAME%

"%APP_HOME%\gradle\wrapper\gradle-wrapper.jar" %*
