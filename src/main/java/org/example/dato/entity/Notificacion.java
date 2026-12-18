package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.TipoNotificacion;

import java.time.LocalDateTime;

// RF-19: aviso para un usuario; leida = la vio en el sistema, enviada = se le mandó por correo
@Setter
@Getter
public class Notificacion {

    private Integer id;
    private Integer usuarioId;
    private Integer tramiteId;
    private String codigoTramite;
    private TipoNotificacion tipo;
    private String mensaje;
    private LocalDateTime fecha;
    private boolean leida;
    private boolean enviada;
}
