<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Simulación Dry Run"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>3. Simulación Dry Run</h1>
        <p>Toma una muestra aleatoria de cada tabla, aplica las técnicas en memoria y muestra los datos <strong>Antes / Después</strong>.
            No se inserta ni modifica ningún registro en ninguna base de datos.</p>
    </div>
</div>

<div class="card">
    <div class="grid grid-3">
        <div><span class="muted">Tablas incluidas</span><br><strong>${fn:length(orderedTables)}</strong> <small class="muted">(orden de carga: <c:forEach var="t" items="${orderedTables}" varStatus="s"><c:out value="${t}"/>${s.last ? '' : ' → '}</c:forEach>)</small></div>
        <div><span class="muted">Registros en el origen</span><br><strong><fmt:formatNumber value="${totalRows}"/></strong></div>
        <div><span class="muted">Columnas a enmascarar</span><br><strong>${maskedColumns}</strong></div>
    </div>
    <c:if test="${hasShuffle}">
        <div class="alert alert-info mt mb-0">RN07: la técnica de <strong>mezcla</strong> necesita todos los registros de la columna, por eso se omite
            en la simulación. Sí se aplica en la ejecución definitiva.</div>
    </c:if>
    <c:if test="${not empty warnings}">
        <div class="alert alert-warn mt mb-0"><ul><c:forEach var="w" items="${warnings}"><li><c:out value="${w}"/></li></c:forEach></ul></div>
    </c:if>
    <form method="post" action="${ctx}/dryrun" class="actions mt" data-busy="Simulando…">
        <input type="hidden" name="_csrf" value="${csrf}">
        <label for="limit" class="mb-0">Registros de muestra por tabla</label>
        <select id="limit" name="limit" class="mb-0" aria-label="Registros de muestra">
            <c:forEach var="n" items="${[10, 20, 50, 100]}">
                <option value="${n}" ${dryRunLimit == n ? 'selected' : ''}>${n}</option>
            </c:forEach>
        </select>
        <button class="btn btn-accent" type="submit">▶ Ejecutar simulación</button>
        <a href="${ctx}/esquema" class="btn btn-secondary">← Ajustar mapeo</a>
        <c:if test="${role == 'ADMIN' && previews != null}"><a href="${ctx}/ejecutar" class="btn">Continuar a ejecución →</a></c:if>
    </form>
</div>

<c:if test="${previews != null}">
    <div class="alert alert-ok">Simulación completada en ${dryRunMillis} ms sobre ${fn:length(previews)} tablas. Las celdas en verde son las que cambiarían.
        Verifique que los correos tengan dominios válidos, que los nombres luzcan humanos y que los DNI tengan 8 dígitos.</div>
    <c:forEach var="p" items="${previews}">
        <c:set var="changed" value="${p.changedMatrix}"/>
        <div class="card">
            <div class="card-head">
                <h2><c:out value="${p.table}"/></h2>
                <span class="badge">${p.sampleSize} de <fmt:formatNumber value="${p.totalRows}"/> registros</span>
            </div>
            <c:forEach var="n" items="${p.notes}"><div class="alert alert-info"><c:out value="${n}"/></div></c:forEach>
            <div class="compare">
                <div>
                    <h4>Datos originales</h4>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><c:forEach var="col" items="${p.columns}"><th><c:out value="${col}"/></th></c:forEach></tr></thead>
                            <tbody>
                            <c:forEach var="row" items="${p.originalRows}">
                                <tr><c:forEach var="v" items="${row}">
                                    <td class="nowrap ${v == null ? 'cell-null' : ''}"><c:out value="${v == null ? 'NULL' : v}"/></td>
                                </c:forEach></tr>
                            </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </div>
                <div>
                    <h4>Datos simulados (enmascarados)</h4>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><c:forEach var="col" items="${p.columns}" varStatus="cs">
                                <th title="${p.techniques[cs.index]}"><c:out value="${col}"/>
                                    <c:if test="${p.techniques[cs.index] != 'COPY'}"><br><span class="badge badge-accent"><c:out value="${p.techniques[cs.index]}"/></span></c:if>
                                </th>
                            </c:forEach></tr></thead>
                            <tbody>
                            <c:forEach var="row" items="${p.maskedRows}" varStatus="rs">
                                <tr><c:forEach var="v" items="${row}" varStatus="cs">
                                    <td class="nowrap ${changed[rs.index][cs.index] ? 'cell-changed' : ''} ${v == null ? 'cell-null' : ''}"><c:out value="${v == null ? 'NULL' : v}"/></td>
                                </c:forEach></tr>
                            </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>
        </div>
    </c:forEach>
</c:if>
<%@ include file="_footer.jspf" %>
