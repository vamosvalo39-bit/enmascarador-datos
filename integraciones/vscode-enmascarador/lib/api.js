'use strict';

/**
 * Cliente de la API REST v1 del Enmascarador de Datos en BD.
 * No depende de VS Code: lo usan la extensión, la CLI y las pruebas (node --test).
 */

class ApiError extends Error {
    constructor(status, message) {
        super(message);
        this.name = 'ApiError';
        this.status = status;
    }
}

/** Nombre del archivo enmascarado que se guarda junto al original: clientes.db → clientes_enmascarado.db */
function maskedFileName(name) {
    const base = String(name).replace(/\.(db|sqlite3?|db3)$/i, '');
    return base + '_enmascarado.db';
}

/** true si el nombre tiene una extensión de base de datos SQLite reconocida. */
function isSqliteFile(name) {
    return /\.(db|sqlite3?|db3)$/i.test(String(name));
}

function query(params) {
    const parts = Object.keys(params)
        .filter((k) => params[k] !== undefined && params[k] !== null && params[k] !== '')
        .map((k) => encodeURIComponent(k) + '=' + encodeURIComponent(params[k]));
    return parts.length ? '?' + parts.join('&') : '';
}

/**
 * @param {{baseUrl: string, token?: string, fetchImpl?: Function}} options
 */
function createClient(options) {
    const base = String(options.baseUrl || '').trim().replace(/\/+$/, '');
    const token = options.token;
    const fetchImpl = options.fetchImpl || globalThis.fetch;
    if (!/^https?:\/\//i.test(base)) {
        throw new ApiError(0, 'La URL del servidor debe empezar con http:// o https://');
    }

    async function request(method, path, extra) {
        const opts = extra || {};
        const headers = Object.assign({}, opts.headers);
        if (token) {
            headers.Authorization = 'Bearer ' + token;
        }
        let res;
        try {
            res = await fetchImpl(base + '/api/v1' + path, {method, headers, body: opts.body});
        } catch (e) {
            throw new ApiError(0, 'No se pudo conectar con ' + base + ': ' + e.message);
        }
        if (!res.ok) {
            let message = 'HTTP ' + res.status;
            try {
                const data = await res.json();
                if (data && data.error) {
                    message = data.error;
                }
            } catch (e) {
                // la respuesta de error no era JSON
            }
            throw new ApiError(res.status, message);
        }
        return opts.raw ? res : res.json();
    }

    function sqliteBody(bytes) {
        return {body: bytes, headers: {'Content-Type': 'application/octet-stream'}};
    }

    return {
        baseUrl: base,
        salud: () => request('GET', '/salud'),
        yo: () => request('GET', '/yo'),
        perfiles: () => request('GET', '/perfiles'),
        ejecuciones: (limite) => request('GET', '/ejecuciones' + query({limite})),
        uso: (dias) => request('GET', '/uso' + query({dias})),
        telemetria: () => request('GET', '/telemetria'),
        analizar: (bytes, nombre, perfil) =>
            request('POST', '/sqlite/analizar' + query({nombre, perfil}), sqliteBody(bytes)),
        dryRun: (bytes, nombre, opciones) => {
            const o = opciones || {};
            return request('POST', '/sqlite/dryrun' + query({nombre, perfil: o.perfil, limite: o.limite}), sqliteBody(bytes));
        },
        /** Devuelve los bytes de la BD enmascarada y el resumen que el servidor manda en las cabeceras X-Enmascarador-*. */
        enmascarar: async (bytes, nombre, perfil) => {
            const res = await request('POST', '/sqlite/enmascarar' + query({nombre, perfil}),
                Object.assign(sqliteBody(bytes), {raw: true}));
            const h = (k) => res.headers.get('x-enmascarador-' + k);
            const num = (k) => (h(k) === null || h(k) === undefined ? null : Number(h(k)));
            return {
                bytes: Buffer.from(await res.arrayBuffer()),
                nombre: maskedFileName(nombre),
                resumen: {
                    ejecucion: num('ejecucion'),
                    filas: num('filas'),
                    columnas: num('columnas'),
                    huerfanos: num('huerfanos'),
                    duracionMs: num('duracion-ms'),
                    filasPorMinuto: num('filas-por-minuto')
                }
            };
        }
    };
}

module.exports = {createClient, ApiError, maskedFileName, isSqliteFile};
