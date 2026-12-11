'use strict';

const vscode = require('vscode');
const crypto = require('crypto');
const path = require('path');
const {createClient, ApiError, maskedFileName, isSqliteFile} = require('./lib/api');
const views = require('./lib/views');

const SECRET_KEY = 'enmascarador.token';
let output;
let statusItem;
let historyProvider;

function config() {
    return vscode.workspace.getConfiguration('enmascarador');
}

async function client(context, interactive) {
    const token = await context.secrets.get(SECRET_KEY);
    if (!token) {
        if (interactive) {
            const pick = await vscode.window.showWarningMessage(
                'Conecte la extensión con su servidor del Enmascarador (URL y token personal).', 'Configurar conexión');
            if (pick) {
                await vscode.commands.executeCommand('enmascarador.configurar');
            }
        }
        return null;
    }
    return createClient({baseUrl: config().get('servidor'), token});
}

function showError(e) {
    const msg = e instanceof ApiError ? e.message : (e && e.message) || String(e);
    output.appendLine('[error] ' + msg);
    if (e instanceof ApiError && e.status === 401) {
        vscode.window.showErrorMessage('Token inválido o revocado. Cree uno nuevo en «Mi cuenta» y vuelva a configurar la conexión.',
            'Configurar conexión').then((p) => p && vscode.commands.executeCommand('enmascarador.configurar'));
        return;
    }
    vscode.window.showErrorMessage('Enmascarador: ' + msg);
}

/** Archivo SQLite sobre el que actuar: el del clic derecho, el abierto o uno elegido en un diálogo. */
async function targetFile(uri) {
    if (uri && uri.fsPath) {
        return uri;
    }
    const active = vscode.window.activeTextEditor && vscode.window.activeTextEditor.document.uri;
    if (active && isSqliteFile(active.fsPath)) {
        return active;
    }
    const picked = await vscode.window.showOpenDialog({
        canSelectMany: false,
        openLabel: 'Usar esta base de datos',
        filters: {'Base de datos SQLite': ['db', 'sqlite', 'sqlite3', 'db3']}
    });
    return picked && picked[0];
}

function panel(context, id, title, html) {
    const p = vscode.window.createWebviewPanel(id, title, vscode.ViewColumn.Active, {enableScripts: false});
    p.iconPath = vscode.Uri.joinPath(context.extensionUri, 'media', 'icon.png');
    p.webview.html = html(crypto.randomBytes(16).toString('base64'), p.webview.cspSource);
    return p;
}

async function updateStatus(context) {
    const api = await client(context, false);
    if (!api) {
        statusItem.text = '$(shield) Enmascarador: sin conectar';
        statusItem.tooltip = 'Configurar la conexión con el servidor del Enmascarador';
        statusItem.command = 'enmascarador.configurar';
        return;
    }
    try {
        const me = await api.yo();
        statusItem.text = '$(shield) ' + me.usuario + ' · ' + me.rol;
        statusItem.tooltip = me.nombre + ' (' + me.rolNombre + ')\n' + api.baseUrl + '\nClic: dashboard de utilización';
        statusItem.command = me.puedeVerHistorial ? 'enmascarador.dashboard' : 'enmascarador.abrirWeb';
        await vscode.commands.executeCommand('setContext', 'enmascarador.puedeEnmascarar', me.puedeEnmascarar);
    } catch (e) {
        statusItem.text = '$(shield) Enmascarador: error de conexión';
        statusItem.tooltip = e.message;
        statusItem.command = 'enmascarador.configurar';
    }
}

// ------------------------------------------------------------------ comandos

async function configurar(context) {
    const url = await vscode.window.showInputBox({
        title: 'Enmascarador: URL del servidor (1/2)',
        value: config().get('servidor'),
        prompt: 'Dirección de la aplicación, por ejemplo https://enmascarador-datos-production-d0bbef64.up.railway.app',
        ignoreFocusOut: true,
        validateInput: (v) => (/^https?:\/\/\S+$/i.test(v.trim()) ? null : 'Debe empezar con http:// o https://')
    });
    if (!url) {
        return;
    }
    const token = await vscode.window.showInputBox({
        title: 'Enmascarador: token personal (2/2)',
        prompt: 'Créelo en la aplicación, en «Mi cuenta» → «Tokens de acceso». Empieza con enm_',
        password: true,
        ignoreFocusOut: true,
        validateInput: (v) => (v.trim().startsWith('enm_') ? null : 'El token empieza con enm_')
    });
    if (!token) {
        return;
    }
    try {
        const me = await createClient({baseUrl: url.trim(), token: token.trim()}).yo();
        await config().update('servidor', url.trim().replace(/\/+$/, ''), vscode.ConfigurationTarget.Global);
        await context.secrets.store(SECRET_KEY, token.trim());
        output.appendLine('Conectado a ' + url.trim() + ' como ' + me.usuario + ' (' + me.rolNombre + ')');
        vscode.window.showInformationMessage('Conectado como ' + me.nombre + ' (' + me.rolNombre + ').');
        await updateStatus(context);
        historyProvider.refresh();
    } catch (e) {
        showError(e);
    }
}

