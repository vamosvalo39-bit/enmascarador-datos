package pe.edu.upt.enmascarador.service;

import java.util.List;
import pe.edu.upt.enmascarador.model.MaskingProfile;
import pe.edu.upt.enmascarador.model.Technique;

/**
 * Definición de los perfiles predefinidos (RF006). Se cargan en la BD interna al iniciar la aplicación.
 * Los patrones se evalúan sobre el nombre de columna normalizado (minúsculas, sin tildes, camelCase → snake_case).
 * Las columnas que no coinciden con el perfil usan la detección automática genérica.
 */
public final class MaskingProfiles {

    private MaskingProfiles() {
    }

    public static List<MaskingProfile> defaults() {
        MaskingProfile bancario = new MaskingProfile("BANCARIO", "Bancario / Financiero",
                "Clientes, cuentas, tarjetas y movimientos. Prioriza PCI-DSS: tarjetas con FF1 + Luhn y cuentas con FF1.")
                .rule("tarjeta|card|(^|_)pan($|_)", Technique.FPE_CARD)
                .rule("cuenta|account|(^|_)cci($|_)|iban", Technique.FPE_DIGITS)
                .rule("(^|_)ruc($|_)", Technique.FPE_DIGITS)
                .rule("titular|beneficiario", Technique.SUBST_FULL_NAME)
                .rule("saldo|balance|sueldo|salario|ingreso|limite|linea_credito|deuda", Technique.SHUFFLE)
                .rule("monto|importe|amount", Technique.OBF_NUMBER)
                .rule("fecha_?nac|nacimiento|birth", Technique.OBF_DATE);

        MaskingProfile salud = new MaskingProfile("SALUD", "Salud / Clínico",
                "Pacientes, historias clínicas y atenciones. Oculta diagnósticos y desplaza fechas clínicas.")
                .rule("historia|(^|_)hc($|_)|nro_hc", Technique.FPE_DIGITS)
                .rule("seguro|poliza|(^|_)sis($|_)|afiliacion", Technique.FPE_DIGITS)
                .rule("diagnostico|tratamiento|alergia|antecedente|observacion|sintoma|motivo|receta|indicacion",
                        Technique.SUBST_TEXT)
                .rule("peso|talla|presion|glucosa|temperatura|frecuencia", Technique.OBF_NUMBER)
                .rule("fecha_?nac|nacimiento|birth|fecha_(atencion|consulta|cita|ingreso|alta)", Technique.OBF_DATE)
                .rule("medico|doctor|apoderado|contacto_emergencia", Technique.SUBST_FULL_NAME);

        MaskingProfile retail = new MaskingProfile("RETAIL", "Retail / Comercio",
                "Clientes, pedidos y entregas. Conserva montos aproximados y oculta datos de contacto y envío.")
                .rule("direccion|address|envio|entrega|domicilio", Technique.SUBST_ADDRESS)
                .rule("tarjeta|card", Technique.FPE_CARD)
                .rule("(^|_)ruc($|_)", Technique.FPE_DIGITS)
                .rule("total|monto|precio|subtotal|importe|descuento", Technique.OBF_NUMBER)
                .rule("fecha_?nac|nacimiento|birth", Technique.OBF_DATE)
                .rule("receptor|destinatario|contacto", Technique.SUBST_FULL_NAME);

        return List.of(bancario, salud, retail);
    }
}
