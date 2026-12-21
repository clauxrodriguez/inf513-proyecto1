package org.example.negocio;

import org.example.dato.FlujoPasoDato;
import org.example.dato.UnidadOrigenDato;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.entity.FlujoPaso;
import org.example.dato.enums.TipoTramite;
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

// RF-06: pasos de la guia procesal de cada tipo de tramite (Flujo A y Flujo B)
public class FlujoPasoNegocio {

    private static final int MAX_NOMBRE = 150;
    private static final int MAX_DESCRIPCION = 1000;
    private static final int MAX_FIRMA_SELLO = 150;

    private static final String CAMPOS = "\"tipo\",\"destino\",orden,unidad_id,\"nombre\",\"descripcion\","
            + "\"firma_requerida\",\"sello_requerido\",\"estado_asociado\"";
    private static final String FORMATO_REG = "REGFLUJOPASO[" + CAMPOS + "]";
    private static final String FORMATO_MOD = "MODFLUJOPASO[id," + CAMPOS + "]";

    private final FlujoPasoDato flujoPasoDato;
    private final UnidadOrigenDato unidadOrigenDato;

    public FlujoPasoNegocio() {
        this(new FlujoPasoDato(new ConexionDB()), new UnidadOrigenDato(new ConexionDB()));
    }

    public FlujoPasoNegocio(FlujoPasoDato flujoPasoDato, UnidadOrigenDato unidadOrigenDato) {
        this.flujoPasoDato = flujoPasoDato;
        this.unidadOrigenDato = unidadOrigenDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISFLUJOPASO[]  o  LISFLUJOPASO["tipo"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty()) {
            return tabla("Pasos del flujo de tramites", listar());
        }
        Parametros.validarCantidad(parametros, 1, "LISFLUJOPASO[]  o  LISFLUJOPASO[\"tipo\"]");
        TipoTramite tipo = Parametros.parsearEnum(TipoTramite.class, parametros.getFirst(), "tipo de tramite");
        return tabla("Flujo de " + tipo, flujoPasoDato.listarPorTipo(tipo));
    }

