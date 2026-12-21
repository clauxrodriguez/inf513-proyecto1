package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

// CU5: certificado de firma de la autoridad o del suplente; el .p12 se guarda en el almacen (certificados/<id>.p12)
@Setter
@Getter
public class CertificadoDigital {

    private Integer id;
    private Integer usuarioId;
    private String numeroSerie;
    private String emisor;
    private LocalDate fechaEmision;
    private LocalDate fechaExpiracion;
    private boolean activo = true;

    public boolean vigenteEn(LocalDate fecha) {
        return activo && !fecha.isBefore(fechaEmision) && !fecha.isAfter(fechaExpiracion);
    }
}
