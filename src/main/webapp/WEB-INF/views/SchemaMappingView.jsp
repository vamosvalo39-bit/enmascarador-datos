<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Mapeo de columnas"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>2. Mapeo de columnas sensibles</h1>
        <p>El sistema leyó el esquema con <code>DatabaseMetaData</code> y sugirió una técnica para cada columna según su nombre,
            su tipo y una muestra de sus valores. Ajuste las técnicas, elija las tablas a incluir y guarde la configuración.</p>
    </div>
</div>

<div class="grid grid-4">
    <div class="stat"><div class="label">Motor</div><div class="value mono"><c:out value="${schema.engine.label}"/></div><div class="hint"><c:out value="${schema.productName}"/></div></div>
    <div class="stat"><div class="label">Tablas</div><div class="value">${fn:length(schema.tables)}</div><div class="hint">${fn:length(selectedTables)} seleccionadas</div></div>
    <div class="stat"><div class="label">Registros</div><div class="value"><fmt:formatNumber value="${schema.totalRows}"/></div><div class="hint">en el origen</div></div>
    <div class="stat"><div class="label">Columnas a enmascarar</div><div class="value">${maskedCount}</div><div class="hint">${fn:length(schema.allForeignKeys)} claves foráneas detectadas</div></div>
</div>

<div class="card mt">
    <div class="card-head">
        <div>
            <h3 class="mb-0">Perfiles predefinidos (RF006)</h3>
            <span class="muted">Aplican reglas específicas del rubro sobre la detección automática.
                Perfil actual: <strong><c:out value="${appliedProfile != null ? appliedProfile : 'Detección automática'}"/></strong></span>
        </div>
        <div class="actions">
            <c:forEach var="p" items="${profiles}">
                <form method="post" action="${ctx}/esquema" class="mb-0">
                    <input type="hidden" name="_csrf" value="${csrf}">
                    <input type="hidden" name="action" value="profile">
                    <input type="hidden" name="profile" value="${p.code}">
                    <button class="btn btn-secondary btn-sm" type="submit" title="${fn:escapeXml(p.description)}"><c:out value="${p.name}"/></button>
                </form>
            </c:forEach>
            <form method="post" action="${ctx}/esquema" class="mb-0">
                <input type="hidden" name="_csrf" value="${csrf}">
                <input type="hidden" name="action" value="profile">
                <input type="hidden" name="profile" value="">
                <button class="btn btn-secondary btn-sm" type="submit">Detección automática</button>
            </form>
            <form method="post" action="${ctx}/esquema" class="mb-0">
                <input type="hidden" name="_csrf" value="${csrf}">
                <input type="hidden" name="action" value="reinspect">
                <button class="btn btn-secondary btn-sm" type="submit">↻ Volver a inspeccionar</button>
            </form>
        </div>
    </div>
</div>

<c:if test="${not empty validation.errors}">
    <div class="alert alert-error"><strong>Errores que bloquean la ejecución:</strong>
        <ul><c:forEach var="m" items="${validation.errors}"><li><c:out value="${m}"/></li></c:forEach></ul>
    </div>
</c:if>
<c:if test="${not empty validation.warnings or not empty schema.warnings}">
    <div class="alert alert-warn"><strong>Advertencias:</strong>
        <ul>
            <c:forEach var="m" items="${validation.warnings}"><li><c:out value="${m}"/></li></c:forEach>
            <c:forEach var="m" items="${schema.warnings}"><li><c:out value="${m}"/></li></c:forEach>
        </ul>
    </div>
</c:if>

