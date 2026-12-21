package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.AlertaSla;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.entity.SemaforoSla;
import org.example.dato.entity.SlaConfig;
import org.example.dato.entity.TiempoFase;
import org.example.dato.enums.TipoAlerta;
import org.example.dato.enums.TipoTramite;
import org.example.services.ConexionDB;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// CU7 - RF-17: semaforo SLA, tiempos por fase, alertas y configuracion del plazo
public class MonitoreoSlaDato {

    private static final String COLUMNAS_ALERTA = "a.id, a.tramite_id, a.sla_config_id, t.codigo, a.tipo, a.horas_transcurridas, "
            + "a.plazo_horas, a.fecha, a.atendida";

    private final ConexionDB conexionDB;

    public MonitoreoSlaDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    // Tramites en curso, los mas proximos a vencer primero
    public List<SemaforoSla> semaforoEnCurso() throws SQLException {
        String sql = "SELECT tramite_id, sla_config_id, codigo, tipo, estado, es_final, prioridad, fecha_ingreso, horas_consumidas, "
                + "plazo_horas, porcentaje, semaforo FROM v_semaforo_sla WHERE NOT es_final "
                + "ORDER BY porcentaje DESC, prioridad DESC, fecha_ingreso";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<SemaforoSla> lista = new ArrayList<>();
            while (rs.next()) {
                lista.add(mapearSemaforo(rs));
            }
            return lista;
        }
    }

    public SemaforoSla semaforoDe(Integer tramiteId) throws SQLException {
        String sql = "SELECT tramite_id, sla_config_id, codigo, tipo, estado, es_final, prioridad, fecha_ingreso, horas_consumidas, "
                + "plazo_horas, porcentaje, semaforo FROM v_semaforo_sla WHERE tramite_id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapearSemaforo(rs) : null;
            }
        }
    }

    // La fase en curso se mide hasta ahora con fn_horas_habiles
    public List<TiempoFase> tiemposPorFase(Integer tramiteId) throws SQLException {
        String sql = "SELECT id, tramite_id, estado, fecha_inicio, fecha_fin, "
                + "COALESCE(horas_habiles, fn_horas_habiles(fecha_inicio, LOCALTIMESTAMP)) AS horas, responsable_id "
                + "FROM tramite_tiempo_fase WHERE tramite_id = ? ORDER BY fecha_inicio, id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            List<TiempoFase> fases = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TiempoFase f = new TiempoFase();
                    f.setId(rs.getInt("id"));
                    f.setTramiteId(rs.getInt("tramite_id"));
                    f.setEstado(Sql.enumeracion(rs, "estado", EstadoTramite.class));
                    f.setFechaInicio(Sql.fechaHora(rs, "fecha_inicio"));
                    f.setFechaFin(Sql.fechaHora(rs, "fecha_fin"));
                    f.setHorasHabiles(rs.getBigDecimal("horas"));
                    f.setResponsableId(Sql.id(rs, "responsable_id"));
                    fases.add(f);
                }
            }
            return fases;
        }
    }

    /** Crea las alertas nuevas y avisa a Recepcion; devuelve cuantas se crearon. */
    public int generarAlertas() throws SQLException {
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT fn_generar_alertas_sla()");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public List<AlertaSla> listarAlertas(boolean soloPendientes) throws SQLException {
        String sql = "SELECT " + COLUMNAS_ALERTA + " FROM alerta_sla a JOIN tramite t ON t.id = a.tramite_id "
                + (soloPendientes ? "WHERE NOT a.atendida " : "") + "ORDER BY a.atendida, a.tipo DESC, a.fecha DESC LIMIT 100";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return alertas(ps);
        }
    }

    public AlertaSla buscarAlerta(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS_ALERTA + " FROM alerta_sla a JOIN tramite t ON t.id = a.tramite_id WHERE a.id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            List<AlertaSla> lista = alertas(ps);
            return lista.isEmpty() ? null : lista.get(0);
        }
    }

    public void marcarAtendida(Integer id) throws SQLException {
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement("UPDATE alerta_sla SET atendida = TRUE WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public List<SlaConfig> listarConfiguracion() throws SQLException {
        String sql = "SELECT id, tipo, plazo_horas, porcentaje_alerta FROM sla_config ORDER BY tipo NULLS FIRST";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<SlaConfig> lista = new ArrayList<>();
            while (rs.next()) {
                SlaConfig c = new SlaConfig();
                c.setId(rs.getInt("id"));
                c.setTipo(Sql.enumeracion(rs, "tipo", TipoTramite.class));
                c.setPlazoHoras(rs.getBigDecimal("plazo_horas"));
                c.setPorcentajeAlerta(rs.getBigDecimal("porcentaje_alerta"));
                lista.add(c);
            }
            return lista;
        }
    }

    // tipo NULL = configuracion general; UNIQUE no impide dos NULL, por eso UPDATE y si no existia INSERT
    public void guardarConfiguracion(TipoTramite tipo, BigDecimal plazo, BigDecimal porcentaje) throws SQLException {
        try (Connection conn = conexionDB.connect()) {
            conn.setAutoCommit(false);
            try {
                int filas;
                try (PreparedStatement ps = conn.prepareStatement("UPDATE sla_config SET plazo_horas = ?, "
                        + "porcentaje_alerta = ? WHERE tipo IS NOT DISTINCT FROM ?::tipo_tramite")) {
                    ps.setBigDecimal(1, plazo);
                    ps.setBigDecimal(2, porcentaje);
                    Sql.texto(ps, 3, tipo);
                    filas = ps.executeUpdate();
                }
                if (filas == 0) {
                    try (PreparedStatement ps = conn.prepareStatement("INSERT INTO sla_config (tipo, plazo_horas, "
                            + "porcentaje_alerta) VALUES (?::tipo_tramite, ?, ?)")) {
                        Sql.texto(ps, 1, tipo);
                        ps.setBigDecimal(2, plazo);
                        ps.setBigDecimal(3, porcentaje);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private List<AlertaSla> alertas(PreparedStatement ps) throws SQLException {
        List<AlertaSla> lista = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                AlertaSla a = new AlertaSla();
                a.setId(rs.getInt("id"));
                a.setTramiteId(rs.getInt("tramite_id"));
                a.setSlaConfigId(Sql.id(rs, "sla_config_id"));
                a.setCodigoTramite(rs.getString("codigo"));
                a.setTipo(Sql.enumeracion(rs, "tipo", TipoAlerta.class));
                a.setHorasTranscurridas(rs.getBigDecimal("horas_transcurridas"));
                a.setPlazoHoras(rs.getBigDecimal("plazo_horas"));
                a.setFecha(Sql.fechaHora(rs, "fecha"));
                a.setAtendida(rs.getBoolean("atendida"));
                lista.add(a);
            }
        }
        return lista;
    }

    private SemaforoSla mapearSemaforo(ResultSet rs) throws SQLException {
        SemaforoSla s = new SemaforoSla();
        s.setTramiteId(rs.getInt("tramite_id"));
        s.setSlaConfigId(Sql.id(rs, "sla_config_id"));
        s.setCodigo(rs.getString("codigo"));
        s.setTipo(Sql.enumeracion(rs, "tipo", TipoTramite.class));
        s.setEstado(Sql.enumeracion(rs, "estado", EstadoTramite.class));
        s.setEsFinal(rs.getBoolean("es_final"));
        s.setPrioridad(Sql.enumeracion(rs, "prioridad", PrioridadTramite.class));
        s.setFechaIngreso(Sql.fechaHora(rs, "fecha_ingreso"));
        s.setHorasConsumidas(rs.getBigDecimal("horas_consumidas"));
        s.setPlazoHoras(rs.getBigDecimal("plazo_horas"));
        s.setPorcentaje(rs.getBigDecimal("porcentaje"));
        s.setSemaforo(rs.getString("semaforo"));
        return s;
    }
}
