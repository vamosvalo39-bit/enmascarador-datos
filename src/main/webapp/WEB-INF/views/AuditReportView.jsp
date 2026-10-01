<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Historial y reportes"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>Historial de ejecuciones y reportes</h1>
        <p>Registro de auditoría de cada simulación y ejecución definitiva: quién la realizó, cuándo, sobre qué tablas, con qué
            técnicas y con qué resultado. Los reportes CSV se generan bajo demanda y no contienen datos personales ni la semilla.</p>
    </div>
    <c:url var="csvUrl" value="/reportes/historial.csv">
        <c:param name="usuario" value="${fUser}"/><c:param name="modo" value="${fMode}"/><c:param name="estado" value="${fStatus}"/>
    </c:url>
    <a class="btn" href="${fn:escapeXml(csvUrl)}">⬇ Exportar historial CSV</a>
</div>

<form class="card actions" method="get" action="${ctx}/historial">
    <div>
        <label for="usuario">Usuario</label>
        <input type="text" id="usuario" name="usuario" value="${fn:escapeXml(fUser)}" maxlength="50">
    </div>
    <div>
        <label for="modo">Modo</label>
        <select id="modo" name="modo">
            <option value="">Todos</option>
            <option value="EJECUCION" ${fMode == 'EJECUCION' ? 'selected' : ''}>Ejecución definitiva</option>
            <option value="DRY_RUN" ${fMode == 'DRY_RUN' ? 'selected' : ''}>Dry Run</option>
        </select>
    </div>
    <div>
        <label for="estado">Estado</label>
        <select id="estado" name="estado">
            <option value="">Todos</option>
            <option value="COMPLETADO" ${fStatus == 'COMPLETADO' ? 'selected' : ''}>Completado</option>
            <option value="ERROR" ${fStatus == 'ERROR' ? 'selected' : ''}>Error</option>
        </select>
    </div>
    <div><label>&nbsp;</label><button class="btn" type="submit">Filtrar</button></div>
</form>

<div class="card">
    <c:choose>
        <c:when test="${empty executions}"><div class="empty">No hay ejecuciones que coincidan con el filtro.</div></c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table>
                    <thead><tr><th>#</th><th>Inicio</th><th>Usuario</th><th>Modo</th><th>Estado</th><th>Origen</th><th>Destino</th>
                        <th class="num">Tablas</th><th class="num">Registros</th><th class="num">Columnas</th><th class="num">Huérfanos</th><th class="num">Duración</th><th></th></tr></thead>
                    <tbody>
                    <c:forEach var="e" items="${executions}">
                        <tr>
                            <td><a href="${ctx}/historial/detalle?id=${e.id}">${e.id}</a></td>
                            <td class="nowrap"><c:out value="${e.startedAt}"/></td>
                            <td><c:out value="${e.username}"/></td>
                            <td><span class="badge ${e.dryRun ? '' : 'badge-primary'}"><c:out value="${e.modeLabel}"/></span></td>
                            <td><span class="badge ${e.status == 'COMPLETADO' ? 'badge-ok' : 'badge-error'}"><c:out value="${e.status}"/></span></td>
                            <td><c:out value="${e.source}"/></td>
                            <td><c:out value="${e.destination}"/></td>
                            <td class="num">${e.tables}</td>
                            <td class="num"><fmt:formatNumber value="${e.rows}"/></td>
                            <td class="num">${e.maskedColumns}</td>
                            <td class="num">${e.dryRun ? '—' : e.orphans}</td>
                            <td class="num nowrap"><fmt:formatNumber value="${e.durationMillis / 1000}" maxFractionDigits="1"/> s</td>
                            <td class="nowrap"><a class="btn btn-secondary btn-sm" href="${ctx}/reportes/csv?id=${e.id}">CSV</a></td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>
</div>
<%@ include file="_footer.jspf" %>
