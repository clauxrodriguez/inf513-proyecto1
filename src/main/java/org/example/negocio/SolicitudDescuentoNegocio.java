package org.example.negocio;

import org.example.dato.SolicitudDescuentoDato;
import org.example.dato.TramiteDato;
import org.example.dato.enums.EstadoFinanciamiento;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.enums.RegimenCarrera;
import org.example.dato.entity.SolicitudDescuento;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Map;

// CU3 - RF-02 / RF-07: descuento del 50% para diplomado (Res. Vicerrectoral 01-28/2013), RN-02 y RN-03
public class SolicitudDescuentoNegocio {

    private static final int MAX_POSTGRADO = 150;
    private static final int MAX_DIPLOMADO = 200;
    private static final int MAX_AVANCE = 20;
    private static final int MAX_MODULO = 150;
    private static final int MAX_FORMULARIO = 30;

    private static final String CAMPOS = "\"unidad_postgrado\",\"nombre_diplomado\",\"gestion\","
            + "\"fecha_inicio_diplomado\",\"nro_avance_academico\",\"regimen\",anio_ultima_nota,periodo_ultima_nota";
    private static final String FORMATO_REG = "REGDESCUENTO[tramite_id|\"codigo\"," + CAMPOS + "]";
    private static final String FORMATO_MOD = "MODDESCUENTO[tramite_id|\"codigo\"," + CAMPOS + "]";

    private final SolicitudDescuentoDato descuentoDato;
    private final TramiteDato tramiteDato;

