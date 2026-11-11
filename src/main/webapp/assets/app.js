/* Enmascarador de Datos en BD - comportamiento de la interfaz (sin dependencias externas) */
(function () {
    'use strict';

    // Confirmación antes de enviar formularios críticos (data-confirm)
    document.querySelectorAll('form[data-confirm]').forEach(function (form) {
        form.addEventListener('submit', function (e) {
            if (!window.confirm(form.getAttribute('data-confirm'))) {
                e.preventDefault();
            }
        });
    });

    // Botón que muestra un estado de "procesando" al enviar
    document.querySelectorAll('form[data-busy]').forEach(function (form) {
        form.addEventListener('submit', function () {
            var btn = form.querySelector('button[type=submit]');
            if (btn) {
                setTimeout(function () {
                    btn.disabled = true;
                    btn.textContent = form.getAttribute('data-busy');
                }, 0);
            }
        });
    });

    // Pestañas
    document.querySelectorAll('[data-tabs]').forEach(function (container) {
        var tabs = container.querySelectorAll('.tab');
        tabs.forEach(function (tab) {
            tab.addEventListener('click', function () {
                tabs.forEach(function (t) { t.classList.remove('active'); });
                container.querySelectorAll('.tab-panel').forEach(function (p) { p.classList.remove('active'); });
                tab.classList.add('active');
                var panel = container.querySelector('#' + tab.getAttribute('data-target'));
                if (panel) { panel.classList.add('active'); }
            });
        });
    });

    // Puerto por defecto según el motor seleccionado
    document.querySelectorAll('select[data-port-target]').forEach(function (sel) {
        sel.addEventListener('change', function () {
            var port = document.getElementById(sel.getAttribute('data-port-target'));
            var opt = sel.options[sel.selectedIndex];
            if (port && opt && opt.getAttribute('data-port')) { port.value = opt.getAttribute('data-port'); }
            var extra = document.getElementById(sel.getAttribute('data-extra-target'));
            if (extra && opt) { extra.value = opt.getAttribute('data-extra') || ''; }
        });
    });

    // Tipo de destino (SQLite descargable o servidor)
    var destRadios = document.querySelectorAll('input[name=destType]');
    function syncDest() {
        var server = document.querySelector('input[name=destType][value=server]');
        var box = document.getElementById('dest-server');
        if (server && box) { box.classList.toggle('hidden', !server.checked); }
    }
    destRadios.forEach(function (r) { r.addEventListener('change', syncDest); });
    syncDest();

    // Mapeo: resaltar filas enmascaradas y filtro "solo sensibles"
    function syncRow(select) {
        var tr = select.closest('tr');
        if (tr) { tr.classList.toggle('row-masked', select.value !== 'COPY'); }
    }
    document.querySelectorAll('select.technique-select').forEach(function (s) {
        syncRow(s);
        s.addEventListener('change', function () { syncRow(s); });
    });
    var onlySensitive = document.getElementById('only-sensitive');
    if (onlySensitive) {
        onlySensitive.addEventListener('change', function () {
            document.querySelectorAll('select.technique-select').forEach(function (s) {
                var tr = s.closest('tr');
                if (tr) { tr.classList.toggle('hidden', onlySensitive.checked && s.value === 'COPY'); }
            });
        });
    }
    document.querySelectorAll('[data-toggle-all]').forEach(function (btn) {
        btn.addEventListener('click', function () {
            var boxes = document.querySelectorAll('input[name=tabla]');
            var allChecked = Array.prototype.every.call(boxes, function (b) { return b.checked; });
            boxes.forEach(function (b) { b.checked = !allChecked; });
        });
    });
    document.querySelectorAll('details.table-block input[name=tabla]').forEach(function (box) {
        box.addEventListener('click', function (e) { e.stopPropagation(); });
    });
    document.querySelectorAll('[data-expand]').forEach(function (btn) {
        btn.addEventListener('click', function () {
            var open = btn.getAttribute('data-expand') === 'open';
            document.querySelectorAll('details.table-block').forEach(function (d) { d.open = open; });
        });
    });

    // Progreso del trabajo asíncrono
    var job = document.getElementById('job');
    if (job) {
        var id = job.getAttribute('data-job-id');
        var base = job.getAttribute('data-base');
        var fmt = new Intl.NumberFormat('es-PE');
        var timer = null;

        function text(elId, value) {
            var el = document.getElementById(elId);
            if (el) { el.textContent = value; }
        }
        function esc(s) {
            return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
                return {'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c];
            });
        }
        function render(d) {
            document.getElementById('bar').style.width = d.progress + '%';
            text('pct', d.progress + ' %');
            text('state', d.stateLabel);
            text('rows', fmt.format(d.rowsDone) + ' / ' + fmt.format(d.rowsTotal));
            text('current', d.currentTable || '—');
            text('duration', (d.durationMs / 1000).toFixed(1) + ' s');
            text('rpm', fmt.format(d.rowsPerMinute));
            var stateBadge = document.getElementById('state');
            stateBadge.className = 'badge ' + (d.state === 'COMPLETADO' ? 'badge-ok' : d.state === 'ERROR' ? 'badge-error' : 'badge-primary');

            var log = document.getElementById('log');
            var atBottom = log.scrollTop + log.clientHeight >= log.scrollHeight - 20;
            log.innerHTML = d.log.map(function (l) {
                var cls = l.indexOf('[ERROR]') >= 0 ? 'l-error' : l.indexOf('[WARN]') >= 0 ? 'l-warn' : '';
                return '<div class="' + cls + '">' + esc(l) + '</div>';
            }).join('');
            if (atBottom) { log.scrollTop = log.scrollHeight; }

            var tbody = document.getElementById('tables');
            tbody.innerHTML = d.tables.length ? d.tables.map(function (t) {
                var badge = t.status === 'OK' ? 'badge-ok' : 'badge-primary';
                return '<tr><td><strong>' + esc(t.table) + '</strong></td><td class="num">' + fmt.format(t.rows) +
                    '</td><td><span class="badge ' + badge + '">' + esc(t.status) + '</span></td><td class="mono">' +
                    esc(t.columns || '—') + '</td><td class="num">' + fmt.format(t.millis) + ' ms</td></tr>';
            }).join('') : '<tr><td colspan="5" class="empty">Esperando inicio…</td></tr>';

            if (d.finished) {
                clearInterval(timer);
                document.getElementById('result').classList.remove('hidden');
                text('job-title', d.state === 'COMPLETADO' ? 'Enmascaramiento completado' : 'Enmascaramiento con errores');
                var ok = d.state === 'COMPLETADO';
                var msg = document.getElementById('result-msg');
                msg.className = 'alert ' + (ok ? (d.totalOrphans === 0 ? 'alert-ok' : 'alert-warn') : 'alert-error');
                msg.textContent = ok
                    ? 'Enmascaramiento completado: ' + fmt.format(d.rowsDone) + ' registros en ' + (d.durationMs / 1000).toFixed(1) +
                      ' s. Integridad referencial: ' + d.totalOrphans + ' registros huérfanos.'
                    : 'El proceso terminó con error: ' + (d.error || 'desconocido') + '. Se revirtió la transacción en curso.';
                var orphans = document.getElementById('orphans');
                orphans.innerHTML = d.orphans.length ? d.orphans.map(function (o) {
                    return '<tr><td class="mono">' + esc(o.fk) + '</td><td class="num">' + o.orphans + '</td><td>' +
                        (o.orphans === 0 ? '<span class="badge badge-ok">Íntegra</span>' : '<span class="badge badge-error">Revisar</span>') + '</td></tr>';
                }).join('') : '<tr><td colspan="3" class="empty">Sin claves foráneas entre las tablas seleccionadas.</td></tr>';
                if (d.hasOutput) { document.getElementById('download').classList.remove('hidden'); }
                if (d.executionId) {
                    var link = document.getElementById('report');
                    link.href = base + '/reportes/csv?id=' + d.executionId;
                    link.classList.remove('hidden');
                    var det = document.getElementById('detail');
                    det.href = base + '/historial/detalle?id=' + d.executionId;
                    det.classList.remove('hidden');
                } else {
                    setTimeout(poll, 1500); // el historial se guarda justo después de terminar
                }
            }
        }
        function poll() {
            fetch(base + '/trabajo/estado?id=' + encodeURIComponent(id), {headers: {'Accept': 'application/json'}, credentials: 'same-origin'})
                .then(function (r) { if (!r.ok) { throw new Error(r.status); } return r.json(); })
                .then(render)
                .catch(function () { clearInterval(timer); text('state', 'Sin conexión con el servidor'); });
        }
        poll();
        timer = setInterval(poll, 1000);
    }

    // ------------------------------------------------------------------ gráficos del dashboard de utilización
    // Los datos llegan como JSON en atributos data-series (la CSP no permite scripts en línea) y se dibujan en SVG.
    var SVG_NS = 'http://www.w3.org/2000/svg';
    function svgEl(name, attrs, parent) {
        var el = document.createElementNS(SVG_NS, name);
        Object.keys(attrs || {}).forEach(function (k) { el.setAttribute(k, attrs[k]); });
        if (parent) { parent.appendChild(el); }
        return el;
    }
    function niceMax(v) {
        if (v <= 4) { return 4; }
        var pow = Math.pow(10, Math.floor(Math.log10(v)));
        var steps = [1, 2, 2.5, 5, 10];
        for (var i = 0; i < steps.length; i++) { if (steps[i] * pow >= v) { return steps[i] * pow; } }
        return 10 * pow;
    }
    function fmt(n) { return Number(n).toLocaleString('es-PE'); }
    function parseSeries(el) {
        try { return JSON.parse(el.getAttribute('data-series') || '[]'); } catch (e) { return []; }
    }
    function emptyChart(el, message) {
        var p = document.createElement('div');
        p.className = 'empty-chart';
        p.textContent = message;
        el.appendChild(p);
    }

    function drawStackedDays(el) {
        var data = parseSeries(el);
        el.textContent = '';
        var total = data.reduce(function (s, d) { return s + d.dryRuns + d.definitivas + d.errores; }, 0);
        if (!data.length || total === 0) {
            emptyChart(el, 'Sin ejecuciones en este periodo.');
            return;
        }
        var W = Math.max(320, el.clientWidth), H = 220, padL = 34, padB = 22, padT = 8;
        var max = niceMax(Math.max.apply(null, data.map(function (d) { return d.dryRuns + d.definitivas + d.errores; })));
        var svg = svgEl('svg', {viewBox: '0 0 ' + W + ' ' + H, role: 'img', 'aria-label': el.getAttribute('aria-label') || ''}, el);
        var plotH = H - padB - padT, plotW = W - padL;
        for (var g = 0; g <= 4; g++) {
            var y = padT + plotH - plotH * g / 4;
            svgEl('line', {x1: padL, x2: W, y1: y, y2: y, 'class': 'grid-line'}, svg);
            var lbl = svgEl('text', {x: padL - 6, y: y + 4, 'text-anchor': 'end', 'class': 'axis-label'}, svg);
            lbl.textContent = fmt(max * g / 4);
        }
        var slot = plotW / data.length, bw = Math.max(2, slot * 0.7);
        var every = Math.ceil(data.length / Math.max(2, Math.floor(plotW / 48)));
        var series = [['dryRuns', 'bar-dry', 'Dry Run'], ['definitivas', 'bar-def', 'Definitivas'], ['errores', 'bar-err', 'Con error']];
        data.forEach(function (d, i) {
            var x = padL + i * slot + (slot - bw) / 2, base = padT + plotH;
            series.forEach(function (s) {
                var v = d[s[0]];
                if (!v) { return; }
                var h = plotH * v / max;
                base -= h;
                var r = svgEl('rect', {x: x, y: base, width: bw, height: Math.max(1, h), 'class': s[1]}, svg);
                svgEl('title', {}, r).textContent = d.fecha + ' · ' + s[2] + ': ' + fmt(v);
            });
            if (i % every === 0) {
                var t = svgEl('text', {x: x + bw / 2, y: H - 6, 'text-anchor': 'middle', 'class': 'axis-label'}, svg);
                t.textContent = d.fecha.substring(8, 10) + '/' + d.fecha.substring(5, 7);
            }
        });
    }

    function drawHBars(el) {
        var data = parseSeries(el), key = el.getAttribute('data-value') || 'valor';
        el.textContent = '';
        var max = Math.max.apply(null, [0].concat(data.map(function (d) { return d[key]; })));
        if (!data.length || max === 0) {
            emptyChart(el, 'Sin datos en este periodo.');
            return;
        }
        data.forEach(function (d) {
            var row = document.createElement('div');
            row.className = 'hbar-row';
            var label = document.createElement('span');
            label.className = 'hbar-label';
            label.textContent = d.nombre;
            label.title = d.nombre;
            var track = document.createElement('div');
            track.className = 'hbar-track';
            var fill = document.createElement('div');
            fill.className = 'hbar-fill';
            fill.style.width = (100 * d[key] / max) + '%';
            track.appendChild(fill);
            var value = document.createElement('span');
            value.className = 'hbar-value';
            value.textContent = fmt(d[key]);
            row.appendChild(label);
            row.appendChild(track);
            row.appendChild(value);
            el.appendChild(row);
        });
    }

    if (document.querySelector('[data-chart]')) {
        document.querySelectorAll('[data-chart="stacked-days"]').forEach(drawStackedDays);
        document.querySelectorAll('[data-chart="hbars"]').forEach(drawHBars);
        var resizeTimer;
        window.addEventListener('resize', function () {
            clearTimeout(resizeTimer);
            resizeTimer = setTimeout(function () {
                document.querySelectorAll('[data-chart="stacked-days"]').forEach(drawStackedDays);
            }, 150);
        });
    }
})();
