package org.example.negocio;

import org.example.dato.ExpedienteDato;
import org.example.dato.TramiteDato;
import org.example.dato.TramiteDocumentoDato;
import org.example.dato.UsuarioDato;
import org.example.dato.enums.EstadoDocumento;
import org.example.dato.entity.Expediente;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.TramiteDocumento;
import org.example.dato.entity.Usuario;
import org.example.services.Adjunto;
import org.example.services.Almacen;
import org.example.services.ConexionDB;
import org.example.services.PdfService;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// CU3 - RF-05: compilacion del expediente en un unico PDF con foliacion continua
public class ExpedienteNegocio {

    private final ExpedienteDato expedienteDato;
    private final TramiteDato tramiteDato;
    private final TramiteDocumentoDato documentoDato;
    private final UsuarioDato usuarioDato;
    private final Almacen almacen;
    private final PdfService pdfService;
    private final TramiteDocumentoNegocio documentoNegocio;

    public ExpedienteNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.expedienteDato = new ExpedienteDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.documentoDato = new TramiteDocumentoDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
        this.almacen = new Almacen();
        this.pdfService = new PdfService();
        this.documentoNegocio = new TramiteDocumentoNegocio();
    }

    // LISEXPEDIENTE[tramite_id|"codigo"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "LISEXPEDIENTE[tramite_id|\"codigo\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        return tabla("Versiones del expediente " + tramite.getCodigo(), expedienteDato.listarPorTramite(tramite.getId()));
    }

    /*
     * COMPEXPEDIENTE[tramite_id|"codigo"]
     * LEGALIZACION: une los PDF de los documentos no rechazados, en el orden de fn_asignar_folios.
     * DESCUENTO_DIPLOMADO: une los PDF adjuntos al correo, en su orden (carta, formulario, avance, GRL).
     */
    public String compilar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1,
                "COMPEXPEDIENTE[tramite_id|\"codigo\"]  (en descuentos, adjunte los PDF del legajo)");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        TramiteNegocio.validarEditable(tramite);

        List<byte[]> partes = tramite.getTipo() == TipoTramite.LEGALIZACION
                ? partesLegalizacion(tramite) : partesDescuento();
        int totalFojas = partes.stream().mapToInt(p -> pdfService.contarPaginas(p, "parte del expediente")).sum();

        byte[] pdf;
        try {
            pdf = pdfService.compilar(partes);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo compilar el PDF del expediente: " + e.getMessage());
        }

        int version = expedienteDato.siguienteVersion(tramite.getId());
        String ruta = "tramites/" + tramite.getCodigo() + "/expediente-v" + version + ".pdf";
        try {
            almacen.guardar(ruta, pdf);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el expediente en el servidor: " + e.getMessage());
        }

        Expediente expediente = new Expediente();
        expediente.setTramiteId(tramite.getId());
        expediente.setRutaPdf(ruta);
        expediente.setTotalFojas(totalFojas);
        expediente.setHashSha256(pdfService.sha256(pdf));
        expediente.setCompiladoPor(Sesion.usuarioId());
        Expediente registrado;
        try {
            registrado = expedienteDato.registrar(expediente, tramite.getTipo() == TipoTramite.LEGALIZACION);
        } catch (SQLException | RuntimeException e) {
            almacen.eliminar(ruta);
            throw e;
        }

        String detalle = tramite.getTipo() == TipoTramite.LEGALIZACION
                ? documentoNegocio.tabla("Foliacion de los documentos", documentoDato.listarPorTramite(tramite.getId()))
                : "";
        return Html.exito("Expediente " + tramite.getCodigo() + " compilado: version " + registrado.getVersion()
                + ", " + totalFojas + " fojas con foliacion continua.")
                + tabla("Expediente vigente", List.of(registrado)) + detalle;
    }

    // ===================== PRIVADOS =====================

    private List<byte[]> partesLegalizacion(Tramite tramite) throws SQLException {
        List<TramiteDocumento> documentos = documentoDato.listarPorTramite(tramite.getId()).stream()
                .filter(d -> d.getEstado() != EstadoDocumento.RECHAZADO).toList();
        if (documentos.isEmpty()) {
            throw new IllegalStateException("El tramite no tiene documentos vigentes para compilar.");
        }
        List<String> sinPdf = documentos.stream().filter(d -> !almacen.existe(d.getArchivoRuta()))
                .map(d -> String.valueOf(d.getId())).toList();
        if (!sinPdf.isEmpty()) {
            throw new IllegalStateException("Falta el PDF de los documentos " + String.join(", ", sinPdf)
                    + " (adjuntelo con PDFDOCTRAMITE).");
        }
        List<byte[]> partes = new ArrayList<>();
        for (TramiteDocumento d : documentos) {
            byte[] contenido = leer(d.getArchivoRuta());
            // La foliacion del PDF debe coincidir con folio_inicio / folio_fin de cada documento
            int paginas = pdfService.contarPaginas(contenido, "documento " + d.getId());
            if (paginas != d.getCantidadPaginas()) {
                throw new IllegalStateException("El PDF del documento " + d.getId() + " tiene " + paginas
                        + " paginas, pero se declararon " + d.getCantidadPaginas() + ".");
            }
            partes.add(contenido);
        }
        return partes;
    }

    private List<byte[]> partesDescuento() {
        List<Adjunto> pdfs = Sesion.pdfs();
        if (pdfs.isEmpty()) {
            throw new IllegalArgumentException("Adjunte al correo los PDF del legajo (carta, formulario, fotocopia "
                    + "del Avance Academico e inscripcion GRL), en ese orden.");
        }
        pdfs.forEach(p -> pdfService.contarPaginas(p.contenido(), p.nombre()));
        return pdfs.stream().map(Adjunto::contenido).toList();
    }

    private byte[] leer(String ruta) {
        try {
            return almacen.leer(ruta);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + ruta + ": " + e.getMessage());
        }
    }

    private String tabla(String titulo, List<Expediente> expedientes) throws SQLException {
        if (expedientes.isEmpty()) {
            return Html.exito(titulo + ": el expediente aun no fue compilado.");
        }
        Map<Integer, String> usuarios = usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
        List<List<Object>> filas = expedientes.stream()
                .map(e -> Arrays.<Object>asList(e.getVersion(), e.getTotalFojas(), e.getHashSha256(), e.getRutaPdf(),
                        e.getCompiladoPor() == null ? null : usuarios.get(e.getCompiladoPor()),
                        e.isVigente() ? "Si" : "No"))
                .toList();
        return Html.tabla(titulo, List.of("Version", "Fojas", "SHA-256", "Archivo", "Compilado por", "Vigente"), filas);
    }
}
