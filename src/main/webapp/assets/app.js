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
})();
