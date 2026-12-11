#!/usr/bin/env node
'use strict';

/**
 * CLI del Enmascarador de Datos en BD (Node.js 18+, sin dependencias).
 * La usan personas en la terminal y agentes de IA (skill de Claude Code en .claude/skills/enmascarador).
 *
 *   ENMASCARADOR_URL=https://…  ENMASCARADOR_TOKEN=enm_…  node enmascarador.js <comando> [opciones]
 */

const fs = require('fs');
const path = require('path');
const {createClient, ApiError, maskedFileName} = require('../vscode-enmascarador/lib/api');

const DEFAULT_URL = 'https://enmascarador-datos-production-d0bbef64.up.railway.app';

const HELP = `Enmascarador de Datos en BD · CLI

Uso: node enmascarador.js <comando> [argumentos] [--json]

Comandos:
  salud                         Estado del servidor (no requiere token)
  yo                            Usuario del token y permisos
  perfiles                      Perfiles de enmascaramiento disponibles
  analizar <archivo.db>         Columnas sensibles detectadas       [--perfil BANCARIO|SALUD|RETAIL]
  dryrun <archivo.db>           Simulación Antes / Después           [--perfil P] [--limite 5..100]
  enmascarar <archivo.db>       Genera una copia enmascarada         [--perfil P] [--salida ruta.db] [--forzar]
  historial                     Últimas ejecuciones                  [--limite N]
  uso                           Estadísticas de utilización          [--dias 7|30|90]
  telemetria                    Métricas del servidor

Variables de entorno:
  ENMASCARADOR_URL     URL de la aplicación (por defecto ${DEFAULT_URL})
  ENMASCARADOR_TOKEN   Token personal (créelo en «Mi cuenta» → «Tokens de acceso»)

Códigos de salida: 0 correcto · 1 error de uso · 2 error de la API · 3 integridad referencial con huérfanos`;

function parseArgs(argv) {
    const args = {_: [], json: false};
    for (let i = 0; i < argv.length; i++) {
        const a = argv[i];
        if (a === '--json') {
            args.json = true;
        } else if (a === '--forzar') {
            args.forzar = true;
        } else if (a === '-h' || a === '--help' || a === '--ayuda') {
            args.help = true;
        } else if (a.startsWith('--')) {
            args[a.slice(2)] = argv[++i];
        } else {
            args._.push(a);
        }
    }
    return args;
}

function fail(message, code) {
    process.stderr.write('Error: ' + message + '\n');
    process.exit(code || 1);
}

function readDb(file) {
    if (!file) {
        fail('Indique el archivo SQLite. Ejemplo: node enmascarador.js analizar clientes.db');
    }
    if (!fs.existsSync(file)) {
        fail('No existe el archivo: ' + file);
    }
    return {bytes: fs.readFileSync(file), name: path.basename(file)};
}

function table(rows, columns) {
    const widths = columns.map((c) => Math.max(c.title.length, ...rows.map((r) => String(r[c.key] === null || r[c.key] === undefined ? '—' : r[c.key]).length)));
    const line = (cells) => cells.map((v, i) => String(v).padEnd(widths[i])).join('  ');
    return [line(columns.map((c) => c.title)), line(widths.map((w) => '-'.repeat(w))),
        ...rows.map((r) => line(columns.map((c) => (r[c.key] === null || r[c.key] === undefined ? '—' : r[c.key]))))].join('\n');
}

