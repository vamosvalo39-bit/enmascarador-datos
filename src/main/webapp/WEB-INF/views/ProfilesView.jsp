<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Perfiles y técnicas"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>Técnicas y perfiles de enmascaramiento</h1>
        <p>Todas las técnicas, salvo la mezcla, son <strong>deterministas</strong>: el mismo valor original produce siempre el mismo
            valor enmascarado con la misma semilla, lo que conserva las relaciones entre tablas sin guardar tablas de mapeo.</p>
    </div>
</div>

<div class="card">
    <h2>Técnicas disponibles</h2>
    <div class="table-wrap">
        <table>
            <thead><tr><th>Familia</th><th>Técnica</th><th>Código</th><th>Descripción</th><th>Determinista</th></tr></thead>
            <tbody>
            <c:forEach var="t" items="${techniques}">
                <tr>
                    <td><span class="badge badge-primary"><c:out value="${t.family.label}"/></span></td>
                    <td><strong><c:out value="${t.label}"/></strong></td>
                    <td class="mono"><c:out value="${t.name}"/></td>
                    <td><c:out value="${t.description}"/></td>
                    <td>${t.deterministic ? '<span class="badge badge-ok">Sí</span>' : '<span class="badge badge-warn">No (RN04, RN07)</span>'}</td>
                </tr>
            </c:forEach>
            </tbody>
        </table>
    </div>
</div>

<div class="grid grid-3">
    <c:forEach var="p" items="${profiles}">
        <div class="card">
            <h2><c:out value="${p.name}"/></h2>
            <p class="muted"><c:out value="${p.description}"/></p>
            <div class="table-wrap">
                <table>
                    <thead><tr><th>Patrón de columna</th><th>Técnica</th></tr></thead>
                    <tbody>
                    <c:forEach var="r" items="${p.rules}">
                        <tr><td class="mono"><c:out value="${r.pattern}"/></td><td><c:out value="${r.technique.fullLabel}"/></td></tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </div>
    </c:forEach>
</div>
<p class="muted">Las columnas que no coinciden con las reglas del perfil se evalúan con la detección automática genérica.
    Los perfiles se guardan en la BD interna (tablas <code>perfil</code> y <code>perfil_regla</code>).</p>
<%@ include file="_footer.jspf" %>
