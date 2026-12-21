package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.enums.EstadoFinanciamiento;
import org.example.dato.enums.RegimenCarrera;
import org.example.dato.entity.SolicitudDescuento;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

/*
 * trg_descuento calcula financiamiento (RN-02 / RN-03) en cada INSERT o UPDATE y
 * trg_descuento_observar registra la observacion FUERA_DE_PLAZO si queda SIN_FINANCIAMIENTO.
 */
public class SolicitudDescuentoDato {

    private static final String COLUMNAS = "tramite_id, unidad_postgrado, nombre_diplomado, gestion_diplomado, "
            + "fecha_inicio_diplomado, nro_avance_academico, regimen, anio_ultima_nota, periodo_ultima_nota, "
            + "financiamiento, modulo_reprobado, fecha_perdida, nro_formulario_emitido, fecha_entrega";

    private final ConexionDB conexionDB;

    public SolicitudDescuentoDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public SolicitudDescuento guardar(SolicitudDescuento solicitud) throws SQLException {
        String sql = "INSERT INTO solicitud_descuento (unidad_postgrado, nombre_diplomado, gestion_diplomado, "
                + "fecha_inicio_diplomado, nro_avance_academico, regimen, anio_ultima_nota, periodo_ultima_nota, "
                + "tramite_id) VALUES (?, ?, ?, ?, ?, ?::regimen_carrera, ?, ?, ?) RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            asignar(ps, solicitud);
            return buscarUno(ps);
        }
    }

    public SolicitudDescuento actualizar(SolicitudDescuento solicitud) throws SQLException {
        String sql = "UPDATE solicitud_descuento SET unidad_postgrado = ?, nombre_diplomado = ?, gestion_diplomado = ?, "
                + "fecha_inicio_diplomado = ?, nro_avance_academico = ?, regimen = ?::regimen_carrera, "
                + "anio_ultima_nota = ?, periodo_ultima_nota = ? WHERE tramite_id = ? RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            asignar(ps, solicitud);
            return buscarUno(ps);
        }
    }

    // RN-03: el trigger pasa el financiamiento a PERDIDO_POR_REPROBACION
    public SolicitudDescuento registrarReprobacion(Integer tramiteId, String moduloReprobado, LocalDate fechaPerdida)
            throws SQLException {
        String sql = "UPDATE solicitud_descuento SET modulo_reprobado = ?, fecha_perdida = ? WHERE tramite_id = ? "
                + "RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, moduloReprobado);
            Sql.fecha(ps, 2, fechaPerdida);
            ps.setInt(3, tramiteId);
            return buscarUno(ps);
        }
    }

    // Seccion III: constancia de entrega; trg_descuento valida beneficio vigente, tramite concluido y entrega unica
    public SolicitudDescuento registrarEntrega(Integer tramiteId, String nroFormulario) throws SQLException {
        String sql = "UPDATE solicitud_descuento SET nro_formulario_emitido = ?, fecha_entrega = CURRENT_DATE "
                + "WHERE tramite_id = ? RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nroFormulario);
            ps.setInt(2, tramiteId);
            return buscarUno(ps);
        }
    }

    public boolean existeFormulario(String nroFormulario) throws SQLException {
        String sql = "SELECT 1 FROM solicitud_descuento WHERE nro_formulario_emitido = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nroFormulario);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public SolicitudDescuento buscarPorTramite(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM solicitud_descuento WHERE tramite_id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            return buscarUno(ps);
        }
    }

    private void asignar(PreparedStatement ps, SolicitudDescuento s) throws SQLException {
        ps.setString(1, s.getUnidadPostgrado());
        ps.setString(2, s.getNombreDiplomado());
        ps.setString(3, s.getGestionDiplomado());
        Sql.fecha(ps, 4, s.getFechaInicioDiplomado());
        ps.setString(5, s.getNroAvanceAcademico());
        ps.setString(6, s.getRegimen().name());
        ps.setInt(7, s.getAnioUltimaNota());
        Sql.entero(ps, 8, s.getPeriodoUltimaNota());
        ps.setInt(9, s.getTramiteId());
    }

    private SolicitudDescuento buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private SolicitudDescuento mapear(ResultSet rs) throws SQLException {
        SolicitudDescuento s = new SolicitudDescuento();
        s.setTramiteId(rs.getInt("tramite_id"));
        s.setUnidadPostgrado(rs.getString("unidad_postgrado"));
        s.setNombreDiplomado(rs.getString("nombre_diplomado"));
        s.setGestionDiplomado(rs.getString("gestion_diplomado"));
        s.setFechaInicioDiplomado(Sql.fecha(rs, "fecha_inicio_diplomado"));
        s.setNroAvanceAcademico(rs.getString("nro_avance_academico"));
        s.setRegimen(RegimenCarrera.valueOf(rs.getString("regimen")));
        s.setAnioUltimaNota(rs.getInt("anio_ultima_nota"));
        s.setPeriodoUltimaNota(Sql.entero(rs, "periodo_ultima_nota"));
        s.setFinanciamiento(Sql.enumeracion(rs, "financiamiento", EstadoFinanciamiento.class));
        s.setModuloReprobado(rs.getString("modulo_reprobado"));
        s.setFechaPerdida(Sql.fecha(rs, "fecha_perdida"));
        s.setNroFormularioEmitido(rs.getString("nro_formulario_emitido"));
        s.setFechaEntrega(Sql.fecha(rs, "fecha_entrega"));
        return s;
    }
}
