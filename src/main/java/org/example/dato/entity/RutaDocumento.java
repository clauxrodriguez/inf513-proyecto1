package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

// RF-06 / RN-04: fila de v_ruta_documento (origen del documento y un eslabón de su cadena de firmas)
@Setter
@Getter
public class RutaDocumento {

    private String documentoCodigo;
    private String documento;
    private String unidadEmisora;
    private Integer orden;                 // null = el documento no tiene firmas precedentes registradas
    private String unidadFirma;
    private String cargoFirmante;
    private Boolean requiereSello;
}
