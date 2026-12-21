package org.example.negocio;

import org.example.dato.MonitoreoSlaDato;
import org.example.dato.TramiteDato;
import org.example.dato.UsuarioDato;
import org.example.dato.entity.AlertaSla;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.entity.SemaforoSla;
import org.example.dato.entity.TiempoFase;
import org.example.dato.enums.TipoAlerta;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// CU7 - RF-17: monitoreo de tiempos de atencion y alertas del plazo de 72 horas habiles
public class MonitoreoSlaNegocio {

    // El reloj se detiene mientras el tramite esta en manos del estudiante y en los estados finales (fn_estado_cuenta_sla)
    private static final Set<EstadoTramite> SIN_RELOJ =
            EnumSet.of(EstadoTramite.OBSERVADO, EstadoTramite.CONCLUIDO, EstadoTramite.RECHAZADO);
    private static final BigDecimal PLAZO_MAXIMO = new BigDecimal("9999.99");

    private final MonitoreoSlaDato monitoreoDato;
    private final TramiteDato tramiteDato;
    private final UsuarioDato usuarioDato;

    public MonitoreoSlaNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.monitoreoDato = new MonitoreoSlaDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // SEMAFORO[]  o  SEMAFORO["ROJO|AMARILLO|VERDE"]: tramites en curso, los mas proximos a vencer primero
    public String semaforo(LinkedList<String> parametros) throws SQLException {
        String color = null;
        if (!parametros.isEmpty()) {
            Parametros.validarCantidad(parametros, 1, "SEMAFORO[]  o  SEMAFORO[\"ROJO|AMARILLO|VERDE\"]");
            color = parametros.getFirst().trim().toUpperCase();
            if (!List.of("ROJO", "AMARILLO", "VERDE").contains(color)) {
                throw new IllegalArgumentException("Color invalido: '" + parametros.getFirst() + "'. Use ROJO, AMARILLO o VERDE.");
            }
        }
        String filtro = color;
        List<SemaforoSla> todos = monitoreoDato.semaforoEnCurso();
        List<SemaforoSla> lista = todos.stream().filter(s -> filtro == null || filtro.equals(s.getSemaforo())).toList();
        Map<String, Long> conteo = todos.stream().collect(Collectors.groupingBy(SemaforoSla::getSemaforo, Collectors.counting()));
        String resumen = Html.exito("Tramites en curso: " + todos.size() + " - ROJO (vencidos): " + conteo.getOrDefault("ROJO", 0L)
                + ", AMARILLO (por vencer): " + conteo.getOrDefault("AMARILLO", 0L) + ", VERDE: " + conteo.getOrDefault("VERDE", 0L) + ".");
        if (lista.isEmpty()) {
            return resumen + Html.exito("No hay tramites en curso" + (filtro == null ? "." : " en " + filtro + "."));
        }
        List<List<Object>> filas = lista.stream()
                .map(s -> Arrays.<Object>asList(s.getCodigo(), s.getSemaforo(), s.getHorasConsumidas() + " / " + s.getPlazoHoras(),
                        s.getPorcentaje() + " %", s.getEstado(), s.getTipo(), s.getPrioridad(),
                        TramiteNegocio.formatear(s.getFechaIngreso())))
                .toList();
        return resumen + Html.tabla("Semaforo SLA" + (filtro == null ? "" : " - " + filtro), List.of("Tramite", "Semaforo",
                "Horas habiles / plazo", "Consumido", "Estado", "Tipo", "Prioridad", "Ingreso"), filas)
                + "<p>El reloj solo corre de lunes a viernes y se detiene mientras el tramite esta OBSERVADO. "
                + "Detalle por fase: TIEMPOSTRAMITE[codigo].</p>";
    }

    // TIEMPOSTRAMITE[tramite_id|"codigo"]: permanencia en cada fase y consumo del plazo
    public String tiempos(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "TIEMPOSTRAMITE[tramite_id|\"codigo\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        SemaforoSla sla = monitoreoDato.semaforoDe(tramite.getId());
        if (sla == null) {
            throw new IllegalStateException("No hay un plazo SLA configurado para " + tramite.getTipo() + " (MODSLA).");
        }
        List<TiempoFase> fases = monitoreoDato.tiemposPorFase(tramite.getId());
        Map<Integer, String> usuarios = nombresDeUsuarios();

        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("Estado", tramite.getEstado());
        campos.put("Horas habiles consumidas", sla.getHorasConsumidas() + " de " + sla.getPlazoHoras() + " (" + sla.getPorcentaje() + " %)");
        campos.put("Semaforo", sla.isEsFinal() ? sla.getSemaforo() + " (tramite finalizado)" : sla.getSemaforo());
        List<List<Object>> filas = fases.stream()
                .map(f -> Arrays.<Object>asList(f.getEstado(), TramiteNegocio.formatear(f.getFechaInicio()),
                        f.getFechaFin() == null ? "En curso" : TramiteNegocio.formatear(f.getFechaFin()), f.getHorasHabiles(),
                        SIN_RELOJ.contains(f.getEstado()) ? "No" : "Si",
                        f.getResponsableId() == null ? null : usuarios.get(f.getResponsableId())))
                .toList();
        return Html.exito("Tiempos de atencion del tramite " + tramite.getCodigo(), campos)
                + Html.tabla("Permanencia por fase", List.of("Fase", "Inicio", "Fin", "Horas habiles", "Cuenta para el SLA",
                "Responsable"), filas);
    }

