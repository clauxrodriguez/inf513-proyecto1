package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.CertificadoOficial;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoCertificado;
import org.example.dato.enums.EstadoFinanciamiento;
import org.example.dato.entity.Seguimiento;
import org.example.dato.enums.TipoCertificado;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.VerificacionCertificado;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// CU6 - RF-15 / RF-16: certificados oficiales, verificación pública y seguimiento del estudiante
public class CertificadoOficialDato {

    static final String COLUMNAS = "id, tramite_id, firma_id, numero, tipo, ruta_pdfa, hash_sha256, codigo_verificacion, "
            + "leyenda_firma, qr_contenido, fecha_emision, estado, fecha_anulacion, motivo_anulacion, anulado_por";

    private final ConexionDB conexionDB;

    public CertificadoOficialDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    /**
     * Número que trg_certificado asignaría (CL-/CD- + año + correlativo). Se reserva antes de generar el PDF porque
     * el número va impreso en él; si la firma no llega a registrarse queda un salto en la numeración.
     */
    public String reservarNumero(TipoCertificado tipo) throws SQLException {
        String sql = "SELECT ? || to_char(LOCALTIMESTAMP, 'YYYY') || '-' || lpad(nextval('seq_certificado')::TEXT, 6, '0')";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo == TipoCertificado.LEGALIZACION ? "CL-" : "CD-");
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    /*
     * La leyenda que fn_leyenda_firma calculará para la firma, antes de que la firma exista (va impresa en el PDF).
     * Al registrar el certificado se compara con la que calcula el trigger: si difieren no se emite.
     */
    public String leyendaPrevia(Integer firmanteId, Integer delegacionId, boolean esRemota) throws SQLException {
        String sql = "SELECT 'Firmado digitalmente por ' || u.nombres || ' ' || u.apellidos || "
                + "CASE WHEN d.id IS NULL THEN ' en calidad de Vicerrector/a titular' "
                + "ELSE ' en calidad de Vicerrector/a Interino/a según Resolución ' || "
                + "CASE d.tipo_resolucion WHEN 'RECTORAL' THEN 'Rectoral' ELSE 'del ICU' END || "
                + "' N° ' || d.nro_resolucion || ' de ' || to_char(d.fecha_resolucion, 'DD/MM/YYYY') END || "
                + "CASE WHEN ? THEN ' (firma remota)' ELSE '' END "
                + "FROM usuario u LEFT JOIN delegacion_autoridad d ON d.id = ? WHERE u.id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, esRemota);
            Sql.id(ps, 2, delegacionId);
            ps.setInt(3, firmanteId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    public CertificadoOficial buscarVigentePorTramite(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_oficial WHERE tramite_id = ? AND estado = 'VIGENTE' "
                + "ORDER BY id DESC LIMIT 1";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            return buscarUno(ps);
        }
    }

    /** RF-15: trg_certificado_anular registra la fecha, el usuario y avisa al interesado. */
    public CertificadoOficial anular(Integer id, String motivo) throws SQLException {
        String sql = "UPDATE certificado_oficial SET estado = 'ANULADO', motivo_anulacion = ? WHERE id = ? RETURNING "
                + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, motivo);
            ps.setInt(2, id);
            return buscarUno(ps);
        }
    }

    public CertificadoOficial buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_oficial WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    /** El último certificado del trámite, vigente o anulado. */
    public CertificadoOficial buscarUltimoPorTramite(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_oficial WHERE tramite_id = ? ORDER BY id DESC LIMIT 1";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            return buscarUno(ps);
        }
    }

    public CertificadoOficial buscarPorNumero(String numero) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_oficial WHERE numero = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, numero);
            return buscarUno(ps);
        }
    }

    public CertificadoOficial buscarPorCodigo(UUID codigo) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_oficial WHERE codigo_verificacion = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, codigo);
            return buscarUno(ps);
        }
    }

    public List<CertificadoOficial> listar(int limite) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_oficial ORDER BY id DESC LIMIT ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limite);
            List<CertificadoOficial> lista = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
            }
            return lista;
        }
    }

    // hash NULL = solo se comprueba que exista y esté vigente
    public VerificacionCertificado verificar(String codigo, String hash) throws SQLException {
        String sql = "SELECT resultado, numero, tipo, tramite, titular, fecha_emision, leyenda_firma "
                + "FROM fn_verificar_certificado(?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            Sql.texto(ps, 2, hash);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new VerificacionCertificado(rs.getString("resultado"), rs.getString("numero"),
                        Sql.enumeracion(rs, "tipo", TipoCertificado.class), rs.getString("tramite"),
                        rs.getString("titular"), Sql.fechaHora(rs, "fecha_emision"), rs.getString("leyenda_firma"));
            }
        }
    }

    public List<Seguimiento> seguimiento(String registro, String ci) throws SQLException {
        String sql = "SELECT codigo, tipo, destino, pais_destino, estado, fecha_ingreso, ultima_actualizacion, "
                + "observaciones_pendientes, financiamiento, nro_certificado, codigo_verificacion "
                + "FROM fn_consultar_seguimiento(?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, registro);
            ps.setString(2, ci);
            List<Seguimiento> lista = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Seguimiento s = new Seguimiento();
                    s.setCodigo(rs.getString("codigo"));
                    s.setTipo(Sql.enumeracion(rs, "tipo", TipoTramite.class));
                    s.setDestino(Sql.enumeracion(rs, "destino", DestinoTramite.class));
                    s.setPaisDestino(rs.getString("pais_destino"));
                    s.setEstado(rs.getString("estado"));
                    s.setFechaIngreso(Sql.fechaHora(rs, "fecha_ingreso"));
                    s.setUltimaActualizacion(Sql.fechaHora(rs, "ultima_actualizacion"));
                    s.setObservacionesPendientes(rs.getInt("observaciones_pendientes"));
                    s.setFinanciamiento(Sql.enumeracion(rs, "financiamiento", EstadoFinanciamiento.class));
                    s.setNroCertificado(rs.getString("nro_certificado"));
                    s.setCodigoVerificacion(rs.getString("codigo_verificacion"));
                    lista.add(s);
                }
            }
            return lista;
        }
    }

    private CertificadoOficial buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    static CertificadoOficial mapear(ResultSet rs) throws SQLException {
        CertificadoOficial c = new CertificadoOficial();
        c.setId(rs.getInt("id"));
        c.setTramiteId(rs.getInt("tramite_id"));
        c.setFirmaId(Sql.id(rs, "firma_id"));
        c.setNumero(rs.getString("numero"));
        c.setTipo(Sql.enumeracion(rs, "tipo", TipoCertificado.class));
        c.setRutaPdfa(rs.getString("ruta_pdfa"));
        c.setHashSha256(rs.getString("hash_sha256"));
        c.setCodigoVerificacion(rs.getObject("codigo_verificacion", UUID.class));
        c.setLeyendaFirma(rs.getString("leyenda_firma"));
        c.setQrContenido(rs.getString("qr_contenido"));
        c.setFechaEmision(Sql.fechaHora(rs, "fecha_emision"));
        c.setEstado(Sql.enumeracion(rs, "estado", EstadoCertificado.class));
        c.setFechaAnulacion(Sql.fechaHora(rs, "fecha_anulacion"));
        c.setMotivoAnulacion(rs.getString("motivo_anulacion"));
        c.setAnuladoPor(Sql.id(rs, "anulado_por"));
        return c;
    }
}
