package org.example.negocio;

import org.example.dato.RequisitoDato;
import org.example.dato.entity.Requisito;
import org.example.dato.enums.TipoTramite;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;

// RF-07 / RN-05: requisitos que se copian a cada tramite al crearlo (trg_tramite_despues_insert)
public class RequisitoNegocio {

    private static final int MAX_CODIGO = 30;
    private static final int MAX_DESCRIPCION = 255;
    private static final int MAX_PAIS = 80;

    private static final String FORMATO_REG =
            "REGREQUISITO[\"tipo\",\"codigo\",\"descripcion\",obligatorio,\"pais_aplica\"]";
    private static final String FORMATO_MOD =
            "MODREQUISITO[id,\"tipo\",\"codigo\",\"descripcion\",obligatorio,\"pais_aplica\"]";

    private final RequisitoDato requisitoDato;

    public RequisitoNegocio() {
        this(new RequisitoDato(new ConexionDB()));
    }

    public RequisitoNegocio(RequisitoDato requisitoDato) {
        this.requisitoDato = requisitoDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISREQUISITO[]  o  LISREQUISITO["tipo"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty()) {
            return tabla("Requisitos por tipo de tramite", listar());
        }
        Parametros.validarCantidad(parametros, 1, "LISREQUISITO[]  o  LISREQUISITO[\"tipo\"]");
        TipoTramite tipo = Parametros.parsearEnum(TipoTramite.class, parametros.getFirst(), "tipo de tramite");
        return tabla("Requisitos de " + tipo, requisitoDato.listarPorTipo(tipo));
    }

    // BUSREQUISITO[id]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSREQUISITO[id]");
        return tabla("Requisito encontrado", List.of(obtener(Parametros.parsearId(parametros.getFirst()))));
    }

    // REGREQUISITO["tipo","codigo","descripcion",obligatorio,"pais_aplica"]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 5, FORMATO_REG);
        Requisito requisito = registrar(Parametros.parsearEnum(TipoTramite.class, parametros.get(0), "tipo de tramite"),
                parametros.get(1), parametros.get(2), Parametros.parsearBooleano(parametros.get(3)), parametros.get(4));
        return tabla("Requisito registrado correctamente", List.of(requisito));
    }

    // MODREQUISITO[id,"tipo","codigo","descripcion",obligatorio,"pais_aplica"]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 6, FORMATO_MOD);
        Requisito requisito = modificar(Parametros.parsearId(parametros.get(0)),
                Parametros.parsearEnum(TipoTramite.class, parametros.get(1), "tipo de tramite"),
                parametros.get(2), parametros.get(3), Parametros.parsearBooleano(parametros.get(4)), parametros.get(5));
        return tabla("Requisito modificado correctamente (aplica a los tramites que se registren desde ahora)",
                List.of(requisito));
    }

    // DELREQUISITO[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELREQUISITO[id]");
        Integer id = Parametros.parsearId(parametros.getFirst());
        eliminar(id);
        return Html.exito("El requisito con id " + id + " fue eliminado correctamente.");
    }

    private String tabla(String titulo, List<Requisito> requisitos) {
        if (requisitos.isEmpty()) {
            return Html.exito("No hay requisitos registrados.");
        }
        List<List<Object>> filas = requisitos.stream()
                .map(r -> Arrays.<Object>asList(r.getId(), r.getTipo(), r.getCodigo(), r.getDescripcion(),
                        r.isObligatorio() ? "Si" : "No", r.getPaisAplica() == null ? "Todos" : r.getPaisAplica()))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Tipo", "Codigo", "Descripcion", "Obligatorio", "Pais"), filas);
    }

    // ===================== OPERACIONES =====================

    public Requisito registrar(TipoTramite tipo, String codigo, String descripcion, boolean obligatorio,
                               String paisAplica) throws SQLException {
        Requisito requisito = construir(tipo, codigo, descripcion, obligatorio, paisAplica);
        validarCodigoLibre(requisito, null);
        return requisitoDato.guardar(requisito);
    }

    public Requisito modificar(Integer id, TipoTramite tipo, String codigo, String descripcion, boolean obligatorio,
                               String paisAplica) throws SQLException {
        obtener(id);
        Requisito requisito = construir(tipo, codigo, descripcion, obligatorio, paisAplica);
        requisito.setId(id);
        validarCodigoLibre(requisito, id);
        requisitoDato.actualizar(requisito);
        return requisito;
    }

    // Si ya se asigno a tramites se conserva: su verificacion forma parte del historial del tramite
    public void eliminar(Integer id) throws SQLException {
        obtener(id);
        if (requisitoDato.tieneReferencias(id)) {
            throw new IllegalStateException("No se puede eliminar el requisito: ya fue asignado a tramites. "
                    + "Puede marcarlo como no obligatorio con MODREQUISITO.");
        }
        requisitoDato.eliminar(id);
    }

    public Requisito obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id del requisito debe ser un numero positivo.");
        }
        Requisito requisito = requisitoDato.buscarPorId(id);
        if (requisito == null) {
            throw new IllegalArgumentException("No existe un requisito con id " + id + ".");
        }
        return requisito;
    }

    public List<Requisito> listar() throws SQLException {
        return requisitoDato.listar();
    }

    // UNIQUE (tipo, codigo)
    private void validarCodigoLibre(Requisito requisito, Integer idActual) throws SQLException {
        Requisito mismo = requisitoDato.buscarPorTipoYCodigo(requisito.getTipo(), requisito.getCodigo());
        if (mismo != null && !mismo.getId().equals(idActual)) {
            throw new IllegalArgumentException("Ya existe un requisito " + requisito.getTipo() + " con el codigo '"
                    + requisito.getCodigo() + "'.");
        }
    }

    private Requisito construir(TipoTramite tipo, String codigo, String descripcion, boolean obligatorio,
                                String paisAplica) {
        if (tipo == null) {
            throw new IllegalArgumentException("El tipo de tramite es obligatorio.");
        }
        Requisito requisito = new Requisito();
        requisito.setTipo(tipo);
        requisito.setCodigo(requerido(codigo, "codigo", MAX_CODIGO).toUpperCase());
        requisito.setDescripcion(requerido(descripcion, "descripcion", MAX_DESCRIPCION));
        requisito.setObligatorio(obligatorio);

        // El trigger del tramite guarda el pais en mayusculas y lo compara por igualdad
        String pais = opcional(paisAplica, "pais", MAX_PAIS);
        if (pais != null && tipo == TipoTramite.DESCUENTO_DIPLOMADO) {
            throw new IllegalArgumentException("Los requisitos de DESCUENTO_DIPLOMADO no dependen del pais: "
                    + "ese tramite siempre es NACIONAL.");
        }
        requisito.setPaisAplica(pais == null ? null : pais.toUpperCase());
        return requisito;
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

    private String opcional(String valor, String campo, int maxLongitud) {
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        return requerido(valor, campo, maxLongitud);
    }
}
