package org.example.dato;

import org.example.dato.entity.DelegacionAutoridad;
import org.example.dato.enums.EstadoDelegacion;
import org.example.dato.enums.MotivoDelegacion;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class DelegacionAutoridadDato {

    private static final String COLUMNAS = "id, titular_id, suplente_id, nro_resolucion, fecha_resolucion, motivo, "
            + "detalle_motivo, justificacion_prelacion, fecha_inicio, fecha_fin, estado, registrado_por";

    private final ConexionDB conexionDB;

    public DelegacionAutoridadDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public DelegacionAutoridad guardar(DelegacionAutoridad delegacion) throws SQLException {
        String sql = "INSERT INTO delegacion_autoridad (titular_id, suplente_id, nro_resolucion, fecha_resolucion, motivo, "
                + "detalle_motivo, justificacion_prelacion, fecha_inicio, fecha_fin, estado, registrado_por) "
                + "VALUES (?, ?, ?, ?, ?::motivo_delegacion, ?, ?, ?, ?, ?::estado_delegacion, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, delegacion.getTitularId());
            ps.setInt(2, delegacion.getSuplenteId());
            ps.setString(3, delegacion.getNroResolucion());
            ps.setDate(4, Date.valueOf(delegacion.getFechaResolucion()));
            ps.setString(5, delegacion.getMotivo().name());
            ps.setString(6, delegacion.getDetalleMotivo());
            ps.setString(7, delegacion.getJustificacionPrelacion());
            ps.setDate(8, Date.valueOf(delegacion.getFechaInicio()));
            ps.setDate(9, Date.valueOf(delegacion.getFechaFin()));
            ps.setString(10, delegacion.getEstado().name());
            setLongNulable(ps, 11, delegacion.getRegistradoPor());
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    delegacion.setId(rs.getInt(1));
                }
            }
            return delegacion;
        }
    }

    // No modifica estado ni registrado_por: el estado tiene su propio método
    public void actualizar(DelegacionAutoridad delegacion) throws SQLException {
        String sql = "UPDATE delegacion_autoridad SET titular_id = ?, suplente_id = ?, nro_resolucion = ?, "
                + "fecha_resolucion = ?, motivo = ?::motivo_delegacion, detalle_motivo = ?, justificacion_prelacion = ?, "
                + "fecha_inicio = ?, fecha_fin = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, delegacion.getTitularId());
            ps.setInt(2, delegacion.getSuplenteId());
            ps.setString(3, delegacion.getNroResolucion());
            ps.setDate(4, Date.valueOf(delegacion.getFechaResolucion()));
            ps.setString(5, delegacion.getMotivo().name());
            ps.setString(6, delegacion.getDetalleMotivo());
            ps.setString(7, delegacion.getJustificacionPrelacion());
            ps.setDate(8, Date.valueOf(delegacion.getFechaInicio()));
            ps.setDate(9, Date.valueOf(delegacion.getFechaFin()));
            ps.setInt(10, delegacion.getId());
            ps.executeUpdate();
        }
    }

    public void actualizarEstado(Integer id, EstadoDelegacion estado) throws SQLException {
        String sql = "UPDATE delegacion_autoridad SET estado = ?::estado_delegacion WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, estado.name());
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public DelegacionAutoridad buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM delegacion_autoridad WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public List<DelegacionAutoridad> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM delegacion_autoridad ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    public List<DelegacionAutoridad> listarPorEstado(EstadoDelegacion estado) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM delegacion_autoridad WHERE estado = ?::estado_delegacion ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, estado.name());
            return buscarVarios(ps);
        }
    }

    // Delegaciones ACTIVAS cuyo rango se cruza con [inicio, fin], excluyendo la indicada (null = ninguna)
    public boolean existeSolapamiento(LocalDate inicio, LocalDate fin, Integer excluirId) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM delegacion_autoridad WHERE estado = 'ACTIVA' "
                + "AND fecha_inicio <= ? AND fecha_fin >= ? AND id <> ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(fin));
            ps.setDate(2, Date.valueOf(inicio));
            ps.setInt(3, excluirId == null ? 0 : excluirId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    public boolean tieneFirmas(Integer id) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM lote_firma WHERE delegacion_id = ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    // Usa fn_autoridad_vigente: suplente con delegación activa hoy o, si no hay, el Vicerrector activo
    public Integer autoridadVigente() throws SQLException {
        String sql = "SELECT fn_autoridad_vigente()";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getObject(1, Integer.class) : null;
        }
    }

    // Pasa a FINALIZADA las delegaciones ACTIVAS cuya fecha_fin ya pasó; devuelve cuántas cambió
    public void finalizarVencidas() throws SQLException {
        String sql = "SELECT fn_finalizar_delegaciones_vencidas()";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                rs.getInt(1);
            }
        }
    }

    private List<DelegacionAutoridad> buscarVarios(PreparedStatement ps) throws SQLException {
        List<DelegacionAutoridad> delegaciones = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                delegaciones.add(mapear(rs));
            }
        }
        return delegaciones;
    }

    private void setLongNulable(PreparedStatement ps, int indice, Integer valor) throws SQLException {
        if (valor == null) {
            ps.setNull(indice, Types.INTEGER);
        } else {
            ps.setInt(indice, valor);
        }
    }

    private DelegacionAutoridad mapear(ResultSet rs) throws SQLException {
        DelegacionAutoridad delegacion = new DelegacionAutoridad();
        delegacion.setId(rs.getInt("id"));
        delegacion.setTitularId(rs.getInt("titular_id"));
        delegacion.setSuplenteId(rs.getInt("suplente_id"));
        delegacion.setNroResolucion(rs.getString("nro_resolucion"));
        delegacion.setFechaResolucion(rs.getDate("fecha_resolucion").toLocalDate());
        delegacion.setMotivo(MotivoDelegacion.valueOf(rs.getString("motivo")));
        delegacion.setDetalleMotivo(rs.getString("detalle_motivo"));
        delegacion.setJustificacionPrelacion(rs.getString("justificacion_prelacion"));
        delegacion.setFechaInicio(rs.getDate("fecha_inicio").toLocalDate());
        delegacion.setFechaFin(rs.getDate("fecha_fin").toLocalDate());
        delegacion.setEstado(EstadoDelegacion.valueOf(rs.getString("estado")));
        delegacion.setRegistradoPor(rs.getObject("registrado_por", Integer.class));
        return delegacion;
    }
}
