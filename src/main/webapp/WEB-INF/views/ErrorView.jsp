<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="${errorTitle}"/>
<%@ include file="_header.jspf" %>
<div class="card">
    <h1><c:out value="${errorTitle}"/></h1>
    <p><c:out value="${errorMessage}"/></p>
    <a class="btn" href="${ctx}/dashboard">Volver al panel</a>
</div>
<%@ include file="_footer.jspf" %>
