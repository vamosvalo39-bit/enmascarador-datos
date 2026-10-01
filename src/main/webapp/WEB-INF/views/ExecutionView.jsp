<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Ejecutar enmascaramiento"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>4. Ejecutar enmascaramiento definitivo</h1>
        <p>El proceso se ejecuta en segundo plano: lee el origen por bloques, aplica las transformaciones en memoria e inserta
            por lotes (<code>executeBatch</code>) en la BD destino respetando el orden de las claves foráneas. Al final verifica
            que no queden registros huérfanos.</p>
    </div>
</div>

<div class="grid grid-2">
    <div class="card">
        <h2>Resumen</h2>
        <dl class="kv">
            <dt>Origen (solo lectura)</dt><dd><c:out value="${source.description}"/></dd>
            <dt>Perfil</dt><dd><c:out value="${config.profileName != null ? config.profileName : 'Detección automática'}"/></dd>
            <dt>Tablas (orden de carga)</dt><dd><c:forEach var="t" items="${orderedTables}" varStatus="s"><c:out value="${t}"/>${s.last ? '' : ' → '}</c:forEach></dd>
            <dt>Registros a procesar</dt><dd><fmt:formatNumber value="${totalRows}"/></dd>
            <dt>Columnas a enmascarar</dt><dd>${maskedColumns}</dd>
            <dt>Semilla</dt><dd>${saltFromEnv ? 'MASKING_MASTER_SALT (variable de entorno)' : 'Temporal: los resultados no serán reproducibles tras reiniciar'}</dd>
        </dl>
        <c:if test="${not empty warnings}">
            <div class="alert alert-warn mt mb-0"><ul><c:forEach var="w" items="${warnings}"><li><c:out value="${w}"/></li></c:forEach></ul></div>
        </c:if>
    </div>

    <form class="card" method="post" action="${ctx}/ejecutar"
          data-confirm="Se escribirán los datos enmascarados en la BD destino. La BD origen no se modificará. ¿Desea continuar?">
        <input type="hidden" name="_csrf" value="${csrf}">
        <h2>Base de datos destino</h2>
        <label class="check"><input type="radio" name="destType" value="sqlite" checked>
            <span><strong>Nueva BD SQLite descargable</strong><br><small class="muted">Recomendado para la demo: se genera un archivo .db con los datos enmascarados que podrá descargar al terminar.</small></span></label>
        <label class="check mt"><input type="radio" name="destType" value="server">
            <span><strong>Servidor MySQL / PostgreSQL</strong><br><small class="muted">La BD destino debe existir y ser distinta del origen. Las tablas se crean si no existen.</small></span></label>

        <div id="dest-server" class="hidden mt">
            <div class="form-grid">
                <div>
                    <label for="engine">Motor</label>
                    <select id="engine" name="engine" data-port-target="port" data-extra-target="extra">
                        <option value="MYSQL" data-port="3306" data-extra="allowPublicKeyRetrieval=true">MySQL / MariaDB</option>
                        <option value="POSTGRESQL" data-port="5432" data-extra="">PostgreSQL</option>
                    </select>
                </div>
                <div><label for="host">Host</label><input type="text" id="host" name="host" value="localhost" maxlength="255"></div>
                <div><label for="port">Puerto</label><input type="number" id="port" name="port" value="3306" min="1" max="65535"></div>
                <div><label for="database">Base de datos destino</label><input type="text" id="database" name="database" maxlength="64" placeholder="finantech_qa"></div>
                <div><label for="schema">Esquema <small>(PostgreSQL)</small></label><input type="text" id="schema" name="schema" maxlength="64"></div>
                <div><label for="user">Usuario</label><input type="text" id="user" name="user" maxlength="100" autocomplete="off"></div>
                <div><label for="password">Contraseña</label><input type="password" id="password" name="password" maxlength="200" autocomplete="new-password"></div>
                <div><label for="extra">Parámetros JDBC</label><input type="text" id="extra" name="extra" value="allowPublicKeyRetrieval=true" maxlength="300"></div>
            </div>
        </div>

        <h3 class="mt">Opciones</h3>
        <label class="check"><input type="checkbox" name="createTables" checked> Crear en el destino las tablas que no existan (columnas, PK, UNIQUE y FK)</label>
        <label class="check"><input type="checkbox" name="truncate" checked> Vaciar las tablas destino antes de cargar</label>
        <div class="mt">
            <label for="batchSize">Tamaño de lote (registros por executeBatch)</label>
            <input type="number" id="batchSize" name="batchSize" value="1000" min="100" max="5000" step="100">
        </div>
        <label class="check mt"><input type="checkbox" name="confirm" value="si" required>
            Confirmo que los datos enmascarados se volcarán en la BD destino seleccionada.</label>
        <div class="actions mt">
            <button type="submit" class="btn btn-lg">Iniciar enmascaramiento definitivo</button>
            <a href="${ctx}/dryrun" class="btn btn-secondary">← Volver al Dry Run</a>
        </div>
    </form>
</div>
<%@ include file="_footer.jspf" %>
