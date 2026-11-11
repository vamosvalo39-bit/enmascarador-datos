<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Utilización del producto"/>
<%@ include file="_header.jspf" %>
<c:set var="k" value="${stats.kpis}"/>
<div class="page-head">
    <div>
        <h1>Utilización del producto</h1>
        <p>Uso del Enmascarador en los últimos <strong>${stats.days} días</strong> (desde <c:out value="${stats.from}"/>),
            calculado a partir del historial de ejecuciones. Actualizado: <c:out value="${stats.generatedAt}"/>
            (caché de 30 s).</p>
    </div>
    <div class="segmented" role="group" aria-label="Periodo">
        <c:forEach var="p" items="${periods}">
            <a class="btn btn-sm ${p == stats.days ? '' : 'btn-secondary'}" href="${ctx}/uso?dias=${p}">${p} días</a>
        </c:forEach>
    </div>
</div>

<div class="grid grid-4">
    <div class="stat"><div class="label">Ejecuciones</div><div class="value"><fmt:formatNumber value="${k.ejecuciones}"/></div>
        <div class="hint"><fmt:formatNumber value="${k.dryRuns}"/> Dry Run · <fmt:formatNumber value="${k.definitivas}"/> definitivas</div></div>
    <div class="stat"><div class="label">Filas enmascaradas</div><div class="value"><fmt:formatNumber value="${k.filasEnmascaradas}"/></div>
        <div class="hint">en ejecuciones definitivas completadas</div></div>
    <div class="stat"><div class="label">Registros huérfanos</div><div class="value ${k.huerfanos == 0 ? 'text-ok' : 'text-error'}"><fmt:formatNumber value="${k.huerfanos}"/></div>
        <div class="hint">meta: 0 (integridad referencial)</div></div>
    <div class="stat"><div class="label">Rendimiento medio</div><div class="value"><fmt:formatNumber value="${k.filasPorMinuto}"/></div>
        <div class="hint">filas por minuto · meta ≥ 10 000</div></div>
    <div class="stat"><div class="label">Tasa de éxito</div><div class="value"><fmt:formatNumber value="${k.tasaExito}" maxFractionDigits="1"/> %</div>
        <div class="hint"><fmt:formatNumber value="${k.errores}"/> ejecuciones con error</div></div>
    <div class="stat"><div class="label">Usuarios activos</div><div class="value"><fmt:formatNumber value="${k.usuariosActivos}"/></div>
        <div class="hint">con al menos una ejecución</div></div>
    <div class="stat"><div class="label">Peticiones (desde el inicio)</div><div class="value"><fmt:formatNumber value="${telemetry.httpRequests}"/></div>
        <div class="hint">p95 <fmt:formatNumber value="${telemetry.latencyP95Ms}" maxFractionDigits="1"/> ms · <fmt:formatNumber value="${telemetry.apiRequests}"/> a la API</div></div>
    <div class="stat"><div class="label">Inicios de sesión</div><div class="value"><fmt:formatNumber value="${telemetry.loginsOk}"/></div>
        <div class="hint"><fmt:formatNumber value="${telemetry.loginsFailed}"/> fallidos desde el inicio</div></div>
</div>

<div class="card mt">
    <div class="card-head">
        <h2>Ejecuciones por día</h2>
        <div class="legend">
            <span class="legend-item"><span class="swatch swatch-1"></span>Dry Run</span>
            <span class="legend-item"><span class="swatch swatch-2"></span>Definitivas</span>
            <span class="legend-item"><span class="swatch swatch-err"></span>Con error</span>
        </div>
    </div>
    <div class="chart" data-chart="stacked-days" data-series="${fn:escapeXml(byDayJson)}"
         aria-label="Ejecuciones por día en los últimos ${stats.days} días"></div>
</div>

<div class="grid grid-2">
    <div class="card">
        <div class="card-head"><h2>Columnas enmascaradas por técnica</h2></div>
        <div class="chart" data-chart="hbars" data-series="${fn:escapeXml(byTechniqueJson)}" data-value="columnas"
             aria-label="Columnas enmascaradas por familia de técnica"></div>
    </div>
    <div class="card">
        <div class="card-head"><h2>Ejecuciones por motor de origen</h2></div>
        <div class="chart" data-chart="hbars" data-series="${fn:escapeXml(byEngineJson)}" data-value="ejecuciones"
             aria-label="Ejecuciones por motor de base de datos de origen"></div>
    </div>
</div>

