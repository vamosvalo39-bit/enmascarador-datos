# Integraciones

El Enmascarador se integra con **Visual Studio Code** (extensión), con **GitHub Copilot** y **Claude Code** (skill y agentes) y con la
**terminal** (CLI). Las tres usan la misma **API REST v1** y un **token personal**.

```
VS Code (extensión) ─┐
Claude Code (skill/agente) ─ CLI ─┼─►  API REST /api/v1  ─►  Enmascarador (motor, historial, telemetría)
Terminal (CLI) ───────────────────┘        Authorization: Bearer enm_…
```

## 1. Token personal

1. Inicie sesión en la aplicación y entre a **Mi cuenta → Tokens de acceso para integraciones**.
2. Escriba un nombre (por ejemplo «VS Code laptop») y pulse **Crear token**.
3. Copie el token (`enm_…`): **solo se muestra una vez**. En la BD únicamente se guarda su SHA-256.
4. Puede revocarlo cuando quiera; las integraciones que lo usen dejarán de funcionar.

El token actúa con su rol: el **Administrador** puede todo, el **Desarrollador** puede analizar y simular, y el
**Auditor** puede ver el historial, el uso y la telemetría (RN08).

## 2. API REST v1

| Método y ruta | Rol | Respuesta |
|---|---|---|
| `GET /api/v1/salud` | público | Estado y versión |
| `GET /api/v1/yo` | todos | Usuario, rol y permisos |
| `GET /api/v1/perfiles` | todos | Perfiles Bancario, Salud y Retail |
| `GET /api/v1/ejecuciones?limite=20` | Admin, Auditor | Historial |
| `GET /api/v1/uso?dias=7\|30\|90` | Admin, Auditor | Estadísticas del dashboard de utilización |
| `GET /api/v1/telemetria` | Admin, Auditor | Peticiones, latencia, errores, memoria y cachés |
| `POST /api/v1/sqlite/analizar?perfil=` | Admin, Desarrollador | Columnas sensibles y técnica sugerida |
| `POST /api/v1/sqlite/dryrun?limite=10` | Admin, Desarrollador | Filas Antes / Después (no escribe nada) |
| `POST /api/v1/sqlite/enmascarar?perfil=` | Admin | Archivo SQLite enmascarado + cabeceras `X-Enmascarador-*` |
| `GET /metrics` | Admin, Auditor | Métricas en formato Prometheus |

Las bases se envían en el cuerpo como `application/octet-stream` (máximo 50 MB); el nombre del archivo va en el
parámetro `nombre`. El servidor borra el archivo al terminar (RN06). Los errores llegan como `{"error": "…", "estado": 4xx}`.

```bash
curl -H "Authorization: Bearer $ENMASCARADOR_TOKEN" -H "Content-Type: application/octet-stream" \
     --data-binary @clientes.db "https://enmascarador-datos-production-d0bbef64.up.railway.app/api/v1/sqlite/analizar?nombre=clientes.db"
```

## 3. Extensión de Visual Studio Code

Código: [`integraciones/vscode-enmascarador`](../integraciones/vscode-enmascarador). El `.vsix` se publica en cada
GitHub Release y como artifact del workflow «Extensión VS Code».

1. Instale desde el [Marketplace](https://marketplace.visualstudio.com/items?itemName=grupo9-upt-enmascarador.enmascarador-datos) (buscar «Enmascarador de Datos en BD») o con `code --install-extension enmascarador-vscode-<versión>.vsix`.
2. `Ctrl+Shift+P` → **Enmascarador: Configurar conexión** → URL de la aplicación y token.
3. Clic derecho sobre un archivo `.db` / `.sqlite`:
   - **Detectar columnas sensibles**: panel con cada tabla, columna, tipo, técnica y motivo.
   - **Simular enmascaramiento (Dry Run)**: filas Antes / Después con las celdas que cambian resaltadas.
   - **Enmascarar copia de la base de datos**: crea `<archivo>_enmascarado.db` junto al original.
4. Barra lateral **Enmascarador**: historial de ejecuciones. Barra de estado: usuario conectado y acceso al
   **dashboard de utilización** dentro del editor.

Pruebas: `npm test` (cliente de la API y vistas) y una prueba de integración que arranca VS Code real
(`test/integration`), ambas en GitHub Actions.

## 4. CLI

Código: [`integraciones/cli/enmascarador.js`](../integraciones/cli/enmascarador.js) (Node.js 18+, sin dependencias).

```bash
export ENMASCARADOR_URL=https://enmascarador-datos-production-d0bbef64.up.railway.app
export ENMASCARADOR_TOKEN=enm_…
node integraciones/cli/enmascarador.js analizar clientes.db --perfil BANCARIO
node integraciones/cli/enmascarador.js dryrun clientes.db --limite 5
node integraciones/cli/enmascarador.js enmascarar clientes.db          # → clientes_enmascarado.db
node integraciones/cli/enmascarador.js historial --limite 10
node integraciones/cli/enmascarador.js uso --dias 30 --json
```

Códigos de salida: `0` correcto, `1` error de uso, `2` error de la API, `3` la copia tiene registros huérfanos.

## 5. Skill y agente de Claude Code

- Skill: [`.claude/skills/enmascarador/SKILL.md`](../.claude/skills/enmascarador/SKILL.md). Claude Code lo carga al
  abrir el repositorio y lo usa cuando se le pide detectar datos sensibles o enmascarar una base SQLite.
- Agente: [`.claude/agents/enmascarador-dba.md`](../.claude/agents/enmascarador-dba.md), un «DBA de privacidad» que
  sigue el flujo detectar → simular → confirmar → enmascarar → verificar 0 huérfanos.

Ejemplo de uso en Claude Code (con `ENMASCARADOR_TOKEN` definido):

> «Usa el agente enmascarador-dba para preparar una copia de docs/sql/finantech_demo.db para QA.»

El skill nunca muestra ni guarda el token, pide confirmación antes de enmascarar y no reemplaza archivos sin permiso.

## 6. Agente de GitHub Copilot (VS Code)

El mismo agente está disponible para el chat de **GitHub Copilot** en VS Code:

- Agente: [`.github/agents/enmascarador-dba.agent.md`](../.github/agents/enmascarador-dba.agent.md). Abra el chat de
  Copilot, despliegue el selector de agentes y elija **enmascarador-dba**.
- Prompt: [`.github/prompts/enmascarar.prompt.md`](../.github/prompts/enmascarar.prompt.md). Escriba `/enmascarar` en el
  chat (opcionalmente seguido de la ruta de la base).

Antes, defina el token en la terminal integrada de VS Code (PowerShell: `$env:ENMASCARADOR_TOKEN = "enm_…"`). El agente
ejecuta la CLI, muestra el análisis y el Dry Run, y pide confirmación antes de enmascarar.