async function run(argv) {
    const args = parseArgs(argv);
    const cmd = args._[0];
    if (!cmd || args.help) {
        console.log(HELP);
        return 0;
    }
    const token = process.env.ENMASCARADOR_TOKEN;
    const api = createClient({baseUrl: process.env.ENMASCARADOR_URL || DEFAULT_URL, token});
    if (cmd !== 'salud' && !token) {
        fail('Defina ENMASCARADOR_TOKEN con un token personal (se crea en «Mi cuenta» → «Tokens de acceso»).');
    }
    const out = (data, text) => console.log(args.json ? JSON.stringify(data, null, 2) : text(data));

    switch (cmd) {
        case 'salud':
            out(await api.salud(), (d) => `${d.aplicacion} ${d.version}: ${d.estado} (${api.baseUrl})`);
            return 0;
        case 'yo':
            out(await api.yo(), (d) => `${d.usuario} · ${d.rolNombre} · analizar: ${d.puedeAnalizar ? 'sí' : 'no'} · enmascarar: ${d.puedeEnmascarar ? 'sí' : 'no'} · historial: ${d.puedeVerHistorial ? 'sí' : 'no'}`);
            return 0;
        case 'perfiles':
            out(await api.perfiles(), (d) => table(d, [{key: 'codigo', title: 'Código'}, {key: 'nombre', title: 'Nombre'}, {key: 'descripcion', title: 'Descripción'}]));
            return 0;
        case 'analizar': {
            const f = readDb(args._[1]);
            out(await api.analizar(f.bytes, f.name, args.perfil), (d) => {
                const rows = [];
                d.tablas.forEach((t) => t.columnas.filter((c) => c.sensible)
                    .forEach((c) => rows.push({tabla: t.nombre, columna: c.nombre, tecnica: c.tecnicaNombre, motivo: c.motivo})));
                return `${d.archivo}: ${d.resumen.sensibles} columnas sensibles de ${d.resumen.columnas} en ${d.resumen.tablas} tablas (${d.resumen.filas} filas)\n\n` +
                    table(rows, [{key: 'tabla', title: 'Tabla'}, {key: 'columna', title: 'Columna'}, {key: 'tecnica', title: 'Técnica'}, {key: 'motivo', title: 'Motivo'}]) +
                    (d.errores.length ? '\n\nErrores: ' + d.errores.join(' | ') : '');
            });
            return 0;
        }
        case 'dryrun': {
            const f = readDb(args._[1]);
            out(await api.dryRun(f.bytes, f.name, {perfil: args.perfil, limite: args.limite}), (d) =>
                d.tablas.map((t) => {
                    const rows = [];
                    t.original.forEach((row, i) => {
                        rows.push(Object.assign({fila: 'antes'}, ...t.columnas.map((c, j) => ({[c]: row[j]}))));
                        rows.push(Object.assign({fila: 'después'}, ...t.columnas.map((c, j) => ({[c]: t.enmascarado[i][j]}))));
                    });
                    return `== ${t.nombre} (${t.filasTotales} filas)\n` + table(rows, [{key: 'fila', title: ''}, ...t.columnas.map((c) => ({key: c, title: c}))]);
                }).join('\n\n') + `\n\nSimulación de ${d.muestraPorTabla} filas por tabla en ${d.duracionMs} ms. No se escribió nada.`);
            return 0;
        }
        case 'enmascarar': {
            const f = readDb(args._[1]);
            const target = args.salida || path.join(path.dirname(args._[1]), maskedFileName(f.name));
            if (fs.existsSync(target) && !args.forzar) {
                fail(`Ya existe ${target}. Use --forzar para reemplazarlo o --salida para otra ruta.`);
            }
            const r = await api.enmascarar(f.bytes, f.name, args.perfil);
            fs.writeFileSync(target, r.bytes);
            out(Object.assign({archivo: target}, r.resumen), (d) =>
                `Copia enmascarada: ${d.archivo}\n${d.filas} filas · ${d.columnas} columnas enmascaradas · ${d.huerfanos} huérfanos · ${d.duracionMs} ms · ejecución #${d.ejecucion}`);
            return r.resumen.huerfanos > 0 ? 3 : 0;
        }
        case 'historial':
            out(await api.ejecuciones(args.limite || 20), (d) => table(d, [{key: 'id', title: '#'}, {key: 'inicio', title: 'Inicio'},
                {key: 'usuario', title: 'Usuario'}, {key: 'modo', title: 'Modo'}, {key: 'estado', title: 'Estado'},
                {key: 'filas', title: 'Filas'}, {key: 'huerfanos', title: 'Huérfanos'}]));
            return 0;
        case 'uso':
            out(await api.uso(args.dias), (d) => {
                const k = d.kpis;
                return `Últimos ${d.days} días (desde ${d.from})\n` +
                    `Ejecuciones: ${k.ejecuciones} (${k.dryRuns} Dry Run, ${k.definitivas} definitivas, ${k.errores} con error)\n` +
                    `Filas enmascaradas: ${k.filasEnmascaradas} · huérfanos: ${k.huerfanos} · filas/min: ${k.filasPorMinuto} · éxito: ${k.tasaExito} % · usuarios activos: ${k.usuariosActivos}\n\n` +
                    table(d.byTechnique, [{key: 'nombre', title: 'Técnica'}, {key: 'columnas', title: 'Columnas'}]);
            });
            return 0;
        case 'telemetria':
            out(await api.telemetria(), (d) => `Peticiones: ${d.httpRequests} (API ${d.apiRequests}) · p95 ${d.latencyP95Ms} ms · 5xx: ${d.http5xx} · heap ${d.heapUsedMb}/${d.heapMaxMb} MB · en línea ${Math.round(d.uptimeSeconds / 60)} min\n` +
                table(d.caches, [{key: 'name', title: 'Caché'}, {key: 'hits', title: 'Aciertos'}, {key: 'misses', title: 'Fallos'}, {key: 'hitRate', title: 'Tasa %'}]));
            return 0;
        default:
            fail(`Comando desconocido: ${cmd}. Use --ayuda para ver los comandos.`);
            return 1;
    }
}

if (require.main === module) {
    run(process.argv.slice(2)).then((code) => process.exit(code), (e) => fail(e.message, e instanceof ApiError ? 2 : 1));
}

module.exports = {run, parseArgs};
