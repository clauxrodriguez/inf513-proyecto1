package org.example.negocio;

import org.example.dato.ReporteDato;
import org.example.dato.ReporteDato.Tabla;
import org.example.services.Adjunto;
import org.example.services.ConexionDB;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/*
 * CU8 - RF-18: reportes de gestión. Cada reporte responde con tablas (y barras como gráfico) en el correo y adjunta
 * un CSV (separador ";" y UTF-8 con BOM, para abrirlo directamente en Excel).
 * Con ["desde", "hasta"] (AAAA-MM-DD) se limita al rango; sin parámetros abarca todo el historial.
 */
public class ReporteNegocio {

    private static final LocalDate INICIO = LocalDate.of(1900, 1, 1);
    private static final LocalDate FIN = LocalDate.of(9999, 12, 31);

    // Encabezados legibles para las columnas de las consultas
    private static final Map<String, String> ENCABEZADOS = Map.ofEntries(
            Map.entry("estado", "Estado"), Map.entry("tramites", "Trámites"), Map.entry("fojas", "Fojas"),
            Map.entry("tipo", "Tipo"), Map.entry("destino", "Destino"), Map.entry("concluidos", "Concluidos"),
            Map.entry("en_proceso", "En proceso"), Map.entry("rechazados", "Rechazados"), Map.entry("pais", "País"),
            Map.entry("facultad", "Facultad"), Map.entry("carrera", "Carrera"), Map.entry("total", "Total"),
            Map.entry("mes", "Mes"), Map.entry("horas_promedio", "Horas hábiles promedio"),
            Map.entry("horas_max", "Horas hábiles máximo"), Map.entry("pct_dentro_72h", "% dentro de 72 h"),
            Map.entry("documento", "Documento"), Map.entry("valorados", "Valorados"), Map.entry("total_bs", "Total Bs"),
            Map.entry("unidad_postgrado", "Unidad de Postgrado"), Map.entry("gestion_diplomado", "Gestión"),
            Map.entry("financiamiento", "Financiamiento"), Map.entry("solicitudes", "Solicitudes"),
            Map.entry("pendientes", "Pendientes"), Map.entry("indicador", "Indicador"), Map.entry("valor", "Valor"),
            Map.entry("unidad", "Unidad"));

    private final ReporteDato reporteDato;

