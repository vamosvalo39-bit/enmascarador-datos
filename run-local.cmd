@echo off
REM Ejecuta el Enmascarador localmente en http://localhost:8080 (descarga Tomcat 10.1 la primera vez)
pushd "%~dp0"
if "%MASKING_MASTER_SALT%"=="" set MASKING_MASTER_SALT=semilla-local-de-desarrollo-cambiar-en-produccion
call "%~dp0mvnw.cmd" -B package cargo:run -DskipTests
popd