<div class="grid grid-2">
    <div class="card">
        <div class="card-head"><h2>Uso por usuario</h2></div>
        <div class="table-wrap">
            <table>
                <thead><tr><th>Usuario</th><th>Rol</th><th class="num">Ejecuciones</th><th class="num">Filas</th><th>Última ejecución</th></tr></thead>
                <tbody>
                <c:forEach var="u" items="${stats.byUser}">
                    <tr>
                        <td><c:out value="${u.username}"/></td>
                        <td><span class="badge"><c:out value="${u.rol}"/></span></td>
                        <td class="num"><fmt:formatNumber value="${u.ejecuciones}"/></td>
                        <td class="num"><fmt:formatNumber value="${u.filas}"/></td>
                        <td class="nowrap"><c:out value="${empty u.ultimaEjecucion ? '—' : u.ultimaEjecucion}"/></td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </div>
    <div class="card">
        <div class="card-head"><h2>Tablas más enmascaradas</h2></div>
        <c:choose>
            <c:when test="${empty stats.topTables}"><div class="empty">Aún no hay tablas procesadas en este periodo.</div></c:when>
            <c:otherwise>
                <div class="table-wrap">
                    <table>
                        <thead><tr><th>Tabla</th><th class="num">Veces</th><th class="num">Filas</th></tr></thead>
                        <tbody>
                        <c:forEach var="t" items="${stats.topTables}">
                            <tr><td><code><c:out value="${t.tabla}"/></code></td>
                                <td class="num"><fmt:formatNumber value="${t.veces}"/></td>
                                <td class="num"><fmt:formatNumber value="${t.filas}"/></td></tr>
                        </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:otherwise>
        </c:choose>
        <h3 class="mt">Perfiles usados</h3>
        <c:choose>
            <c:when test="${empty stats.byProfile}"><p class="muted">Sin ejecuciones en este periodo.</p></c:when>
            <c:otherwise>
                <ul class="plain-list">
                    <c:forEach var="p" items="${stats.byProfile}">
                        <li><c:out value="${p.nombre}"/> <span class="badge">${p.ejecuciones}</span></li>
                    </c:forEach>
                </ul>
            </c:otherwise>
        </c:choose>
    </div>
</div>

<div class="card">
    <div class="card-head">
        <h2>Telemetría del servidor</h2>
        <a class="btn btn-secondary btn-sm" href="${ctx}/metrics">Métricas Prometheus (/metrics)</a>
    </div>
    <div class="grid grid-4">
        <div><div class="muted">Tiempo en línea</div><strong><fmt:formatNumber value="${telemetry.uptimeSeconds / 3600}" maxFractionDigits="1"/> h</strong></div>
        <div><div class="muted">Latencia media / p95</div><strong><fmt:formatNumber value="${telemetry.latencyAvgMs}" maxFractionDigits="1"/> / <fmt:formatNumber value="${telemetry.latencyP95Ms}" maxFractionDigits="1"/> ms</strong></div>
        <div><div class="muted">Respuestas 4xx / 5xx</div><strong>${telemetry.http4xx} / ${telemetry.http5xx}</strong></div>
        <div><div class="muted">Memoria heap</div><strong>${telemetry.heapUsedMb} de ${telemetry.heapMaxMb} MB · ${telemetry.threads} hilos</strong></div>
        <div><div class="muted">Ejecuciones (proceso actual)</div><strong>${telemetry.jobsCompleted} completadas · ${telemetry.jobsFailed} con error</strong></div>
        <div><div class="muted">Dry Run (proceso actual)</div><strong>${telemetry.dryRuns}</strong></div>
        <div><div class="muted">Filas enmascaradas (proceso actual)</div><strong><fmt:formatNumber value="${telemetry.rowsMasked}"/></strong></div>
        <div><div class="muted">Peticiones 2xx / 3xx</div><strong>${telemetry.http2xx} / ${telemetry.http3xx}</strong></div>
    </div>
    <h3 class="mt">Cachés</h3>
    <div class="table-wrap">
        <table>
            <thead><tr><th>Caché</th><th class="num">Entradas</th><th class="num">Aciertos</th><th class="num">Fallos</th><th class="num">Tasa de aciertos</th><th class="num">TTL</th></tr></thead>
            <tbody>
            <c:forEach var="ca" items="${telemetry.caches}">
                <tr><td><code><c:out value="${ca.name}"/></code></td><td class="num">${ca.size}</td><td class="num">${ca.hits}</td>
                    <td class="num">${ca.misses}</td><td class="num">${ca.hitRate} %</td><td class="num">${ca.ttlSeconds} s</td></tr>
            </c:forEach>
            </tbody>
        </table>
    </div>
</div>
<%@ include file="_footer.jspf" %>
