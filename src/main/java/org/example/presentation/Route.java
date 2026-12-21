package org.example.presentation;

import org.example.negocio.CarreraNegocio;
import org.example.negocio.CatalogoDocumentoNegocio;
import org.example.negocio.CertificadoDigitalNegocio;
import org.example.negocio.CertificadoOficialNegocio;
import org.example.negocio.DespachoNegocio;
import org.example.negocio.CatalogoFirmaPrecedenteNegocio;
import org.example.negocio.DelegacionAutoridadNegocio;
import org.example.negocio.FacultadNegocio;
import org.example.negocio.FlujoPasoNegocio;
import org.example.negocio.RequisitoNegocio;
import org.example.negocio.ExpedienteNegocio;
import org.example.negocio.MonitoreoSlaNegocio;
import org.example.negocio.NotificacionNegocio;
import org.example.negocio.BitacoraNegocio;
import org.example.negocio.GuiaProcesalNegocio;
import org.example.negocio.ObservacionNegocio;
import org.example.negocio.ReporteNegocio;
import org.example.negocio.SolicitudDescuentoNegocio;
import org.example.negocio.TramiteDocumentoNegocio;
import org.example.negocio.TramiteNegocio;
import org.example.negocio.TramiteRequisitoNegocio;
import org.example.negocio.UnidadOrigenNegocio;
import org.example.negocio.UsuarioNegocio;
import org.example.dato.UsuarioDato;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.services.Sesion;
import org.example.services.Adjunto;
import org.example.services.Respuesta;
import org.example.utils.Help;
import org.example.utils.Html;

import java.sql.SQLException;
import java.util.LinkedList;
import java.util.List;

public class Route {

    private final UsuarioDato usuarioDato;
    private final FacultadNegocio facultadNegocio;
    private final CarreraNegocio carreraNegocio;
    private final UsuarioNegocio usuarioNegocio;
    private final DelegacionAutoridadNegocio delegacionNegocio;
    private final UnidadOrigenNegocio unidadOrigenNegocio;
    private final CatalogoDocumentoNegocio catalogoDocumentoNegocio;
    private final CatalogoFirmaPrecedenteNegocio firmaPrecedenteNegocio;
    private final RequisitoNegocio requisitoNegocio;
    private final FlujoPasoNegocio flujoPasoNegocio;
    private final TramiteNegocio tramiteNegocio;
    private final TramiteDocumentoNegocio tramiteDocumentoNegocio;
    private final TramiteRequisitoNegocio tramiteRequisitoNegocio;
    private final SolicitudDescuentoNegocio descuentoNegocio;
    private final ExpedienteNegocio expedienteNegocio;
    private final ObservacionNegocio observacionNegocio;
    private final BitacoraNegocio bitacoraNegocio;
    private final GuiaProcesalNegocio guiaNegocio;
    private final CertificadoDigitalNegocio certificadoNegocio;
    private final DespachoNegocio despachoNegocio;
    private final CertificadoOficialNegocio certificadoOficialNegocio;
    private final MonitoreoSlaNegocio monitoreoNegocio;
    private final NotificacionNegocio notificacionNegocio;
    private final ReporteNegocio reporteNegocio;

