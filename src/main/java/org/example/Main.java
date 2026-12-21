package org.example;

import org.example.utils.Parametros;
import org.example.services.Adjunto;
import org.example.services.Respuesta;
import java.util.List;

import org.example.negocio.TareasProgramadas;
import org.example.presentation.Route;
import org.example.services.PopService;
import org.example.services.SmtpService;

import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Locale;
import java.util.Set;


public class Main {

    private static final int TIEMPO_ESPERA = 15000; // 15 segundos
    // Comandos cuyo primer parametro es el PIN del certificado de firma: no se escribe en la consola
    private static final Set<String> CON_PIN = Set.of("FIRMARLOTE", "REGCERTDIGITAL");

    private final PopService pop3;
    private final SmtpService smtp;
    private final Route route;
    private final TareasProgramadas tareas;

    public Main() {
        pop3 = new PopService();
        smtp = new SmtpService();
        route = new Route();
        tareas = new TareasProgramadas();
    }

    public static void main(String[] args) {
        Main mail = new Main();
        mail.iniciarServicio();
    }

    private void iniciarServicio() {
        System.out.println("Iniciando servidor...");

        while (true) {
            try {
                System.out.println("Buscando nuevos correos...");
                comprobarYProbarCorreos();
                // CU7: alertas SLA, delegaciones vencidas y envio de notificaciones
                tareas.ejecutar();

                System.out.println("Proxima revision en " + (TIEMPO_ESPERA / 1000) + " segundos.");
                Thread.sleep(TIEMPO_ESPERA);
            } catch (InterruptedException e) {
                System.out.println("Servicio interrumpido. Saliendo.");
                Thread.currentThread().interrupt(); // Buena practica al capturar InterruptedException
                break; // Sale del bucle while
            } catch (Exception e) {
                System.out.println("Error inesperado en el bucle principal: " + e.getMessage());
                // Espera antes de reintentar para evitar spam de errores si la conexion falla
                try {
                    Thread.sleep(TIEMPO_ESPERA);
                } catch (InterruptedException ie) {
                    break;
                }
            }
        }

    }

    private void comprobarYProbarCorreos() {
        try {
            pop3.connect();
            pop3.logIn();

            int nroCorreos = Integer.parseInt(pop3.getStat());

            if (nroCorreos > 0) {
                System.out.println("Se encontraron " + nroCorreos + " correos nuevos.");

                procesarLoteDeCorreos(nroCorreos);
            } else {
                System.out.println("No se encontraron correos nuevos.");
            }
        } catch (Exception e) {
            System.out.println("Error al conectar o procesar correos (POP3): " + e.getMessage());
        } finally {
            try {
                pop3.logOut();
                pop3.close();
            } catch (Exception e) {
                System.out.println("Error al desconectar del servidor POP3: " + e.getMessage());
            }
        }
    }

    private void procesarLoteDeCorreos(int nroCorreos) {
        try {
            smtp.connect();
            smtp.logIn();

            for (int i = 1; i <= nroCorreos; i++) {
                try {
                    System.out.println("---Procesando correo #" + i + "---");
                    procesarUnCorreo(String.valueOf(i));

                    pop3.delete(String.valueOf(i));
                    System.out.println("Correo #" + i + " procesado y eliminado del servidor.");
                } catch (Exception e){
                    System.out.println("Error al procesar correo #" + i + ": " + e.getMessage());
                }
            }
        } catch (Exception e) {
            System.out.println("Error al conectar o procesar correos (SMTP): " + e.getMessage());
        } finally {
            try {
                smtp.logOut();
                smtp.close();
            } catch (Exception e) {
                System.out.println("Error al desconectar del servidor SMTP: " + e.getMessage());
            }
        }
    }

