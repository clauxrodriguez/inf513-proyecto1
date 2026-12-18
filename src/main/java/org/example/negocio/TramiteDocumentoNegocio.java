package org.example.negocio;

import org.example.dato.CatalogoDocumentoDato;
import org.example.dato.ExpedienteDato;
import org.example.dato.TramiteDato;
import org.example.dato.TramiteDocumentoDato;
import org.example.dato.entity.CatalogoDocumento;
import org.example.dato.enums.EstadoDocumento;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.TramiteDocumento;
import org.example.dato.enums.UnidadCobro;
import org.example.services.Adjunto;
import org.example.services.Almacen;
import org.example.services.ConexionDB;
import org.example.services.PdfService;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// CU3 - RF-04 / RF-05 / RF-07: documentos del catálogo, su PDF escaneado, firmas precedentes y valorado de caja
public class TramiteDocumentoNegocio {

    private static final int MAX_VALORADO = 40;
    private static final String FORMATO_REG = "REGDOCTRAMITE[tramite_id|\"codigo\",catalogo_documento_id,"
            + "cantidad_paginas,cantidad_materias,emitido_por_uagrm]  (+ PDF adjunto opcional)";
    private static final String FORMATO_MOD = "MODDOCTRAMITE[id,catalogo_documento_id,cantidad_paginas,"
            + "cantidad_materias,emitido_por_uagrm]";

    private final TramiteDocumentoDato documentoDato;
    private final TramiteDato tramiteDato;
    private final CatalogoDocumentoDato catalogoDato;
    private final ExpedienteDato expedienteDato;
    private final Almacen almacen;
    private final PdfService pdfService;

    public TramiteDocumentoNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.documentoDato = new TramiteDocumentoDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.catalogoDato = new CatalogoDocumentoDato(conexion);
        this.expedienteDato = new ExpedienteDato(conexion);
        this.almacen = new Almacen();
        this.pdfService = new PdfService();
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISDOCTRAMITE[tramite_id|"codigo"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "LISDOCTRAMITE[tramite_id|\"codigo\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        return tabla("Documentos del trámite " + tramite.getCodigo(), documentoDato.listarPorTramite(tramite.getId()));
    }