    public Route() {
        this.usuarioDato = new UsuarioDato(new ConexionDB());
        this.facultadNegocio = new FacultadNegocio();
        this.carreraNegocio = new CarreraNegocio();
        this.usuarioNegocio = new UsuarioNegocio();
        this.delegacionNegocio = new DelegacionAutoridadNegocio();
        this.unidadOrigenNegocio = new UnidadOrigenNegocio();
        this.catalogoDocumentoNegocio = new CatalogoDocumentoNegocio();
        this.firmaPrecedenteNegocio = new CatalogoFirmaPrecedenteNegocio();
        this.requisitoNegocio = new RequisitoNegocio();
        this.flujoPasoNegocio = new FlujoPasoNegocio();
        this.tramiteNegocio = new TramiteNegocio();
        this.tramiteDocumentoNegocio = new TramiteDocumentoNegocio();
        this.tramiteRequisitoNegocio = new TramiteRequisitoNegocio();
        this.descuentoNegocio = new SolicitudDescuentoNegocio();
        this.expedienteNegocio = new ExpedienteNegocio();
        this.observacionNegocio = new ObservacionNegocio();
        this.bitacoraNegocio = new BitacoraNegocio();
        this.guiaNegocio = new GuiaProcesalNegocio();
        this.certificadoNegocio = new CertificadoDigitalNegocio();
        this.despachoNegocio = new DespachoNegocio();
        this.certificadoOficialNegocio = new CertificadoOficialNegocio();
        this.monitoreoNegocio = new MonitoreoSlaNegocio();
        this.notificacionNegocio = new NotificacionNegocio();
        this.reporteNegocio = new ReporteNegocio();
    }

    /**
     * Ejecuta el comando en nombre del remitente del correo (RF-01).
     * HELP es publico; el resto exige un usuario registrado, activo y con un rol autorizado (Permisos).
     */
    public String routes(String remitente, String comando, LinkedList<String> parametros) {
        return routes(remitente, comando, parametros, List.of());
    }

    public String routes(String remitente, String comando, LinkedList<String> parametros, List<Adjunto> adjuntos) {
        return procesar(remitente, comando, parametros, adjuntos).html();
    }

    /** Como routes, pero devuelve tambien los archivos que el comando adjunta a la respuesta (ej. VERLEGAJO). */
    public Respuesta procesar(String remitente, String comando, LinkedList<String> parametros, List<Adjunto> adjuntos) {
        String cmd = comando.trim().toUpperCase();
        try {
            if (!Permisos.esConocido(cmd)) {
                return new Respuesta(Html.error("Comando no reconocido: '" + comando + "'. Envie HELP para ver los comandos disponibles."), List.of());
            }
            Usuario usuario = null;
            boolean identificable = true;
            try {
                usuario = identificar(remitente);
            } catch (SQLException e) {
                // En un comando publico (HELP) una base caida no impide responder
                if (!Permisos.esPublico(cmd)) {
                    throw e;
                }
                System.out.println("No se pudo identificar a " + remitente + ": " + e.getMessage());
                identificable = false;
            }
            if (usuario == null && !Permisos.esPublico(cmd)) {
                return new Respuesta(Html.error("El correo '" + remitente + "' no esta registrado en el sistema. "
                        + "Solicite su registro al Administrador."), List.of());
            }
            if (usuario != null) {
                if (!usuario.isActivo()) {
                    return new Respuesta(Html.error("Su usuario esta inactivo. Comuniquese con el Administrador."), List.of());
                }
                Permisos.validar(usuario, cmd, parametros);
            }
            Sesion.iniciar(usuario, adjuntos);
            String resultado = ejecutar(cmd, parametros);
            return new Respuesta("HELP".equals(cmd) ? identificacion(usuario, identificable) + resultado : resultado,
                    Sesion.adjuntosRespuesta());
        } catch (IllegalArgumentException | IllegalStateException e) {
            return new Respuesta(Html.error(e.getMessage()), List.of());
        } catch (SQLException e) {
            String reglaIncumplida = mensajeDeTrigger(e);
            if (reglaIncumplida != null) {
                return new Respuesta(Html.error(reglaIncumplida), List.of());
            }
            System.out.println("Error de base de datos en " + comando + ": " + e.getMessage());
            return new Respuesta(Html.error("Ocurrio un error en la base de datos al procesar la solicitud."), List.of());
        } finally {
            Sesion.cerrar();
        }
    }

