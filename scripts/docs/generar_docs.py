"""Genera la documentación automática del README.md (workflow docs.yml).

- Diccionario de datos y diagrama entidad-relación (Mermaid) a partir del catálogo de PostgreSQL
  (catalogo.sql ejecutado sobre la BD creada por Liquibase).
- Diagramas de clases (Mermaid) a partir del código fuente Java, uno por paquete.
- Diagramas de componentes y despliegue: imágenes SVG renderizadas desde PlantUML.

Reemplaza el contenido entre <!-- DOCS-AUTO:INICIO --> y <!-- DOCS-AUTO:FIN --> en README.md.

Uso: python generar_docs.py <catalogo.json> <src/main/java> <README.md>
"""
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path

INICIO = "<!-- DOCS-AUTO:INICIO -->"
FIN = "<!-- DOCS-AUTO:FIN -->"


def celda(texto):
    return (texto or "").replace("|", "\\|").replace("\n", " ")


# ---------------------------------------------------------------- base de datos
def diccionario(cat):
    out = ["### Diccionario de datos", "",
           "BD interna `enmascarador_app` (PostgreSQL 16), creada por Liquibase (`liquibase/changelog`).", ""]
    out += ["| Tabla | Descripción | Columnas |", "|---|---|---|"]
    for t in cat["tablas"]:
        out.append(f"| [`{t['nombre']}`](#tabla-{t['nombre']}) | {celda(t['comentario'])} | {len(t['columnas'])} |")
    for t in cat["tablas"]:
        out += ["", f"#### Tabla `{t['nombre']}`", "", celda(t["comentario"]), "",
                "| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |", "|---|---|---|---|---|---|"]
        for c in t["columnas"]:
            clave = " ".join(filter(None, ["PK" if c["pk"] else "", "UQ" if c["uq"] else "",
                                           f"FK → `{c['fk']}`" if c["fk"] else ""]))
            defecto = c["defecto"] or ""
            if defecto.startswith("nextval("):
                defecto = "autoincremental"
            out.append(f"| `{c['nombre']}` | {c['tipo']} | {'Sí' if c['nulo'] else 'No'} | {clave} | "
                       f"{celda(defecto)} | {celda(c['comentario'])} |")
        if t.get("checks"):
            out += ["", "Restricciones: " + "; ".join(f"`{celda(k)}`" for k in t["checks"])]
        if t.get("indices"):
            idx = [re.sub(r"^CREATE (UNIQUE )?INDEX (\w+) ON public\.\w+ USING btree ", r"\2 ", i) for i in t["indices"]]
            out += ["", "Índices: " + "; ".join(f"`{celda(i)}`" for i in idx)]
    if cat.get("vistas"):
        out += ["", "#### Vistas", "", "| Vista | Descripción |", "|---|---|"]
        for v in cat["vistas"]:
            out.append(f"| `{v['nombre']}` | {celda(v['comentario'])} |")
    return out


def tipo_er(tipo):
    return re.sub(r"[^A-Za-z0-9_]", "_", tipo.split("(")[0].replace("character varying", "varchar")
                  .replace("timestamp without time zone", "timestamp"))


def diagrama_er(cat):
    out = ["### Diagrama entidad-relación", "", "```mermaid", "erDiagram"]
    for t in cat["tablas"]:
        out.append(f"    {t['nombre']} {{")
        for c in t["columnas"]:
            claves = ",".join(filter(None, ["PK" if c["pk"] else "", "FK" if c["fk"] else "", "UK" if c["uq"] else ""]))
            out.append(f"        {tipo_er(c['tipo'])} {c['nombre']}{' ' + claves if claves else ''}")
        out.append("    }")
    for t in cat["tablas"]:
        for c in t["columnas"]:
            if c["fk"]:
                destino = c["fk"].split(".")[0]
                out.append(f'    {destino} ||--o{{ {t["nombre"]} : "{c["nombre"]}"')
    # Relación lógica sin FK física (ejecucion.usuario guarda el username)
    nombres = {t["nombre"] for t in cat["tablas"]}
    if {"usuario", "ejecucion"} <= nombres:
        out.append('    usuario ||..o{ ejecucion : "username = usuario"')
    out.append("```")
    return out


# ---------------------------------------------------------------- clases Java
DECL = re.compile(r"^public\s+(?:final\s+|abstract\s+|sealed\s+)*(class|interface|enum|record)\s+(\w+)"
                  r"(?:<[^>{]*>)?(?:\s*\([^)]*\))?(?:\s+extends\s+([\w.<>, ]+?))?(?:\s+implements\s+([\w.<>, ]+?))?\s*\{",
                  re.M)
MIEMBRO = re.compile(r"^    (public|protected|private)\s+((?:static\s+|final\s+|synchronized\s+|abstract\s+)*)"
                     r"([\w.<>\[\], ?]+?)\s+(\w+)\s*(\(|=|;)", re.M)
METODO_INTERFAZ = re.compile(r"^    (?:default\s+)?([\w.<>\[\], ?]+?)\s+(\w+)\s*\(([^)]*)\)", re.M)
VIS = {"public": "+", "protected": "#", "private": "-"}


def tipo_simple(tipo):
    tipo = tipo.strip()
    while re.search(r"<[^<>]*<", tipo):  # genéricos anidados: se conserva solo el exterior
        tipo = re.sub(r"<[^<>]*>", "", tipo, count=1)
    return tipo.replace("<", "~").replace(">", "~").replace(" ", "")


