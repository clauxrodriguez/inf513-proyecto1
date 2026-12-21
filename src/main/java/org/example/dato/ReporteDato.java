package org.example.dato;

import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/*
 * CU8 - RF-18: reportes sobre las vistas v_rep_* y fn_indicadores_gestion. Cada consulta es una constante de esta
 * clase (nunca texto del usuario); el rango de fechas se pasa como parametro.
 */
public class ReporteDato {

    /** Resultado tabular de un reporte. */
    public record Tabla(List<String> columnas, List<List<Object>> filas) {
    }

    private static final String RANGO_INGRESO = " WHERE fecha_ingreso::DATE BETWEEN ? AND ? ";

    public static final String TRAMITES_POR_ESTADO = "SELECT fn_estado_nombre(estado) AS estado, COUNT(*) AS tramites, "
            + "COALESCE(SUM(total_fojas), 0) AS fojas FROM v_rep_tramites" + RANGO_INGRESO
            + "GROUP BY estado ORDER BY estado";

    public static final String TRAMITES_POR_TIPO = "SELECT tipo, destino, COUNT(*) AS tramites, "
            + "COUNT(*) FILTER (WHERE estado = 'CONCLUIDO') AS concluidos, "
            + "COUNT(*) FILTER (WHERE fecha_conclusion IS NULL) AS en_proceso, "
            + "COUNT(*) FILTER (WHERE estado = 'RECHAZADO') AS rechazados, "
            + "COALESCE(SUM(total_fojas), 0) AS fojas FROM v_rep_tramites" + RANGO_INGRESO
            + "GROUP BY tipo, destino ORDER BY tipo, destino";

    public static final String TRAMITES_POR_PAIS = "SELECT pais_destino AS pais, COUNT(*) AS tramites "
            + "FROM v_rep_tramites" + RANGO_INGRESO + "AND destino = 'EXTERIOR' GROUP BY pais_destino ORDER BY 2 DESC";

    // Igual que v_rep_por_carrera, pero con rango de fechas
    public static final String POR_CARRERA = "SELECT facultad, carrera, tipo, COUNT(*) AS total, "
            + "COUNT(*) FILTER (WHERE estado = 'CONCLUIDO') AS concluidos, "
            + "COUNT(*) FILTER (WHERE fecha_conclusion IS NULL) AS en_proceso, "
            + "COALESCE(SUM(total_fojas), 0) AS fojas FROM v_rep_tramites" + RANGO_INGRESO
            + "GROUP BY facultad, carrera, tipo ORDER BY total DESC, facultad, carrera";

    public static final String TIEMPOS_POR_MES = "SELECT to_char(mes, 'YYYY-MM') AS mes, tipo, destino, concluidos, "
            + "horas_promedio, horas_max, pct_dentro_72h FROM v_rep_tiempos_despacho "
            + "WHERE mes BETWEEN date_trunc('month', ?::DATE)::DATE AND ? ORDER BY mes DESC, tipo, destino";

    public static final String TIEMPOS_GLOBAL = "SELECT COUNT(*) AS concluidos, ROUND(AVG(horas_consumidas), 2) AS "
            + "horas_promedio, MAX(horas_consumidas) AS horas_max, "
            + "ROUND(100.0 * COUNT(*) FILTER (WHERE semaforo <> 'ROJO') / NULLIF(COUNT(*), 0), 1) AS pct_dentro_72h "
            + "FROM v_rep_tramites WHERE estado = 'CONCLUIDO' AND fecha_conclusion::DATE BETWEEN ? AND ?";

    public static final String VALORADOS_DETALLE = "SELECT to_char(mes, 'YYYY-MM') AS mes, documento, carrera, valorados, "
            + "total_bs FROM v_rep_valorados WHERE mes BETWEEN date_trunc('month', ?::DATE)::DATE AND ? "
            + "ORDER BY mes DESC, total_bs DESC";

    public static final String VALORADOS_POR_DOCUMENTO = "SELECT documento, SUM(valorados) AS valorados, "
            + "SUM(total_bs) AS total_bs FROM v_rep_valorados WHERE mes BETWEEN date_trunc('month', ?::DATE)::DATE AND ? "
            + "GROUP BY documento ORDER BY total_bs DESC";

    public static final String DESCUENTOS = "SELECT unidad_postgrado, gestion_diplomado, financiamiento, solicitudes "
            + "FROM v_rep_descuentos";

    public static final String OBSERVACIONES = "SELECT tipo, total, pendientes FROM v_rep_observaciones";

    public static final String INDICADORES = "SELECT indicador, valor, unidad FROM fn_indicadores_gestion(?, ?)";

    private final ConexionDB conexionDB;

    public ReporteDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    /** Ejecuta una de las consultas de esta clase; las fechas se asignan en orden a los "?". */
    public Tabla consultar(String consulta, LocalDate... fechas) throws SQLException {
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(consulta)) {
            for (int i = 0; i < fechas.length; i++) {
                ps.setDate(i + 1, Date.valueOf(fechas[i]));
            }
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                List<String> columnas = new ArrayList<>();
                for (int c = 1; c <= meta.getColumnCount(); c++) {
                    columnas.add(meta.getColumnLabel(c));
                }
                List<List<Object>> filas = new ArrayList<>();
                while (rs.next()) {
                    List<Object> fila = new ArrayList<>();
                    for (int c = 1; c <= columnas.size(); c++) {
                        fila.add(rs.getObject(c));
                    }
                    filas.add(fila);
                }
                return new Tabla(columnas, filas);
            }
        }
    }
}
