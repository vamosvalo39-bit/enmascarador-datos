'use strict';

/**
 * HTML de los paneles (webviews) de la extensión. Sin JavaScript: solo HTML y CSS con los colores del tema de
 * VS Code. La CSP permite únicamente el bloque de estilos con el nonce del panel.
 */

function esc(value) {
    return String(value === null || value === undefined ? '' : value)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
}

function num(n) {
    return Number(n || 0).toLocaleString('es-PE');
}

const STYLE = `
body { font-family: var(--vscode-font-family); color: var(--vscode-foreground); padding: 4px 18px 24px; line-height: 1.5; }
h1 { font-size: 1.4em; margin: 12px 0 4px; }
h2 { font-size: 1.1em; margin: 22px 0 8px; }
.muted { color: var(--vscode-descriptionForeground); }
.kpis { display: grid; grid-template-columns: repeat(auto-fill, minmax(170px, 1fr)); gap: 10px; margin: 14px 0; }
.kpi { border: 1px solid var(--vscode-panel-border); border-radius: 6px; padding: 10px 12px; }
.kpi .label { font-size: .78em; text-transform: uppercase; letter-spacing: .04em; color: var(--vscode-descriptionForeground); }
.kpi .value { font-size: 1.6em; font-weight: 600; font-variant-numeric: tabular-nums; }
table { border-collapse: collapse; width: 100%; margin: 6px 0 14px; font-size: .92em; }
th, td { text-align: left; padding: 4px 8px; border-bottom: 1px solid var(--vscode-panel-border); vertical-align: top; }
th { font-weight: 600; color: var(--vscode-descriptionForeground); }
td.num, th.num { text-align: right; font-variant-numeric: tabular-nums; }
code { font-family: var(--vscode-editor-font-family); }
.tag { display: inline-block; padding: 0 6px; border-radius: 4px; font-size: .85em; border: 1px solid var(--vscode-panel-border); }
.sensible { color: var(--vscode-charts-orange); font-weight: 600; }
.ok { color: var(--vscode-charts-green); }
.err { color: var(--vscode-errorForeground); }
.changed { background: var(--vscode-diffEditor-insertedTextBackground); }
.scroll { overflow-x: auto; }
meter { width: 100%; height: 12px; }
.bars td.bar { width: 55%; }
.note { border-left: 3px solid var(--vscode-charts-orange); padding: 2px 10px; margin: 8px 0; }
svg .dry { fill: var(--vscode-charts-green); } svg .def { fill: var(--vscode-charts-blue); } svg .err { fill: var(--vscode-charts-red); }
svg .axis { fill: var(--vscode-descriptionForeground); font-size: 10px; } svg .grid { stroke: var(--vscode-panel-border); }
`;

function page(title, nonce, cspSource, body) {
    return `<!DOCTYPE html>
<html lang="es"><head><meta charset="UTF-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src ${esc(cspSource)} data:; style-src 'nonce-${esc(nonce)}';">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>${esc(title)}</title><style nonce="${esc(nonce)}">${STYLE}</style></head>
<body>${body}</body></html>`;
}

function kpi(label, value, extra) {
    return `<div class="kpi"><div class="label">${esc(label)}</div><div class="value ${extra || ''}">${esc(value)}</div></div>`;
}

