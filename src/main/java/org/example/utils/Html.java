package org.example.utils;

import java.util.List;
import java.util.Map;

public class Html {

    /** Celda que ya es HTML seguro (ej. una barra de grafico): Html.tabla no la escapa. */
    public record Crudo(String html) {
    }

    /** Barra horizontal proporcional a valor/maximo (hasta 160 px), para graficos dentro del correo. */
    public static Crudo barra(double valor, double maximo) {
        int ancho = maximo <= 0 ? 0 : (int) Math.round(160 * Math.max(0, valor) / maximo);
        return new Crudo("<div style='background:#1f4e99;height:12px;width:" + Math.max(ancho, valor > 0 ? 2 : 0)
                + "px;'></div>");
    }

    public static String exito(String mensaje) {
        return "<p style='color:green;'>" + escapar(mensaje) + "</p>";
    }

    // Mensaje de exito seguido de un campo por renglon; se recomienda un LinkedHashMap para conservar el orden
    public static String exito(String mensaje, Map<String, Object> campos) {
        StringBuilder html = new StringBuilder("<p style='color:green;'>").append(escapar(mensaje));
        campos.forEach((campo, valor) -> html.append("<br><b>").append(escapar(campo)).append(":</b> ")
                .append(escapar(valor == null ? null : valor.toString())));
        return html.append("</p>").toString();
    }

    public static String error(String mensaje) {
        return "<p style='color:red;'><b>Error:</b> " + escapar(mensaje) + "</p>";
    }

    // Las celdas se escapan aqui; un valor null se muestra vacio
    public static String tabla(String titulo, List<String> cabeceras, List<List<Object>> filas) {
        StringBuilder html = new StringBuilder();
        html.append("<h3>").append(escapar(titulo)).append("</h3>");
        html.append("<table border='1' cellpadding='5' cellspacing='0'><tr>");
        for (String cabecera : cabeceras) {
            html.append("<th>").append(escapar(cabecera)).append("</th>");
        }
        html.append("</tr>");
        for (List<Object> fila : filas) {
            html.append("<tr>");
            for (Object celda : fila) {
                String contenido = celda instanceof Crudo crudo ? crudo.html() : escapar(celda == null ? null : celda.toString());
                html.append("<td>").append(contenido).append("</td>");
            }
            html.append("</tr>");
        }
        html.append("</table>");
        return html.toString();
    }

    public static String escapar(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