async function cerrarSesion(context) {
    await context.secrets.delete(SECRET_KEY);
    vscode.window.showInformationMessage('Token eliminado de VS Code. Para revocarlo del todo, hágalo también en «Mi cuenta».');
    await updateStatus(context);
    historyProvider.refresh();
}

async function readTarget(uri) {
    const file = await targetFile(uri);
    if (!file) {
        return null;
    }
    const bytes = Buffer.from(await vscode.workspace.fs.readFile(file));
    return {file, bytes, name: path.basename(file.fsPath)};
}

async function analizar(context, uri) {
    const api = await client(context, true);
    const t = api && await readTarget(uri);
    if (!t) {
        return;
    }
    try {
        const data = await vscode.window.withProgress({location: vscode.ProgressLocation.Notification,
            title: 'Detectando columnas sensibles en ' + t.name + '…'}, () => api.analizar(t.bytes, t.name, config().get('perfil')));
        output.appendLine(`Análisis de ${t.name}: ${data.resumen.sensibles} columnas sensibles de ${data.resumen.columnas} en ${data.resumen.tablas} tablas`);
        panel(context, 'enmascarador.analisis', 'Sensibles · ' + t.name, (nonce, csp) => views.analysisHtml(data, nonce, csp));
    } catch (e) {
        showError(e);
    }
}

async function dryRun(context, uri) {
    const api = await client(context, true);
    const t = api && await readTarget(uri);
    if (!t) {
        return;
    }
    try {
        const data = await vscode.window.withProgress({location: vscode.ProgressLocation.Notification,
            title: 'Simulando el enmascaramiento de ' + t.name + '…'},
        () => api.dryRun(t.bytes, t.name, {perfil: config().get('perfil'), limite: config().get('muestraDryRun')}));
        output.appendLine(`Dry Run de ${t.name}: ${data.tablas.length} tablas en ${data.duracionMs} ms`);
        panel(context, 'enmascarador.dryrun', 'Dry Run · ' + t.name, (nonce, csp) => views.dryRunHtml(data, t.name, nonce, csp));
        historyProvider.refresh();
    } catch (e) {
        showError(e);
    }
}

async function enmascarar(context, uri) {
    const api = await client(context, true);
    const t = api && await readTarget(uri);
    if (!t) {
        return;
    }
    const outUri = vscode.Uri.joinPath(vscode.Uri.file(path.dirname(t.file.fsPath)), maskedFileName(t.name));
    const ok = await vscode.window.showWarningMessage(
        `Se generará «${path.basename(outUri.fsPath)}» con los datos enmascarados. El archivo original no se modifica.`,
        {modal: true}, 'Enmascarar');
    if (ok !== 'Enmascarar') {
        return;
    }
    try {
        await vscode.workspace.fs.stat(outUri);
        const replace = await vscode.window.showWarningMessage(`«${path.basename(outUri.fsPath)}» ya existe. ¿Reemplazarlo?`,
            {modal: true}, 'Reemplazar');
        if (replace !== 'Reemplazar') {
            return;
        }
    } catch (e) {
        // no existe: se crea
    }
    try {
        const result = await vscode.window.withProgress({location: vscode.ProgressLocation.Notification,
            title: 'Enmascarando ' + t.name + '…'}, () => api.enmascarar(t.bytes, t.name, config().get('perfil')));
        await vscode.workspace.fs.writeFile(outUri, result.bytes);
        const r = result.resumen;
        const msg = `${t.name} enmascarada: ${r.filas} filas, ${r.columnas} columnas, ${r.huerfanos} huérfanos (ejecución #${r.ejecucion}).`;
        output.appendLine(msg + ' → ' + outUri.fsPath);
        historyProvider.refresh();
        const pick = await vscode.window.showInformationMessage(msg, 'Mostrar en el explorador');
        if (pick) {
            await vscode.commands.executeCommand('revealInExplorer', outUri);
        }
    } catch (e) {
        showError(e);
    }
}

