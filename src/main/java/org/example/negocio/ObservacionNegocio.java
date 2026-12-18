package org.example.negocio;

import org.example.dato.DelegacionAutoridadDato;
import org.example.dato.ObservacionDato;
import org.example.dato.TramiteDato;
import org.example.dato.TramiteDocumentoDato;
import org.example.dato.UsuarioDato;
import org.example.dato.enums.EstadoObservacion;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.entity.Observacion;
import org.example.dato.enums.RolUsuario;
import org.example.dato.enums.TipoObservacion;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.TramiteDocumento;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// CU4 - RF-09: inconsistencias puntuales (fojas ilegibles, sellos faltantes, pagos insuficientes...)
public class ObservacionNegocio {

    private static final int MAX_DESCRIPCION = 500;

    // Las gestiona trg_documento_valorado: se crean y se subsanan solas según el valorado registrado
    private static final Set<TipoObservacion> AUTOMATICAS =
            EnumSet.of(TipoObservacion.VALORADO_FALTANTE, TipoObservacion.VALORADO_INSUFICIENTE);
    private static final Set<RolUsuario> OPERADOR = EnumSet.of(RolUsuario.RECEPCION);

    private final ObservacionDato observacionDato;
    private final TramiteDato tramiteDato;
    private final TramiteDocumentoDato documentoDato;
    private final UsuarioDato usuarioDato;
    private final DelegacionAutoridadDato delegacionDato;

