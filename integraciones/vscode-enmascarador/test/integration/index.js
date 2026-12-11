'use strict';

/**
 * Prueba de integración dentro de VS Code (sin dependencias). Se ejecuta con:
 *   code --extensionDevelopmentPath=<carpeta de la extensión> --extensionTestsPath=<esta carpeta>
 * VS Code llama a run(); si la promesa se rechaza, el proceso termina con código distinto de 0.
 */
const assert = require('assert');
const vscode = require('vscode');

const EXPECTED = [
    'enmascarador.configurar', 'enmascarador.cerrarSesion', 'enmascarador.analizar', 'enmascarador.dryRun',
    'enmascarador.enmascarar', 'enmascarador.dashboard', 'enmascarador.historial.refrescar', 'enmascarador.abrirWeb'
];

async function run() {
    const ext = vscode.extensions.getExtension('grupo9-upt-enmascarador.enmascarador-datos');
    assert.ok(ext, 'la extensión está instalada');
    await ext.activate();
    assert.ok(ext.isActive, 'la extensión se activa');

    const commands = await vscode.commands.getCommands(true);
    EXPECTED.forEach((c) => assert.ok(commands.includes(c), 'comando registrado: ' + c));

    const cfg = vscode.workspace.getConfiguration('enmascarador');
    assert.strictEqual(cfg.get('servidor'), 'https://enmascarador-datos-production-d0bbef64.up.railway.app');
    assert.strictEqual(cfg.get('muestraDryRun'), 10);

    // La vista de historial se puede abrir y refrescar sin token (muestra «Configurar la conexión…»)
    await vscode.commands.executeCommand('workbench.view.extension.enmascarador');
    await vscode.commands.executeCommand('enmascarador.historial.refrescar');

    const manifest = ext.packageJSON;
    const menu = manifest.contributes.menus['explorer/context'].map((m) => m.command);
    assert.deepStrictEqual(menu, ['enmascarador.analizar', 'enmascarador.dryRun', 'enmascarador.enmascarar']);
    const msg = 'Integración VS Code: OK (' + EXPECTED.length + ' comandos, vista de historial y menú contextual)';
    console.log(msg);
    if (process.env.ENMASCARADOR_TEST_RESULT) {
        require('fs').writeFileSync(process.env.ENMASCARADOR_TEST_RESULT, msg);
    }
}

module.exports = {run};