    // LISALERTA[]  (pendientes)  o  LISALERTA["TODAS"]
    public String listarAlertas(LinkedList<String> parametros) throws SQLException {
        boolean todas = false;
        if (!parametros.isEmpty()) {
            Parametros.validarCantidad(parametros, 1, "LISALERTA[]  o  LISALERTA[\"TODAS\"]");
            if (!"TODAS".equalsIgnoreCase(parametros.getFirst().trim())) {
                throw new IllegalArgumentException("Use LISALERTA[] para las pendientes o LISALERTA[\"TODAS\"].");
            }
            todas = true;
        }
        List<AlertaSla> alertas = monitoreoDato.listarAlertas(!todas);
        if (alertas.isEmpty()) {
            return Html.exito(todas ? "No se registraron alertas SLA." : "No hay alertas SLA pendientes.");
        }
        List<List<Object>> filas = alertas.stream()
                .map(a -> Arrays.<Object>asList(a.getId(), a.getCodigoTramite(),
                        a.getTipo() == TipoAlerta.VENCIDA ? "VENCIDA (plazo superado)" : "PREVENTIVA (por vencer)",
                        a.getHorasTranscurridas() + " / " + a.getPlazoHoras(), TramiteNegocio.formatear(a.getFecha()),
                        a.isAtendida() ? "Si" : "No"))
                .toList();
        return Html.tabla(todas ? "Alertas SLA" : "Alertas SLA pendientes", List.of("ID", "Tramite", "Tipo",
                "Horas al generarse / plazo", "Fecha", "Atendida"), filas);
    }

    // ATENDERALERTA[id]
    public String atenderAlerta(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "ATENDERALERTA[id]");
        AlertaSla alerta = monitoreoDato.buscarAlerta(Parametros.parsearId(parametros.getFirst()));
        if (alerta == null) {
            throw new IllegalArgumentException("No existe la alerta SLA " + parametros.getFirst() + ".");
        }
        if (alerta.isAtendida()) {
            throw new IllegalStateException("La alerta " + alerta.getId() + " ya fue atendida.");
        }
        monitoreoDato.marcarAtendida(alerta.getId());
        return Html.exito("Alerta " + alerta.getTipo() + " del tramite " + alerta.getCodigoTramite() + " marcada como atendida.");
    }

    // GENALERTAS[]: genera ahora las alertas (el sistema tambien lo hace solo cada pocos minutos)
    public String generarAlertas(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "GENALERTAS[]");
        int nuevas = monitoreoDato.generarAlertas();
        return Html.exito(nuevas == 0 ? "No hay alertas nuevas." : "Se generaron " + nuevas + " alerta(s) nueva(s) y se "
                + "notifico a Recepcion.") + listarAlertas(new LinkedList<>());
    }

    // LISSLA[]
    public String listarConfiguracion(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "LISSLA[]");
        List<List<Object>> filas = monitoreoDato.listarConfiguracion().stream()
                .map(c -> Arrays.<Object>asList(c.getTipo() == null ? "GENERAL" : c.getTipo(), c.getPlazoHoras(),
                        c.getPorcentajeAlerta() + " %"))
                .toList();
        return Html.tabla("Plazos SLA (horas habiles)", List.of("Tipo de tramite", "Plazo", "Alerta preventiva al"), filas)
                + "<p>Un tipo sin configuracion propia usa la GENERAL.</p>";
    }

    // MODSLA["tipo|GENERAL", plazo_horas, porcentaje_alerta]
    public String modificarConfiguracion(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 3, "MODSLA[\"LEGALIZACION|DESCUENTO_DIPLOMADO|GENERAL\", plazo_horas, porcentaje_alerta]");
        String tipoTexto = parametros.get(0).trim();
        TipoTramite tipo = "GENERAL".equalsIgnoreCase(tipoTexto) ? null
                : Parametros.parsearEnum(TipoTramite.class, tipoTexto, "tipo de tramite");
        BigDecimal plazo = Parametros.parsearMonto(parametros.get(1), "plazo_horas", 4);
        BigDecimal porcentaje = Parametros.parsearMonto(parametros.get(2), "porcentaje_alerta", 2);
        if (plazo.signum() <= 0 || plazo.compareTo(PLAZO_MAXIMO) > 0) {
            throw new IllegalArgumentException("El plazo debe ser mayor a 0 y menor a 10000 horas.");
        }
        if (porcentaje.compareTo(BigDecimal.ONE) < 0 || porcentaje.compareTo(new BigDecimal("99")) > 0) {
            throw new IllegalArgumentException("El porcentaje de alerta debe estar entre 1 y 99.");
        }
        monitoreoDato.guardarConfiguracion(tipo, plazo, porcentaje);
        return Html.exito("Plazo SLA de " + (tipo == null ? "GENERAL" : tipo) + ": " + plazo + " horas habiles, alerta "
                + "preventiva al " + porcentaje + " %.") + listarConfiguracion(new LinkedList<>());
    }

    private Map<Integer, String> nombresDeUsuarios() throws SQLException {
        return usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
    }
}
