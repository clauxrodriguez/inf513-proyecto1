package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.CalidadFirmante;

import java.time.LocalDateTime;

// RF-13 / RF-14: una sola confirmación para uno o varios expedientes; calidad y delegación las fija trg_lote_validar
@Setter
@Getter
public class LoteFirma {

    private Integer id;
    private Integer firmanteId;
    private Integer certificadoId;
    private Integer delegacionId;
    private CalidadFirmante calidad;
    private boolean esRemota;
    private String ubicacion;
    private String ipOrigen;
    private LocalDateTime fecha;
}
