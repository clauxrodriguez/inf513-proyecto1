package org.example.negocio;

import org.example.dato.CatalogoDocumentoDato;
import org.example.dato.CatalogoFirmaPrecedenteDato;
import org.example.dato.UnidadOrigenDato;
import org.example.dato.entity.CatalogoDocumento;
import org.example.dato.entity.CatalogoFirmaPrecedente;
import org.example.dato.entity.UnidadOrigen;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// RN-04 / RF-06: cadena de firmas y sellos que cada documento debe traer antes de llegar a Vicerrectorado
public class CatalogoFirmaPrecedenteNegocio {

    private static final int MAX_CARGO = 150;

    private static final String FORMATO_REG =
            "REGFIRMAPREC[catalogo_documento_id,orden,unidad_id,\"cargo_firmante\",requiere_sello]";
    private static final String FORMATO_MOD =
            "MODFIRMAPREC[id,catalogo_documento_id,orden,unidad_id,\"cargo_firmante\",requiere_sello]";

    private final CatalogoFirmaPrecedenteDato firmaDato;
    private final CatalogoDocumentoDato catalogoDocumentoDato;
    private final UnidadOrigenDato unidadOrigenDato;

    public CatalogoFirmaPrecedenteNegocio() {
        this(new CatalogoFirmaPrecedenteDato(new ConexionDB()), new CatalogoDocumentoDato(new ConexionDB()),
                new UnidadOrigenDato(new ConexionDB()));
    }

    public CatalogoFirmaPrecedenteNegocio(CatalogoFirmaPrecedenteDato firmaDato,
                                          CatalogoDocumentoDato catalogoDocumentoDato,
                                          UnidadOrigenDato unidadOrigenDato) {
        this.firmaDato = firmaDato;
        this.catalogoDocumentoDato = catalogoDocumentoDato;
        this.unidadOrigenDato = unidadOrigenDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISFIRMAPREC[]  o  LISFIRMAPREC[catalogo_documento_id]  o  LISFIRMAPREC["codigo_documento"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty()) {
            return tabla("Firmas precedentes del catálogo", listar());
        }
        Parametros.validarCantidad(parametros, 1,
                "LISFIRMAPREC[]  o  LISFIRMAPREC[catalogo_documento_id]  o  LISFIRMAPREC[\"codigo_documento\"]");
        String valor = parametros.getFirst();
        CatalogoDocumento documento = Parametros.esNumero(valor)
                ? obtenerDocumento(Integer.parseInt(valor)) : obtenerDocumentoPorCodigo(valor);
        return tabla("Cadena de firmas de " + documento.getNombre(), firmaDato.listarPorDocumento(documento.getId()));
    }

