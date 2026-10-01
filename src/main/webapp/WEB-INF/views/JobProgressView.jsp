<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Progreso del enmascaramiento"/>
<%@ include file="_header.jspf" %>
<div id="job" data-job-id="${job.jobId}" data-base="${ctx}"></div>
<div class="page-head">
    <div>
        <h1 id="job-title">Enmascaramiento en curso</h1>
        <p>Trabajo <code><c:out value="${job.jobId}"/></code> · Origen: <c:out value="${job.sourceDescription}"/> · Destino: <c:out value="${job.destinationDescription}"/></p>
    </div>
    <span id="state" class="badge badge-primary"><c:out value="${job.state.label}"/></span>
</div>

<div class="card">
    <div class="card-head">
        <h2 class="mb-0">Avance</h2>
        <strong id="pct">0 %</strong>
    </div>
    <div class="progress"><div class="progress-bar" id="bar"></div></div>
    <div class="grid grid-4 mt">
        <div><span class="muted">Registros</span><br><strong id="rows">0 / 0</strong></div>
        <div><span class="muted">Tabla actual</span><br><strong id="current">—</strong></div>
        <div><span class="muted">Duración</span><br><strong id="duration">0 s</strong></div>
        <div><span class="muted">Registros por minuto</span><br><strong id="rpm">0</strong> <small class="muted">(meta RNF001: 10 000)</small></div>
    </div>
</div>

<div id="result" class="card hidden">
    <h2>Resultado</h2>
    <div id="result-msg" class="alert alert-info"></div>
    <h3>Verificación de integridad referencial en el destino (RNF005)</h3>
    <div class="table-wrap">
        <table>
            <thead><tr><th>Clave foránea</th><th class="num">Registros huérfanos</th><th>Estado</th></tr></thead>
            <tbody id="orphans"></tbody>
        </table>
    </div>
    <div class="actions mt">
        <a id="download" class="btn btn-accent hidden" href="${ctx}/trabajo/descargar?id=${job.jobId}">⬇ Descargar BD enmascarada (.db)</a>
        <a id="report" class="btn hidden" href="#">⬇ Reporte CSV</a>
        <a id="detail" class="btn btn-secondary hidden" href="#">Ver en historial</a>
        <a class="btn btn-secondary" href="${ctx}/dashboard">Volver al panel</a>
    </div>
</div>

<div class="grid grid-2">
    <div class="card">
        <h2>Tablas</h2>
        <div class="table-wrap">
            <table>
                <thead><tr><th>Tabla</th><th class="num">Registros</th><th>Estado</th><th>Columnas enmascaradas</th><th class="num">Tiempo</th></tr></thead>
                <tbody id="tables"><tr><td colspan="5" class="empty">Esperando inicio…</td></tr></tbody>
            </table>
        </div>
    </div>
    <div class="card">
        <h2>Log del proceso</h2>
        <div class="log" id="log"></div>
        <p class="muted mt mb-0"><small>El log nunca incluye valores originales, valores enmascarados ni la semilla secreta.</small></p>
    </div>
</div>
<%@ include file="_footer.jspf" %>