    public ReporteNegocio() {
        this.reporteDato = new ReporteDato(new ConexionDB());
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // REPTRAMITES[]  o  REPTRAMITES["desde", "hasta"]: trámites atendidos por estado, tipo, destino y país
    public String tramites(LinkedList<String> parametros) throws SQLException {
        LocalDate[] r = rango(parametros, "REPTRAMITES");
        Tabla porEstado = reporteDato.consultar(ReporteDato.TRAMITES_POR_ESTADO, r);
        Tabla porTipo = reporteDato.consultar(ReporteDato.TRAMITES_POR_TIPO, r);
        Tabla porPais = reporteDato.consultar(ReporteDato.TRAMITES_POR_PAIS, r);
        adjuntarCsv("tramites-por-tipo", r, porTipo);
        return titulo("Trámites atendidos", r)
                + Html.exito("Total de trámites ingresados: " + suma(porEstado, 1) + " (" + suma(porEstado, 2) + " fojas).")
                + tabla("Por estado", porEstado, 1)
                + tabla("Por tipo y destino", porTipo, 2)
                + tabla("Trámites al exterior por país", porPais, 1);
    }

    // REPCARRERA[]  o  REPCARRERA["desde", "hasta"]: distribución por facultad y carrera
    public String porCarrera(LinkedList<String> parametros) throws SQLException {
        LocalDate[] r = rango(parametros, "REPCARRERA");
        Tabla tabla = reporteDato.consultar(ReporteDato.POR_CARRERA, r);
        adjuntarCsv("tramites-por-carrera", r, tabla);
        return titulo("Distribución por carrera", r) + tabla("Trámites por facultad y carrera", tabla, 3);
    }

    // REPTIEMPOS[]  o  REPTIEMPOS["desde", "hasta"]: tiempos promedio de despacho (por fecha de conclusión)
    public String tiempos(LinkedList<String> parametros) throws SQLException {
        LocalDate[] r = rango(parametros, "REPTIEMPOS");
        Tabla global = reporteDato.consultar(ReporteDato.TIEMPOS_GLOBAL, r);
        Tabla porMes = reporteDato.consultar(ReporteDato.TIEMPOS_POR_MES, r);
        adjuntarCsv("tiempos-de-despacho", r, porMes);
        List<Object> g = global.filas().getFirst();
        String resumen = numero(g.get(0)) == 0 ? Html.exito("No hay trámites concluidos en el periodo.")
                : Html.exito("Concluidos: " + g.get(0) + " - promedio " + g.get(1) + " horas hábiles - máximo " + g.get(2)
                + " - " + g.get(3) + " % dentro del plazo de 72 horas hábiles.");
        return titulo("Tiempos de despacho", r) + resumen + tabla("Por mes, tipo y destino", porMes, 4);
    }

    // REPVALORADOS[]  o  REPVALORADOS["desde", "hasta"]: valorados de caja registrados (el área no cobra)
    public String valorados(LinkedList<String> parametros) throws SQLException {
        LocalDate[] r = rango(parametros, "REPVALORADOS");
        Tabla porDocumento = reporteDato.consultar(ReporteDato.VALORADOS_POR_DOCUMENTO, r);
        Tabla detalle = reporteDato.consultar(ReporteDato.VALORADOS_DETALLE, r);
        adjuntarCsv("valorados", r, detalle);
        return titulo("Recaudación por valorados de caja", r)
                + Html.exito("Total: " + suma(porDocumento, 1) + " valorados por Bs " + montoTotal(porDocumento, 2)
                + ". Son importes pagados en Caja y registrados por Recepción como constancia; el área no cobra.")
                + tabla("Por documento", porDocumento, 2)
                + tabla("Detalle por mes, documento y carrera", detalle, -1);
    }

    // REPDESCUENTOS[]: solicitudes del 50% por unidad de postgrado, gestión y financiamiento
    public String descuentos(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "REPDESCUENTOS[]");
        Tabla tabla = reporteDato.consultar(ReporteDato.DESCUENTOS);
        adjuntarCsv("descuentos", null, tabla);
        return titulo("Descuentos del 50% para diplomado", null)
                + Html.exito("Total de solicitudes: " + suma(tabla, 3) + ".")
                + tabla("Por unidad de postgrado, gestión y financiamiento", tabla, 3);
    }