    // REGFIRMAPREC[catalogo_documento_id,orden,unidad_id,"cargo_firmante",requiere_sello]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 5, FORMATO_REG);
        CatalogoFirmaPrecedente firma = registrar(Parametros.parsearId(parametros.get(0)),
                Parametros.parsearEnteroPositivo(parametros.get(1), "orden"), Parametros.parsearId(parametros.get(2)),
                parametros.get(3), Parametros.parsearBooleano(parametros.get(4)));
        return tabla("Firma precedente registrada correctamente", List.of(firma));
    }

    // MODFIRMAPREC[id,catalogo_documento_id,orden,unidad_id,"cargo_firmante",requiere_sello]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 6, FORMATO_MOD);
        CatalogoFirmaPrecedente firma = modificar(Parametros.parsearId(parametros.get(0)),
                Parametros.parsearId(parametros.get(1)), Parametros.parsearEnteroPositivo(parametros.get(2), "orden"),
                Parametros.parsearId(parametros.get(3)), parametros.get(4),
                Parametros.parsearBooleano(parametros.get(5)));
        return tabla("Firma precedente modificada correctamente", List.of(firma));
    }

    // DELFIRMAPREC[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELFIRMAPREC[id]");
        Integer id = Parametros.parsearId(parametros.getFirst());
        eliminar(id);
        return Html.exito("La firma precedente con id " + id + " fue eliminada correctamente.");
    }

    private String tabla(String titulo, List<CatalogoFirmaPrecedente> firmas) throws SQLException {
        if (firmas.isEmpty()) {
            return Html.exito("No hay firmas precedentes registradas.");
        }
        Map<Integer, String> documentos = catalogoDocumentoDato.listar().stream()
                .collect(Collectors.toMap(CatalogoDocumento::getId, CatalogoDocumento::getNombre));
        Map<Integer, String> unidades = unidadOrigenDato.listar().stream()
                .collect(Collectors.toMap(UnidadOrigen::getId, UnidadOrigen::getNombre));
        List<List<Object>> filas = firmas.stream()
                .map(f -> Arrays.<Object>asList(f.getId(), documentos.get(f.getCatalogoDocumentoId()), f.getOrden(),
                        unidades.get(f.getUnidadId()), f.getCargoFirmante(), f.isRequiereSello() ? "Sí" : "No"))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Documento", "Orden", "Unidad", "Cargo firmante", "Requiere sello"),
                filas);
    }

    // ===================== OPERACIONES =====================

    public CatalogoFirmaPrecedente registrar(Integer catalogoDocumentoId, int orden, Integer unidadId,
                                             String cargoFirmante, boolean requiereSello) throws SQLException {
        CatalogoFirmaPrecedente firma = construir(catalogoDocumentoId, orden, unidadId, cargoFirmante, requiereSello);
        validarReferencias(firma);
        validarOrdenLibre(firma, null);
        return firmaDato.guardar(firma);
    }

    public CatalogoFirmaPrecedente modificar(Integer id, Integer catalogoDocumentoId, int orden, Integer unidadId,
                                             String cargoFirmante, boolean requiereSello) throws SQLException {
        obtener(id);
        CatalogoFirmaPrecedente firma = construir(catalogoDocumentoId, orden, unidadId, cargoFirmante, requiereSello);
        firma.setId(id);
        validarReferencias(firma);
        validarOrdenLibre(firma, id);
        firmaDato.actualizar(firma);
        return firma;
    }

    public void eliminar(Integer id) throws SQLException {
        obtener(id);
        firmaDato.eliminar(id);
    }

    public CatalogoFirmaPrecedente obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id de la firma precedente debe ser un número positivo.");
        }
        CatalogoFirmaPrecedente firma = firmaDato.buscarPorId(id);
        if (firma == null) {
            throw new IllegalArgumentException("No existe una firma precedente con id " + id + ".");
        }
        return firma;
    }

    public List<CatalogoFirmaPrecedente> listar() throws SQLException {
        return firmaDato.listar();
    }

    public List<CatalogoFirmaPrecedente> listarPorDocumento(Integer catalogoDocumentoId) throws SQLException {
        return firmaDato.listarPorDocumento(obtenerDocumento(catalogoDocumentoId).getId());
    }

    private void validarReferencias(CatalogoFirmaPrecedente firma) throws SQLException {
        obtenerDocumento(firma.getCatalogoDocumentoId());
        if (unidadOrigenDato.buscarPorId(firma.getUnidadId()) == null) {
            throw new IllegalArgumentException("No existe una unidad de origen con id " + firma.getUnidadId() + ".");
        }
    }

    // UNIQUE (catalogo_documento_id, orden): cada posición de la cadena es única por documento
    private void validarOrdenLibre(CatalogoFirmaPrecedente firma, Integer idActual) throws SQLException {
        CatalogoFirmaPrecedente ocupado =
                firmaDato.buscarPorDocumentoYOrden(firma.getCatalogoDocumentoId(), firma.getOrden());
        if (ocupado != null && !ocupado.getId().equals(idActual)) {
            throw new IllegalArgumentException("El documento ya tiene una firma en el orden " + firma.getOrden()
                    + " (id " + ocupado.getId() + ").");
        }
    }

    private CatalogoDocumento obtenerDocumento(Integer id) throws SQLException {
        CatalogoDocumento documento = catalogoDocumentoDato.buscarPorId(id);
        if (documento == null) {
            throw new IllegalArgumentException("No existe un documento en el catálogo con id " + id + ".");
        }
        return documento;
    }

    private CatalogoDocumento obtenerDocumentoPorCodigo(String codigo) throws SQLException {
        String codigoLimpio = codigo == null ? "" : codigo.trim().toUpperCase();
        CatalogoDocumento documento = catalogoDocumentoDato.buscarPorCodigo(codigoLimpio);
        if (documento == null) {
            throw new IllegalArgumentException("No existe un documento con el código '" + codigoLimpio + "'.");
        }
        return documento;
    }

    private CatalogoFirmaPrecedente construir(Integer catalogoDocumentoId, int orden, Integer unidadId,
                                              String cargoFirmante, boolean requiereSello) {
        if (orden <= 0) {
            throw new IllegalArgumentException("El orden debe ser un número entero mayor a 0.");
        }
        CatalogoFirmaPrecedente firma = new CatalogoFirmaPrecedente();
        firma.setCatalogoDocumentoId(catalogoDocumentoId);
        firma.setOrden(orden);
        firma.setUnidadId(unidadId);
        firma.setCargoFirmante(requerido(cargoFirmante, "cargo firmante", MAX_CARGO));
        firma.setRequiereSello(requiereSello);
        return firma;
    }

    private String requerido(String valor, String campo, int maxLongitud) {
        if (valor == null || valor.trim().isEmpty()) {
            throw new IllegalArgumentException("El campo " + campo + " es obligatorio.");
        }
        String limpio = valor.trim();
        if (limpio.length() > maxLongitud) {
            throw new IllegalArgumentException("El campo " + campo + " no puede superar " + maxLongitud + " caracteres.");
        }
        return limpio;
    }
}
