package org.example.utils;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Asignacion y lectura de columnas que admiten NULL. */
public final class Sql {

    private Sql() {
    }

    public static void texto(PreparedStatement ps, int i, String valor) throws SQLException {
        if (valor == null) ps.setNull(i, Types.VARCHAR); else ps.setString(i, valor);
    }

    public static void texto(PreparedStatement ps, int i, Enum<?> valor) throws SQLException {
        texto(ps, i, valor == null ? null : valor.name());
    }

    public static void entero(PreparedStatement ps, int i, Integer valor) throws SQLException {
        if (valor == null) ps.setNull(i, Types.INTEGER); else ps.setInt(i, valor);
    }

    public static void id(PreparedStatement ps, int i, Integer valor) throws SQLException {
        if (valor == null) ps.setNull(i, Types.INTEGER); else ps.setInt(i, valor);
    }

    public static void decimal(PreparedStatement ps, int i, BigDecimal valor) throws SQLException {
        if (valor == null) ps.setNull(i, Types.NUMERIC); else ps.setBigDecimal(i, valor);
    }

    public static void fecha(PreparedStatement ps, int i, LocalDate valor) throws SQLException {
        if (valor == null) ps.setNull(i, Types.DATE); else ps.setDate(i, Date.valueOf(valor));
    }

    public static Integer id(ResultSet rs, String columna) throws SQLException {
        int valor = rs.getInt(columna);
        return rs.wasNull() ? null : valor;
    }

    public static Integer id(ResultSet rs, int columna) throws SQLException {
        int valor = rs.getInt(columna);
        return rs.wasNull() ? null : valor;
    }

    public static Integer entero(ResultSet rs, String columna) throws SQLException {
        int valor = rs.getInt(columna);
        return rs.wasNull() ? null : valor;
    }

    public static LocalDate fecha(ResultSet rs, String columna) throws SQLException {
        Date valor = rs.getDate(columna);
        return valor == null ? null : valor.toLocalDate();
    }

    public static LocalDateTime fechaHora(ResultSet rs, String columna) throws SQLException {
        Timestamp valor = rs.getTimestamp(columna);
        return valor == null ? null : valor.toLocalDateTime();
    }

    public static <E extends Enum<E>> E enumeracion(ResultSet rs, String columna, Class<E> tipo) throws SQLException {
        String valor = rs.getString(columna);
        return valor == null ? null : Enum.valueOf(tipo, valor);
    }
}
