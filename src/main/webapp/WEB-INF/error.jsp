<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" isErrorPage="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="code" value="${requestScope['jakarta.servlet.error.status_code']}"/>
<!DOCTYPE html>
<html lang="es">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Error · Enmascarador de Datos en BD</title>
    <link rel="stylesheet" href="${ctx}/assets/app.css">
</head>
<body>
<div class="login-form-wrap">
    <div class="login-card">
        <div class="card">
            <c:choose>
                <c:when test="${code == 404}">
                    <h1>Página no encontrada</h1>
                    <p class="muted">La dirección solicitada no existe.</p>
                </c:when>
                <c:otherwise>
                    <h1>Ocurrió un error</h1>
                    <p class="muted">No se pudo completar la operación. El detalle quedó registrado en el log del servidor.</p>
                </c:otherwise>
            </c:choose>
            <a class="btn" href="${ctx}/dashboard">Volver al inicio</a>
        </div>
    </div>
</div>
</body>
</html>
