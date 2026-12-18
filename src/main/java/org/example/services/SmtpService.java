package org.example.services;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public class SmtpService implements AutoCloseable {

    private static final String SALTO = "\r\n";
    private static final Base64.Encoder BASE64 = Base64.getMimeEncoder();

    private final String server;
    private final int port;
    private final String emisor;

    private Socket conexion;
    private BufferedReader entrada;
    private BufferedWriter salida;

    public SmtpService() {
        Properties props = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("config.properties")) {
            if (input == null) throw new IllegalStateException("No se encontro config.properties");
            props.load(input);
            this.server = props.getProperty("smtp.host");
            this.port = Integer.parseInt(props.getProperty("smtp.port"));
            this.emisor = props.getProperty("smtp.user", props.getProperty("smtp.email"));
        } catch (Exception e) {
            throw new RuntimeException("Error al cargar config SMTP: " + e.getMessage(), e);
        }
    }

    public void connect() throws IOException {
        conexion = new Socket(server, port);
        entrada = new BufferedReader(new InputStreamReader(conexion.getInputStream(), StandardCharsets.UTF_8));
        salida = new BufferedWriter(new OutputStreamWriter(conexion.getOutputStream(), StandardCharsets.UTF_8));
        leerRespuesta();
    }

    @Override
    public void close() throws IOException {
        // Cerrar el socket cierra también sus flujos de entrada y salida
        if (conexion != null && !conexion.isClosed()) {
            conexion.close();
        }
        System.out.println("Conexion SMTP cerrada.");
    }

    public void logIn() throws IOException {
        comando("HELO " + server);
    }

    public void logOut() throws IOException {
        comando("QUIT");
    }

    public void sendMail(String to, String subject, String content) throws IOException {
        String mensaje = cabeceras(to, subject)
                + "MIME-Version: 1.0" + SALTO
                + parteHtml(content);
        enviar(to, mensaje, "C: [Enviando cabeceras y cuerpo del mensaje...]");
    }

    public void sendMimeMail(String to, String subject, String htmlBody, String imagePath, String cid) throws IOException {
        String encodedImage;
        try {
            encodedImage = BASE64.encodeToString(Files.readAllBytes(Path.of(imagePath)));
        } catch (IOException e) {
            System.out.println("Error al leer la imagen: " + e.getMessage());
            sendMail(to, "Error en su solicitud", "<p>No se pudo encontrar o leer la imagen en el servidor: " + imagePath + "</p>");
            return;
        }
        String mimeType = imagePath.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
        String boundary = "----=Multipart_Boundary_g14sa";

        StringBuilder sb = inicioMultipart(to, subject, htmlBody, boundary);
        parteImagen(sb, boundary, mimeType, cid, encodedImage);
        sb.append(SALTO).append("--").append(boundary).append("--").append(SALTO);

        enviar(to, sb.toString(), "C: [Enviando cabeceras y cuerpo MIME...]");
    }

    /**
     * Envía un correo MIME con múltiples imágenes incrustadas por CID.
     * @param cidToPaths Mapa de CID → ruta absoluta del archivo PNG
     */
    public void sendMimeMailMultiple(String to, String subject, String htmlBody,
                                     Map<String, String> cidToPaths) throws IOException {
        String boundary = "----=Multipart_Boundary_g26sa_multi";

        StringBuilder sb = inicioMultipart(to, subject, htmlBody, boundary);
        for (Map.Entry<String, String> entry : cidToPaths.entrySet()) {
            try {
                String encodedImage = BASE64.encodeToString(Files.readAllBytes(Path.of(entry.getValue())));
                parteImagen(sb, boundary, "image/png", entry.getKey(), encodedImage);
            } catch (IOException e) {
                System.out.println("Aviso: no se pudo leer QR para CID '" + entry.getKey() + "': " + e.getMessage());
            }
        }
        sb.append(SALTO).append("--").append(boundary).append("--").append(SALTO);

        enviar(to, sb.toString(), "C: [Enviando MIME con " + cidToPaths.size() + " imagen(es) QR...]");
    }

    /** Correo HTML con archivos adjuntos (multipart/mixed), ej. el legajo PDF de VERLEGAJO. */
    public void sendMailConAdjuntos(String to, String subject, String htmlBody, List<Adjunto> adjuntos) throws IOException {
        String boundary = "----=Multipart_Boundary_g20sa_mixed";
        StringBuilder sb = new StringBuilder(cabeceras(to, subject))
                .append("MIME-Version: 1.0").append(SALTO)
                .append("Content-Type: multipart/mixed; boundary=\"").append(boundary).append('"').append(SALTO)
                .append(SALTO)
                .append("--").append(boundary).append(SALTO)
                .append(parteHtml(htmlBody));
        for (Adjunto adjunto : adjuntos) {
            String tipo = adjunto.tipoContenido() == null ? "application/octet-stream" : adjunto.tipoContenido();
            String nombre = adjunto.nombre().replace("\"", "");
            sb.append(SALTO).append("--").append(boundary).append(SALTO)
                    .append("Content-Type: ").append(tipo).append("; name=\"").append(nombre).append('"').append(SALTO)
                    .append("Content-Transfer-Encoding: base64").append(SALTO)
                    .append("Content-Disposition: attachment; filename=\"").append(nombre).append('"').append(SALTO)
                    .append(SALTO)
                    .append(BASE64.encodeToString(adjunto.contenido())).append(SALTO);
        }
        sb.append(SALTO).append("--").append(boundary).append("--").append(SALTO);

        enviar(to, sb.toString(), "C: [Enviando MIME con " + adjuntos.size() + " adjunto(s)...]");
    }

    /** Envía un comando SMTP y muestra la respuesta del servidor. */
    private void comando(String cmd) throws IOException {
        System.out.println("C: " + cmd);
        escribir(cmd + SALTO);
        leerRespuesta();
    }

    /** Lee la respuesta completa del servidor (las líneas "250-..." continúan hasta "250 ..."). */
    private void leerRespuesta() throws IOException {
        String linea;
        do {
            linea = entrada.readLine();
            if (linea == null) throw new IOException("El servidor SMTP cerró la conexión");
            System.out.println("S: " + linea);
        } while (linea.length() > 3 && linea.charAt(3) == '-');
    }

    /** Transacción completa: MAIL FROM, RCPT TO, DATA, mensaje y punto final. */
    private void enviar(String to, String mensaje, String log) throws IOException {
        comando("MAIL FROM: <" + emisor + ">");
        comando("RCPT TO: <" + to + ">");
        comando("DATA");
        System.out.println(log);
        escribir(dotStuffing(mensaje));
        comando(".");
    }

    private void escribir(String datos) throws IOException {
        salida.write(datos);
        salida.flush();
    }

    private String cabeceras(String to, String subject) {
        return "SUBJECT: " + subject + SALTO
                + "FROM: " + emisor + SALTO
                + "TO: <" + to + ">" + SALTO;
    }

    private StringBuilder inicioMultipart(String to, String subject, String htmlBody, String boundary) {
        return new StringBuilder(cabeceras(to, subject))
                .append("MIME-Version: 1.0").append(SALTO)
                .append("Content-Type: multipart/related; boundary=\"").append(boundary).append('"').append(SALTO)
                .append(SALTO)
                .append("--").append(boundary).append(SALTO)
                .append(parteHtml(htmlBody));
    }

    /*
     * Cuerpo HTML en base64 con líneas de 76 caracteres. El HTML de las respuestas va en una sola línea larga y
     * SMTP admite como máximo 998 caracteres por línea: el servidor la cortaba insertando "!" en cualquier punto,
     * a veces dentro de una etiqueta, y las tablas (ej. HELP) llegaban descuadradas.
     */
    private static String parteHtml(String html) {
        return "Content-Type: text/html; charset=utf-8" + SALTO
                + "Content-Transfer-Encoding: base64" + SALTO
                + SALTO
                + BASE64.encodeToString(html.getBytes(StandardCharsets.UTF_8)) + SALTO;
    }

    private static void parteImagen(StringBuilder sb, String boundary, String mimeType, String cid, String base64) {
        sb.append(SALTO).append("--").append(boundary).append(SALTO)
                .append("Content-Type: ").append(mimeType).append(SALTO)
                .append("Content-Transfer-Encoding: base64").append(SALTO)
                .append("Content-ID: <").append(cid).append('>').append(SALTO)
                .append("Content-Disposition: inline").append(SALTO)
                .append(SALTO)
                .append(base64).append(SALTO);
    }

    /**
     * Normaliza los saltos de línea a CRLF y duplica el punto inicial de cada
     * línea (RFC 5321 §4.5.2) para que el contenido no corte la sección DATA.
     */
    private static String dotStuffing(String mensaje) {
        String normalizado = mensaje.replace("\r\n", "\n").replace("\r", "\n").replace("\n", SALTO);
        return (normalizado.startsWith(".") ? "." : "") + normalizado.replace(SALTO + ".", SALTO + "..");
    }
}
