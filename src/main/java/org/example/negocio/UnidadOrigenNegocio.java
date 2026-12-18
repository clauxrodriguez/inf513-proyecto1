package org.example.negocio;

import org.example.dato.UnidadOrigenDato;
import org.example.dato.entity.UnidadOrigen;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;

public class UnidadOrigenNegocio {

    private static final int MAX_CODIGO = 30;
    private static final int MAX_NOMBRE = 150;

    private final UnidadOrigenDato unidadOrigenDato;

    public UnidadOrigenNegocio(){
        this(new UnidadOrigenDato(new ConexionDB()));
    }

    public UnidadOrigenNegocio(UnidadOrigenDato unidadOrigenDato) {
        this.unidadOrigenDato = unidadOrigenDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISUNIDADORIGEN[]
    public String listar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "LISUNIDADORIGEN[]");
        return tabla("Listado de unidades de origen", listar());
    }

    // BUSUNIDADORIGEN[id] o BUSUNIDADORIGEN["codigo"]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSUNIDADORIGEN[id] o BUSUNIDADORIGEN[\"codigo\"]");
        String valor = parametros.getFirst();
        UnidadOrigen origen = Parametros.esNumero(valor) ? obtener(Integer.parseInt(valor)) : obtenerPorCodigo(valor);
        return tabla("Unidad de origen encontrada", List.of(origen));
    }

    // REGUNIDADORIGEN["codigo","nombre"]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "REGUNIDADORIGEN[\"codigo\",\"nombre\"]");
        UnidadOrigen origen = registrar(parametros.get(0), parametros.get(1));
        return tabla("Unidad de origen registrada correctamente", List.of(origen));
    }

    public UnidadOrigen registrar(String codigo, String nombre) throws SQLException {
        UnidadOrigen origen = construir(codigo, nombre);

        if (unidadOrigenDato.buscarPorCodigo(origen.getCodigo()) != null) {
            throw new IllegalArgumentException("Ya existe una unidad de origen con el código: " + origen.getCodigo());
        }
        return unidadOrigenDato.guardar(origen);
    }

    public UnidadOrigen obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id de la unidad de origen debe ser un número positivo.");
        }
        UnidadOrigen origen = unidadOrigenDato.buscarPorId(id);
        if (origen == null) {
            throw new IllegalArgumentException("No existe una unidad de origen con id " + id + ".");
        }
        return origen;
    }

    public UnidadOrigen obtenerPorCodigo(String codigo) throws SQLException {
        String codigoLimpio = requerido(codigo, "código", MAX_CODIGO).toUpperCase();
        UnidadOrigen origen = unidadOrigenDato.buscarPorCodigo(codigoLimpio);
        if (origen == null) {
            throw new IllegalArgumentException("No existe una unidad de origen con el código '" + codigoLimpio + "'.");
        }
        return origen;
    }

    public List<UnidadOrigen> listar() throws SQLException {
        return unidadOrigenDato.listar();
    }

    private UnidadOrigen construir(String codigo, String nombre) {
        UnidadOrigen origen = new UnidadOrigen();
        origen.setCodigo(requerido(codigo, "código", MAX_CODIGO).toUpperCase());
        origen.setNombre(requerido(nombre, "nombre", MAX_NOMBRE));
        return origen;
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

    private String tabla(String titulo, List<UnidadOrigen> origens) {
        if (origens.isEmpty()){
            return Html.exito("No hay unidades de origen registradas");
        }
        List<List<Object>> filas = origens.stream()
                .map(o -> Arrays.<Object>asList(o.getId(), o.getCodigo(), o.getNombre()))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Código", "Nombre"), filas);
    }
}
