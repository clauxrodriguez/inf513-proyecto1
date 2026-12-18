package org.example.negocio;

import org.example.dato.GuiaProcesalDato;
import org.example.dato.TramiteDato;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.entity.PasoGuia;
import org.example.dato.entity.RutaDocumento;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

// CU4 - RF-06: ruta del proceso y origen de cada documento, con firmas y sellos reglamentarios
public class GuiaProcesalNegocio {

    private static final String CELDA = "style='padding:6px;border:1px solid #999;'";

    private final GuiaProcesalDato guiaDato;
    private final TramiteDato tramiteDato;

    public GuiaProcesalNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.guiaDato = new GuiaProcesalDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
    }

    // GUIAPROCESAL["tipo","destino"]  (destino vacío = NACIONAL)
    public String guia(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "GUIAPROCESAL[\"LEGALIZACION|DESCUENTO_DIPLOMADO\",\"NACIONAL|EXTERIOR\"]");
        TipoTramite tipo = Parametros.parsearEnum(TipoTramite.class, parametros.get(0), "tipo de trámite");
        String destinoTexto = parametros.get(1);
        DestinoTramite destino = destinoTexto == null || destinoTexto.isBlank() ? DestinoTramite.NACIONAL
                : Parametros.parsearEnum(DestinoTramite.class, destinoTexto, "destino");
        if (tipo == TipoTramite.DESCUENTO_DIPLOMADO && destino == DestinoTramite.EXTERIOR) {
            throw new IllegalArgumentException("El descuento de diplomado siempre es NACIONAL.");
        }
        List<PasoGuia> pasos = guiaDato.guia(tipo.name(), destino.name());
        if (pasos.isEmpty()) {
            return Html.exito("No hay pasos registrados para " + tipo + " " + destino + " (vea LISFLUJOPASO).");
        }
        StringBuilder html = new StringBuilder("<h3>Guía procesal: " + tipo + " - " + destino + "</h3>")
                .append("<table border='1' cellspacing='0'><tr><th>Paso</th><th>Unidad</th><th>Qué se hace</th>")
                .append("<th>Firma requerida</th><th>Sello requerido</th></tr>");
        for (PasoGuia p : pasos) {
            html.append("<tr><td ").append(CELDA).append("><b>").append(p.getOrden()).append(". ")
                    .append(Html.escapar(p.getPaso())).append("</b></td>")
                    .append(celda(p.getUnidad())).append(celda(p.getDescripcion()))
                    .append(celda(p.getFirmaRequerida())).append(celda(p.getSelloRequerido())).append("</tr>");
        }
        return html.append("</table>").toString();
    }

    // FLUJOTRAMITE[id|"codigo"]: dónde está el trámite y de dónde viene cada documento
    public String flujoTramite(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "FLUJOTRAMITE[id|\"codigo\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        String html = flujo(tramite);
        if (tramite.getTipo() == TipoTramite.LEGALIZACION) {
            html += rutaDocumentos(guiaDato.rutaDocumentosTramite(tramite.getId()));
        }
        return html;
    }

    /** Ruta del trámite: pasos cumplidos, el actual y los pendientes. */
    public String flujo(Tramite tramite) throws SQLException {
        List<PasoGuia> pasos = guiaDato.flujoTramite(tramite.getCodigo());
        if (pasos.isEmpty()) {
            return Html.exito("No hay pasos de flujo registrados para este tipo de trámite.");
        }
        StringBuilder html = new StringBuilder("<h3>Ruta del trámite " + Html.escapar(tramite.getCodigo())
                + " (" + tramite.getEstado() + ")</h3>");
        if (tramite.getEstado() == EstadoTramite.RECHAZADO) {
            html.append("<p style='color:red;'><b>Trámite rechazado:</b> no continúa el flujo.</p>");
        }
        html.append("<table border='1' cellspacing='0'><tr><th>Estado</th><th>Paso</th><th>Unidad</th>")
                .append("<th>Firma requerida</th><th>Sello requerido</th></tr>");
        boolean actualMarcado = tramite.getEstado() == EstadoTramite.RECHAZADO;
        for (PasoGuia p : pasos) {
            String marca;
            String fondo;
            if (Boolean.TRUE.equals(p.getCompletado())) {
                marca = "&#10004; Cumplido";
                fondo = "#d4edda";
            } else if (!actualMarcado) {
                marca = "&#9654; En curso";
                fondo = "#fff3cd";
                actualMarcado = true;
            } else {
                marca = "&#9675; Pendiente";
                fondo = "#f2f2f2";
            }
            html.append("<tr style='background-color:").append(fondo).append(";'><td ").append(CELDA).append(">")
                    .append(marca).append("</td><td ").append(CELDA).append(">").append(p.getOrden()).append(". ")
                    .append(Html.escapar(p.getPaso())).append("</td>").append(celda(p.getUnidad()))
                    .append(celda(p.getFirmaRequerida())).append(celda(p.getSelloRequerido())).append("</tr>");
        }
        return html.append("</table>").toString();
    }

    // RN-04: por documento, la unidad que lo emite y la cadena de firmas y sellos que debe traer
    private String rutaDocumentos(List<RutaDocumento> rutas) {
        if (rutas.isEmpty()) {
            return Html.exito("El trámite aún no tiene documentos registrados.");
        }
        Map<String, List<RutaDocumento>> porDocumento = new LinkedHashMap<>();
        rutas.forEach(r -> porDocumento.computeIfAbsent(r.getDocumentoCodigo(), k -> new java.util.ArrayList<>()).add(r));

        StringBuilder html = new StringBuilder("<h3>Origen y firmas precedentes de cada documento</h3><ul>");
        for (List<RutaDocumento> cadena : porDocumento.values()) {
            RutaDocumento primero = cadena.getFirst();
            html.append("<li><b>").append(Html.escapar(primero.getDocumento())).append("</b> (emite: ")
                    .append(Html.escapar(primero.getUnidadEmisora())).append(")<br>");
            if (primero.getOrden() == null) {
                html.append("Sin firmas precedentes registradas en el catálogo.");
            } else {
                for (int i = 0; i < cadena.size(); i++) {
                    RutaDocumento r = cadena.get(i);
                    html.append(i == 0 ? "" : " &rarr; ").append(r.getOrden()).append(". ")
                            .append(Html.escapar(r.getUnidadFirma())).append(": ").append(Html.escapar(r.getCargoFirmante()))
                            .append(Boolean.TRUE.equals(r.getRequiereSello()) ? " + sello" : "");
                }
            }
            html.append("</li>");
        }
        return html.append("</ul>").toString();
    }

    private String celda(String texto) {
        return "<td " + CELDA + ">" + Html.escapar(texto) + "</td>";
    }
}