<form method="post" action="${ctx}/esquema">
    <input type="hidden" name="_csrf" value="${csrf}">
    <input type="hidden" name="action" value="save">
    <div class="actions mb-0">
        <button type="button" class="btn btn-secondary btn-sm" data-toggle-all>Marcar / desmarcar todas</button>
        <button type="button" class="btn btn-secondary btn-sm" data-expand="open">Expandir</button>
        <button type="button" class="btn btn-secondary btn-sm" data-expand="close">Contraer</button>
        <label class="check mb-0"><input type="checkbox" id="only-sensitive"> Mostrar solo columnas enmascaradas</label>
    </div>
    <div class="mt"></div>

    <c:forEach var="t" items="${schema.tableList}" varStatus="ti">
        <details class="table-block" open>
            <summary>
                <input type="checkbox" name="tabla" value="${ti.index}" ${selectedTables.contains(t.name) ? 'checked' : ''} aria-label="Incluir tabla">
                <span class="tname"><c:out value="${t.name}"/></span>
                <span class="badge"><fmt:formatNumber value="${t.rowCount}"/> registros</span>
                <c:forEach var="fk" items="${t.foreignKeys}">
                    <span class="badge badge-fk">FK <c:out value="${fk.column}"/> → <c:out value="${fk.refTable}"/>.<c:out value="${fk.refColumn}"/></span>
                </c:forEach>
                <c:if test="${!t.hasPrimaryKey()}"><span class="badge badge-warn">Sin PK</span></c:if>
            </summary>
            <div class="inner table-wrap">
                <table>
                    <thead><tr><th>Columna</th><th>Tipo</th><th>Restricciones</th><th>Técnica de enmascaramiento</th><th>Motivo de la sugerencia</th></tr></thead>
                    <tbody>
                    <c:forEach var="col" items="${t.columns}" varStatus="ci">
                        <c:set var="rule" value="${rules[t.name.concat('.').concat(col.name)]}"/>
                        <tr>
                            <td><strong class="mono"><c:out value="${col.name}"/></strong></td>
                            <td class="mono"><c:out value="${col.typeLabel}"/></td>
                            <td>
                                <c:if test="${col.primaryKey}"><span class="badge badge-pk">PK</span></c:if>
                                <c:if test="${col.autoIncrement}"><span class="badge badge-pk">AUTO</span></c:if>
                                <c:if test="${col.unique}"><span class="badge badge-uq">UNIQUE</span></c:if>
                                <c:if test="${col.foreignKey}"><span class="badge badge-fk">FK</span></c:if>
                                <c:if test="${col.referencedByOthers}"><span class="badge badge-fk">Referenciada</span></c:if>
                                <c:if test="${!col.nullable}"><span class="badge">NOT NULL</span></c:if>
                            </td>
                            <td>
                                <select name="r_${ti.index}_${ci.index}" class="technique-select" aria-label="Técnica para ${fn:escapeXml(col.name)}">
                                    <c:forEach var="fam" items="${families}">
                                        <optgroup label="${fam.label}">
                                            <c:forEach var="tech" items="${techniques}">
                                                <c:if test="${tech.family == fam}">
                                                    <option value="${tech.name}" ${rule.technique == tech ? 'selected' : ''} title="${fn:escapeXml(tech.description)}"><c:out value="${tech.label}"/></option>
                                                </c:if>
                                            </c:forEach>
                                        </optgroup>
                                    </c:forEach>
                                </select>
                            </td>
                            <td class="reason">
                                <span class="badge ${rule.source == 'AUTO' ? 'badge-accent' : rule.source == 'PROFILE' ? 'badge-primary' : rule.source == 'PROPAGATED' ? 'badge-fk' : ''}"><c:out value="${rule.source.label}"/></span>
                                <c:out value="${rule.reason}"/>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </details>
    </c:forEach>

    <div class="sticky-bar">
        <span class="muted">Las FK reciben automáticamente la misma técnica que la columna que referencian (integridad referencial).</span>
        <div class="actions">
            <button type="submit" class="btn">Guardar configuración de mapeo</button>
            <button type="submit" class="btn btn-accent" name="next" value="dryrun">Guardar e ir a Dry Run →</button>
        </div>
    </div>
</form>
<%@ include file="_footer.jspf" %>
