<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Panel principal"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>Hola, <c:out value="${currentUser.fullName}"/></h1>
        <p>Enmascara bases de datos para entornos de desarrollo, pruebas y capacitación sin exponer información personal
            (Ley N.° 29733). La BD origen se abre siempre en <strong>solo lectura</strong> y los datos se escriben en una BD destino separada.</p>
    </div>
    <span class="badge badge-primary"><c:out value="${currentUser.role.label}"/></span>
</div>

<c:if test="${!saltFromEnv}">
    <div class="alert alert-warn">
        <strong>Semilla temporal en uso.</strong> No se definió la variable de entorno <code>MASKING_MASTER_SALT</code>:
        el enmascaramiento es determinista solo mientras el servidor siga encendido. Defínala antes de usar la herramienta
        en un entorno real (RN02).
    </div>
</c:if>

<div class="grid grid-4">
    <div class="stat"><div class="label">Ejecuciones registradas</div><div class="value"><fmt:formatNumber value="${totalExecutions}"/></div><div class="hint">Dry Run + definitivas</div></div>
    <div class="stat"><div class="label">Ejecuciones definitivas</div><div class="value"><fmt:formatNumber value="${totalDefinitive}"/></div><div class="hint">completadas con éxito</div></div>
    <div class="stat"><div class="label">Registros procesados</div><div class="value"><fmt:formatNumber value="${totalRows}"/></div><div class="hint">en todas las ejecuciones</div></div>
    <div class="stat"><div class="label">Técnicas disponibles</div><div class="value">4</div><div class="hint">sustitución · ofuscación · mezcla · FF1</div></div>
</div>

<c:if test="${role == 'ADMIN' || role == 'DEVELOPER'}">
    <div class="card mt">
        <div class="card-head"><h2>Flujo de trabajo</h2></div>
        <div class="steps">
            <div class="step-card ${source != null ? 'done' : ''}">
                <span class="num">${source != null ? '✓' : '1'}</span>
                <strong>Conectar origen</strong>
                <p>BD demo FinanTech, archivo SQLite (máx. 50 MB) o servidor MySQL / PostgreSQL en solo lectura.</p>
                <a class="btn btn-secondary btn-sm" href="${ctx}/conexion">Configurar</a>
            </div>
            <div class="step-card ${hasRules ? 'done' : ''}">
                <span class="num">${hasRules ? '✓' : '2'}</span>
                <strong>Revisar el mapeo</strong>
                <p>Detección automática de columnas sensibles y perfiles Bancario, Salud o Retail.</p>
                <a class="btn btn-secondary btn-sm" href="${ctx}/esquema">Mapear columnas</a>
            </div>
            <div class="step-card">
                <span class="num">3</span>
                <strong>Simular (Dry Run)</strong>
                <p>Compara Antes / Después sobre una muestra sin escribir en ninguna base de datos.</p>
                <a class="btn btn-secondary btn-sm" href="${ctx}/dryrun">Simular</a>
            </div>
            <div class="step-card">
                <span class="num">4</span>
                <strong>Ejecutar</strong>
                <p>Carga por lotes en la BD destino y verificación de integridad referencial.</p>
                <c:choose>
                    <c:when test="${role == 'ADMIN'}"><a class="btn btn-sm" href="${ctx}/ejecutar">Ejecutar</a></c:when>
                    <c:otherwise><span class="badge">Solo administrador (RN08)</span></c:otherwise>
                </c:choose>
            </div>
        </div>
    </div>
</c:if>

<c:if test="${role == 'AUDITOR'}">
    <div class="card mt">
        <h2>Auditoría de cumplimiento</h2>
        <p>Consulte el historial de ejecuciones, revise los logs de cada proceso y descargue los reportes CSV que
            documentan qué columnas se enmascararon y con qué técnica. Los reportes no contienen datos personales ni la semilla.</p>
        <a class="btn" href="${ctx}/historial">Ir al historial</a>
    </div>
</c:if>

<c:if test="${recent != null}">
    <div class="card">
        <div class="card-head">
            <h2>Últimas ejecuciones</h2>
            <a href="${ctx}/historial" class="btn btn-secondary btn-sm">Ver historial completo</a>
        </div>
        <c:choose>
            <c:when test="${empty recent}"><div class="empty">Aún no hay ejecuciones registradas.</div></c:when>
            <c:otherwise>
                <div class="table-wrap">
                    <table>
                        <thead><tr><th>#</th><th>Fecha</th><th>Usuario</th><th>Modo</th><th>Estado</th><th class="num">Registros</th><th class="num">Huérfanos</th></tr></thead>
                        <tbody>
                        <c:forEach var="e" items="${recent}">
                            <tr>
                                <td><a href="${ctx}/historial/detalle?id=${e.id}">${e.id}</a></td>
                                <td class="nowrap"><c:out value="${e.startedAt}"/></td>
                                <td><c:out value="${e.username}"/></td>
                                <td><c:out value="${e.modeLabel}"/></td>
                                <td><span class="badge ${e.status == 'COMPLETADO' ? 'badge-ok' : 'badge-error'}"><c:out value="${e.status}"/></span></td>
                                <td class="num"><fmt:formatNumber value="${e.rows}"/></td>
                                <td class="num">${e.dryRun ? '—' : e.orphans}</td>
                            </tr>
                        </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:otherwise>
        </c:choose>
    </div>
</c:if>

<div class="card">
    <h2>Roles del sistema</h2>
    <div class="grid grid-3">
        <c:forEach var="r" items="${roles}">
            <div>
                <strong><c:out value="${r.label}"/></strong>
                <p class="muted"><c:out value="${r.description}"/></p>
            </div>
        </c:forEach>
    </div>
</div>
<%@ include file="_footer.jspf" %>