    // REPOBSERVACIONES[]: inconsistencias más frecuentes
    public String observaciones(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "REPOBSERVACIONES[]");
        Tabla tabla = reporteDato.consultar(ReporteDato.OBSERVACIONES);
        adjuntarCsv("observaciones", null, tabla);
        return titulo("Observaciones por tipo", null)
                + Html.exito("Total: " + suma(tabla, 1) + " observaciones, " + suma(tabla, 2) + " pendientes.")
                + tabla("Inconsistencias registradas", tabla, 1);
    }

    // INDICADORES[]  (mes actual)  o  INDICADORES["desde", "hasta"]: indicadores de gestión (CU2)
    public String indicadores(LinkedList<String> parametros) throws SQLException {
        LocalDate[] r;
        if (parametros.isEmpty()) {
            LocalDate hoy = LocalDate.now();
            r = new LocalDate[]{hoy.withDayOfMonth(1), hoy};
        } else {
            r = rango(parametros, "INDICADORES");
        }
        Tabla tabla = reporteDato.consultar(ReporteDato.INDICADORES, r);
        adjuntarCsv("indicadores", r, tabla);
        return titulo("Indicadores de gestión", r) + tabla("Indicadores", tabla, -1)
                + "<p>Sin datos en el periodo, los porcentajes y promedios quedan vacíos.</p>";
    }

    // ===================== PRIVADOS =====================

    private static LocalDate[] rango(LinkedList<String> parametros, String comando) {
        if (parametros.isEmpty()) {
            return new LocalDate[]{INICIO, FIN};
        }
        Parametros.validarCantidad(parametros, 2, comando + "[]  o  " + comando + "[\"desde\", \"hasta\"]  (AAAA-MM-DD)");
        LocalDate desde = Parametros.parsearFecha(parametros.get(0), "desde");
        LocalDate hasta = Parametros.parsearFecha(parametros.get(1), "hasta");
        if (hasta.isBefore(desde)) {
            throw new IllegalArgumentException("La fecha 'hasta' no puede ser anterior a 'desde'.");
        }
        return new LocalDate[]{desde, hasta};
    }

    private static String titulo(String nombre, LocalDate[] r) {
        String periodo = r == null || (r[0].equals(INICIO) && r[1].equals(FIN)) ? "todo el historial"
                : "del " + r[0] + " al " + r[1];
        return "<h2>" + Html.escapar(nombre) + "</h2><p>Periodo: " + Html.escapar(periodo)
                + ". Se adjunta en CSV para Excel.</p>";
    }

    // columnaBarra: índice de la columna numérica a graficar (-1 = sin gráfico)
    private static String tabla(String titulo, Tabla tabla, int columnaBarra) {
        if (tabla.filas().isEmpty()) {
            return Html.exito(titulo + ": sin datos en el periodo.");
        }
        List<String> cabeceras = new ArrayList<>(tabla.columnas().stream().map(c -> ENCABEZADOS.getOrDefault(c, c)).toList());
        List<List<Object>> filas = tabla.filas();
        if (columnaBarra >= 0) {
            double maximo = filas.stream().mapToDouble(f -> numero(f.get(columnaBarra))).max().orElse(0);
            cabeceras.add("Gráfico");
            filas = filas.stream().map(f -> {
                List<Object> fila = new ArrayList<>(f);
                fila.add(Html.barra(numero(f.get(columnaBarra)), maximo));
                return fila;
            }).toList();
        }
        return Html.tabla(titulo, cabeceras, filas);
    }

    private static double numero(Object valor) {
        return valor instanceof Number n ? n.doubleValue() : 0;
    }

    private static long suma(Tabla tabla, int columna) {
        return Math.round(tabla.filas().stream().mapToDouble(f -> numero(f.get(columna))).sum());
    }

    private static BigDecimal montoTotal(Tabla tabla, int columna) {
        return tabla.filas().stream().map(f -> f.get(columna) instanceof BigDecimal b ? b : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void adjuntarCsv(String nombre, LocalDate[] r, Tabla tabla) {
        String sufijo = r == null || (r[0].equals(INICIO) && r[1].equals(FIN)) ? "" : "-" + r[0] + "-a-" + r[1];
        StringBuilder csv = new StringBuilder("﻿");
        csv.append(tabla.columnas().stream().map(c -> celda(ENCABEZADOS.getOrDefault(c, c))).collect(Collectors.joining(";")))
                .append("\r\n");
        for (List<Object> fila : tabla.filas()) {
            csv.append(fila.stream().map(v -> celda(v == null ? "" : v.toString())).collect(Collectors.joining(";")))
                    .append("\r\n");
        }
        Sesion.adjuntarRespuesta(new Adjunto("reporte-" + nombre + sufijo + ".csv", "text/csv; charset=utf-8",
                csv.toString().getBytes(StandardCharsets.UTF_8)));
    }

    // Comillas si el texto tiene separador, comillas o saltos; "=", "+", "@" iniciales se neutralizan para que Excel
    // no los tome como fórmula ("-" no, para no alterar números negativos)
    private static String celda(String texto) {
        String valor = !texto.isEmpty() && "=+@".indexOf(texto.charAt(0)) >= 0 ? "'" + texto : texto;
        if (valor.contains(";") || valor.contains("\"") || valor.contains("\n") || valor.contains("\r")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }
}