    /*
     * Los triggers validan reglas de negocio con RAISE EXCEPTION (SQLSTATE P0001), por ejemplo
     * "El tramite LEG-... tiene 2 documento(s) sin valorado de caja registrado": ese texto es para el usuario.
     */
    private static String mensajeDeTrigger(SQLException e) {
        if ("P0001".equals(e.getSQLState()) && e instanceof org.postgresql.util.PSQLException psql
                && psql.getServerErrorMessage() != null) {
            return psql.getServerErrorMessage().getMessage();
        }
        return null;
    }

    private Usuario identificar(String remitente) throws SQLException {
        if (remitente == null || remitente.isBlank()) {
            return null;
        }
        return usuarioDato.buscarPorEmail(remitente.trim());
    }

    private String identificacion(Usuario usuario, boolean identificable) {
        if (!identificable) {
            return Html.error("No se pudo verificar su usuario porque la base de datos no esta disponible. "
                    + "Se muestra la ayuda general.");
        }
        if (usuario == null) {
            return Html.exito("Su correo no esta registrado: solo puede consultar esta ayuda.");
        }
        return Html.exito("Identificado como " + usuario.getNombres() + " " + usuario.getApellidos()
                + " (id " + usuario.getId() + ", rol " + usuario.getRol() + ").");
    }

