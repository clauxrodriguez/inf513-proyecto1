package org.example.negocio;

import org.example.dato.CarreraDato;
import org.example.dato.FacultadDato;
import org.example.dato.entity.Carrera;
import org.example.dato.entity.Facultad;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class CarreraNegocio {

    private static final int MAX_CODIGO = 15;
    private static final int MAX_NOMBRE = 150;

    private final CarreraDato carreraDato;
    private final FacultadDato facultadDato;

    public CarreraNegocio() {
        this(new CarreraDato(new ConexionDB()), new FacultadDato(new ConexionDB()));
    }

    public CarreraNegocio(CarreraDato carreraDato, FacultadDato facultadDato) {
        this.carreraDato = carreraDato;
        this.facultadDato = facultadDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISCARRERA[]
    public String listar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "LISCARRERA[]");
        return tabla("Listado de carreras", listar());
    }

    // BUSCARRERA[id] o BUSCARRERA["codigo"]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSCARRERA[id] o BUSCARRERA[\"codigo\"]");
        String valor = parametros.getFirst();
        Carrera carrera = Parametros.esNumero(valor) ? obtener(Integer.parseInt(valor)) : obtenerPorCodigo(valor);
        return tabla("Carrera encontrada", List.of(carrera));
    }

    // REGCARRERA["codigo","nombre",facultad_id]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 3, "REGCARRERA[\"codigo\",\"nombre\",facultad_id]");
        Carrera carrera = registrar(parametros.get(0), parametros.get(1), Parametros.parsearId(parametros.get(2)));
        return tabla("Carrera registrada correctamente", List.of(carrera));
    }

    // MODCARRERA[id,"codigo","nombre",facultad_id]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 4, "MODCARRERA[id,\"codigo\",\"nombre\",facultad_id]");
        Integer id = Parametros.parsearId(parametros.get(0));
        Carrera carrera = modificar(id, parametros.get(1), parametros.get(2), Parametros.parsearId(parametros.get(3)));
        return tabla("Carrera modificada correctamente", List.of(carrera));
    }

    // DELCARRERA[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELCARRERA[id]");
        Integer id = Parametros.parsearId(parametros.getFirst());
        eliminar(id);
        return Html.exito("La carrera con id " + id + " fue eliminada correctamente.");
    }

    private String tabla(String titulo, List<Carrera> carreras) throws SQLException {
        if (carreras.isEmpty()) {
            return Html.exito("No hay carreras registradas.");
        }
        Map<Integer, String> facultades = facultadDato.listar().stream()
                .collect(Collectors.toMap(Facultad::getId, Facultad::getNombre));
        List<List<Object>> filas = carreras.stream()
                .map(c -> Arrays.<Object>asList(c.getId(), c.getCodigo(), c.getNombre(),
                        facultades.get(c.getFacultadId())))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Codigo", "Nombre", "Facultad"), filas);
    }

    // ===================== OPERACIONES =====================

    public Carrera registrar(String codigo, String nombre, Integer facultadId) throws SQLException {
        Carrera carrera = construir(codigo, nombre, facultadId);
        validarFacultad(facultadId);

        if (carreraDato.buscarPorCodigo(carrera.getCodigo()) != null) {
            throw new IllegalArgumentException("Ya existe una carrera con el codigo '" + carrera.getCodigo() + "'.");
        }
        return carreraDato.guardar(carrera);
    }

    public Carrera modificar(Integer id, String codigo, String nombre, Integer facultadId) throws SQLException {
        obtener(id);
        Carrera carrera = construir(codigo, nombre, facultadId);
        validarFacultad(facultadId);
        carrera.setId(id);

        Carrera mismoCodigo = carreraDato.buscarPorCodigo(carrera.getCodigo());
        if (mismoCodigo != null && !mismoCodigo.getId().equals(id)) {
            throw new IllegalArgumentException("Ya existe otra carrera con el codigo '" + carrera.getCodigo() + "'.");
        }
        carreraDato.actualizar(carrera);
        return carrera;
    }

    public void eliminar(Integer id) throws SQLException {
        obtener(id);
        if (carreraDato.tieneReferencias(id)) {
            throw new IllegalStateException("No se puede eliminar la carrera: tiene usuarios o tramites asociados.");
        }
        carreraDato.eliminar(id);
    }

    public Carrera obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id de la carrera debe ser un numero positivo.");
        }
        Carrera carrera = carreraDato.buscarPorId(id);
        if (carrera == null) {
            throw new IllegalArgumentException("No existe una carrera con id " + id + ".");
        }
        return carrera;
    }

    public Carrera obtenerPorCodigo(String codigo) throws SQLException {
        String codigoLimpio = requerido(codigo, "codigo", MAX_CODIGO).toUpperCase();
        Carrera carrera = carreraDato.buscarPorCodigo(codigoLimpio);
        if (carrera == null) {
            throw new IllegalArgumentException("No existe una carrera con el codigo '" + codigoLimpio + "'.");
        }
        return carrera;
    }

    public List<Carrera> listar() throws SQLException {
        return carreraDato.listar();
    }

    private void validarFacultad(Integer facultadId) throws SQLException {
        if (facultadDato.buscarPorId(facultadId) == null) {
            throw new IllegalArgumentException("No existe una facultad con id " + facultadId + ".");
        }
    }

    private Carrera construir(String codigo, String nombre, Integer facultadId) {
        Carrera carrera = new Carrera();
        carrera.setCodigo(requerido(codigo, "codigo", MAX_CODIGO).toUpperCase());
        carrera.setNombre(requerido(nombre, "nombre", MAX_NOMBRE));
        carrera.setFacultadId(facultadId);
        return carrera;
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