    // BUSFLUJOPASO[id]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSFLUJOPASO[id]");
        return tabla("Paso encontrado", List.of(obtener(Parametros.parsearId(parametros.getFirst()))));
    }

    // REGFLUJOPASO["tipo","destino",orden,unidad_id,"nombre","descripcion","firma_requerida","sello_requerido","estado_asociado"]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 9, FORMATO_REG);
        FlujoPaso paso = registrar(construir(parametros, 0));
        return tabla("Paso registrado correctamente", List.of(paso));
    }

    // MODFLUJOPASO[id,"tipo","destino",orden,unidad_id,"nombre","descripcion","firma_requerida","sello_requerido","estado_asociado"]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 10, FORMATO_MOD);
        Integer id = Parametros.parsearId(parametros.get(0));
        FlujoPaso paso = modificar(id, construir(parametros, 1));
        return tabla("Paso modificado correctamente", List.of(paso));
    }

    // DELFLUJOPASO[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELFLUJOPASO[id]");
        Integer id = Parametros.parsearId(parametros.getFirst());
        eliminar(id);
        return Html.exito("El paso con id " + id + " fue eliminado correctamente.");
    }

    private String tabla(String titulo, List<FlujoPaso> pasos) throws SQLException {
        if (pasos.isEmpty()) {
            return Html.exito("No hay pasos de flujo registrados.");
        }
        Map<Integer, String> unidades = unidadOrigenDato.listar().stream()
                .collect(Collectors.toMap(UnidadOrigen::getId, UnidadOrigen::getNombre));
        List<List<Object>> filas = pasos.stream()
                .map(p -> Arrays.<Object>asList(p.getId(), p.getTipo(),
                        p.getDestino() == null ? "AMBOS" : p.getDestino(), p.getOrden(), unidades.get(p.getUnidadId()),
                        p.getNombre(), p.getDescripcion(), p.getFirmaRequerida(), p.getSelloRequerido(),
                        p.getEstadoAsociado() == null ? "Externo" : p.getEstadoAsociado()))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Tipo", "Destino", "Orden", "Unidad", "Paso", "Descripcion",
                "Firma requerida", "Sello requerido", "Estado asociado"), filas);
    }

    // ===================== OPERACIONES =====================

    public FlujoPaso registrar(FlujoPaso paso) throws SQLException {
        validar(paso, null);
        return flujoPasoDato.guardar(paso);
    }

    public FlujoPaso modificar(Integer id, FlujoPaso paso) throws SQLException {
        obtener(id);
        paso.setId(id);
        validar(paso, id);
        flujoPasoDato.actualizar(paso);
        return paso;
    }

    // Ninguna tabla referencia a flujo_paso: la guia y v_tramite_flujo se recalculan al consultarlas
    public void eliminar(Integer id) throws SQLException {
        obtener(id);
        flujoPasoDato.eliminar(id);
    }

    public FlujoPaso obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id del paso debe ser un numero positivo.");
        }
        FlujoPaso paso = flujoPasoDato.buscarPorId(id);
        if (paso == null) {
            throw new IllegalArgumentException("No existe un paso de flujo con id " + id + ".");
        }
        return paso;
    }

    public List<FlujoPaso> listar() throws SQLException {
        return flujoPasoDato.listar();
    }

    private void validar(FlujoPaso paso, Integer idActual) throws SQLException {
        if (unidadOrigenDato.buscarPorId(paso.getUnidadId()) == null) {
            throw new IllegalArgumentException("No existe una unidad de origen con id " + paso.getUnidadId() + ".");
        }

        // CHECK de tramite: el descuento de diplomado solo es NACIONAL y nunca pasa por Rectorado
        if (paso.getTipo() == TipoTramite.DESCUENTO_DIPLOMADO) {
            if (paso.getDestino() == DestinoTramite.EXTERIOR) {
                throw new IllegalArgumentException("El tramite DESCUENTO_DIPLOMADO no tiene destino EXTERIOR.");
            }
            if (paso.getEstadoAsociado() == EstadoTramite.DERIVADO_RECTORADO) {
                throw new IllegalArgumentException("El tramite DESCUENTO_DIPLOMADO no se deriva a Rectorado.");
            }
        }
        // Solo los tramites EXTERIOR pasan por DERIVADO_RECTORADO: en otro destino el paso nunca se completaria
        if (paso.getEstadoAsociado() == EstadoTramite.DERIVADO_RECTORADO
                && paso.getDestino() != DestinoTramite.EXTERIOR) {
            throw new IllegalArgumentException("Un paso con estado DERIVADO_RECTORADO debe tener destino EXTERIOR.");
        }
        // v_tramite_flujo marca un paso completado cuando el tramite alcanza su estado en el orden del flujo;
        // OBSERVADO y RECHAZADO son desvios, no hitos del avance
        if (paso.getEstadoAsociado() == EstadoTramite.OBSERVADO
                || paso.getEstadoAsociado() == EstadoTramite.RECHAZADO) {
            throw new IllegalArgumentException("El estado asociado no puede ser " + paso.getEstadoAsociado()
                    + ": no representa un avance del flujo.");
        }

        // UNIQUE (tipo, orden)
        FlujoPaso mismoOrden = flujoPasoDato.buscarPorTipoYOrden(paso.getTipo(), paso.getOrden());
        if (mismoOrden != null && !mismoOrden.getId().equals(idActual)) {
            throw new IllegalArgumentException("El flujo " + paso.getTipo() + " ya tiene un paso en el orden "
                    + paso.getOrden() + " (id " + mismoOrden.getId() + ").");
        }
    }

    // Lee los 9 campos del paso a partir de la posicion indicada
    private FlujoPaso construir(LinkedList<String> p, int i) {
        FlujoPaso paso = new FlujoPaso();
        paso.setTipo(Parametros.parsearEnum(TipoTramite.class, p.get(i), "tipo de tramite"));
        paso.setDestino(parsearDestino(p.get(i + 1)));
        paso.setOrden(Parametros.parsearEnteroPositivo(p.get(i + 2), "orden"));
        paso.setUnidadId(Parametros.parsearId(p.get(i + 3)));
        paso.setNombre(requerido(p.get(i + 4), "nombre", MAX_NOMBRE));
        paso.setDescripcion(opcional(p.get(i + 5), "descripcion", MAX_DESCRIPCION));
        paso.setFirmaRequerida(opcional(p.get(i + 6), "firma requerida", MAX_FIRMA_SELLO));
        paso.setSelloRequerido(opcional(p.get(i + 7), "sello requerido", MAX_FIRMA_SELLO));
        paso.setEstadoAsociado(Parametros.parsearEnumOpcional(EstadoTramite.class, p.get(i + 8), "estado asociado"));
        return paso;
    }

    // Vacio o AMBOS = el paso aplica a los dos destinos
    private DestinoTramite parsearDestino(String valor) {
        if (valor == null || valor.isBlank() || "AMBOS".equalsIgnoreCase(valor.trim())) {
            return null;
        }
        return Parametros.parsearEnum(DestinoTramite.class, valor, "destino");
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
