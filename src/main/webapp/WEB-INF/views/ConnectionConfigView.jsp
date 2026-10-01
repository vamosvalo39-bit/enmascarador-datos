<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Conexión origen"/>
<%@ include file="_header.jspf" %>
<div class="page-head">
    <div>
        <h1>1. Base de datos origen</h1>
        <p>La conexión origen se abre siempre en modo <strong>solo lectura</strong> (RN01): ninguna sentencia UPDATE, INSERT,
            DELETE o DROP puede ejecutarse sobre ella. Las credenciales se guardan solo en su sesión, nunca en la BD ni en los logs.</p>
    </div>
</div>

<c:if test="${source != null}">
    <div class="card">
        <div class="card-head">
            <div>
                <h3 class="mb-0">Origen actual</h3>
                <span class="muted"><c:out value="${source.description}"/></span>
            </div>
            <div class="actions">
                <a href="${ctx}/esquema" class="btn">Continuar al mapeo →</a>
                <form method="post" action="${ctx}/conexion" class="mb-0">
                    <input type="hidden" name="_csrf" value="${csrf}">
                    <input type="hidden" name="action" value="clear">
                    <button class="btn btn-secondary" type="submit">Quitar conexión</button>
                </form>
            </div>
        </div>
    </div>
</c:if>

<div class="card" data-tabs>
    <div class="tabs">
        <button type="button" class="tab active" data-target="tab-demo">BD demo FinanTech</button>
        <button type="button" class="tab" data-target="tab-upload">Subir archivo SQLite</button>
        <button type="button" class="tab" data-target="tab-server">MySQL / PostgreSQL</button>
    </div>

    <div class="tab-panel active" id="tab-demo">
        <h3>FinanTech Data Solutions S.A.C. (caso de estudio)</h3>
        <p>Base de datos SQLite de demostración con <strong>8 tablas y ~12 000 registros ficticios</strong>: clientes, cuentas,
            tarjetas, transacciones, empleados, pacientes, atenciones y pedidos. Incluye una clave foránea por clave natural
            (<code>cuentas.cliente_dni → clientes.dni</code>) y DNIs repetidos entre clientes, empleados y pacientes para
            comprobar que el enmascaramiento determinista conserva la integridad referencial.</p>
        <form method="post" action="${ctx}/conexion">
            <input type="hidden" name="_csrf" value="${csrf}">
            <input type="hidden" name="action" value="demo">
            <button class="btn" type="submit">Usar BD demo</button>
        </form>
    </div>

    <div class="tab-panel" id="tab-upload">
        <h3>Archivo SQLite (.db, .sqlite, .sqlite3)</h3>
        <p>Tamaño máximo: <strong>${maxUploadMb} MB</strong>. Se valida la cabecera del archivo y su integridad
            (<code>PRAGMA quick_check</code>). El archivo se guarda en un directorio temporal y se elimina al terminar la
            ejecución o al cerrar la sesión (RN06).</p>
        <form method="post" action="${ctx}/conexion?_csrf=${csrf}" enctype="multipart/form-data" data-busy="Validando…">
            <input type="hidden" name="_csrf" value="${csrf}">
            <input type="hidden" name="action" value="upload">
            <div class="form-grid">
                <div class="full">
                    <label for="archivo">Archivo</label>
                    <input type="file" id="archivo" name="archivo" accept=".db,.sqlite,.sqlite3" required>
                </div>
            </div>
            <button class="btn mt" type="submit">Subir y validar</button>
        </form>
    </div>

    <div class="tab-panel" id="tab-server">
        <h3>Servidor de base de datos</h3>
        <p class="muted">MySQL se conecta con MariaDB Connector/J (LGPL, compatible con la licencia MIT del proyecto).
            Use un usuario con permisos de solo lectura sobre la BD origen.</p>
        <form method="post" action="${ctx}/conexion" data-busy="Conectando…">
            <input type="hidden" name="_csrf" value="${csrf}">
            <div class="form-grid">
                <div>
                    <label for="engine">Motor</label>
                    <select id="engine" name="engine" data-port-target="port" data-extra-target="extra">
                        <option value="MYSQL" data-port="3306" data-extra="allowPublicKeyRetrieval=true">MySQL / MariaDB</option>
                        <option value="POSTGRESQL" data-port="5432" data-extra="">PostgreSQL</option>
                    </select>
                </div>
                <div>
                    <label for="host">Host</label>
                    <input type="text" id="host" name="host" value="localhost" required maxlength="255">
                </div>
                <div>
                    <label for="port">Puerto</label>
                    <input type="number" id="port" name="port" value="3306" min="1" max="65535" required>
                </div>
                <div>
                    <label for="database">Base de datos</label>
                    <input type="text" id="database" name="database" required maxlength="64" placeholder="finantech">
                </div>
                <div>
                    <label for="schema">Esquema <small>(solo PostgreSQL, opcional)</small></label>
                    <input type="text" id="schema" name="schema" maxlength="64" placeholder="public">
                </div>
                <div>
                    <label for="user">Usuario</label>
                    <input type="text" id="user" name="user" required maxlength="100" autocomplete="off">
                </div>
                <div>
                    <label for="password">Contraseña</label>
                    <input type="password" id="password" name="password" maxlength="200" autocomplete="new-password">
                </div>
                <div>
                    <label for="extra">Parámetros JDBC adicionales</label>
                    <input type="text" id="extra" name="extra" value="allowPublicKeyRetrieval=true" maxlength="300">
                    <div class="field-hint">Ej.: <code>sslMode=trust</code> o <code>ssl=true</code></div>
                </div>
            </div>
            <div class="actions mt">
                <button class="btn" type="submit" name="action" value="server">Probar y usar como origen</button>
                <button class="btn btn-secondary" type="submit" name="action" value="test">Solo probar conexión</button>
            </div>
        </form>
    </div>
</div>
<%@ include file="_footer.jspf" %>
