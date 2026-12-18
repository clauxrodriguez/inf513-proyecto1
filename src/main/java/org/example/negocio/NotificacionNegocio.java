package org.example.negocio;

import org.example.dato.NotificacionDato;
import org.example.dato.UsuarioDato;
import org.example.dato.entity.Notificacion;
import org.example.dato.enums.TipoNotificacion;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.services.Sesion;
import org.example.services.SmtpService;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/*
 * CU7 - RF-19: los triggers crean las notificaciones (pendiente de revisión, de firma, de Rectorado, cambios de
 * estado y alertas SLA); aquí se consultan y se envían por correo, un correo por usuario con todo lo pendiente.
 */
public class NotificacionNegocio {

    private static final int LOTE_ENVIO = 500;

    // Qué comando atiende cada tipo de aviso
    private static final Map<TipoNotificacion, String> ACCION = new EnumMap<>(Map.of(
            TipoNotificacion.PENDIENTE_REVISION, "Revise los trámites con LISTRAMITE[\"EN_REVISION\"] o BUSTRAMITE[codigo].",
            TipoNotificacion.PENDIENTE_FIRMA, "Revise su bandeja con BANDEJA[] y firme con FIRMARLOTE[\"pin\", \"ubicacion\", codigo].",
            TipoNotificacion.PENDIENTE_RECTORADO, "Revise con LISTRAMITE[\"DERIVADO_RECTORADO\"] y concluya con "
                    + "ESTTRAMITE[codigo, \"CONCLUIDO\", \"\"] tras el sello final.",
            TipoNotificacion.CAMBIO_ESTADO, "Consulte el estado con SEGUIMIENTO[\"registro\", \"ci\"].",
            TipoNotificacion.ALERTA_SLA, "Revise el semáforo con SEMAFORO[] y las alertas con LISALERTA[]."));

    private final NotificacionDato notificacionDato;
    private final UsuarioDato usuarioDato;

    public NotificacionNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.notificacionDato = new NotificacionDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISNOTIFICACION[]  (no leídas)  o  LISNOTIFICACION["TODAS"]: siempre las del remitente
    public String listar(LinkedList<String> parametros) throws SQLException {
        boolean todas = false;
        if (!parametros.isEmpty()) {
            Parametros.validarCantidad(parametros, 1, "LISNOTIFICACION[]  o  LISNOTIFICACION[\"TODAS\"]");
            if (!"TODAS".equalsIgnoreCase(parametros.getFirst().trim())) {
                throw new IllegalArgumentException("Use LISNOTIFICACION[] para las no leídas o LISNOTIFICACION[\"TODAS\"].");
            }
            todas = true;
        }
        List<Notificacion> lista = notificacionDato.listarPorUsuario(Sesion.usuarioId(), !todas);
        if (lista.isEmpty()) {
            return Html.exito(todas ? "No tiene notificaciones." : "No tiene notificaciones sin leer.");
        }
        List<List<Object>> filas = lista.stream()
                .map(n -> Arrays.<Object>asList(n.getId(), TramiteNegocio.formatear(n.getFecha()), n.getTipo(),
                        n.getCodigoTramite(), n.getMensaje(), n.isLeida() ? "Sí" : "No"))
                .toList();
        return Html.tabla(todas ? "Sus notificaciones (últimas 100)" : "Sus notificaciones sin leer",
                List.of("ID", "Fecha", "Tipo", "Trámite", "Mensaje", "Leída"), filas)
                + "<p>Márquelas como leídas con LEERNOTIFICACION[id] o LEERNOTIFICACION[\"TODAS\"].</p>";
    }

    // LEERNOTIFICACION[id]  o  LEERNOTIFICACION["TODAS"]
    public String marcarLeida(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "LEERNOTIFICACION[id]  o  LEERNOTIFICACION[\"TODAS\"]");
        Integer usuarioId = Sesion.usuarioId();
        if ("TODAS".equalsIgnoreCase(parametros.getFirst().trim())) {
            int n = notificacionDato.marcarTodasLeidas(usuarioId);
            return Html.exito(n == 0 ? "No tenía notificaciones sin leer." : n + " notificación(es) marcadas como leídas.");
        }
        Notificacion notificacion = notificacionDato.buscarPorId(Parametros.parsearId(parametros.getFirst()));
        // Una notificación ajena se trata como inexistente
        if (notificacion == null || !notificacion.getUsuarioId().equals(usuarioId)) {
            throw new IllegalArgumentException("No tiene una notificación con id " + parametros.getFirst() + ".");
        }
        if (notificacion.isLeida()) {
            throw new IllegalStateException("La notificación " + notificacion.getId() + " ya estaba leída.");
        }
        notificacionDato.marcarLeida(notificacion.getId());
        return Html.exito("Notificación " + notificacion.getId() + " marcada como leída.");
    }

    // ===================== ENVÍO POR CORREO (tarea automática) =====================

    /**
     * Envía por correo las notificaciones pendientes, una por usuario, y las marca como enviadas.
     * Si el servidor SMTP falla se detiene: lo que no se envió queda pendiente para el próximo ciclo.
     * Devuelve cuántas notificaciones se enviaron.
     */
    public int despacharPendientes(SmtpService smtp) throws SQLException, IOException {
        List<Notificacion> pendientes = notificacionDato.pendientesDeEnvio(LOTE_ENVIO);
        if (pendientes.isEmpty()) {
            return 0;
        }
        Map<Integer, List<Notificacion>> porUsuario = pendientes.stream()
                .collect(Collectors.groupingBy(Notificacion::getUsuarioId, LinkedHashMap::new, Collectors.toList()));
        int enviadas = 0;
        smtp.connect();
        try {
            smtp.logIn();
            for (Map.Entry<Integer, List<Notificacion>> grupo : porUsuario.entrySet()) {
                Usuario usuario = usuarioDato.buscarPorId(grupo.getKey());
                List<Notificacion> avisos = grupo.getValue();
                smtp.sendMail(usuario.getEmail(), "Legalizaciones UAGRM: " + avisos.size() + " notificación(es)",
                        correo(usuario, avisos));
                notificacionDato.marcarEnviadas(avisos.stream().map(Notificacion::getId).toList());
                enviadas += avisos.size();
                System.out.println("Notificaciones enviadas a " + usuario.getEmail() + ": " + avisos.size());
            }
            smtp.logOut();
        } finally {
            smtp.close();
        }
        return enviadas;
    }

    private String correo(Usuario usuario, List<Notificacion> avisos) {
        List<List<Object>> filas = avisos.stream()
                .map(n -> Arrays.<Object>asList(TramiteNegocio.formatear(n.getFecha()), n.getCodigoTramite(), n.getMensaje()))
                .toList();
        String acciones = avisos.stream().map(Notificacion::getTipo).distinct()
                .map(t -> "<li>" + Html.escapar(ACCION.get(t)) + "</li>").collect(Collectors.joining());
        return "<p>Estimado/a " + Html.escapar(usuario.getNombres() + " " + usuario.getApellidos()) + ":</p>"
                + Html.tabla("Novedades de sus trámites", List.of("Fecha", "Trámite", "Aviso"), filas)
                + "<p><b>Qué puede hacer</b> (envíe un correo con el comando en el asunto):</p><ul>" + acciones + "</ul>"
                + "<p>Consulte todas sus notificaciones con LISNOTIFICACION[] y márquelas como leídas con "
                + "LEERNOTIFICACION[\"TODAS\"].</p><p style='color:gray;'>Sistema de Legalizaciones - Vicerrectorado UAGRM</p>";
    }
}