/** Resultado de POST /sqlite/analizar: columnas sensibles detectadas y técnica sugerida. */
function analysisHtml(data, nonce, cspSource) {
    const r = data.resumen || {};
    let body = `<h1>Columnas sensibles · ${esc(data.archivo)}</h1>
<p class="muted">Perfil: ${esc(data.perfil)}. Detección automática por nombre de columna, tipo SQL y muestra de valores.</p>
<div class="kpis">${kpi('Tablas', num(r.tablas))}${kpi('Columnas', num(r.columnas))}${kpi('Sensibles', num(r.sensibles), 'sensible')}${kpi('Filas', num(r.filas))}</div>`;
    (data.errores || []).forEach((e) => { body += `<p class="note err">${esc(e)}</p>`; });
    (data.avisos || []).forEach((a) => { body += `<p class="note">${esc(a)}</p>`; });
    (data.tablas || []).forEach((t) => {
        const sens = t.columnas.filter((c) => c.sensible).length;
        body += `<h2><code>${esc(t.nombre)}</code> <span class="muted">· ${num(t.filas)} filas · ${sens} de ${t.columnas.length} columnas sensibles</span></h2>
<table><thead><tr><th>Columna</th><th>Tipo</th><th>Técnica</th><th>Origen</th><th>Motivo</th></tr></thead><tbody>`;
        t.columnas.forEach((c) => {
            body += `<tr><td><code>${esc(c.nombre)}</code></td><td>${esc(c.tipo)}</td>
<td class="${c.sensible ? 'sensible' : 'muted'}">${esc(c.tecnicaNombre)}</td><td>${esc(c.origen)}</td><td class="muted">${esc(c.motivo)}</td></tr>`;
        });
        body += '</tbody></table>';
    });
    return page('Análisis · ' + data.archivo, nonce, cspSource, body);
}

/** Resultado de POST /sqlite/dryrun: muestra Antes / Después por tabla, resaltando las celdas que cambian. */
function dryRunHtml(data, fileName, nonce, cspSource) {
    let body = `<h1>Dry Run · ${esc(fileName)}</h1>
<p class="muted">Simulación sobre ${num(data.muestraPorTabla)} filas por tabla en ${num(data.duracionMs)} ms. No se escribió nada: el archivo original no cambia.</p>`;
    (data.tablas || []).forEach((t) => {
        body += `<h2><code>${esc(t.nombre)}</code> <span class="muted">· ${num(t.filasTotales)} filas en total</span></h2>`;
        (t.notas || []).forEach((n) => { body += `<p class="note">${esc(n)}</p>`; });
        body += '<div class="scroll"><table><thead><tr><th></th>';
        t.columnas.forEach((c, i) => {
            const tech = t.tecnicas[i];
            body += `<th><code>${esc(c)}</code><br><span class="${tech === 'COPY' ? 'muted' : 'sensible'}">${esc(tech)}</span></th>`;
        });
        body += '</tr></thead><tbody>';
        t.original.forEach((row, r) => {
            body += '<tr><td class="muted">Antes</td>' + row.map((v) => `<td>${esc(v)}</td>`).join('') + '</tr>';
            body += '<tr><td class="muted">Después</td>' + t.enmascarado[r].map((v, c) =>
                `<td class="${String(v) !== String(row[c]) ? 'changed' : ''}">${esc(v)}</td>`).join('') + '</tr>';
        });
        body += '</tbody></table></div>';
    });
    return page('Dry Run · ' + fileName, nonce, cspSource, body);
}

function barsTable(rows, labelKey, valueKey) {
    const max = Math.max(1, ...rows.map((r) => Number(r[valueKey]) || 0));
    if (!rows.length) {
        return '<p class="muted">Sin datos en este periodo.</p>';
    }
    return '<table class="bars"><tbody>' + rows.map((r) =>
        `<tr><td>${esc(r[labelKey])}</td><td class="bar"><meter min="0" max="${max}" value="${Number(r[valueKey]) || 0}"></meter></td><td class="num">${num(r[valueKey])}</td></tr>`
    ).join('') + '</tbody></table>';
}

