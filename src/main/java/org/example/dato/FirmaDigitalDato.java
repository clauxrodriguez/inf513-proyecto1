package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.enums.CalidadFirmante;
import org.example.dato.entity.CertificadoOficial;
import org.example.dato.entity.FirmaDigital;
import org.example.dato.entity.LoteFirma;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// CU5 - RF-13 / RF-14: lotes de firma y firmas de cada expediente
public class FirmaDigitalDato {

    private static final String COLUMNAS_LOTE = "id, firmante_id, certificado_id, delegacion_id, calidad, es_remota, "
            + "ubicacion, ip_origen, fecha";
    private static final String COLUMNAS_FIRMA = "id, lote_id, tramite_id, expediente_id, hash_documento, firma_valor, "
            + "fecha_firma, valida";

    private final ConexionDB conexionDB;

    public FirmaDigitalDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    /** Firma de un expediente y el certificado oficial (RF-15) que se emite con ella. */
    public record Emision(FirmaDigital firma, CertificadoOficial certificado) {
    }

    /*
     * Una sola transacción para todo el lote (una sola confirmación): crea el lote (trg_lote_validar fija la calidad
     * TITULAR/INTERINO y la delegación, y valida el certificado), y por cada trámite registra la firma
     * (trg_firma_validar exige que siga en la bandeja), su certificado oficial (trg_certificado calcula la leyenda y
     * el QR) y lo pasa a FIRMADO_DIGITALMENTE. Si uno falla no se firma ninguno.
     * La leyenda y el QR ya van impresos en el PDF del certificado: si el trigger calcula otros, se revierte todo.
     */
    public LoteFirma registrarLote(LoteFirma lote, List<Emision> emisiones) throws SQLException {
        try (Connection conn = conexionDB.connect()) {
            conn.setAutoCommit(false);
            try {
                LoteFirma guardado;
                try (PreparedStatement ps = conn.prepareStatement("INSERT INTO lote_firma (firmante_id, certificado_id, "
                        + "es_remota, ubicacion, ip_origen) VALUES (?, ?, ?, ?, ?) RETURNING " + COLUMNAS_LOTE)) {
                    ps.setInt(1, lote.getFirmanteId());
                    ps.setInt(2, lote.getCertificadoId());
                    ps.setBoolean(3, lote.isEsRemota());
                    Sql.texto(ps, 4, lote.getUbicacion());
                    Sql.texto(ps, 5, lote.getIpOrigen());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        guardado = mapearLote(rs);
                    }
                }
                if (lote.getCalidad() != null && lote.getCalidad() != guardado.getCalidad()) {
                    throw new IllegalStateException("La calidad del firmante cambió durante la firma ("
                            + guardado.getCalidad() + "). Vuelva a firmar.");
                }
                try (PreparedStatement firma = conn.prepareStatement("INSERT INTO firma_digital (lote_id, tramite_id, "
                        + "expediente_id, hash_documento, firma_valor) VALUES (?, ?, ?, ?, ?) RETURNING id");
                     PreparedStatement certificado = conn.prepareStatement("INSERT INTO certificado_oficial (tramite_id, "
                             + "firma_id, numero, tipo, ruta_pdfa, hash_sha256, codigo_verificacion, qr_contenido) "
                             + "VALUES (?, ?, ?, ?::tipo_certificado, ?, ?, ?, ?) RETURNING " + CertificadoOficialDato.COLUMNAS);
                     PreparedStatement estado = conn.prepareStatement("UPDATE tramite SET estado = "
                             + "'FIRMADO_DIGITALMENTE'::estado_tramite WHERE id = ?")) {
                    for (Emision e : emisiones) {
                        FirmaDigital f = e.firma();
                        firma.setInt(1, guardado.getId());
                        firma.setInt(2, f.getTramiteId());
                        Sql.id(firma, 3, f.getExpedienteId());
                        firma.setString(4, f.getHashDocumento());
                        firma.setString(5, f.getFirmaValor());
                        int firmaId;
                        try (ResultSet rs = firma.executeQuery()) {
                            rs.next();
                            firmaId = rs.getInt(1);
                        }

                        CertificadoOficial c = e.certificado();
                        certificado.setInt(1, f.getTramiteId());
                        certificado.setInt(2, firmaId);
                        certificado.setString(3, c.getNumero());
                        certificado.setString(4, c.getTipo().name());
                        certificado.setString(5, c.getRutaPdfa());
                        certificado.setString(6, c.getHashSha256());
                        certificado.setObject(7, c.getCodigoVerificacion());
                        certificado.setString(8, c.getQrContenido());
                        CertificadoOficial emitido;
                        try (ResultSet rs = certificado.executeQuery()) {
                            rs.next();
                            emitido = CertificadoOficialDato.mapear(rs);
                        }
                        if (!java.util.Objects.equals(emitido.getLeyendaFirma(), c.getLeyendaFirma())
                                || !java.util.Objects.equals(emitido.getQrContenido(), c.getQrContenido())) {
                            throw new IllegalStateException("La leyenda o el QR impresos en el certificado " + c.getNumero()
                                    + " no coinciden con los registrados. No se firmó ninguno.");
                        }
                        c.setId(emitido.getId());
                        c.setFirmaId(firmaId);
                        c.setFechaEmision(emitido.getFechaEmision());
                        c.setEstado(emitido.getEstado());

                        estado.setInt(1, f.getTramiteId());
                        estado.executeUpdate();
                    }
                }
                conn.commit();
                return guardado;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public LoteFirma buscarLote(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS_LOTE + " FROM lote_firma WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapearLote(rs) : null;
            }
        }
    }

