package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.entity.ItemBandeja;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.enums.TipoTramite;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// RF-11: v_bandeja_despacho ya viene ordenada por prioridad, semaforo SLA, tipo, destino e ingreso
public class BandejaDespachoDato {

    private final ConexionDB conexionDB;

    public BandejaDespachoDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public List<ItemBandeja> listar() throws SQLException {
        String sql = "SELECT tramite_id, codigo, tipo, destino, pais_destino, institucion_destino, solicitante, registro, "
                + "carrera, prioridad, total_fojas, expediente_id, ruta_pdf, horas_consumidas, semaforo, fecha_ingreso "
                + "FROM v_bandeja_despacho";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<ItemBandeja> items = new ArrayList<>();
            while (rs.next()) {
                items.add(mapear(rs));
            }
            return items;
        }
    }

    private ItemBandeja mapear(ResultSet rs) throws SQLException {
        ItemBandeja i = new ItemBandeja();
        i.setTramiteId(rs.getInt("tramite_id"));
        i.setCodigo(rs.getString("codigo"));
        i.setTipo(Sql.enumeracion(rs, "tipo", TipoTramite.class));
        i.setDestino(Sql.enumeracion(rs, "destino", DestinoTramite.class));
        i.setPaisDestino(rs.getString("pais_destino"));
        i.setInstitucionDestino(rs.getString("institucion_destino"));
        i.setSolicitante(rs.getString("solicitante"));
        i.setRegistro(rs.getString("registro"));
        i.setCarrera(rs.getString("carrera"));
        i.setPrioridad(Sql.enumeracion(rs, "prioridad", PrioridadTramite.class));
        i.setTotalFojas(rs.getInt("total_fojas"));
        i.setExpedienteId(Sql.id(rs, "expediente_id"));
        i.setRutaPdf(rs.getString("ruta_pdf"));
        i.setHorasConsumidas(rs.getBigDecimal("horas_consumidas"));
        i.setSemaforo(rs.getString("semaforo"));
        i.setFechaIngreso(Sql.fechaHora(rs, "fecha_ingreso"));
        return i;
    }
}