function daysSvg(days) {
    const W = 640, H = 160, padL = 28, padB = 18;
    const totals = days.map((d) => d.dryRuns + d.definitivas + d.errores);
    const max = Math.max(4, ...totals);
    const slot = (W - padL) / Math.max(1, days.length);
    const bw = Math.max(2, slot * 0.7);
    let s = `<svg viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Ejecuciones por día">`;
    for (let g = 0; g <= 2; g++) {
        const y = (H - padB) - (H - padB - 6) * g / 2;
        s += `<line class="grid" x1="${padL}" x2="${W}" y1="${y}" y2="${y}"></line><text class="axis" x="${padL - 4}" y="${y + 3}" text-anchor="end">${Math.round(max * g / 2)}</text>`;
    }
    days.forEach((d, i) => {
        let base = H - padB;
        const x = padL + i * slot + (slot - bw) / 2;
        [['dryRuns', 'dry'], ['definitivas', 'def'], ['errores', 'err']].forEach(([k, cls]) => {
            const h = (H - padB - 6) * d[k] / max;
            if (h > 0) {
                base -= h;
                s += `<rect class="${cls}" x="${x.toFixed(1)}" y="${base.toFixed(1)}" width="${bw.toFixed(1)}" height="${h.toFixed(1)}"><title>${esc(d.fecha)}: ${d[k]}</title></rect>`;
            }
        });
        if (i % Math.ceil(days.length / 8) === 0) {
            s += `<text class="axis" x="${(x + bw / 2).toFixed(1)}" y="${H - 4}" text-anchor="middle">${esc(d.fecha.slice(8, 10) + '/' + d.fecha.slice(5, 7))}</text>`;
        }
    });
    return s + '</svg>';
}

/** Dashboard de utilización (GET /uso y GET /telemetria) dentro de VS Code. */
function dashboardHtml(uso, tele, serverUrl, nonce, cspSource) {
    const k = uso.kpis || {};
    let body = `<h1>Utilización del Enmascarador</h1>
<p class="muted">Últimos ${esc(uso.days)} días (desde ${esc(uso.from)}) · ${esc(serverUrl)} · actualizado ${esc(uso.generatedAt)}</p>
<div class="kpis">
${kpi('Ejecuciones', num(k.ejecuciones))}${kpi('Dry Run', num(k.dryRuns))}${kpi('Definitivas', num(k.definitivas))}
${kpi('Filas enmascaradas', num(k.filasEnmascaradas))}${kpi('Huérfanos (meta 0)', num(k.huerfanos), Number(k.huerfanos) === 0 ? 'ok' : 'err')}
${kpi('Filas por minuto', num(k.filasPorMinuto))}${kpi('Tasa de éxito', esc(k.tasaExito) + ' %')}${kpi('Usuarios activos', num(k.usuariosActivos))}
</div>
<h2>Ejecuciones por día <span class="muted">(verde: Dry Run · azul: definitivas · rojo: con error)</span></h2>
${daysSvg(uso.byDay || [])}
<h2>Columnas enmascaradas por técnica</h2>${barsTable(uso.byTechnique || [], 'nombre', 'columnas')}
<h2>Ejecuciones por motor de origen</h2>${barsTable(uso.byEngine || [], 'nombre', 'ejecuciones')}
<h2>Uso por usuario</h2><table><thead><tr><th>Usuario</th><th>Rol</th><th class="num">Ejecuciones</th><th class="num">Filas</th><th>Última</th></tr></thead><tbody>
${(uso.byUser || []).map((u) => `<tr><td>${esc(u.username)}</td><td>${esc(u.rol)}</td><td class="num">${num(u.ejecuciones)}</td><td class="num">${num(u.filas)}</td><td>${esc(u.ultimaEjecucion || '—')}</td></tr>`).join('')}
</tbody></table>`;
    if (tele) {
        body += `<h2>Telemetría del servidor</h2><div class="kpis">
${kpi('Peticiones HTTP', num(tele.httpRequests))}${kpi('Latencia p95', esc(tele.latencyP95Ms) + ' ms')}
${kpi('Errores 5xx', num(tele.http5xx), Number(tele.http5xx) === 0 ? 'ok' : 'err')}${kpi('Memoria heap', num(tele.heapUsedMb) + ' MB')}
</div><table><thead><tr><th>Caché</th><th class="num">Aciertos</th><th class="num">Fallos</th><th class="num">Tasa</th></tr></thead><tbody>
${(tele.caches || []).map((c) => `<tr><td><code>${esc(c.name)}</code></td><td class="num">${num(c.hits)}</td><td class="num">${num(c.misses)}</td><td class="num">${esc(c.hitRate)} %</td></tr>`).join('')}
</tbody></table>`;
    }
    return page('Utilización', nonce, cspSource, body);
}

module.exports = {esc, analysisHtml, dryRunHtml, dashboardHtml};
