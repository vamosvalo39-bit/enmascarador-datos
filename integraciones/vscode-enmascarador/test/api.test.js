'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const {createClient, ApiError, maskedFileName, isSqliteFile} = require('../lib/api');
const views = require('../lib/views');

function fakeFetch(handler) {
    const calls = [];
    const fn = async (url, init) => {
        calls.push({url, init});
        const r = handler(url, init);
        const body = r.body === undefined ? '' : r.body;
        return {
            ok: r.status >= 200 && r.status < 300,
            status: r.status,
            statusText: 'x',
            headers: new Map(Object.entries(r.headers || {}).map(([k, v]) => [k.toLowerCase(), v])),
            json: async () => (typeof body === 'string' ? JSON.parse(body) : body),
            arrayBuffer: async () => Uint8Array.from(Buffer.from(String(body))).buffer
        };
    };
    fn.calls = calls;
    return fn;
}

test('nombres de archivo', () => {
    assert.equal(maskedFileName('clientes.db'), 'clientes_enmascarado.db');
    assert.equal(maskedFileName('base.SQLITE3'), 'base_enmascarado.db');
    assert.ok(isSqliteFile('a.db') && isSqliteFile('b.sqlite') && isSqliteFile('c.DB3'));
    assert.ok(!isSqliteFile('notas.txt'));
});

test('envía el token y arma la URL de la API', async () => {
    const f = fakeFetch(() => ({status: 200, body: {usuario: 'admin'}}));
    const api = createClient({baseUrl: 'https://demo.app/', token: 'enm_x', fetchImpl: f});
    assert.equal((await api.yo()).usuario, 'admin');
    assert.equal(f.calls[0].url, 'https://demo.app/api/v1/yo');
    assert.equal(f.calls[0].init.headers.Authorization, 'Bearer enm_x');
    await api.uso(7);
    assert.equal(f.calls[1].url, 'https://demo.app/api/v1/uso?dias=7');
});

test('analizar manda el archivo como octet-stream con nombre y perfil', async () => {
    const f = fakeFetch(() => ({status: 200, body: {resumen: {sensibles: 28}}}));
    const api = createClient({baseUrl: 'http://localhost:8080', token: 'enm_x', fetchImpl: f});
    const out = await api.analizar(Buffer.from('SQLite'), 'clientes ñ.db', 'BANCARIO');
    assert.equal(out.resumen.sensibles, 28);
    assert.equal(f.calls[0].init.method, 'POST');
    assert.equal(f.calls[0].init.headers['Content-Type'], 'application/octet-stream');
    assert.match(f.calls[0].url, /\/sqlite\/analizar\?nombre=clientes%20%C3%B1\.db&perfil=BANCARIO$/);
});

test('enmascarar devuelve los bytes y el resumen de las cabeceras', async () => {
    const f = fakeFetch(() => ({status: 200, body: 'SQLite format 3',
        headers: {'X-Enmascarador-Filas': '12180', 'X-Enmascarador-Huerfanos': '0', 'X-Enmascarador-Ejecucion': '10'}}));
    const api = createClient({baseUrl: 'http://localhost:8080', token: 'enm_x', fetchImpl: f});
    const r = await api.enmascarar(Buffer.from('x'), 'finantech.db');
    assert.equal(r.nombre, 'finantech_enmascarado.db');
    assert.equal(r.resumen.filas, 12180);
    assert.equal(r.resumen.huerfanos, 0);
    assert.equal(r.resumen.ejecucion, 10);
    assert.equal(r.resumen.columnas, null);
    assert.equal(r.bytes.toString(), 'SQLite format 3');
});

test('los errores de la API llegan con su estado y mensaje', async () => {
    const f = fakeFetch(() => ({status: 403, body: {error: 'Su rol no tiene permiso'}}));
    const api = createClient({baseUrl: 'http://localhost:8080', token: 'enm_x', fetchImpl: f});
    await assert.rejects(api.enmascarar(Buffer.from('x'), 'a.db'), (e) => e instanceof ApiError && e.status === 403 && /rol/.test(e.message));
    const down = createClient({baseUrl: 'http://localhost:1', fetchImpl: async () => { throw new Error('ECONNREFUSED'); }});
    await assert.rejects(down.salud(), (e) => e.status === 0 && /No se pudo conectar/.test(e.message));
    assert.throws(() => createClient({baseUrl: 'ftp://x'}), /http/);
});

test('las vistas escapan el contenido (sin inyección de HTML)', () => {
    const html = views.analysisHtml({
        archivo: '<script>alert(1)</script>.db', perfil: 'Auto', resumen: {tablas: 1, columnas: 1, sensibles: 1, filas: 3},
        avisos: [], errores: [],
        tablas: [{nombre: 'clientes', filas: 3, columnas: [{nombre: 'dni', tipo: 'TEXT', sensible: true,
            tecnicaNombre: 'DNI (FF1)', origen: 'Detección automática', motivo: 'x"><img src=x>'}]}]
    }, 'NONCE', 'vscode-resource:');
    assert.ok(!html.includes('<script>alert'));
    assert.ok(html.includes('&lt;script&gt;'));
    assert.ok(!html.includes('<img src=x>'));
    assert.match(html, /style-src 'nonce-NONCE'/);
    assert.ok(!/script-src/.test(html), 'los paneles no ejecutan JavaScript');
});

test('dry run resalta las celdas que cambian y el dashboard dibuja los días', () => {
    const dry = views.dryRunHtml({muestraPorTabla: 5, duracionMs: 12, tablas: [{nombre: 'clientes', filasTotales: 1000,
        columnas: ['id', 'dni'], tecnicas: ['COPY', 'FPE_DNI'], original: [['1', '32938038']], enmascarado: [['1', '44972840']], notas: []}]},
    'f.db', 'N', 'c');
    assert.equal((dry.match(/class="changed"/g) || []).length, 1);
    const dash = views.dashboardHtml({days: 7, from: '2026-11-05', generatedAt: 'ahora',
        kpis: {ejecuciones: 3, huerfanos: 0, tasaExito: 100},
        byDay: [{fecha: '2026-11-10', dryRuns: 1, definitivas: 2, errores: 0, filas: 10}],
        byTechnique: [{nombre: 'Sustitución', columnas: 4}], byEngine: [], byUser: []},
    {httpRequests: 9, latencyP95Ms: 3.2, http5xx: 0, heapUsedMb: 80, caches: [{name: 'uso', hits: 1, misses: 1, hitRate: 50}]},
    'https://demo.app', 'N', 'c');
    assert.equal((dash.match(/<rect /g) || []).length, 2);
    assert.match(dash, /<meter min="0" max="4" value="4">/);
    assert.match(dash, /<code>uso<\/code>/);
});