    private void procesarUnCorreo(String mailId) throws Exception{
        String direccionRespuesta = pop3.getSender(mailId);

        if (direccionRespuesta.isEmpty()) {
            throw new Exception("No se pudo obtener la direccion de respuesta del remite del correo.");
        }
        System.out.println("Correo: " + direccionRespuesta);

        String asunto = pop3.getSubject(mailId);

        int indiceCorchete = asunto.indexOf("[");
        // El usuario puede escribir "help", "Help", "lisUsuario"...: se normaliza a mayusculas
        String patronBusqueda = ((indiceCorchete != -1) ? asunto.substring(0, indiceCorchete) : asunto)
                .trim().toUpperCase(Locale.ROOT);
        boolean conPin = CON_PIN.contains(patronBusqueda);
        // El asunto de la respuesta tampoco repite el PIN
        String asuntoVisible = conPin ? patronBusqueda + "[***]" : asunto;
        System.out.println("Asunto (patron de busqueda): '" + asuntoVisible + "'");
        System.out.println("Patron de busqueda estraido: '" + patronBusqueda + "'");

        LinkedList<String> parametros = extraerParametros(asunto);
        System.out.println("Contenido de la lista: " + (conPin ? "[parametros ocultos: contiene el PIN]" : parametros));

        List<Adjunto> adjuntos = leerAdjuntos(mailId);
        Respuesta salida = route.procesar(direccionRespuesta, patronBusqueda, parametros, adjuntos);
        String resultado = salida.html();
        String respuesta = "Resultado para: '" + asuntoVisible + "'";

        if (salida.tieneAdjuntos()) {
            // Ej. VERLEGAJO: el legajo PDF va como archivo adjunto
            smtp.sendMailConAdjuntos(direccionRespuesta, respuesta, resultado, salida.adjuntos());
            System.out.println("Correo con " + salida.adjuntos().size() + " adjunto(s) enviado a " + direccionRespuesta);

        } else if (resultado.startsWith("MIME_MULTI_IMAGE:::")) {
            // Correo con multiples imagenes QR incrustadas
            System.out.println("Detectada solicitud de correo MIME multi-imagen.");
            String[] partes = resultado.split(":::", 3);
            if (partes.length == 3) {
                String htmlBody   = partes[1];
                String imageMapStr = partes[2];
                LinkedHashMap<String, String> cidToPaths = new LinkedHashMap<>();
                if (!imageMapStr.isEmpty()) {
                    for (String pair : imageMapStr.split("\\|\\|\\|")) {
                        int sep = pair.indexOf("<<<");
                        if (sep > 0) {
                            cidToPaths.put(pair.substring(0, sep), pair.substring(sep + 3));
                        }
                    }
                }
                smtp.sendMimeMailMultiple(direccionRespuesta, respuesta, htmlBody, cidToPaths);
                System.out.println("Correo MIME multi-imagen enviado a " + direccionRespuesta);
            } else {
                smtp.sendMail(direccionRespuesta, "Error en solicitud",
                        "<p>Error interno: respuesta MIME_MULTI_IMAGE malformada.</p>");
            }

        } else if (resultado.startsWith("MIME_WITH_IMAGE:::")) {
            // Correo con una sola imagen incrustada
            System.out.println("Detectada solicitud de correo MIME.");
            String[] partes = resultado.split(":::", 4);
            if (partes.length == 4) {
                String cid       = partes[1];
                String imagePath = partes[2];
                String htmlBody  = partes[3];
                smtp.sendMimeMail(direccionRespuesta, respuesta, htmlBody, imagePath, cid);
                System.out.println("Correo MIME enviado a " + direccionRespuesta);
            } else {
                smtp.sendMail(direccionRespuesta, "Error en solicitud",
                        "<p>Error interno: respuesta MIME malformada.</p>");
            }

        } else {
            // Respuesta HTML simple
            smtp.sendMail(direccionRespuesta, respuesta, resultado);
            System.out.println("Correo simple enviado.");
        }
    }


    // Un error al leer los adjuntos no impide responder: el comando que los necesite lo informara
    private List<Adjunto> leerAdjuntos(String mailId) {
        try {
            List<Adjunto> adjuntos = pop3.getAdjuntos(mailId);
            adjuntos.forEach(a -> System.out.println("Adjunto: " + a.nombre() + " (" + a.contenido().length + " bytes)"));
            return adjuntos;
        } catch (Exception e) {
            System.out.println("No se pudieron leer los adjuntos del correo #" + mailId + ": " + e.getMessage());
            return List.of();
        }
    }

    private LinkedList<String> extraerParametros(String asunto) {
        LinkedList<String> parametros = Parametros.extraer(asunto);
        if (asunto.indexOf('[') == -1) {
            // Comandos sin parametros (ej. "HELP")
            System.out.println("No se encontro el bloque de corchetes '[]' en la cadena.");
        }
        return parametros;
    }


}
