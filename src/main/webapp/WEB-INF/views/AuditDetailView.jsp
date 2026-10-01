<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Detalle de ejecución"/>
<%@ include file="_header.jspf" %>
<c:set var="e" value="${execution}"/>
<div class="page-head">
    <div>
        <h1>Ejecución #${e.id}</h1>
        <p><c:out value="${e.modeLabel}"/> realizada por <strong><c:out value="${e.username}"/></strong> el <c:out value="${e.startedAt}"/>.</p>
    </div>
    <div class="actions">
        <a class="btn" href="${ctx}/reportes/csv?id=${e.id}">⬇ Reporte CSV</a>
        <a class="btn btn-secondary" href="${ctx}/historial">← Historial</a>
    </div>
</div>

<div class="grid grid-2">
    <div class="card">
        <h2>Datos generales</h2>
        <dl class="kv">
            <dt>Estado</dt><dd><span class="badge ${e.status == 'COMPLETADO' ? 'badge-ok' : 'badge-error'}"><c:out value="${e.status}"/></span></dd>
            <dt>Inicio / fin</dt><dd><c:out value="${e.startedAt}"/> — <c:out value="${e.finishedAt}"/></dd>
            <dt>Duración</dt><dd><fmt:formatNumber value="${e.durationMillis}"/> ms</dd>
            <dt>Origen</dt><dd><c:out value="${e.source}"/></dd>
            <dt>Destino</dt><dd><c:out value="${e.destination}"/></dd>
            <dt>Perfil</dt><dd><c:out value="${e.profile != null ? e.profile : 'Detección automática'}"/></dd>
            <c:if test="${e.message != null}"><dt>Mensaje</dt><dd><c:out value="${e.message}"/></dd></c:if>
        </dl>
    </div>
    <div class="card">
        <h2>Indicadores</h2>
        <div class="grid grid-2">
            <div class="stat"><div class="label">Registros</div><div class="value"><fmt:formatNumber value="${e.rows}"/></div><div class="hint">${e.dryRun ? 'de muestra' : 'procesados'}</div></div>
            <div class="stat"><div class="label">Columnas enmascaradas</div><div class="value">${e.maskedColumns}</div><div class="hint">en ${e.tables} tablas</div></div>
            <c:if test="${!e.dryRun}">
                <div class="stat"><div class="label">Registros / minuto</div><div class="value"><fmt:formatNumber value="${e.rowsPerMinute}"/></div><div class="hint">meta RNF001: 10 000</div></div>
                <div class="stat"><div class="label">Registros huérfanos</div><div class="value">${e.orphans}</div><div class="hint">meta RNF005: 0</div></div>
            </c:if>
        </div>
    </div>
</div>

<c:if test="${not empty e.details}">
    <div class="card">
        <h2>Detalle por tabla</h2>
        <div class="table-wrap">
            <table>
                <thead><tr><th>Tabla</th><th class="num">Registros</th><th>Columnas enmascaradas (columna:técnica)</th><th>Estado</th><th class="num">Tiempo</th></tr></thead>
                <tbody>
                <c:forEach var="d" items="${e.details}">
                    <tr>
                        <td><strong><c:out value="${d.table}"/></strong></td>
                        <td class="num"><fmt:formatNumber value="${d.rows}"/></td>
                        <td class="mono"><c:out value="${empty d.columns ? '—' : d.columns}"/></td>
                        <td><span class="badge ${d.status == 'OK' ? 'badge-ok' : 'badge-warn'}"><c:out value="${d.status}"/></span></td>
                        <td class="num"><fmt:formatNumber value="${d.millis}"/> ms</td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </div>
</c:if>

<c:if test="${not empty e.logLines}">
    <div class="card">
        <h2>Log del proceso</h2>
        <div class="log"><c:forEach var="l" items="${e.logLines}"><div class="${fn:contains(l, '[ERROR]') ? 'l-error' : fn:contains(l, '[WARN]') ? 'l-warn' : ''}"><c:out value="${l}"/></div></c:forEach></div>
    </div>
</c:if>
<%@ include file="_footer.jspf" %>
