package org.example.negocio;

import org.example.dato.TramiteDato;
import org.example.dato.TramiteRequisitoDato;
import org.example.dato.UsuarioDato;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.TramiteRequisito;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// CU3 - RF-07: cotejo de los requisitos que el trigger asigno al tramite segun su tipo y pais (RN-05)
public class TramiteRequisitoNegocio {

    private final TramiteRequisitoDato requisitoDato;
    private final TramiteDato tramiteDato;
    private final UsuarioDato usuarioDato;

    public TramiteRequisitoNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.requisitoDato = new TramiteRequisitoDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
    }

    // LISREQTRAMITE[tramite_id|"codigo"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "LISREQTRAMITE[tramite_id|\"codigo\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        return tabla("Requisitos del tramite " + tramite.getCodigo(), requisitoDato.listarPorTramite(tramite.getId()));
    }

    // VERREQTRAMITE[tramite_id|"codigo",requisito_id|"codigo_requisito",true|false]
    public String verificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 3,
                "VERREQTRAMITE[tramite_id|\"codigo\",requisito_id|\"codigo_requisito\",true|false]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.get(0));
        TramiteNegocio.validarEditable(tramite);
        TramiteRequisito requisito = buscarEnTramite(tramite, parametros.get(1));
        boolean cumplido = Parametros.parsearBooleano(parametros.get(2));

        requisitoDato.verificar(tramite.getId(), requisito.getRequisitoId(), cumplido);
        List<TramiteRequisito> requisitos = requisitoDato.listarPorTramite(tramite.getId());
        long faltan = requisitos.stream().filter(r -> r.isObligatorio() && !r.isCumplido()).count();
        return Html.exito("Requisito " + requisito.getCodigo() + (cumplido ? " cumplido." : " marcado como no cumplido.")
                + (faltan == 0 ? " Todos los requisitos obligatorios estan cumplidos."
                               : " Faltan " + faltan + " requisito(s) obligatorio(s)."))
                + tabla("Requisitos del tramite " + tramite.getCodigo(), requisitos);
    }

    public String tabla(String titulo, List<TramiteRequisito> requisitos) throws SQLException {
        if (requisitos.isEmpty()) {
            return Html.exito(titulo + ": el tramite no tiene requisitos asignados.");
        }
        Map<Integer, String> usuarios = usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
        List<List<Object>> filas = requisitos.stream()
                .map(r -> Arrays.<Object>asList(r.getRequisitoId(), r.getCodigo(), r.getDescripcion(),
                        r.isObligatorio() ? "Si" : "No", r.isCumplido() ? "Si" : "No",
                        r.getVerificadoPor() == null ? null : usuarios.get(r.getVerificadoPor()),
                        TramiteNegocio.formatear(r.getFechaVerificacion())))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Codigo", "Descripcion", "Obligatorio", "Cumplido", "Verificado por",
                "Fecha de verificacion"), filas);
    }

    // Acepta el id del requisito o su codigo (CARTA, RECIBO_PAGO...), siempre entre los asignados al tramite
    private TramiteRequisito buscarEnTramite(Tramite tramite, String referencia) throws SQLException {
        String limpio = Parametros.texto(referencia, "requisito", 30).toUpperCase();
        for (TramiteRequisito r : requisitoDato.listarPorTramite(tramite.getId())) {
            if (limpio.equals(String.valueOf(r.getRequisitoId())) || limpio.equals(r.getCodigo())) {
                return r;
            }
        }
        throw new IllegalArgumentException("El requisito '" + limpio + "' no esta asignado al tramite "
                + tramite.getCodigo() + " (vea LISREQTRAMITE).");
    }
}
