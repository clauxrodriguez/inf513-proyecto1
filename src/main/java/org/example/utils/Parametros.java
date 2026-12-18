package org.example.utils;

import java.util.LinkedList;

public class Parametros {

    /**
     * Extrae los parámetros de un asunto con formato COMANDO[p1, "p 2", ...].
     * La coma separa parámetros solo fuera de comillas, así un texto entre comillas puede contener comas
     * (y corchetes). Se quitan los espacios exteriores y las comillas que envuelven cada parámetro;
     * las comillas tipográficas (“ ”) que insertan algunos clientes de correo cuentan como comillas.
     * Sin corchetes, o con "[]", la lista queda vacía.
     */
    public static LinkedList<String> extraer(String asunto) {
        LinkedList<String> parametros = new LinkedList<>();
        int inicio = asunto == null ? -1 : asunto.indexOf('[');
        if (inicio == -1) {
            return parametros;
        }
        String texto = asunto.substring(inicio + 1).replace('\u201C', '"').replace('\u201D', '"');

        StringBuilder actual = new StringBuilder();
        boolean enComillas = false;
        boolean hayContenido = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c == '"') {
                enComillas = !enComillas;
            } else if (!enComillas && c == ',') {
                parametros.add(limpiar(actual.toString()));
                actual.setLength(0);
                hayContenido = true;
                continue;
            } else if (!enComillas && c == ']') {
                break;
            }
            actual.append(c);
        }
        // "[]" o "[   ]" = sin parámetros; en cualquier otro caso se agrega el último
        if (hayContenido || !actual.toString().isBlank()) {
            parametros.add(limpiar(actual.toString()));
        }
        return parametros;
    }

    private static String limpiar(String parametro) {
        String limpio = parametro.trim();
        if (limpio.length() >= 2 && limpio.startsWith("\"") && limpio.endsWith("\"")) {
            return limpio.substring(1, limpio.length() - 1);
        }
        // Comilla sin cerrar: se descarta la de apertura
        return limpio.startsWith("\"") ? limpio.substring(1) : limpio;
    }

    public static void validarCantidad(LinkedList<String> parametros, int esperados, String formato) {
        if (parametros.size() != esperados) {
            throw new IllegalArgumentException("Se esperaban " + esperados + " parámetro(s) y se recibieron "
                    + parametros.size() + ". Formato: " + formato);
        }
    }

    public static Integer parsearId(String valor) {
        if (!esNumero(valor)) {
            throw new IllegalArgumentException("El id debe ser un número entero: '" + valor + "'.");
        }
        return Integer.parseInt(valor);
    }

    public static Integer parsearEnteroOpcional(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        if (!valor.matches("\\d{1,9}")) {
            throw new IllegalArgumentException("El campo " + campo + " debe ser un número entero: '" + valor + "'.");
        }
        return Integer.parseInt(valor);
    }

    public static String texto(String valor, String campo, int maxLongitud) {
        if (valor == null || valor.trim().isEmpty()) {
            throw new IllegalArgumentException("El campo " + campo + " es obligatorio.");
        }
        String limpio = valor.trim();
        if (limpio.length() > maxLongitud) {
            throw new IllegalArgumentException("El campo " + campo + " no puede superar " + maxLongitud + " caracteres.");
        }
        return limpio;
    }

    // Vacío = null
    public static String textoOpcional(String valor, String campo, int maxLongitud) {
        return valor == null || valor.isBlank() ? null : texto(valor, campo, maxLongitud);
    }

    // Monto en Bs con hasta 2 decimales; acepta coma o punto decimal (la coma exige comillas)
    public static java.math.BigDecimal parsearMonto(String valor, String campo, int maxEnteros) {
        String limpio = valor == null ? "" : valor.trim().replace(',', '.');
        if (!limpio.matches("\\d{1," + maxEnteros + "}(\\.\\d{1,2})?")) {
            throw new IllegalArgumentException("El campo " + campo + " debe ser un monto válido (ej. 15 o 45.50): '"
                    + valor + "'.");
        }
        return new java.math.BigDecimal(limpio);
    }

    public static java.time.LocalDate parsearFecha(String valor, String campo) {
        String limpio = valor == null ? "" : valor.trim();
        try {
            return java.time.LocalDate.parse(limpio);
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("El campo " + campo + " debe tener el formato AAAA-MM-DD: '" + limpio + "'.");
        }
    }

    public static java.time.LocalDate parsearFechaOpcional(String valor, String campo) {
        return valor == null || valor.isBlank() ? null : parsearFecha(valor, campo);
    }

    public static int parsearEnteroPositivo(String valor, String campo) {
        String limpio = valor == null ? "" : valor.trim();
        if (!limpio.matches("\\d{1,9}") || Integer.parseInt(limpio) <= 0) {
            throw new IllegalArgumentException("El campo " + campo + " debe ser un número entero mayor a 0: '" + valor + "'.");
        }
        return Integer.parseInt(limpio);
    }

    public static <E extends Enum<E>> E parsearEnum(Class<E> tipo, String valor, String campo) {
        String limpio = valor == null ? "" : valor.trim().toUpperCase();
        try {
            return Enum.valueOf(tipo, limpio);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Valor de " + campo + " inválido: '" + valor + "'. Valores permitidos: "
                    + java.util.Arrays.toString(tipo.getEnumConstants()) + ".");
        }
    }

    // Vacío = null (campo opcional)
    public static <E extends Enum<E>> E parsearEnumOpcional(Class<E> tipo, String valor, String campo) {
        return valor == null || valor.isBlank() ? null : parsearEnum(tipo, valor, campo);
    }

    public static boolean parsearBooleano(String valor) {
        return switch (valor.trim().toLowerCase()) {
            case "true", "1", "activo" -> true;
            case "false", "0", "inactivo" -> false;
            default -> throw new IllegalArgumentException("Valor de estado inválido: '" + valor + "'. Use true o false.");
        };
    }

    public static boolean esNumero(String valor) {
        return valor != null && valor.matches("\\d{1,9}");
    }
}
