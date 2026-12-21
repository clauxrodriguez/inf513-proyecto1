package org.example.services;

import javax.mail.MessagingException;
import javax.mail.Multipart;
import javax.mail.Part;
import javax.mail.internet.MimeMessage;
import javax.mail.internet.MimeUtility;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.UnsupportedEncodingException;
import java.net.Socket;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PopService implements AutoCloseable {

    private static final String SALTO = "\r\n";
    // Palabra codificada RFC 2047: =?charset?B|Q?texto?=
    private static final Pattern PALABRA_MIME = Pattern.compile("=\\?([^?]+)\\?([BbQq])\\?([^?]*)\\?=");

    private final String servidor;
    private final int puerto;
    private final String usuario;
    private final String contrasenha;

    private Socket conexion;
    private BufferedReader entrada;
    private BufferedWriter salida;

    public PopService() {
        Properties props = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("config.properties")) {
            if (input == null) throw new IllegalStateException("No se encontro config.properties");
            props.load(input);
            this.servidor = props.getProperty("pop3.host");
            this.puerto = Integer.parseInt(props.getProperty("pop3.port"));
            this.usuario = props.getProperty("pop3.user");
            this.contrasenha = props.getProperty("pop3.password");
        } catch (Exception e) {
            throw new RuntimeException("Error al cargar config POP3: " + e.getMessage(), e);
        }
    }

    public void connect() throws IOException {
        conexion = new Socket(servidor, puerto);
        // Usar ISO-8859-1 para leer los bytes tal cual del socket (evita perdida de datos)
        entrada = new BufferedReader(new InputStreamReader(conexion.getInputStream(), StandardCharsets.ISO_8859_1));
        salida = new BufferedWriter(new OutputStreamWriter(conexion.getOutputStream(), StandardCharsets.ISO_8859_1));
        System.out.println("S: " + entrada.readLine());
    }

    @Override
    public void close() throws IOException {
        // Cerrar el socket cierra tambien sus flujos de entrada y salida
        if (conexion != null && !conexion.isClosed()) {
            conexion.close();
        }
        System.out.println("Conexion cerrada.");
    }

    public void logIn() throws IOException {
        comando("USER " + usuario);
        comando("PASS " + contrasenha, "PASS *****");
    }

    public void logOut() throws IOException {
        comando("QUIT");
    }

    public void delete(String j) throws IOException {
        comando("DELE " + j);
    }

    public String getStat() throws IOException {
        String line = comando("STAT");
        if (line != null && line.startsWith("+OK")) {
            String[] parts = line.split(" ");
            if (parts.length > 1) return parts[1]; // Devuelve el numero de mensajes
        }
        return "0";
    }

    public String getSubject(String mailIndex) throws IOException {
        String subject = buscarCabecera(getHeaders(mailIndex), "subject:");
        if (subject == null) subject = "";

        // Decodificar posibles palabras MIME (ej. =?UTF-8?B?....?=) para obtener caracteres con tildes y 'ñ'
        try {
            String decoded = decodeMime(subject);
            System.out.println("[DEBUG] Asunto original: " + subject);
            System.out.println("[DEBUG] Asunto decodificado: " + decoded);
            return decoded;
        } catch (UnsupportedEncodingException e) {
            // Si falla la decodificacion, devolver el subject tal cual
            System.out.println("[WARN] No se pudo decodificar Subject MIME: " + e.getMessage());
            return subject;
        }
    }

    public String getSender(String mailIndex) throws IOException {
        String from = buscarCabecera(getHeaders(mailIndex), "from:");
        if (from == null) return ""; // No se encontro remitente

        // Extraemos la direccion de correo entre < y > si existe
        int inicio = from.indexOf('<');
        int fin = from.indexOf('>', inicio + 1);
        return (inicio >= 0 && fin > inicio) ? from.substring(inicio + 1, fin) : from;
    }

    public String getLastMail(BufferedReader in) throws IOException {
        String line;
        String lastLine = "";
        while (!(line = leerLinea(in)).equals(".")) {
            lastLine = line;
        }

        if (lastLine.contains(" ")) {
            return lastLine.split(" ")[0].trim();
        }
        System.out.println("[POP-SERVICE] Formato inesperado en la ultima linea recibida: " + lastLine);
        return null;
    }

    public String getMail(String mailIndex) throws IOException {
        comando("RETR " + mailIndex);
        return getData(entrada);
    }

    /**
     * Descarga el correo completo (RETR) y devuelve sus archivos adjuntos (RF-05).
     * El correo se lee en ISO-8859-1, que conserva cada byte, asi que el mensaje MIME se reconstruye sin perdida.
     */
    public List<Adjunto> getAdjuntos(String mailIndex) throws IOException {
        String crudo = getMail(mailIndex);
        try {
            MimeMessage mensaje = new MimeMessage(javax.mail.Session.getInstance(new Properties()),
                    new ByteArrayInputStream(crudo.getBytes(StandardCharsets.ISO_8859_1)));
            List<Adjunto> adjuntos = new ArrayList<>();
            recolectarAdjuntos(mensaje, adjuntos);
            return adjuntos;
        } catch (MessagingException e) {
            throw new IOException("No se pudo leer la estructura MIME del correo: " + e.getMessage(), e);
        }
    }

    private static void recolectarAdjuntos(Part parte, List<Adjunto> adjuntos) throws MessagingException, IOException {
        if (parte.isMimeType("multipart/*")) {
            Multipart partes = (Multipart) parte.getContent();
            for (int i = 0; i < partes.getCount(); i++) {
                recolectarAdjuntos(partes.getBodyPart(i), adjuntos);
            }
        } else if (Part.ATTACHMENT.equalsIgnoreCase(parte.getDisposition()) || parte.getFileName() != null) {
            String nombre = parte.getFileName() == null ? "adjunto" : MimeUtility.decodeText(parte.getFileName());
            try (InputStream datos = parte.getInputStream()) {
                adjuntos.add(new Adjunto(nombre, parte.getContentType(), leerTodosLosBytes(datos)));
            }
        }
    }

    /*
     * No usar InputStream.readAllBytes() con javax.mail 1.6.2: BASE64DecoderStream.read(buf, off, 0)
     * devuelve -1 en vez de 0, por lo que readAllBytes() trunca cualquier adjunto mayor a 8192 bytes.
     */
    private static byte[] leerTodosLosBytes(InputStream datos) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int leidos;
        while ((leidos = datos.read(buffer)) != -1) {
            salida.write(buffer, 0, leidos);
        }
        return salida.toByteArray();
    }

    static protected String getData(BufferedReader buffer) throws IOException {
        StringBuilder dataBuilder = new StringBuilder();
        String line;
        while ((line = buffer.readLine()) != null && !line.equals(".")) {
            // Quitar el punto de relleno (dot-stuffing) del servidor
            dataBuilder.append(line.startsWith(".") ? line.substring(1) : line).append('\n');
        }
        return dataBuilder.toString();
    }

    public String procesarEmail(String email) {
        System.out.println("[DEBUG] Contenido del email recibido:\n" + email);

        int beginIndex = email.indexOf("Subject: ");
        if (beginIndex == -1) {
            System.out.println("[ERROR] No se encontro 'Subject: ' en el email.");
            return null;
        }
        beginIndex += "Subject: ".length();
        System.out.println("[DEBUG] Contexto del email alrededor del 'Subject':\n"
                + email.substring(Math.max(0, beginIndex - 50), Math.min(email.length(), beginIndex + 50)));

        int endIndex = email.indexOf('\n', beginIndex);
        if (endIndex == -1) {
            System.out.println("[ERROR] No se encontro el final del campo 'Subject'");
            return null;
        }

        String subject = email.substring(beginIndex, endIndex).trim();
        System.out.println("[DEBUG] Asunto extraido: " + subject);
        return subject;
    }

    // ---------------------------------------------------------------- helpers

    /** Envia un comando POP3 y devuelve (y muestra) la respuesta de una linea. */
    private String comando(String cmd) throws IOException {
        return comando(cmd, cmd);
    }

    private String comando(String cmd, String log) throws IOException {
        enviar(cmd, log);
        String respuesta = entrada.readLine();
        System.out.println("S: " + respuesta);
        return respuesta;
    }

    private void enviar(String cmd, String log) throws IOException {
        salida.write(cmd + SALTO);
        salida.flush();
        System.out.println("C: " + log);
    }

    private static String leerLinea(BufferedReader in) throws IOException {
        String line = in.readLine();
        if (line == null) throw new IOException("S: Server cerro la conexion inesperadamente.");
        return line;
    }

    /**
     * Descarga solo las cabeceras con TOP n 0 (sin cuerpo ni adjuntos).
     * Si el servidor no soporta TOP, descarga el correo completo con RETR.
     */
    private String getHeaders(String mailIndex) throws IOException {
        String respuesta = comando("TOP " + mailIndex + " 0");
        return respuesta != null && respuesta.startsWith("+OK") ? getData(entrada) : getMail(mailIndex);
    }

    /**
     * Devuelve el valor de la cabecera indicada (sin distinguir mayusculas), uniendo
     * las lineas de continuacion que empiezan con espacio o tab. Null si no existe.
     */
    private static String buscarCabecera(String mail, String nombre) {
        StringBuilder valor = null;
        for (String line : mail.split("\n")) {
            if (valor == null) {
                if (line.isEmpty()) break; // Fin de las cabeceras
                if (line.regionMatches(true, 0, nombre, 0, nombre.length())) {
                    valor = new StringBuilder(line.substring(nombre.length()).trim());
                }
            } else if (line.startsWith(" ") || line.startsWith("\t")) {
                valor.append(' ').append(line.trim());
            } else {
                break;
            }
        }
        return valor == null ? null : valor.toString();
    }

    /**
     * Decodifica palabras MIME (RFC 2047). El texto se leyo como ISO-8859-1, asi que
     * los bytes de cada palabra se reconstruyen y se decodifican con su charset.
     * Las palabras contiguas con el mismo charset se unen antes de decodificar para
     * no romper caracteres multibyte partidos entre dos palabras.
     */
    static String decodeMime(String texto) throws UnsupportedEncodingException {
        Matcher m = PALABRA_MIME.matcher(texto);
        StringBuilder sb = new StringBuilder();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Charset charsetActual = null;
        int ultimo = 0;

        while (m.find()) {
            String entre = texto.substring(ultimo, m.start());
            Charset charset = charset(m.group(1));
            // El espacio entre dos palabras codificadas se ignora (RFC 2047 §6.2)
            boolean contigua = charsetActual != null && entre.isBlank();
            if (!contigua || !charset.equals(charsetActual)) {
                if (charsetActual != null) sb.append(bytes.toString(charsetActual));
                bytes.reset();
                if (!contigua) sb.append(entre);
            }
            charsetActual = charset;
            byte[] decodificado = m.group(2).equalsIgnoreCase("B")
                    ? Base64.getMimeDecoder().decode(m.group(3))
                    : decodeQ(m.group(3));
            bytes.writeBytes(decodificado);
            ultimo = m.end();
        }
        if (charsetActual != null) sb.append(bytes.toString(charsetActual));
        return sb.append(texto.substring(ultimo)).toString();
    }

    private static Charset charset(String nombre) throws UnsupportedEncodingException {
        int idioma = nombre.indexOf('*'); // RFC 2231: charset*idioma
        try {
            return Charset.forName(idioma >= 0 ? nombre.substring(0, idioma) : nombre);
        } catch (IllegalArgumentException e) {
            throw new UnsupportedEncodingException(nombre);
        }
    }

    /** Codificacion "Q": '_' es espacio y =XX es un byte en hexadecimal. */
    private static byte[] decodeQ(String texto) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c == '_') {
                out.write(' ');
            } else if (c == '=' && i + 2 < texto.length()
                    && Character.digit(texto.charAt(i + 1), 16) >= 0 && Character.digit(texto.charAt(i + 2), 16) >= 0) {
                out.write(Integer.parseInt(texto.substring(i + 1, i + 3), 16));
                i += 2;
            } else {
                out.write(c);
            }
        }
        return out.toByteArray();
    }
}
