package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoFinanciamiento;
import org.example.dato.enums.TipoTramite;

import java.time.LocalDateTime;

// RF-16: fila de v_seguimiento (portal del estudiante)
@Setter
@Getter
public class Seguimiento {

    private String codigo;
    private TipoTramite tipo;
    private DestinoTramite destino;
    private String paisDestino;
    private String estado;              // nombre legible (fn_estado_nombre)
    private LocalDateTime fechaIngreso;
    private LocalDateTime ultimaActualizacion;
    private int observacionesPendientes;
    private EstadoFinanciamiento financiamiento;
    private String nroCertificado;
    private String codigoVerificacion;
}