    public SolicitudDescuentoNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.descuentoDato = new SolicitudDescuentoDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // REGDESCUENTO[tramite,"unidad_postgrado","nombre_diplomado","gestion","fecha_inicio","nro_avance","regimen",anio,periodo]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 9, FORMATO_REG);
        Tramite tramite = descuentoEditable(parametros.get(0));
        if (descuentoDato.buscarPorTramite(tramite.getId()) != null) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo()
                    + " ya tiene los datos del diplomado: use MODDESCUENTO.");
        }
        SolicitudDescuento solicitud = construir(parametros, tramite);
        return resultado("Datos del diplomado registrados", descuentoDato.guardar(solicitud));
    }

    // MODDESCUENTO[tramite,...] (mismos campos que REGDESCUENTO): el plazo RN-02 se recalcula
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 9, FORMATO_MOD);
        Tramite tramite = descuentoEditable(parametros.get(0));
        if (descuentoDato.buscarPorTramite(tramite.getId()) == null) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo()
                    + " aún no tiene datos del diplomado: use REGDESCUENTO.");
        }
        return resultado("Datos del diplomado modificados", descuentoDato.actualizar(construir(parametros, tramite)));
    }

    // REPDESCUENTO[tramite_id|"codigo","modulo_reprobado","fecha_perdida"]  (RN-03; fecha vacía = hoy)
    public String registrarReprobacion(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 3, "REPDESCUENTO[tramite_id|\"codigo\",\"modulo_reprobado\",\"fecha_perdida\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.get(0));
        TramiteNegocio.validarTipo(tramite, TipoTramite.DESCUENTO_DIPLOMADO);
        SolicitudDescuento actual = descuentoDato.buscarPorTramite(tramite.getId());
        if (actual == null || actual.getFinanciamiento() != EstadoFinanciamiento.CON_FINANCIAMIENTO) {
            throw new IllegalStateException("Solo se registra la reprobación de un descuento CON_FINANCIAMIENTO.");
        }
        String modulo = Parametros.texto(parametros.get(1), "módulo reprobado", MAX_MODULO);
        LocalDate fecha = Parametros.parsearFechaOpcional(parametros.get(2), "fecha de pérdida");
        if (fecha != null && fecha.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("La fecha de pérdida no puede ser futura.");
        }
        return resultado("Reprobación registrada: el estudiante pierde el beneficio y paga íntegros los módulos restantes",
                descuentoDato.registrarReprobacion(tramite.getId(), modulo, fecha));
    }

    /*
     * ENTDESCUENTO[tramite_id|"codigo", "nro_formulario"]  Flujo B, Sección III: se sella la constancia de entrega y el
     * estudiante la presenta en la Unidad de Postgrado. Una sola vez, con el beneficio vigente y el trámite CONCLUIDO
     * (trg_descuento lo vuelve a comprobar).
     */
    public String registrarEntrega(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "ENTDESCUENTO[tramite_id|\"codigo\", \"nro_formulario\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.get(0));
        TramiteNegocio.validarTipo(tramite, TipoTramite.DESCUENTO_DIPLOMADO);
        SolicitudDescuento actual = descuentoDato.buscarPorTramite(tramite.getId());
        if (actual == null) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo() + " no tiene datos del diplomado.");
        }
        if (actual.getFechaEntrega() != null) {
            throw new IllegalStateException("La constancia del trámite " + tramite.getCodigo() + " ya se entregó el "
                    + actual.getFechaEntrega() + " (formulario " + actual.getNroFormularioEmitido() + ").");
        }
        if (actual.getFinanciamiento() != EstadoFinanciamiento.CON_FINANCIAMIENTO) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo() + " está " + actual.getFinanciamiento()
                    + ": no corresponde entregar la constancia de descuento.");
        }
        if (tramite.getEstado() != EstadoTramite.CONCLUIDO) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo() + " debe estar CONCLUIDO para entregar la "
                    + "constancia (estado actual: " + tramite.getEstado() + "). Use ESTTRAMITE[" + tramite.getId()
                    + ", \"CONCLUIDO\"].");
        }
        String formulario = Parametros.texto(parametros.get(1), "N° de formulario", MAX_FORMULARIO).toUpperCase();
        if (descuentoDato.existeFormulario(formulario)) {
            throw new IllegalStateException("El formulario " + formulario + " ya se registró en otra entrega.");
        }
        return Html.exito("Constancia de entrega registrada (Sección III): el estudiante presenta la constancia en "
                + "la Unidad de Postgrado y paga el 50% del arancel.")
                + resumen(descuentoDato.registrarEntrega(tramite.getId(), formulario));
    }

    // Bloque para la ficha del trámite
    public String resumen(SolicitudDescuento s) {
        if (s == null) {
            return Html.exito("Descuento: faltan los datos del diplomado y del Avance Académico (REGDESCUENTO).");
        }
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("Unidad de postgrado", s.getUnidadPostgrado());
        campos.put("Diplomado", s.getNombreDiplomado() + " (" + s.getGestionDiplomado() + ")");
        campos.put("Inicio del diplomado", s.getFechaInicioDiplomado());
        campos.put("Avance Académico N°", s.getNroAvanceAcademico());
        campos.put("Régimen", s.getRegimen());
        campos.put("Última nota", s.getRegimen() == RegimenCarrera.SEMESTRAL
                ? s.getPeriodoUltimaNota() + "/" + s.getAnioUltimaNota() : String.valueOf(s.getAnioUltimaNota()));
        campos.put("Financiamiento", s.getFinanciamiento());
        if (s.getModuloReprobado() != null) {
            campos.put("Módulo reprobado", s.getModuloReprobado() + " (" + s.getFechaPerdida() + ")");
        }
        campos.put("Entrega (Sección III)", s.getFechaEntrega() == null ? "Pendiente"
                : s.getFechaEntrega() + " - formulario " + s.getNroFormularioEmitido());
        return Html.exito("Descuento del 50%", campos);
    }

    // ===================== PRIVADOS =====================

    private String resultado(String titulo, SolicitudDescuento s) {
        String aviso = switch (s.getFinanciamiento()) {
            case CON_FINANCIAMIENTO -> "Dentro del plazo de la RN-02: CON FINANCIAMIENTO.";
            case SIN_FINANCIAMIENTO -> "Fuera del plazo de la RN-02 (2 semestres o 1 gestión desde la última nota): "
                    + "catalogado de oficio SIN FINANCIAMIENTO; se registró la observación FUERA_DE_PLAZO.";
            case PERDIDO_POR_REPROBACION -> "Beneficio PERDIDO POR REPROBACIÓN (RN-03).";
        };
        return Html.exito(titulo + ". " + aviso) + resumen(s);
    }

    private Tramite descuentoEditable(String referencia) throws SQLException {
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, referencia);
        TramiteNegocio.validarTipo(tramite, TipoTramite.DESCUENTO_DIPLOMADO);
        TramiteNegocio.validarEditable(tramite);
        return tramite;
    }

    private SolicitudDescuento construir(LinkedList<String> p, Tramite tramite) {
        SolicitudDescuento s = new SolicitudDescuento();
        s.setTramiteId(tramite.getId());
        s.setUnidadPostgrado(Parametros.texto(p.get(1), "unidad de postgrado", MAX_POSTGRADO));
        s.setNombreDiplomado(Parametros.texto(p.get(2), "nombre del diplomado", MAX_DIPLOMADO));

        String gestion = Parametros.texto(p.get(3), "gestión del diplomado", 10).toUpperCase();
        if (!gestion.matches("(I|II)-\\d{4}|\\d{4}")) {
            throw new IllegalArgumentException("La gestión del diplomado debe ser I-AAAA, II-AAAA o AAAA: '" + gestion + "'.");
        }
        s.setGestionDiplomado(gestion);
        s.setFechaInicioDiplomado(Parametros.parsearFechaOpcional(p.get(4), "fecha de inicio del diplomado"));
        s.setNroAvanceAcademico(Parametros.texto(p.get(5), "N° de Avance Académico", MAX_AVANCE));
        s.setRegimen(Parametros.parsearEnum(RegimenCarrera.class, p.get(6), "régimen"));

        int anio = Parametros.parsearEnteroPositivo(p.get(7), "año de la última nota");
        if (anio < 1950 || anio > Year.now().getValue()) {
            throw new IllegalArgumentException("El año de la última nota debe estar entre 1950 y " + Year.now() + ".");
        }
        s.setAnioUltimaNota(anio);

        // CHECK: el periodo solo existe en carreras semestrales
        String periodo = p.get(8);
        if (s.getRegimen() == RegimenCarrera.SEMESTRAL) {
            int valor = Parametros.parsearEnteroPositivo(periodo, "periodo de la última nota");
            if (valor > 2) {
                throw new IllegalArgumentException("El periodo de la última nota debe ser 1 o 2.");
            }
            s.setPeriodoUltimaNota(valor);
        } else if (periodo != null && !periodo.isBlank()) {
            throw new IllegalArgumentException("En una carrera ANUAL deje vacío (\"\") el periodo de la última nota.");
        }
        return s;
    }
}