    // REGDOCTRAMITE[tramite_id|"codigo",catalogo_documento_id,cantidad_paginas,cantidad_materias,emitido_por_uagrm]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 5, FORMATO_REG);
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.get(0));
        TramiteDocumento documento = construir(parametros, 1);
        documento.setTramiteId(tramite.getId());
        Adjunto pdf = pdfUnicoOpcional();

        TramiteDocumento registrado = registrar(tramite, documento, pdf);
        String aviso = registrado.getEstado() == EstadoDocumento.RECHAZADO
                ? "Documento RECHAZADO: no fue emitido por la UAGRM y se remite a su entidad de origen."
                : "Documento registrado. Arancel esperado del valorado: Bs " + registrado.getArancelEsperado()
                + (registrado.getArchivoRuta() == null ? ". Falta adjuntar el PDF (PDFDOCTRAMITE)." : ".");
        return Html.exito(aviso) + tabla("Documento", List.of(registrado));
    }

    // MODDOCTRAMITE[id,catalogo_documento_id,cantidad_paginas,cantidad_materias,emitido_por_uagrm]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 5, FORMATO_MOD);
        TramiteDocumento actual = obtener(Parametros.parsearId(parametros.get(0)));
        TramiteDocumento cambios = construir(parametros, 1);
        cambios.setId(actual.getId());
        cambios.setTramiteId(actual.getTramiteId());
        return tabla("Documento modificado correctamente", List.of(modificar(actual, cambios)));
    }

    // PDFDOCTRAMITE[id]  + un PDF adjunto
    public String adjuntarPdf(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "PDFDOCTRAMITE[id]  (adjunte un PDF al correo)");
        Adjunto pdf = pdfUnicoOpcional();
        if (pdf == null) {
            throw new IllegalArgumentException("Adjunte al correo el PDF escaneado del documento.");
        }
        TramiteDocumento documento = obtener(Parametros.parsearId(parametros.getFirst()));
        Tramite tramite = editable(documento.getTramiteId());
        guardarPdf(tramite, documento, pdf);
        expedienteDato.invalidarVigente(tramite.getId());
        return tabla("PDF adjuntado correctamente (" + pdf.nombre() + ")", List.of(obtener(documento.getId())));
    }

    // VALDOCTRAMITE[id,"nro_valorado",importe]
    public String registrarValorado(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 3, "VALDOCTRAMITE[id,\"nro_valorado\",importe]");
        TramiteDocumento documento = obtener(Parametros.parsearId(parametros.get(0)));
        editable(documento.getTramiteId());
        String nro = Parametros.texto(parametros.get(1), "N° de valorado", MAX_VALORADO).toUpperCase();
        BigDecimal importe = Parametros.parsearMonto(parametros.get(2), "importe del valorado", 8);
        if (importe.signum() <= 0) {
            throw new IllegalArgumentException("El importe del valorado debe ser mayor a 0.");
        }
        // nro_valorado es UNIQUE: un mismo comprobante de caja no respalda dos documentos
        TramiteDocumento usado = documentoDato.buscarPorValorado(nro);
        if (usado != null && !usado.getId().equals(documento.getId())) {
            throw new IllegalArgumentException("El valorado " + nro + " ya está registrado en el documento "
                    + usado.getId() + ".");
        }
        TramiteDocumento actualizado = documentoDato.registrarValorado(documento.getId(), nro, importe);
        BigDecimal falta = actualizado.getArancelEsperado().subtract(importe);
        String aviso = falta.signum() > 0
                ? "Valorado registrado, pero NO cubre el arancel: faltan Bs " + falta
                  + " (se registró la observación VALORADO_INSUFICIENTE)."
                : "Valorado registrado: cubre el arancel esperado de Bs " + actualizado.getArancelEsperado() + ".";
        return Html.exito(aviso) + tabla("Documento", List.of(actualizado));
    }

    // FIRDOCTRAMITE[id,true|false]  (RN-04: cadena de firmas precedentes completa, ver LISFIRMAPREC)
    public String verificarFirmas(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "FIRDOCTRAMITE[id,true|false]");
        TramiteDocumento documento = obtener(Parametros.parsearId(parametros.get(0)));
        editable(documento.getTramiteId());
        boolean verificadas = Parametros.parsearBooleano(parametros.get(1));
        return tabla("Firmas precedentes " + (verificadas ? "verificadas" : "marcadas como incompletas"),
                List.of(documentoDato.marcarFirmas(documento.getId(), verificadas)));
    }

    // DELDOCTRAMITE[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELDOCTRAMITE[id]");
        TramiteDocumento documento = obtener(Parametros.parsearId(parametros.getFirst()));
        editable(documento.getTramiteId());
        documentoDato.eliminar(documento.getId());
        almacen.eliminar(documento.getArchivoRuta());
        expedienteDato.invalidarVigente(documento.getTramiteId());
        return Html.exito("El documento " + documento.getId() + " fue quitado del trámite.");
    }

    // ===================== OPERACIONES =====================

    public TramiteDocumento registrar(Tramite tramite, TramiteDocumento documento, Adjunto pdf) throws SQLException {
        TramiteNegocio.validarTipo(tramite, TipoTramite.LEGALIZACION);
        TramiteNegocio.validarEditable(tramite);
        validarCatalogo(documento);
        if (pdf != null) {
            validarPaginas(pdf, documento.getCantidadPaginas());
        }
        TramiteDocumento registrado = documentoDato.guardar(documento);
        if (pdf != null) {
            guardarPdf(tramite, registrado, pdf);
            registrado = obtener(registrado.getId());
        }
        expedienteDato.invalidarVigente(tramite.getId());
        return registrado;
    }

    public TramiteDocumento modificar(TramiteDocumento actual, TramiteDocumento cambios) throws SQLException {
        editable(actual.getTramiteId());
        validarCatalogo(cambios);
        // El PDF ya cargado debe seguir coincidiendo con la cantidad de páginas declarada
        if (actual.getArchivoRuta() != null && !actual.getCantidadPaginas().equals(cambios.getCantidadPaginas())) {
            throw new IllegalArgumentException("El PDF cargado tiene " + actual.getCantidadPaginas() + " páginas. "
                    + "Para cambiar la cantidad, adjunte el PDF corregido con PDFDOCTRAMITE y luego modifique.");
        }
        TramiteDocumento actualizado = documentoDato.actualizar(cambios);
        expedienteDato.invalidarVigente(actual.getTramiteId());
        return actualizado;
    }

    public TramiteDocumento obtener(Integer id) throws SQLException {
        TramiteDocumento documento = documentoDato.buscarPorId(id);
        if (documento == null) {
            throw new IllegalArgumentException("No existe un documento de trámite con id " + id + ".");
        }
        return documento;
    }

    public String tabla(String titulo, List<TramiteDocumento> documentos) throws SQLException {
        if (documentos.isEmpty()) {
            return Html.exito(titulo + ": sin documentos registrados.");
        }
        Map<Integer, String> catalogo = catalogoDato.listar().stream()
                .collect(Collectors.toMap(CatalogoDocumento::getId, CatalogoDocumento::getNombre));
        List<List<Object>> filas = documentos.stream()
                .map(d -> Arrays.<Object>asList(d.getId(), catalogo.get(d.getCatalogoDocumentoId()), d.getCantidadPaginas(),
                        d.getCantidadMaterias(), d.isEmitidoPorUagrm() ? "Sí" : "No",
                        d.isFirmasVerificadas() ? "Sí" : "No", d.getNroValorado(),
                        d.getImporteValorado() == null ? null : "Bs " + d.getImporteValorado(),
                        "Bs " + d.getArancelEsperado(),
                        d.getFolioInicio() == null ? null : d.getFolioInicio() + " - " + d.getFolioFin(),
                        d.getArchivoRuta() == null ? "No" : "Sí", d.getEstado()))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Documento", "Páginas", "Materias", "UAGRM", "Firmas verificadas",
                "Valorado", "Importe", "Arancel esperado", "Folios", "PDF", "Estado"), filas);
    }

    // ===================== PRIVADOS =====================

    private TramiteDocumento construir(LinkedList<String> p, int i) {
        TramiteDocumento documento = new TramiteDocumento();
        documento.setCatalogoDocumentoId(Parametros.parsearId(p.get(i)));
        documento.setCantidadPaginas(Parametros.parsearEnteroPositivo(p.get(i + 1), "cantidad de páginas"));
        String materias = p.get(i + 2);
        documento.setCantidadMaterias(materias == null || materias.isBlank() ? null
                : Parametros.parsearEnteroPositivo(materias, "cantidad de materias"));
        documento.setEmitidoPorUagrm(Parametros.parsearBooleano(p.get(i + 3)));
        return documento;
    }

    // RF-04: documento vigente del catálogo; el arancel por MATERIA exige la cantidad de materias
    private void validarCatalogo(TramiteDocumento documento) throws SQLException {
        CatalogoDocumento catalogo = catalogoDato.buscarPorId(documento.getCatalogoDocumentoId());
        if (catalogo == null) {
            throw new IllegalArgumentException("No existe un documento en el catálogo con id "
                    + documento.getCatalogoDocumentoId() + ".");
        }
        if (!catalogo.isActivo()) {
            throw new IllegalArgumentException("El documento '" + catalogo.getNombre() + "' está inactivo en el catálogo.");
        }
        if (catalogo.getUnidadCobro() == UnidadCobro.MATERIA && documento.getCantidadMaterias() == null) {
            throw new IllegalArgumentException("El valorado de '" + catalogo.getNombre()
                    + "' se calcula por materia: indique la cantidad de materias.");
        }
    }

    private Tramite editable(Integer tramiteId) throws SQLException {
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, tramiteId);
        TramiteNegocio.validarEditable(tramite);
        return tramite;
    }

    private Adjunto pdfUnicoOpcional() {
        List<Adjunto> pdfs = Sesion.pdfs();
        if (pdfs.size() > 1) {
            throw new IllegalArgumentException("Adjunte un solo PDF por documento (se recibieron " + pdfs.size() + ").");
        }
        return pdfs.isEmpty() ? null : pdfs.getFirst();
    }

    // RF-04: la cantidad de páginas declarada debe coincidir con el escaneado
    private void validarPaginas(Adjunto pdf, int declaradas) {
        int paginas = pdfService.contarPaginas(pdf.contenido(), pdf.nombre());
        if (paginas != declaradas) {
            throw new IllegalArgumentException("El PDF '" + pdf.nombre() + "' tiene " + paginas
                    + " páginas, pero se declararon " + declaradas + ".");
        }
    }

    private void guardarPdf(Tramite tramite, TramiteDocumento documento, Adjunto pdf) throws SQLException {
        validarPaginas(pdf, documento.getCantidadPaginas());
        String ruta = "tramites/" + tramite.getCodigo() + "/doc-" + documento.getId() + ".pdf";
        try {
            almacen.guardar(ruta, pdf.contenido());
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el PDF en el servidor: " + e.getMessage());
        }
        documentoDato.actualizarArchivo(documento.getId(), ruta);
    }
}
