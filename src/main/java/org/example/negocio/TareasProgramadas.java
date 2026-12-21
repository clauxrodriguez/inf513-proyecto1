package org.example.negocio;

import org.example.dato.DelegacionAutoridadDato;
import org.example.dato.MonitoreoSlaDato;
import org.example.services.ConexionDB;
import org.example.services.SmtpService;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/*
 * CU7: tareas que Main ejecuta en cada ciclo de revision de correos.
 * - Cada sla.intervalo.minutos: finaliza las delegaciones vencidas (CU2) y genera las alertas SLA (RF-17).
 * - Siempre: envia por correo las notificaciones pendientes (RF-19), si notificaciones.correo=true.
 * Un error en una tarea se informa en consola y no detiene el servicio.
 */
public class TareasProgramadas {

    private final long intervaloSlaMs;
    private final boolean enviarCorreos;
    private final MonitoreoSlaDato monitoreoDato;
    private final DelegacionAutoridadDato delegacionDato;
    private final NotificacionNegocio notificacionNegocio;
    private long ultimaRevisionSla;

    public TareasProgramadas() {
        Properties props = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("config.properties")) {
            if (input != null) {
                props.load(input);
            }
        } catch (IOException e) {
            System.out.println("No se pudo leer config.properties para las tareas programadas: " + e.getMessage());
        }
        this.intervaloSlaMs = Math.max(1, Long.parseLong(props.getProperty("sla.intervalo.minutos", "5").trim())) * 60_000L;
        this.enviarCorreos = Boolean.parseBoolean(props.getProperty("notificaciones.correo", "true").trim());
        ConexionDB conexion = new ConexionDB();
        this.monitoreoDato = new MonitoreoSlaDato(conexion);
        this.delegacionDato = new DelegacionAutoridadDato(conexion);
        this.notificacionNegocio = new NotificacionNegocio();
    }

    public void ejecutar() {
        long ahora = System.currentTimeMillis();
        if (ahora - ultimaRevisionSla >= intervaloSlaMs) {
            ultimaRevisionSla = ahora;
            try {
                delegacionDato.finalizarVencidas();
                int alertas = monitoreoDato.generarAlertas();
                if (alertas > 0) {
                    System.out.println("Alertas SLA nuevas: " + alertas);
                }
            } catch (Exception e) {
                System.out.println("Error en la revision SLA / delegaciones: " + e.getMessage());
            }
        }
        if (enviarCorreos) {
            try {
                notificacionNegocio.despacharPendientes(new SmtpService());
            } catch (Exception e) {
                System.out.println("Error al enviar notificaciones (se reintentara): " + e.getMessage());
            }
        }
    }
}