async function dashboard(context) {
    const api = await client(context, true);
    if (!api) {
        return;
    }
    try {
        const [uso, tele] = await Promise.all([api.uso(config().get('diasDashboard')), api.telemetria()]);
        panel(context, 'enmascarador.dashboard', 'Utilización · Enmascarador',
            (nonce, csp) => views.dashboardHtml(uso, tele, api.baseUrl, nonce, csp));
    } catch (e) {
        showError(e);
    }
}

// ------------------------------------------------------------------ vista de historial

class HistoryProvider {
    constructor(context) {
        this.context = context;
        this._emitter = new vscode.EventEmitter();
        this.onDidChangeTreeData = this._emitter.event;
    }

    refresh() {
        this._emitter.fire();
    }

    getTreeItem(item) {
        return item;
    }

    async getChildren() {
        const api = await client(this.context, false);
        if (!api) {
            const item = new vscode.TreeItem('Configurar la conexión…');
            item.command = {command: 'enmascarador.configurar', title: 'Configurar conexión'};
            item.iconPath = new vscode.ThemeIcon('plug');
            return [item];
        }
        try {
            const list = await api.ejecuciones(config().get('limiteHistorial'));
            if (!list.length) {
                return [new vscode.TreeItem('Aún no hay ejecuciones')];
            }
            return list.map((e) => {
                const dry = e.modo === 'DRY_RUN';
                const item = new vscode.TreeItem(`#${e.id} ${dry ? 'Dry Run' : 'Enmascaramiento'} · ${e.estado}`);
                item.description = `${e.filas} filas · ${e.usuario} · ${e.inicio}`;
                item.tooltip = new vscode.MarkdownString(
                    `**Ejecución #${e.id}** (${dry ? 'simulación' : 'definitiva'})\n\n` +
                    `- Origen: ${e.origen}\n- Perfil: ${e.perfil || '—'}\n- Tablas: ${e.tablas} · filas: ${e.filas}\n` +
                    `- Columnas enmascaradas: ${e.columnasEnmascaradas}\n- Huérfanos: ${dry ? '—' : e.huerfanos}\n` +
                    `- Duración: ${e.duracionMs} ms${e.mensaje ? '\n- Mensaje: ' + e.mensaje : ''}`);
                item.iconPath = new vscode.ThemeIcon(e.estado === 'ERROR' ? 'error' : (dry ? 'eye' : 'shield'));
                item.command = {command: 'vscode.open', title: 'Ver detalle',
                    arguments: [vscode.Uri.parse(api.baseUrl + '/historial/detalle?id=' + e.id)]};
                return item;
            });
        } catch (e) {
            const item = new vscode.TreeItem(e.status === 403 ? 'Su rol no puede ver el historial' : 'Error: ' + e.message);
            item.iconPath = new vscode.ThemeIcon('warning');
            return [item];
        }
    }
}

// ------------------------------------------------------------------ activación

function activate(context) {
    output = vscode.window.createOutputChannel('Enmascarador');
    statusItem = vscode.window.createStatusBarItem(vscode.StatusBarAlignment.Left, 50);
    statusItem.show();
    historyProvider = new HistoryProvider(context);

    const reg = (id, fn) => context.subscriptions.push(vscode.commands.registerCommand(id, (...args) => fn(context, ...args)));
    reg('enmascarador.configurar', configurar);
    reg('enmascarador.cerrarSesion', cerrarSesion);
    reg('enmascarador.analizar', analizar);
    reg('enmascarador.dryRun', dryRun);
    reg('enmascarador.enmascarar', enmascarar);
    reg('enmascarador.dashboard', dashboard);
    reg('enmascarador.historial.refrescar', () => historyProvider.refresh());
    reg('enmascarador.abrirWeb', () => vscode.env.openExternal(vscode.Uri.parse(config().get('servidor'))));

    context.subscriptions.push(
        output, statusItem,
        vscode.window.registerTreeDataProvider('enmascarador.historial', historyProvider),
        vscode.workspace.onDidChangeConfiguration((e) => {
            if (e.affectsConfiguration('enmascarador.servidor')) {
                updateStatus(context);
                historyProvider.refresh();
            }
        }),
        context.secrets.onDidChange((e) => e.key === SECRET_KEY && updateStatus(context))
    );
    updateStatus(context);
}

function deactivate() {
    // nada que liberar: VS Code desecha las suscripciones
}

module.exports = {activate, deactivate};