    public List<LoteFirma> listarLotes(int limite) throws SQLException {
        String sql = "SELECT " + COLUMNAS_LOTE + " FROM lote_firma ORDER BY id DESC LIMIT ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limite);
            List<LoteFirma> lotes = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lotes.add(mapearLote(rs));
                }
            }
            return lotes;
        }
    }

    public List<FirmaDigital> listarPorLote(Integer loteId) throws SQLException {
        return listarFirmas("lote_id", loteId);
    }

    public List<FirmaDigital> listarPorTramite(Integer tramiteId) throws SQLException {
        return listarFirmas("tramite_id", tramiteId);
    }

    public FirmaDigital buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS_FIRMA + " FROM firma_digital WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapearFirma(rs) : null;
            }
        }
    }

    /** Firma válida más reciente del trámite (la que respalda su estado FIRMADO_DIGITALMENTE). */
    public FirmaDigital buscarVigente(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS_FIRMA + " FROM firma_digital WHERE tramite_id = ? AND valida ORDER BY id DESC LIMIT 1";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapearFirma(rs) : null;
            }
        }
    }

    // columna es una constante interna (lote_id / tramite_id), nunca un dato del usuario
    private List<FirmaDigital> listarFirmas(String columna, Integer valor) throws SQLException {
        String sql = "SELECT " + COLUMNAS_FIRMA + " FROM firma_digital WHERE " + columna + " = ? ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, valor);
            List<FirmaDigital> firmas = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    firmas.add(mapearFirma(rs));
                }
            }
            return firmas;
        }
    }

    private LoteFirma mapearLote(ResultSet rs) throws SQLException {
        LoteFirma l = new LoteFirma();
        l.setId(rs.getInt("id"));
        l.setFirmanteId(rs.getInt("firmante_id"));
        l.setCertificadoId(rs.getInt("certificado_id"));
        l.setDelegacionId(Sql.id(rs, "delegacion_id"));
        l.setCalidad(Sql.enumeracion(rs, "calidad", CalidadFirmante.class));
        l.setEsRemota(rs.getBoolean("es_remota"));
        l.setUbicacion(rs.getString("ubicacion"));
        l.setIpOrigen(rs.getString("ip_origen"));
        l.setFecha(Sql.fechaHora(rs, "fecha"));
        return l;
    }

    private FirmaDigital mapearFirma(ResultSet rs) throws SQLException {
        FirmaDigital f = new FirmaDigital();
        f.setId(rs.getInt("id"));
        f.setLoteId(rs.getInt("lote_id"));
        f.setTramiteId(rs.getInt("tramite_id"));
        f.setExpedienteId(Sql.id(rs, "expediente_id"));
        f.setHashDocumento(rs.getString("hash_documento"));
        f.setFirmaValor(rs.getString("firma_valor"));
        f.setFechaFirma(Sql.fechaHora(rs, "fecha_firma"));
        f.setValida(rs.getBoolean("valida"));
        return f;
    }
}
