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
<%@ include file="_footer.jspf" %>
