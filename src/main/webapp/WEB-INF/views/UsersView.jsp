<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Usuarios"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>Usuarios y roles</h1>
        <p>Control de acceso basado en roles (RF002). Las contraseñas se guardan como hash Argon2 y nunca se muestran.</p>
    </div>
</div>

<div class="card">
    <div class="table-wrap">
        <table>
            <thead><tr><th>Usuario</th><th>Nombre</th><th>Rol y estado</th><th>Último acceso</th><th>Restablecer contraseña</th></tr></thead>
            <tbody>
            <c:forEach var="u" items="${users}">
                <tr>
                    <td><strong class="mono"><c:out value="${u.username}"/></strong><br><small class="muted">desde <c:out value="${u.createdAt}"/></small></td>
                    <td><c:out value="${u.fullName}"/></td>
                    <td>
                        <form method="post" action="${ctx}/usuarios" class="actions mb-0">
                            <input type="hidden" name="_csrf" value="${csrf}">
                            <input type="hidden" name="action" value="update">
                            <input type="hidden" name="id" value="${u.id}">
                            <select name="role" aria-label="Rol">
                                <c:forEach var="r" items="${roles}">
                                    <option value="${r.name}" ${u.role == r ? 'selected' : ''}><c:out value="${r.label}"/></option>
                                </c:forEach>
                            </select>
                            <label class="check mb-0"><input type="checkbox" name="active" ${u.active ? 'checked' : ''}> Activo</label>
                            <button type="submit" class="btn btn-secondary btn-sm">Guardar</button>
                        </form>
                    </td>
                    <td class="nowrap"><c:out value="${u.lastLogin != null ? u.lastLogin : 'Nunca'}"/></td>
                    <td>
                        <form method="post" action="${ctx}/usuarios" class="actions mb-0">
                            <input type="hidden" name="_csrf" value="${csrf}">
                            <input type="hidden" name="action" value="reset">
                            <input type="hidden" name="id" value="${u.id}">
                            <input type="password" name="password" placeholder="Nueva contraseña" minlength="8" maxlength="128" required autocomplete="new-password" aria-label="Nueva contraseña">
                            <button type="submit" class="btn btn-secondary btn-sm">Restablecer</button>
                        </form>
                    </td>
                </tr>
            </c:forEach>
            </tbody>
        </table>
    </div>
</div>

<form class="card" method="post" action="${ctx}/usuarios">
    <input type="hidden" name="_csrf" value="${csrf}">
    <input type="hidden" name="action" value="create">
    <h2>Nuevo usuario</h2>
    <div class="form-grid">
        <div><label for="username">Usuario</label><input type="text" id="username" name="username" required pattern="[a-zA-Z0-9._-]{3,50}" maxlength="50"></div>
        <div><label for="fullName">Nombre completo</label><input type="text" id="fullName" name="fullName" required maxlength="120"></div>
        <div>
            <label for="role">Rol</label>
            <select id="role" name="role">
                <c:forEach var="r" items="${roles}"><option value="${r.name}"><c:out value="${r.label}"/></option></c:forEach>
            </select>
        </div>
        <div>
            <label for="password">Contraseña inicial</label>
            <input type="password" id="password" name="password" required minlength="8" maxlength="128" autocomplete="new-password">
            <div class="field-hint">Mínimo 8 caracteres, con letras y números.</div>
        </div>
    </div>
    <button type="submit" class="btn mt">Crear usuario</button>
</form>
<%@ include file="_footer.jspf" %>
