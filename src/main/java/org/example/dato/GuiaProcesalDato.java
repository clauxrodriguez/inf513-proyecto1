package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.PasoGuia;
import org.example.dato.entity.RutaDocumento;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// RF-06: lectura de las vistas v_guia_procesal, v_tramite_flujo y v_ruta_documento
public class GuiaProcesalDato {

    private final ConexionDB conexionDB;

    public GuiaProcesalDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    // Pasos que aplican a un tipo y destino (los de destino AMBOS incluidos)
    public List<PasoGuia> guia(String tipo, String destino) throws SQLException {
        String sql = "SELECT tipo::TEXT AS tipo, destino, orden, unidad, paso, descripcion, firma_requerida, "
                + "sello_requerido FROM v_guia_procesal WHERE tipo = ?::tipo_tramite "
                + "AND (destino = 'AMBOS' OR destino = ?) ORDER BY orden";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo);
            ps.setString(2, destino);
            List<PasoGuia> pasos = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    PasoGuia p = mapearPaso(rs);
                    p.setTipo(rs.getString("tipo"));
                    p.setDestino(rs.getString("destino"));
                    p.setDescripcion(rs.getString("descripcion"));
                    pasos.add(p);
                }
            }
            return pasos;
        }
    }

    // Pasos del tramite con su marca de completado segun el estado actual
    public List<PasoGuia> flujoTramite(String codigo) throws SQLException {
        String sql = "SELECT orden, unidad, paso, firma_requerida, sello_requerido, completado "
                + "FROM v_tramite_flujo WHERE codigo = ? ORDER BY orden";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            List<PasoGuia> pasos = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    PasoGuia p = mapearPaso(rs);
                    p.setCompletado(rs.getBoolean("completado"));
                    pasos.add(p);
                }
            }
            return pasos;
        }
    }

    // Origen y cadena de firmas de los documentos vigentes (no rechazados) de un tramite
    public List<RutaDocumento> rutaDocumentosTramite(Integer tramiteId) throws SQLException {
        String sql = "SELECT v.* FROM v_ruta_documento v WHERE v.documento_codigo IN ("
                + "SELECT cd.codigo FROM tramite_documento td JOIN catalogo_documento cd ON cd.id = td.catalogo_documento_id "
                + "WHERE td.tramite_id = ? AND td.estado <> 'RECHAZADO') ORDER BY v.documento_codigo, v.orden";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            List<RutaDocumento> rutas = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    RutaDocumento r = new RutaDocumento();
                    r.setDocumentoCodigo(rs.getString("documento_codigo"));
                    r.setDocumento(rs.getString("documento"));
                    r.setUnidadEmisora(rs.getString("unidad_emisora"));
                    r.setOrden(Sql.entero(rs, "orden"));
                    r.setUnidadFirma(rs.getString("unidad_firma"));
                    r.setCargoFirmante(rs.getString("cargo_firmante"));
                    boolean sello = rs.getBoolean("requiere_sello");
                    r.setRequiereSello(rs.wasNull() ? null : sello);
                    rutas.add(r);
                }
            }
            return rutas;
        }
    }

    private PasoGuia mapearPaso(ResultSet rs) throws SQLException {
        PasoGuia p = new PasoGuia();
        p.setOrden(rs.getInt("orden"));
        p.setUnidad(rs.getString("unidad"));
        p.setPaso(rs.getString("paso"));
        p.setFirmaRequerida(rs.getString("firma_requerida"));
        p.setSelloRequerido(rs.getString("sello_requerido"));
        return p;
    }
}
