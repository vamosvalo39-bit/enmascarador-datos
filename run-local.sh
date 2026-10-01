#!/bin/sh
# Ejecuta el Enmascarador localmente en http://localhost:8080 (descarga Tomcat 10.1 la primera vez)
cd "$(dirname "$0")"
: "${MASKING_MASTER_SALT:=semilla-local-de-desarrollo-cambiar-en-produccion}"
export MASKING_MASTER_SALT
./mvnw -B package cargo:run -DskipTests