    private String ejecutar(String comando, LinkedList<String> parametros) throws SQLException {
        return switch (comando) {
            // CU1 - Usuarios
            case "LISUSUARIO" -> usuarioNegocio.listar(parametros);
            case "BUSUSUARIO" -> usuarioNegocio.buscar(parametros);
            case "REGUSUARIO" -> usuarioNegocio.registrar(parametros);
            case "MODUSUARIO" -> usuarioNegocio.modificar(parametros);
            case "PASSUSUARIO" -> usuarioNegocio.cambiarPassword(parametros);
            case "ESTUSUARIO" -> usuarioNegocio.cambiarEstado(parametros);
            case "DELUSUARIO" -> usuarioNegocio.eliminar(parametros);

            // CU1 - Facultades (orden de prelacion)
            case "LISFACULTAD" -> facultadNegocio.listar(parametros);
            case "BUSFACULTAD" -> facultadNegocio.buscar(parametros);
            case "REGFACULTAD" -> facultadNegocio.registrar(parametros);
            case "MODFACULTAD" -> facultadNegocio.modificar(parametros);
            case "DELFACULTAD" -> facultadNegocio.eliminar(parametros);

            // CU1 - Carreras
            case "LISCARRERA" -> carreraNegocio.listar(parametros);
            case "BUSCARRERA" -> carreraNegocio.buscar(parametros);
            case "REGCARRERA" -> carreraNegocio.registrar(parametros);
            case "MODCARRERA" -> carreraNegocio.modificar(parametros);
            case "DELCARRERA" -> carreraNegocio.eliminar(parametros);

            // CU2 - Delegacion de autoridad
            case "LISDELEGACION" -> delegacionNegocio.listar(parametros);
            case "BUSDELEGACION" -> delegacionNegocio.buscar(parametros);
            case "REGDELEGACION" -> delegacionNegocio.registrar(parametros);
            case "MODDELEGACION" -> delegacionNegocio.modificar(parametros);
            case "REVDELEGACION" -> delegacionNegocio.revocar(parametros);
            case "FINDELEGACION" -> delegacionNegocio.finalizar(parametros);
            case "AUTVIGENTE" -> delegacionNegocio.autoridadVigente(parametros);

            // CU3 - Unidad de origen
            case "LISUNIDADORIGEN" -> unidadOrigenNegocio.listar(parametros);
            case "BUSUNIDADORIGEN" -> unidadOrigenNegocio.buscar(parametros);
            case "REGUNIDADORIGEN" -> unidadOrigenNegocio.registrar(parametros);

            // CU3 - Catalogo de documentos (RF-04)
            case "LISCATDOCUMENTO" -> catalogoDocumentoNegocio.listar(parametros);
            case "BUSCATDOCUMENTO" -> catalogoDocumentoNegocio.buscar(parametros);
            case "REGCATDOCUMENTO" -> catalogoDocumentoNegocio.registrar(parametros);
            case "MODCATDOCUMENTO" -> catalogoDocumentoNegocio.modificar(parametros);
            case "ESTCATDOCUMENTO" -> catalogoDocumentoNegocio.cambiarEstado(parametros);
            case "DELCATDOCUMENTO" -> catalogoDocumentoNegocio.eliminar(parametros);

            // CU3 - Firmas precedentes por documento (RN-04)
            case "LISFIRMAPREC" -> firmaPrecedenteNegocio.listar(parametros);
            case "REGFIRMAPREC" -> firmaPrecedenteNegocio.registrar(parametros);
            case "MODFIRMAPREC" -> firmaPrecedenteNegocio.modificar(parametros);
            case "DELFIRMAPREC" -> firmaPrecedenteNegocio.eliminar(parametros);

            // CU3 - Requisitos por tipo de tramite (RF-07 / RN-05)
            case "LISREQUISITO" -> requisitoNegocio.listar(parametros);
            case "BUSREQUISITO" -> requisitoNegocio.buscar(parametros);
            case "REGREQUISITO" -> requisitoNegocio.registrar(parametros);
            case "MODREQUISITO" -> requisitoNegocio.modificar(parametros);
            case "DELREQUISITO" -> requisitoNegocio.eliminar(parametros);

            // CU4 - Pasos del flujo / guia procesal (RF-06)
            case "LISFLUJOPASO" -> flujoPasoNegocio.listar(parametros);
            case "BUSFLUJOPASO" -> flujoPasoNegocio.buscar(parametros);
            case "REGFLUJOPASO" -> flujoPasoNegocio.registrar(parametros);
            case "MODFLUJOPASO" -> flujoPasoNegocio.modificar(parametros);
            case "DELFLUJOPASO" -> flujoPasoNegocio.eliminar(parametros);

            // CU3 - Tramites (RF-02 / RF-03)
            case "LISTRAMITE" -> tramiteNegocio.listar(parametros);
            case "BUSTRAMITE" -> tramiteNegocio.buscar(parametros);
            case "REGTRAMITE" -> tramiteNegocio.registrar(parametros);
            case "MODTRAMITE" -> tramiteNegocio.modificar(parametros);

            // CU3 - Documentos del tramite (RF-04 / RF-05 / RF-07)
            case "LISDOCTRAMITE" -> tramiteDocumentoNegocio.listar(parametros);
            case "REGDOCTRAMITE" -> tramiteDocumentoNegocio.registrar(parametros);
            case "MODDOCTRAMITE" -> tramiteDocumentoNegocio.modificar(parametros);
            case "PDFDOCTRAMITE" -> tramiteDocumentoNegocio.adjuntarPdf(parametros);
            case "VALDOCTRAMITE" -> tramiteDocumentoNegocio.registrarValorado(parametros);
            case "FIRDOCTRAMITE" -> tramiteDocumentoNegocio.verificarFirmas(parametros);
            case "DELDOCTRAMITE" -> tramiteDocumentoNegocio.eliminar(parametros);

            // CU3 - Requisitos del tramite (RF-07)
            case "LISREQTRAMITE" -> tramiteRequisitoNegocio.listar(parametros);
            case "VERREQTRAMITE" -> tramiteRequisitoNegocio.verificar(parametros);

            // CU3 - Descuento del 50% para diplomado (RN-02 / RN-03)
            case "REGDESCUENTO" -> descuentoNegocio.registrar(parametros);
            case "MODDESCUENTO" -> descuentoNegocio.modificar(parametros);
            case "REPDESCUENTO" -> descuentoNegocio.registrarReprobacion(parametros);
            case "ENTDESCUENTO" -> descuentoNegocio.registrarEntrega(parametros);

            // CU3 - Expediente (RF-05)
            case "COMPEXPEDIENTE" -> expedienteNegocio.compilar(parametros);
            case "LISEXPEDIENTE" -> expedienteNegocio.listar(parametros);

            // CU4 - Estados, observaciones, guia procesal y bitacora (RF-06 / RF-08 / RF-09 / RF-10)
            case "ESTTRAMITE" -> tramiteNegocio.cambiarEstado(parametros);
            case "LISOBSERVACION" -> observacionNegocio.listar(parametros);
            case "REGOBSERVACION" -> observacionNegocio.registrar(parametros);
            case "SUBOBSERVACION" -> observacionNegocio.subsanar(parametros);
            case "ANUOBSERVACION" -> observacionNegocio.anular(parametros);
            case "GUIAPROCESAL" -> guiaNegocio.guia(parametros);
            case "FLUJOTRAMITE" -> guiaNegocio.flujoTramite(parametros);
            case "BITACORA" -> bitacoraNegocio.listar(parametros);
            case "VERBITACORA" -> bitacoraNegocio.verificar(parametros);

            // CU5 - Despacho, previsualizacion y firma digital (RF-11 a RF-14)
            case "BANDEJA" -> despachoNegocio.bandeja(parametros);
            case "VERLEGAJO" -> despachoNegocio.verLegajo(parametros);
            case "FIRMARLOTE" -> despachoNegocio.firmarLote(parametros);
            case "LISFIRMA" -> despachoNegocio.listarFirmas(parametros);
            case "LISLOTE" -> despachoNegocio.listarLotes(parametros);
            case "REGCERTDIGITAL" -> certificadoNegocio.registrar(parametros);
            case "LISCERTDIGITAL" -> certificadoNegocio.listar(parametros);
            case "ESTCERTDIGITAL" -> certificadoNegocio.cambiarEstado(parametros);

            // CU6 - Certificado oficial con QR y portal de seguimiento (RF-15 / RF-16)
            case "VERCERT" -> certificadoOficialNegocio.ver(parametros);
            case "LISCERT" -> certificadoOficialNegocio.listar(parametros);
            case "ANULCERT" -> certificadoOficialNegocio.anular(parametros);
            case "VERIFICARCERT" -> certificadoOficialNegocio.verificar(parametros);
            case "SEGUIMIENTO" -> certificadoOficialNegocio.seguimiento(parametros);

            // CU7 - Monitoreo SLA y notificaciones (RF-17 / RF-19)
            case "SEMAFORO" -> monitoreoNegocio.semaforo(parametros);
            case "TIEMPOSTRAMITE" -> monitoreoNegocio.tiempos(parametros);
            case "LISALERTA" -> monitoreoNegocio.listarAlertas(parametros);
            case "ATENDERALERTA" -> monitoreoNegocio.atenderAlerta(parametros);
            case "GENALERTAS" -> monitoreoNegocio.generarAlertas(parametros);
            case "LISSLA" -> monitoreoNegocio.listarConfiguracion(parametros);
            case "MODSLA" -> monitoreoNegocio.modificarConfiguracion(parametros);
            case "LISNOTIFICACION" -> notificacionNegocio.listar(parametros);
            case "LEERNOTIFICACION" -> notificacionNegocio.marcarLeida(parametros);

            // CU8 - Reportes y estadisticas (RF-18) e indicadores de gestion (CU2)
            case "REPTRAMITES" -> reporteNegocio.tramites(parametros);
            case "REPCARRERA" -> reporteNegocio.porCarrera(parametros);
            case "REPTIEMPOS" -> reporteNegocio.tiempos(parametros);
            case "REPVALORADOS" -> reporteNegocio.valorados(parametros);
            case "REPDESCUENTOS" -> reporteNegocio.descuentos(parametros);
            case "REPOBSERVACIONES" -> reporteNegocio.observaciones(parametros);
            case "INDICADORES" -> reporteNegocio.indicadores(parametros);

            case "HELP" -> Help.getHelp(Sesion.usuario());
            default ->
                    Html.error("Comando no reconocido: '" + comando + "'. Envie HELP para ver los comandos disponibles.");
        };
    }
}
