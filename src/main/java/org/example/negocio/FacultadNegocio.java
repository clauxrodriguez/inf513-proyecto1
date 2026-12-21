package org.example.negocio;

import org.example.dato.FacultadDato;
import org.example.dato.entity.Facultad;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;

public class FacultadNegocio {

    private static final int MAX_CODIGO = 15;
    private static final int MAX_NOMBRE = 150;
    private static final int MIN_ANIO = 1800;
    private static final int MAX_ANIO = 2100;

    private static final String FORMATO_REGISTRAR = "REGFACULTAD[\"codigo\",\"nombre\",orden_prelacion,anio_creacion]";
    private static final String FORMATO_MODIFICAR = "MODFACULTAD[id,\"codigo\",\"nombre\",orden_prelacion,anio_creacion]";

    private final FacultadDato facultadDato;

    public FacultadNegocio() {
        this(new FacultadDato(new ConexionDB()));
    }

    public FacultadNegocio(FacultadDato facultadDato) {
        this.facultadDato = facultadDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISFACULTAD[]
    public String listar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "LISFACULTAD[]");
        return tabla("Facultades por orden de prelacion", listar());
    }

    // BUSFACULTAD[id] o BUSFACULTAD["codigo"]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSFACULTAD[id] o BUSFACULTAD[\"codigo\"]");
        String valor = parametros.getFirst();
        Facultad facultad = Parametros.esNumero(valor) ? obtener(Integer.parseInt(valor)) : obtenerPorCodigo(valor);
        return tabla("Facultad encontrada", List.of(facultad));
    }

    // REGFACULTAD["codigo","nombre",orden_prelacion,anio_creacion]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 4, FORMATO_REGISTRAR);
        Facultad facultad = registrar(parametros.get(0), parametros.get(1),
                Parametros.parsearEnteroOpcional(parametros.get(2), "orden_prelacion"),
                Parametros.parsearEnteroOpcional(parametros.get(3), "anio_creacion"));
        return tabla("Facultad registrada correctamente", List.of(facultad));
    }

    // MODFACULTAD[id,"codigo","nombre",orden_prelacion,anio_creacion]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 5, FORMATO_MODIFICAR);
        Facultad facultad = modificar(Parametros.parsearId(parametros.get(0)), parametros.get(1), parametros.get(2),
                Parametros.parsearEnteroOpcional(parametros.get(3), "orden_prelacion"),
                Parametros.parsearEnteroOpcional(parametros.get(4), "anio_creacion"));
        return tabla("Facultad modificada correctamente", List.of(facultad));
    }

    // DELFACULTAD[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELFACULTAD[id]");
        Integer id = Parametros.parsearId(parametros.getFirst());
        eliminar(id);
        return Html.exito("La facultad con id " + id + " fue eliminada correctamente.");
    }

    private String tabla(String titulo, List<Facultad> facultades) {
        if (facultades.isEmpty()) {
            return Html.exito("No hay facultades registradas.");
        }
        List<List<Object>> filas = facultades.stream()
                .map(f -> Arrays.<Object>asList(f.getOrdenPrelacion(), f.getId(), f.getCodigo(), f.getNombre(),
                        f.getAnioCreacion()))
                .toList();
        return Html.tabla(titulo, List.of("Prelacion", "ID", "Codigo", "Nombre", "Año de creacion"), filas);
    }

    // ===================== OPERACIONES =====================

    public Facultad registrar(String codigo, String nombre, Integer ordenPrelacion, Integer anioCreacion)
            throws SQLException {
        Facultad facultad = construir(codigo, nombre, ordenPrelacion, anioCreacion);
        validarUnicos(facultad, null);
        return facultadDato.guardar(facultad);
    }

    public Facultad modificar(Integer id, String codigo, String nombre, Integer ordenPrelacion, Integer anioCreacion)
            throws SQLException {
        obtener(id);
        Facultad facultad = construir(codigo, nombre, ordenPrelacion, anioCreacion);
        facultad.setId(id);
        validarUnicos(facultad, id);
        facultadDato.actualizar(facultad);
        return facultad;
    }

    public void eliminar(Integer id) throws SQLException {
        obtener(id);
        if (facultadDato.tieneCarreras(id)) {
            throw new IllegalStateException("No se puede eliminar la facultad: tiene carreras asociadas.");
        }
        facultadDato.eliminar(id);
    }

    public Facultad obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id de la facultad debe ser un numero positivo.");
        }
        Facultad facultad = facultadDato.buscarPorId(id);
        if (facultad == null) {
            throw new IllegalArgumentException("No existe una facultad con id " + id + ".");
        }
        return facultad;
    }

    public Facultad obtenerPorCodigo(String codigo) throws SQLException {
        String codigoLimpio = requerido(codigo, "codigo", MAX_CODIGO).toUpperCase();
        Facultad facultad = facultadDato.buscarPorCodigo(codigoLimpio);
        if (facultad == null) {
            throw new IllegalArgumentException("No existe una facultad con el codigo '" + codigoLimpio + "'.");
        }
        return facultad;
    }

    public List<Facultad> listar() throws SQLException {
        return facultadDato.listar();
    }

    // ===================== VALIDACIONES =====================

    private Facultad construir(String codigo, String nombre, Integer ordenPrelacion, Integer anioCreacion) {
        if (ordenPrelacion == null || ordenPrelacion <= 0) {
            throw new IllegalArgumentException("El orden de prelacion es obligatorio y debe ser mayor a 0.");
        }
        if (anioCreacion != null && (anioCreacion < MIN_ANIO || anioCreacion > MAX_ANIO)) {
            throw new IllegalArgumentException("El año de creacion debe estar entre " + MIN_ANIO + " y " + MAX_ANIO + ".");
        }
        Facultad facultad = new Facultad();
        facultad.setCodigo(requerido(codigo, "codigo", MAX_CODIGO).toUpperCase());
        facultad.setNombre(requerido(nombre, "nombre", MAX_NOMBRE));
        facultad.setOrdenPrelacion(ordenPrelacion);
        facultad.setAnioCreacion(anioCreacion);
        return facultad;
    }

    private void validarUnicos(Facultad facultad, Integer idActual) throws SQLException {
        if (esDeOtra(facultadDato.buscarPorCodigo(facultad.getCodigo()), idActual)) {
            throw new IllegalArgumentException("Ya existe una facultad con el codigo '" + facultad.getCodigo() + "'.");
        }
        if (esDeOtra(facultadDato.buscarPorNombre(facultad.getNombre()), idActual)) {
            throw new IllegalArgumentException("Ya existe una facultad con el nombre '" + facultad.getNombre() + "'.");
        }
        Facultad mismoOrden = facultadDato.buscarPorOrden(facultad.getOrdenPrelacion());
        if (esDeOtra(mismoOrden, idActual)) {
            throw new IllegalArgumentException("El orden de prelacion " + facultad.getOrdenPrelacion()
                    + " ya lo tiene la facultad '" + mismoOrden.getNombre() + "'.");
        }
    }

    private boolean esDeOtra(Facultad encontrada, Integer idActual) {
        return encontrada != null && !encontrada.getId().equals(idActual);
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