    public ObservacionNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.observacionDato = new ObservacionDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.documentoDato = new TramiteDocumentoDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
        this.delegacionDato = new DelegacionAutoridadDato(conexion);
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISOBSERVACION[tramite_id|"codigo"]  o  LISOBSERVACION[tramite_id|"codigo","estado"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.size() != 1) {
            Parametros.validarCantidad(parametros, 2,
                    "LISOBSERVACION[tramite_id|\"codigo\"]  o  LISOBSERVACION[tramite_id|\"codigo\",\"estado\"]");
        }
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.get(0));
        EstadoObservacion estado = parametros.size() == 2
                ? Parametros.parsearEnum(EstadoObservacion.class, parametros.get(1), "estado") : null;
        return tabla("Observaciones del trámite " + tramite.getCodigo(),
                observacionDato.listarPorTramite(tramite.getId(), estado));
    }

    // REGOBSERVACION[tramite_id|"codigo","tipo","descripcion",tramite_documento_id]  (documento vacío = todo el trámite)
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 4,
                "REGOBSERVACION[tramite_id|\"codigo\",\"tipo\",\"descripcion\",tramite_documento_id]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.get(0));
        validarPuedeObservar(tramite);

        Observacion observacion = new Observacion();
        observacion.setTramiteId(tramite.getId());
        observacion.setTipo(Parametros.parsearEnum(TipoObservacion.class, parametros.get(1), "tipo de observación"));
        if (AUTOMATICAS.contains(observacion.getTipo())) {
            throw new IllegalArgumentException("Las observaciones " + observacion.getTipo() + " las registra el sistema "
                    + "al cotejar el valorado (VALDOCTRAMITE).");
        }
        observacion.setDescripcion(Parametros.texto(parametros.get(2), "descripción", MAX_DESCRIPCION));
        String documento = parametros.get(3);
        if (documento != null && !documento.isBlank()) {
            observacion.setTramiteDocumentoId(documentoDelTramite(tramite, Parametros.parsearId(documento)).getId());
        }

        Observacion registrada = observacionDato.guardar(observacion);
        String siguiente = tramite.getEstado() == EstadoTramite.OBSERVADO ? ""
                : " Para devolver el trámite al estudiante: ESTTRAMITE[\"" + tramite.getCodigo() + "\",\"OBSERVADO\",\"\"].";
        return Html.exito("Observación registrada." + siguiente)
                + tabla("Observación", List.of(registrada));
    }

    // SUBOBSERVACION[id]
    public String subsanar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "SUBOBSERVACION[id]");
        Observacion observacion = pendiente(Parametros.parsearId(parametros.getFirst()));
        if (AUTOMATICAS.contains(observacion.getTipo())) {
            throw new IllegalStateException("La observación " + observacion.getTipo() + " se subsana sola al registrar "
                    + "un valorado que cubra el arancel (VALDOCTRAMITE).");
        }
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, observacion.getTramiteId());
        validarOperador(tramite);
        return resultado("Observación subsanada.", observacionDato.cambiarEstado(observacion.getId(),
                EstadoObservacion.SUBSANADA), tramite);
    }

    // ANUOBSERVACION[id]  (registrada por error o que ya no corresponde)
    public String anular(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "ANUOBSERVACION[id]");
        Observacion observacion = pendiente(Parametros.parsearId(parametros.getFirst()));
        if (AUTOMATICAS.contains(observacion.getTipo())) {
            throw new IllegalStateException("La observación " + observacion.getTipo() + " la controla el sistema: "
                    + "se anula al rechazar el documento o se subsana al registrar el valorado.");
        }
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, observacion.getTramiteId());
        validarPuedeObservar(tramite);
        return resultado("Observación anulada.", observacionDato.cambiarEstado(observacion.getId(),
                EstadoObservacion.ANULADA), tramite);
    }

    public String tabla(String titulo, List<Observacion> observaciones) throws SQLException {
        if (observaciones.isEmpty()) {
            return Html.exito(titulo + ": sin observaciones.");
        }
        Map<Integer, String> usuarios = usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
        List<List<Object>> filas = observaciones.stream()
                .map(o -> Arrays.<Object>asList(o.getId(), o.getTipo(), o.getDescripcion(), o.getTramiteDocumentoId(),
                        o.getEstado(), o.getRegistradoPor() == null ? "Sistema" : usuarios.get(o.getRegistradoPor()),
                        TramiteNegocio.formatear(o.getFechaRegistro()), TramiteNegocio.formatear(o.getFechaSubsanacion())))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Tipo", "Descripción", "Documento", "Estado", "Registrada por",
                "Fecha", "Subsanada"), filas);
    }

    // ===================== PRIVADOS =====================

    private String resultado(String mensaje, Observacion observacion, Tramite tramite) throws SQLException {
        int pendientes = tramiteDato.contarObservacionesPendientes(tramite.getId());
        String siguiente = pendientes > 0 ? " Quedan " + pendientes + " observación(es) pendiente(s)."
                : tramite.getEstado() == EstadoTramite.OBSERVADO
                ? " No quedan pendientes: vuelva a revisión con ESTTRAMITE[\"" + tramite.getCodigo() + "\",\"EN_REVISION\",\"\"]."
                : " No quedan observaciones pendientes.";
        return Html.exito(mensaje + siguiente) + tabla("Observación", List.of(observacion));
    }

    private Observacion pendiente(Integer id) throws SQLException {
        Observacion observacion = observacionDato.buscarPorId(id);
        if (observacion == null) {
            throw new IllegalArgumentException("No existe una observación con id " + id + ".");
        }
        if (observacion.getEstado() != EstadoObservacion.PENDIENTE) {
            throw new IllegalStateException("La observación " + id + " ya está " + observacion.getEstado() + ".");
        }
        return observacion;
    }

    private TramiteDocumento documentoDelTramite(Tramite tramite, Integer documentoId) throws SQLException {
        TramiteDocumento documento = documentoDato.buscarPorId(documentoId);
        if (documento == null || !documento.getTramiteId().equals(tramite.getId())) {
            throw new IllegalArgumentException("El documento " + documentoId + " no pertenece al trámite "
                    + tramite.getCodigo() + " (vea LISDOCTRAMITE).");
        }
        return documento;
    }

    /*
     * Recepción observa mientras el trámite se revisa; la autoridad vigente (Vicerrector/a o
     * su suplente) observa desde la bandeja de despacho, antes de firmar.
     */
    private void validarPuedeObservar(Tramite tramite) throws SQLException {
        Usuario usuario = Sesion.usuario();
        if (tramite.getEstado() == EstadoTramite.EN_BANDEJA_DESPACHO) {
            if (!esAutoridadVigente(usuario) && !OPERADOR.contains(usuario.getRol())) {
                throw new IllegalStateException("Solo la autoridad vigente o el personal de Legalizaciones observa "
                        + "un trámite en la bandeja de despacho.");
            }
            return;
        }
        validarOperador(tramite);
    }

    private void validarOperador(Tramite tramite) {
        if (!OPERADOR.contains(Sesion.usuario().getRol())) {
            throw new IllegalStateException("Solo Recepción gestiona las observaciones en revisión.");
        }
        TramiteNegocio.validarEditable(tramite);
    }

    boolean esAutoridadVigente(Usuario usuario) throws SQLException {
        delegacionDato.finalizarVencidas();
        Integer autoridad = delegacionDato.autoridadVigente();
        return autoridad != null && autoridad.equals(usuario.getId());
    }
}
