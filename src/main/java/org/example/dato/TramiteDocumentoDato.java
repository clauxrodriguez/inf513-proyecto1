package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.enums.EstadoDocumento;
import org.example.dato.entity.TramiteDocumento;
import org.example.services.ConexionDB;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/*
 * Triggers relacionados: trg_documento_antes (arancel_esperado; RECHAZADO si no es de la UAGRM),
 * trg_documento_totales (total_fojas del tramite; observacion DOCUMENTO_EXTERNO),
 * trg_documento_valorado (observaciones VALORADO_FALTANTE / VALORADO_INSUFICIENTE) y trg_aud_documento.
 */
public class TramiteDocumentoDato {

    private static final String COLUMNAS = "id, tramite_id, catalogo_documento_id, cantidad_paginas, "
            + "emitido_por_uagrm, firmas_verificadas, cantidad_materias, nro_valorado, importe_valorado, "
            + "arancel_esperado, archivo_ruta, folio_inicio, folio_fin, estado";

    private final ConexionDB conexionDB;

    public TramiteDocumentoDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public TramiteDocumento guardar(TramiteDocumento documento) throws SQLException {
        String sql = "INSERT INTO tramite_documento (tramite_id, catalogo_documento_id, cantidad_paginas, "
                + "cantidad_materias, emitido_por_uagrm) VALUES (?, ?, ?, ?, ?) RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, documento.getTramiteId());
            ps.setInt(2, documento.getCatalogoDocumentoId());
            ps.setInt(3, documento.getCantidadPaginas());
            Sql.entero(ps, 4, documento.getCantidadMaterias());
            ps.setBoolean(5, documento.isEmitidoPorUagrm());
            return buscarUno(ps);
        }
    }

    // Un documento rechazado por ser externo vuelve a PENDIENTE si se corrige; el trigger lo rechaza de nuevo si sigue siendolo
    public TramiteDocumento actualizar(TramiteDocumento documento) throws SQLException {
        String sql = "UPDATE tramite_documento SET catalogo_documento_id = ?, cantidad_paginas = ?, "
                + "cantidad_materias = ?, emitido_por_uagrm = ?, "
                + "estado = CASE WHEN estado = 'RECHAZADO' THEN 'PENDIENTE'::estado_documento ELSE estado END "
                + "WHERE id = ? RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, documento.getCatalogoDocumentoId());
            ps.setInt(2, documento.getCantidadPaginas());
            Sql.entero(ps, 3, documento.getCantidadMaterias());
            ps.setBoolean(4, documento.isEmitidoPorUagrm());
            ps.setInt(5, documento.getId());
            return buscarUno(ps);
        }
    }

    public TramiteDocumento registrarValorado(Integer id, String nroValorado, BigDecimal importe) throws SQLException {
        String sql = "UPDATE tramite_documento SET nro_valorado = ?, importe_valorado = ? WHERE id = ? RETURNING "
                + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nroValorado);
            ps.setBigDecimal(2, importe);
            ps.setInt(3, id);
            return buscarUno(ps);
        }
    }

    public TramiteDocumento marcarFirmas(Integer id, boolean verificadas) throws SQLException {
        String sql = "UPDATE tramite_documento SET firmas_verificadas = ? WHERE id = ? RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, verificadas);
            ps.setInt(2, id);
            return buscarUno(ps);
        }
    }

    public void actualizarArchivo(Integer id, String archivoRuta) throws SQLException {
        String sql = "UPDATE tramite_documento SET archivo_ruta = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            Sql.texto(ps, 1, archivoRuta);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /*
     * La FK de observacion es ON DELETE SET NULL: sus observaciones pendientes (p. ej. VALORADO_FALTANTE)
     * quedarian sueltas y bloquearian el despacho, asi que se anulan en la misma transaccion.
     */
    public void eliminar(Integer id) throws SQLException {
        try (Connection conn = conexionDB.connect()) {
            conn.setAutoCommit(false);
            try (PreparedStatement anular = conn.prepareStatement("UPDATE observacion SET estado = 'ANULADA' "
                         + "WHERE tramite_documento_id = ? AND estado = 'PENDIENTE'");
                 PreparedStatement borrar = conn.prepareStatement("DELETE FROM tramite_documento WHERE id = ?")) {
                anular.setInt(1, id);
                anular.executeUpdate();
                borrar.setInt(1, id);
                borrar.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public TramiteDocumento buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM tramite_documento WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    public TramiteDocumento buscarPorValorado(String nroValorado) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM tramite_documento WHERE nro_valorado = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nroValorado);
            return buscarUno(ps);
        }
    }

    // Mismo orden que fn_asignar_folios: la foliacion del PDF coincide con folio_inicio / folio_fin
    public List<TramiteDocumento> listarPorTramite(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM tramite_documento WHERE tramite_id = ? ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            List<TramiteDocumento> documentos = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    documentos.add(mapear(rs));
                }
            }
            return documentos;
        }
    }

    private TramiteDocumento buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private TramiteDocumento mapear(ResultSet rs) throws SQLException {
        TramiteDocumento documento = new TramiteDocumento();
        documento.setId(rs.getInt("id"));
        documento.setTramiteId(rs.getInt("tramite_id"));
        documento.setCatalogoDocumentoId(rs.getInt("catalogo_documento_id"));
        documento.setCantidadPaginas(rs.getInt("cantidad_paginas"));
        documento.setEmitidoPorUagrm(rs.getBoolean("emitido_por_uagrm"));
        documento.setFirmasVerificadas(rs.getBoolean("firmas_verificadas"));
        documento.setCantidadMaterias(Sql.entero(rs, "cantidad_materias"));
        documento.setNroValorado(rs.getString("nro_valorado"));
        documento.setImporteValorado(rs.getBigDecimal("importe_valorado"));
        documento.setArancelEsperado(rs.getBigDecimal("arancel_esperado"));
        documento.setArchivoRuta(rs.getString("archivo_ruta"));
        documento.setFolioInicio(Sql.entero(rs, "folio_inicio"));
        documento.setFolioFin(Sql.entero(rs, "folio_fin"));
        documento.setEstado(EstadoDocumento.valueOf(rs.getString("estado")));
        return documento;
    }
}
