package org.example.negocio;

import org.example.dato.CatalogoDocumentoDato;
import org.example.dato.UnidadOrigenDato;
import org.example.dato.entity.CatalogoDocumento;
import org.example.dato.enums.UnidadCobro;
import org.example.dato.entity.UnidadOrigen;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class CatalogoDocumentoNegocio {

    private static final int MAX_CODIGO = 30;
    private static final int MAX_NOMBRE = 200;
    // NUMERIC(8,2): hasta 999999.99
    private static final BigDecimal MAX_ARANCEL = new BigDecimal("999999.99");

    private static final String FORMATO_REG =
            "REGCATDOCUMENTO[\"codigo\",\"nombre\",unidad_emisora_id,\"unidad_cobro\",arancel_referencial]";
    private static final String FORMATO_MOD =
            "MODCATDOCUMENTO[id,\"codigo\",\"nombre\",unidad_emisora_id,\"unidad_cobro\",arancel_referencial]";

    private final CatalogoDocumentoDato catalogoDocumentoDato;
    private final UnidadOrigenDato unidadOrigenDato;

    public CatalogoDocumentoNegocio() {
        this(new CatalogoDocumentoDato(new ConexionDB()), new UnidadOrigenDato(new ConexionDB()));
    }

    public CatalogoDocumentoNegocio(CatalogoDocumentoDato catalogoDocumentoDato, UnidadOrigenDato unidadOrigenDato) {
        this.catalogoDocumentoDato = catalogoDocumentoDato;
        this.unidadOrigenDato = unidadOrigenDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISCATDOCUMENTO[]  o  LISCATDOCUMENTO["activos"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.size() == 1 && "activos".equalsIgnoreCase(parametros.getFirst().trim())) {
            return tabla("Documentos legalizables vigentes", listarActivos());
        }
        Parametros.validarCantidad(parametros, 0, "LISCATDOCUMENTO[]  o  LISCATDOCUMENTO[\"activos\"]");
        return tabla("Catálogo de documentos", listar());
    }

    // BUSCATDOCUMENTO[id] o BUSCATDOCUMENTO["codigo"]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSCATDOCUMENTO[id] o BUSCATDOCUMENTO[\"codigo\"]");
        String valor = parametros.getFirst();
        CatalogoDocumento documento = Parametros.esNumero(valor)
                ? obtener(Integer.parseInt(valor)) : obtenerPorCodigo(valor);
        return tabla("Documento encontrado", List.of(documento));
    }

    // REGCATDOCUMENTO["codigo","nombre",unidad_emisora_id,"unidad_cobro",arancel_referencial]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 5, FORMATO_REG);
        CatalogoDocumento documento = registrar(parametros.get(0), parametros.get(1),
                Parametros.parsearId(parametros.get(2)), parsearUnidadCobro(parametros.get(3)),
                parsearArancel(parametros.get(4)));
        return tabla("Documento registrado correctamente en el catálogo", List.of(documento));
    }

    // MODCATDOCUMENTO[id,"codigo","nombre",unidad_emisora_id,"unidad_cobro",arancel_referencial]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 6, FORMATO_MOD);
        Integer id = Parametros.parsearId(parametros.get(0));
        CatalogoDocumento documento = modificar(id, parametros.get(1), parametros.get(2),
                Parametros.parsearId(parametros.get(3)), parsearUnidadCobro(parametros.get(4)),
                parsearArancel(parametros.get(5)));
        return tabla("Documento modificado correctamente", List.of(documento));
    }

    // ESTCATDOCUMENTO[id,true|false]
    public String cambiarEstado(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "ESTCATDOCUMENTO[id,true|false]");
        Integer id = Parametros.parsearId(parametros.get(0));
        CatalogoDocumento documento = cambiarEstado(id, Parametros.parsearBooleano(parametros.get(1)));
        return tabla("Documento " + (documento.isActivo() ? "activado" : "desactivado") + " correctamente",
                List.of(documento));
    }

    // DELCATDOCUMENTO[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELCATDOCUMENTO[id]");
        Integer id = Parametros.parsearId(parametros.getFirst());
        eliminar(id);
        return Html.exito("El documento con id " + id + " fue eliminado del catálogo correctamente.");
    }

    private String tabla(String titulo, List<CatalogoDocumento> documentos) throws SQLException {
        if (documentos.isEmpty()) {
            return Html.exito("No hay documentos registrados en el catálogo.");
        }
        Map<Integer, String> unidades = unidadOrigenDato.listar().stream()
                .collect(Collectors.toMap(UnidadOrigen::getId, UnidadOrigen::getNombre));
        List<List<Object>> filas = documentos.stream()
                .map(d -> Arrays.<Object>asList(d.getId(), d.getCodigo(), d.getNombre(),
                        unidades.get(d.getUnidadEmisoraId()), d.getUnidadCobro(),
                        "Bs. " + d.getArancelReferencial(), d.isActivo() ? "Activo" : "Inactivo"))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Código", "Nombre", "Unidad emisora", "Unidad de cobro",
                "Arancel referencial", "Estado"), filas);
    }

    // ===================== OPERACIONES =====================

    public CatalogoDocumento registrar(String codigo, String nombre, Integer unidadEmisoraId,
                                       UnidadCobro unidadCobro, BigDecimal arancel) throws SQLException {
        CatalogoDocumento documento = construir(codigo, nombre, unidadEmisoraId, unidadCobro, arancel);
        validarUnidadEmisora(unidadEmisoraId);

        if (catalogoDocumentoDato.buscarPorCodigo(documento.getCodigo()) != null) {
            throw new IllegalArgumentException("Ya existe un documento con el código '" + documento.getCodigo() + "'.");
        }
        documento.setActivo(true);
        return catalogoDocumentoDato.guardar(documento);
    }

    public CatalogoDocumento modificar(Integer id, String codigo, String nombre, Integer unidadEmisoraId,
                                       UnidadCobro unidadCobro, BigDecimal arancel) throws SQLException {
        CatalogoDocumento actual = obtener(id);
        CatalogoDocumento documento = construir(codigo, nombre, unidadEmisoraId, unidadCobro, arancel);
        validarUnidadEmisora(unidadEmisoraId);
        documento.setId(id);
        documento.setActivo(actual.isActivo());

        CatalogoDocumento mismoCodigo = catalogoDocumentoDato.buscarPorCodigo(documento.getCodigo());
        if (mismoCodigo != null && !mismoCodigo.getId().equals(id)) {
            throw new IllegalArgumentException("Ya existe otro documento con el código '" + documento.getCodigo() + "'.");
        }
        catalogoDocumentoDato.actualizar(documento);
        return documento;
    }

    public CatalogoDocumento cambiarEstado(Integer id, boolean activo) throws SQLException {
        CatalogoDocumento documento = obtener(id);
        if (documento.isActivo() == activo) {
            throw new IllegalStateException("El documento ya se encuentra " + (activo ? "activo" : "inactivo") + ".");
        }
        catalogoDocumentoDato.cambiarEstado(id, activo);
        documento.setActivo(activo);
        return documento;
    }

    // Si ya se usó en trámites solo se permite desactivarlo, para no perder el historial
    public void eliminar(Integer id) throws SQLException {
        obtener(id);
        if (catalogoDocumentoDato.tieneReferencias(id)) {
            throw new IllegalStateException("No se puede eliminar el documento: ya fue utilizado en trámites. "
                    + "Desactívelo con ESTCATDOCUMENTO[" + id + ",false].");
        }
        catalogoDocumentoDato.eliminar(id);
    }

    public CatalogoDocumento obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id del documento debe ser un número positivo.");
        }
        CatalogoDocumento documento = catalogoDocumentoDato.buscarPorId(id);
        if (documento == null) {
            throw new IllegalArgumentException("No existe un documento en el catálogo con id " + id + ".");
        }
        return documento;
    }

    public CatalogoDocumento obtenerPorCodigo(String codigo) throws SQLException {
        String codigoLimpio = requerido(codigo, "código", MAX_CODIGO).toUpperCase();
        CatalogoDocumento documento = catalogoDocumentoDato.buscarPorCodigo(codigoLimpio);
        if (documento == null) {
            throw new IllegalArgumentException("No existe un documento con el código '" + codigoLimpio + "'.");
        }
        return documento;
    }

    public List<CatalogoDocumento> listar() throws SQLException {
        return catalogoDocumentoDato.listar();
    }

    public List<CatalogoDocumento> listarActivos() throws SQLException {
        return catalogoDocumentoDato.listarActivos();
    }

    private void validarUnidadEmisora(Integer unidadEmisoraId) throws SQLException {
        if (unidadEmisoraId == null || unidadOrigenDato.buscarPorId(unidadEmisoraId) == null) {
            throw new IllegalArgumentException("No existe una unidad de origen con id " + unidadEmisoraId + ".");
        }
    }

    private CatalogoDocumento construir(String codigo, String nombre, Integer unidadEmisoraId,
                                        UnidadCobro unidadCobro, BigDecimal arancel) {
        if (unidadCobro == null) {
            throw new IllegalArgumentException("La unidad de cobro es obligatoria.");
        }
        validarArancel(arancel);

        CatalogoDocumento documento = new CatalogoDocumento();
        documento.setCodigo(requerido(codigo, "código", MAX_CODIGO).toUpperCase());
        documento.setNombre(requerido(nombre, "nombre", MAX_NOMBRE));
        documento.setUnidadEmisoraId(unidadEmisoraId);
        documento.setUnidadCobro(unidadCobro);
        documento.setArancelReferencial(arancel);
        return documento;
    }

    private void validarArancel(BigDecimal arancel) {
        if (arancel == null) {
            throw new IllegalArgumentException("El arancel referencial es obligatorio.");
        }
        if (arancel.signum() < 0) {
            throw new IllegalArgumentException("El arancel referencial no puede ser negativo.");
        }
        if (arancel.scale() > 2) {
            throw new IllegalArgumentException("El arancel referencial admite como máximo 2 decimales.");
        }
        if (arancel.compareTo(MAX_ARANCEL) > 0) {
            throw new IllegalArgumentException("El arancel referencial no puede superar Bs. " + MAX_ARANCEL + ".");
        }
    }

    private UnidadCobro parsearUnidadCobro(String valor) {
        String limpio = valor == null ? "" : valor.trim().toUpperCase();
        try {
            return UnidadCobro.valueOf(limpio);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unidad de cobro inválida: '" + valor + "'. Use FOJA, MATERIA o DOCUMENTO.");
        }
    }

    private BigDecimal parsearArancel(String valor) {
        String limpio = valor == null ? "" : valor.trim().replace(',', '.');
        if (!limpio.matches("\\d{1,6}(\\.\\d{1,2})?")) {
            throw new IllegalArgumentException("El arancel referencial debe ser un monto válido (ej. 15 o 45.50): '"
                    + valor + "'.");
        }
        return new BigDecimal(limpio);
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
