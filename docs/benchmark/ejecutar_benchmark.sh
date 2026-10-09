#!/usr/bin/env bash
# ==================================================================
# Benchmark: Enmascarador de Datos vs SQL Server DDM vs PostgreSQL Anonymizer
# ------------------------------------------------------------------
# Ejecuta las tres herramientas sobre la misma BD FinanTech y guarda la salida en docs/benchmark/resultados/.
# Requisitos: Docker y JDK 17. Uso (desde la raíz del repositorio):  bash docs/benchmark/ejecutar_benchmark.sh
# ==================================================================
set -euo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash en Windows: no convertir las rutas de los contenedores

RAIZ="$(cd "$(dirname "$0")/../.." && pwd)"
DIR="$RAIZ/docs/benchmark"
RES="$DIR/resultados"
mkdir -p "$RES"
cd "$RAIZ"

MSSQL_IMG="mcr.microsoft.com/mssql/server:2022-latest"
ANON_IMG="registry.gitlab.com/dalibo/postgresql_anonymizer:stable"
SA_PW="Bench$(date +%s)Aa1!"

limpiar() { docker rm -f bench-mssql bench-anon >/dev/null 2>&1 || true; }
trap limpiar EXIT
limpiar

echo "==> 1/3 SQL Server Dynamic Data Masking"
docker run -d --name bench-mssql -e ACCEPT_EULA=Y -e "MSSQL_SA_PASSWORD=$SA_PW" "$MSSQL_IMG" >/dev/null
SQLCMD=(docker exec bench-mssql /opt/mssql-tools18/bin/sqlcmd -C -S localhost -U sa -P "$SA_PW")
for _ in $(seq 1 40); do "${SQLCMD[@]}" -Q "SELECT 1" >/dev/null 2>&1 && break; sleep 3; done
"${SQLCMD[@]}" -Q "CREATE DATABASE finantech" >/dev/null
docker cp "docs/benchmark/sqlserver/00_finantech_mssql.sql" bench-mssql:/tmp/00.sql
docker cp "docs/benchmark/sqlserver/01_ddm_prueba.sql" bench-mssql:/tmp/01.sql
"${SQLCMD[@]}" -d finantech -f 65001 -b -i /tmp/00.sql >/dev/null
{
  echo "SQL Server Dynamic Data Masking - $("${SQLCMD[@]}" -h -1 -W -Q "SET NOCOUNT ON; SELECT CAST(SERVERPROPERTY('ProductVersion') AS NVARCHAR(30))")"
  echo "Fecha: $(date -u '+%Y-%m-%d %H:%M UTC')"
  echo
  "${SQLCMD[@]}" -d finantech -f 65001 -W -i /tmp/01.sql
} > "$RES/1_sqlserver_ddm.txt" 2>&1
echo "    resultados/1_sqlserver_ddm.txt"

echo "==> 2/3 PostgreSQL Anonymizer"
docker run -d --name bench-anon -e POSTGRES_PASSWORD=bench -e POSTGRES_DB=finantech "$ANON_IMG" >/dev/null
for _ in $(seq 1 40); do docker exec bench-anon pg_isready -U postgres -q 2>/dev/null && break; sleep 2; done
sleep 3
docker cp "docs/sql/finantech_demo_postgresql.sql" bench-anon:/tmp/ft.sql
docker cp "docs/benchmark/pg_anonymizer/01_anon_prueba.sql" bench-anon:/tmp/01.sql
docker exec bench-anon psql -U postgres -d finantech -q -v ON_ERROR_STOP=1 -f /tmp/ft.sql >/dev/null 2>&1
{
  echo "PostgreSQL Anonymizer sobre $(docker exec bench-anon psql -U postgres -Atc 'SHOW server_version')"
  echo "Fecha: $(date -u '+%Y-%m-%d %H:%M UTC')"
  echo
  docker exec bench-anon psql -U postgres -d finantech -v ON_ERROR_STOP=1 -f /tmp/01.sql 2>&1 | grep -v '^SECURITY LABEL$'
} > "$RES/2_pg_anonymizer.txt"
echo "    resultados/2_pg_anonymizer.txt"

echo "==> 3/3 Enmascarador de Datos (nuestro)"
MVNW=./mvnw
[[ "${OS:-}" == "Windows_NT" ]] && MVNW=./mvnw.cmd
"$MVNW" -B -q -ntp test -Dtest=BenchmarkComparativoTest >/dev/null
{
  echo "Enmascarador de Datos en BD $(awk -F'[<>]' '/<version>/{print $3; exit}' pom.xml)"
  echo "Fecha: $(date -u '+%Y-%m-%d %H:%M UTC')"
  cat target/benchmark-enmascarador.txt
} > "$RES/3_enmascarador.txt"
echo "    resultados/3_enmascarador.txt"

echo "Listo. Resumen comparativo: docs/benchmark/README.md"
