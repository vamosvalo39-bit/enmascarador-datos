<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="es">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Iniciar sesión · Enmascarador de Datos en BD</title>
    <link rel="icon" href="${ctx}/assets/favicon.svg" type="image/svg+xml">
    <link rel="stylesheet" href="${ctx}/assets/app.css">
</head>
<body>
<div class="login-page">
    <section class="login-hero">
        <div class="brand-title"><span class="brand-logo">EM</span> Enmascarador de Datos en BD</div>
        <h1>Datos realistas para desarrollo y pruebas, sin exponer información personal.</h1>
        <p>Transforma datos sensibles de MySQL, PostgreSQL y SQLite en datos ficticios pero funcionalmente equivalentes,
            conservando el formato y la integridad referencial.</p>
        <div class="mask-demo">
            <div><span class="from">Ana Martínez</span> → <span class="to">Clara Díaz</span></div>
            <div><span class="from">ana.martinez@banco.com</span> → <span class="to">clara.diaz.3f9a1c@pruebas.com</span></div>
            <div><span class="from">DNI 12345678</span> → <span class="to">DNI 58203917</span> <small>(FF1, sin colisiones)</small></div>
            <div><span class="from">4557 8801 2345 6787</span> → <span class="to">4557 8893 1027 4412</span> <small>(Luhn válido)</small></div>
        </div>
        <ul>
            <li>Sustitución, ofuscación, mezcla y formato preservado (FF1 · NIST SP 800-38G).</li>
            <li>Determinista con semilla secreta: sin tablas de mapeo y con 0 registros huérfanos.</li>
            <li>Origen en solo lectura, modo Dry Run y reportes CSV para auditoría (Ley N.° 29733).</li>
        </ul>
    </section>
    <section class="login-form-wrap">
        <div class="login-card">
            <c:forEach var="f" items="${flashes}">
                <div class="alert alert-${f.type}"><c:out value="${f.text}"/></div>
            </c:forEach>
            <div class="card">
                <h2>Iniciar sesión</h2>
                <p class="muted">Ingrese con su usuario asignado.</p>
                <form method="post" action="${ctx}/login" autocomplete="on">
                    <input type="hidden" name="_csrf" value="${csrf}">
                    <div class="mt">
                        <label for="username">Usuario</label>
                        <input type="text" id="username" name="username" required maxlength="50" autofocus autocomplete="username">
                    </div>
                    <div class="mt">
                        <label for="password">Contraseña</label>
                        <input type="password" id="password" name="password" required maxlength="128" autocomplete="current-password">
                    </div>
                    <button type="submit" class="btn btn-lg btn-block mt">Ingresar</button>
                </form>
            </div>
            <c:if test="${showDemoUsers}">
                <div class="demo-users">
                    <strong>Usuarios de demostración</strong> (cámbielos en producción):<br>
                    <c:if test="${defaultAdminPassword}">Administrador: <code>admin</code> / <code>Admin#2026</code><br></c:if>
                    Desarrollador: <code>desarrollador</code> / <code>Dev#2026</code><br>
                    Auditor: <code>auditor</code> / <code>Audit#2026</code>
                </div>
            </c:if>
            <p class="demo-users mt">Proyecto del curso Base de Datos II · Universidad Privada de Tacna · 2026<br>
                Jimenez Laura, Carlos Raí · Cutipa Flores, Arturo Sebastian</p>
        </div>
    </section>
</div>
</body>
</html>
