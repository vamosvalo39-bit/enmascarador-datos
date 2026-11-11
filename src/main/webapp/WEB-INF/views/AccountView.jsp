<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Mi cuenta"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>Mi cuenta</h1>
        <p>Usuario <strong class="mono"><c:out value="${currentUser.username}"/></strong> · <c:out value="${currentUser.role.label}"/>.
            La sesión expira tras 30 minutos de inactividad.</p>
    </div>
</div>
<form class="card" method="post" action="${ctx}/cuenta">
    <input type="hidden" name="_csrf" value="${csrf}">
    <h2>Cambiar contraseña</h2>
    <div class="form-grid">
        <div class="full"><label for="current">Contraseña actual</label><input type="password" id="current" name="current" required autocomplete="current-password" maxlength="128"></div>
        <div><label for="password">Nueva contraseña</label><input type="password" id="password" name="password" required minlength="8" maxlength="128" autocomplete="new-password"></div>
        <div><label for="confirm">Confirmar nueva contraseña</label><input type="password" id="confirm" name="confirm" required minlength="8" maxlength="128" autocomplete="new-password"></div>
    </div>
    <p class="field-hint">Mínimo 8 caracteres, combinando letras y números. Se almacena como hash Argon2.</p>
    <button type="submit" class="btn">Actualizar contraseña</button>
</form>

<div class="card" id="tokens">
    <h2>Tokens de acceso para integraciones</h2>
    <p>Permiten usar el Enmascarador desde la <strong>extensión de Visual Studio Code</strong>, la <strong>CLI</strong> y
        agentes de IA (skill de Claude Code) con su usuario y su rol (<c:out value="${currentUser.role.label}"/>).
        El token se muestra una sola vez; en el servidor solo se guarda su hash SHA-256.</p>

    <c:if test="${newToken != null}">
        <div class="alert alert-ok">
            <strong>Copie este token ahora: no se volverá a mostrar.</strong>
            <pre class="token-box"><c:out value="${newToken}"/></pre>
            En VS Code: <em>Enmascarador: Configurar conexión</em> → URL <code><c:out value="${apiBase}"/></code> y este token.
        </div>
    </c:if>

    <form method="post" action="${ctx}/cuenta" class="inline-form">
        <input type="hidden" name="_csrf" value="${csrf}">
        <input type="hidden" name="action" value="token-create">
        <label for="tokenName">Nombre del token</label>
        <input type="text" id="tokenName" name="tokenName" required maxlength="80" placeholder="Por ejemplo: VS Code laptop">
        <button type="submit" class="btn">Crear token</button>
    </form>

    <c:choose>
        <c:when test="${empty tokens}"><div class="empty">Aún no tiene tokens.</div></c:when>
        <c:otherwise>
            <div class="table-wrap mt">
                <table>
                    <thead><tr><th>Nombre</th><th>Token</th><th>Creado</th><th>Último uso</th><th></th></tr></thead>
                    <tbody>
                    <c:forEach var="t" items="${tokens}">
                        <tr>
                            <td><c:out value="${t.name}"/></td>
                            <td><code><c:out value="${t.prefix}"/>…</code></td>
                            <td class="nowrap"><c:out value="${t.createdAt}"/></td>
                            <td class="nowrap"><c:out value="${empty t.lastUsedAt ? 'Nunca' : t.lastUsedAt}"/></td>
                            <td class="right">
                                <form method="post" action="${ctx}/cuenta" class="mb-0">
                                    <input type="hidden" name="_csrf" value="${csrf}">
                                    <input type="hidden" name="action" value="token-revoke">
                                    <input type="hidden" name="id" value="${t.id}">
                                    <button type="submit" class="btn btn-secondary btn-sm">Revocar</button>
                                </form>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>
</div>
<%@ include file="_footer.jspf" %>