def parsear_java(raiz):
    clases = {}
    for f in sorted(Path(raiz).rglob("*.java")):
        texto = f.read_text(encoding="utf-8")
        m = DECL.search(texto)
        if not m:
            continue
        tipo, nombre, ext, impl = m.groups()
        paquete = re.search(r"^package\s+([\w.]+);", texto, re.M).group(1).split(".")[-1]
        miembros, firmas = [], set()
        for mm in MIEMBRO.finditer(texto):
            vis, mods, t, n, fin = mm.groups()
            if t in ("class", "interface", "enum", "record", "return", "new"):
                continue
            estatico = "$" if "static" in mods else ""
            if fin == "(":
                cierre = texto.find(")", mm.end())
                params = ", ".join(tipo_simple(p.strip().rsplit(" ", 1)[0]) for p in
                                   re.sub(r"@\w+\s*", "", texto[mm.end():cierre]).split(",") if p.strip())
                linea = f"{VIS[vis]}{n}({params}){estatico} {tipo_simple(t)}"
            else:
                if "static" in mods and "final" in mods:
                    continue  # constantes: no aportan al diagrama
                linea = f"{VIS[vis]}{tipo_simple(t)} {n}{estatico}"
            if linea not in firmas:
                firmas.add(linea)
                miembros.append(linea)
        if tipo == "interface":  # en una interfaz los métodos son públicos sin modificador explícito
            for t, n, params in METODO_INTERFAZ.findall(texto):
                params = ", ".join(tipo_simple(p.strip().rsplit(" ", 1)[0]) for p in params.split(",") if p.strip())
                miembros.append(f"+{n}({params}) {tipo_simple(t)}")
        clases[nombre] = {"tipo": tipo, "paquete": paquete, "ext": ext, "impl": impl,
                          "miembros": miembros, "texto": texto}
    return clases


def diagramas_clases(clases):
    out = ["### Diagrama de clases", "",
           f"Generado a partir del código fuente ({len(clases)} clases). Un diagrama por paquete:", ""]
    paquetes = sorted({c["paquete"] for c in clases.values()},
                      key=lambda p: ["model", "masking", "service", "dao", "web", "config"].index(p)
                      if p in ["model", "masking", "service", "dao", "web", "config"] else 99)
    for paq in paquetes:
        nombres = sorted(n for n, c in clases.items() if c["paquete"] == paq)
        out += [f"<details{' open' if paq == 'masking' else ''}><summary><b>{paq}</b> ({len(nombres)} clases)</summary>",
                "", "```mermaid", "classDiagram"]
        for n in nombres:
            c = clases[n]
            out.append(f"    class {n} {{")
            if c["tipo"] in ("interface", "enum", "record"):
                out.append(f"        <<{c['tipo']}>>")
            out += [f"        {m}" for m in c["miembros"][:25]]
            if len(c["miembros"]) > 25:
                out.append(f"        +...({len(c['miembros']) - 25} más)")
            out.append("    }")
        relaciones = set()
        for n in nombres:
            c = clases[n]
            for padre in re.findall(r"\w+", re.sub(r"<[^>]*>", "", c["ext"] or "")):
                if padre in clases:
                    relaciones.add(f"    {padre} <|-- {n}")
            for itf in re.findall(r"\w+", re.sub(r"<[^>]*>", "", c["impl"] or "")):
                if itf in clases:
                    relaciones.add(f"    {itf} <|.. {n}")
            for otro in nombres:
                if otro != n and re.search(rf"^    private\s+(?:final\s+)?[\w<>, ]*\b{otro}\b[\w<>, ]*\s+\w+\s*[;=]",
                                           c["texto"], re.M):
                    relaciones.add(f"    {n} --> {otro}")
        out += sorted(relaciones)
        out += ["```", "", "</details>", ""]
    return out


# ---------------------------------------------------------------- README
def main():
    catalogo, src, readme = sys.argv[1:4]
    cat = json.loads(Path(catalogo).read_text(encoding="utf-8"))
    clases = parsear_java(src)
    ahora = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")

    bloque = [INICIO, "",
              "## Documentación técnica (generada automáticamente)", "",
              f"> Generada por el workflow `docs.yml` el {ahora}. No edite esta sección a mano.", ""]
    bloque += diccionario(cat) + [""] + diagrama_er(cat) + [""] + diagramas_clases(clases)
    bloque += ["### Diagrama de componentes", "", "![Diagrama de componentes](docs/diagramas/svg/componentes.svg)", "",
               "### Diagrama de despliegue", "",
               "![Diagrama de despliegue en Azure](docs/diagramas/svg/despliegue_azure.svg)", "",
               "Otros diagramas UML (casos de uso, secuencia, actividad, paquetes): [`docs/diagramas/svg`](docs/diagramas/svg).",
               "", FIN]

    ruta = Path(readme)
    texto = ruta.read_text(encoding="utf-8")
    nuevo = "\n".join(bloque)
    if INICIO in texto and FIN in texto:
        texto = texto[:texto.index(INICIO)] + nuevo + texto[texto.index(FIN) + len(FIN):]
    else:
        texto = texto.rstrip() + "\n\n" + nuevo + "\n"
    ruta.write_text(texto, encoding="utf-8")
    print(f"README actualizado: {len(cat['tablas'])} tablas, {len(cat.get('vistas') or [])} vistas, {len(clases)} clases")


if __name__ == "__main__":
    main()
