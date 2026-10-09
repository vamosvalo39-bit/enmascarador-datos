"""Reporte de costos de la infraestructura en Railway (Infracost no soporta Railway).

Lee los servicios y volúmenes declarados en infra/main.tf, los precios y el consumo estimado de infra/costos.json,
y genera el reporte en Markdown (resumen del workflow) y JSON.

Uso: python railway_costos.py <infra/main.tf> <infra/costos.json> <salida.md> <salida.json>
"""
import json
import re
import sys
from pathlib import Path


def servicios_terraform(main_tf):
    """Devuelve {nombre_servicio: tiene_volumen} a partir de los recursos railway_service."""
    texto = Path(main_tf).read_text(encoding="utf-8")
    servicios = {}
    for bloque in re.findall(r'resource\s+"railway_service"\s+"\w+"\s*\{(.*?)\n\}', texto, re.S):
        nombre = re.search(r'^\s*name\s*=\s*"([^"]+)"', bloque, re.M).group(1)
        servicios[nombre] = "volume" in bloque
    return servicios


def usd(valor):
    return f"USD {valor:,.2f}"


def main():
    main_tf, costos_json, salida_md, salida_json = sys.argv[1:5]
    cfg = json.loads(Path(costos_json).read_text(encoding="utf-8"))
    precios, consumo = cfg["precios"], cfg["consumo_estimado"]
    servicios = servicios_terraform(main_tf)

    faltan = set(servicios) - set(consumo["servicios"])
    if faltan:
        sys.exit(f"Falta el consumo estimado de: {', '.join(sorted(faltan))} (infra/costos.json)")

    filas, total = [], 0.0
    for nombre in sorted(servicios):
        c = consumo["servicios"][nombre]
        cpu = c["vcpu"] * precios["vcpu_mes"]
        ram = c["ram_gb"] * precios["ram_gb_mes"]
        total += cpu + ram
        filas.append({"recurso": f"Servicio {nombre}", "detalle": f"{c['vcpu']} vCPU · {c['ram_gb']} GB RAM",
                      "costo": round(cpu + ram, 2)})
    volumenes = sum(1 for v in servicios.values() if v)
    vol = consumo["volumen_gb"] * volumenes * precios["volumen_gb_mes"]
    egreso = consumo["egreso_gb"] * precios["egreso_gb"]
    total += vol + egreso
    filas.append({"recurso": f"Volumen ({volumenes})", "detalle": f"{consumo['volumen_gb']} GB c/u", "costo": round(vol, 2)})
    filas.append({"recurso": "Tráfico de salida", "detalle": f"{consumo['egreso_gb']} GB/mes", "costo": round(egreso, 2)})

    plan = cfg["planes"][cfg["plan"]]
    a_pagar = plan["cuota_mes"] + max(0.0, total - plan["consumo_incluido"])

    md = [
        "## 💰 Reporte de costos (Railway)",
        "",
        f"Precios de lista de Railway ({cfg['fuente']}, consultado {cfg['consultado']}). "
        "Infracost no soporta Railway: el costo se calcula con los recursos de `infra/main.tf` "
        "y el consumo estimado de `infra/costos.json`.",
        "",
        "| Recurso | Consumo estimado | Costo mensual |",
        "|---|---|---|",
    ]
    md += [f"| {f['recurso']} | {f['detalle']} | {usd(f['costo'])} |" for f in filas]
    md += [
        f"| **Consumo total** | | **{usd(total)}** |",
        "",
        f"| Plan {cfg['plan']} | Valor |",
        "|---|---|",
        f"| Cuota mensual | {usd(plan['cuota_mes'])} (incluye {usd(plan['consumo_incluido'])} de consumo) |",
        f"| **Pago mensual estimado** | **{usd(a_pagar)}** |",
        f"| **Pago anual estimado** | **{usd(a_pagar * 12)}** |",
        "",
        f"Precios unitarios: vCPU {usd(precios['vcpu_mes'])}/mes · RAM {usd(precios['ram_gb_mes'])}/GB/mes · "
        f"volumen {usd(precios['volumen_gb_mes'])}/GB/mes · salida {usd(precios['egreso_gb'])}/GB.",
    ]
    Path(salida_md).write_text("\n".join(md) + "\n", encoding="utf-8")
    Path(salida_json).write_text(json.dumps({
        "recursos": filas, "consumo_total_mes": round(total, 2), "plan": cfg["plan"],
        "pago_mes": round(a_pagar, 2), "pago_anual": round(a_pagar * 12, 2), "fuente": cfg["fuente"],
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print("\n".join(md))


if __name__ == "__main__":
    main()
