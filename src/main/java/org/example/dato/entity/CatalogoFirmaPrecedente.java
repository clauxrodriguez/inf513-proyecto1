package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

// RN-04: un eslabón de la cadena de firmas y sellos que exige un documento del catálogo
@Setter
@Getter
public class CatalogoFirmaPrecedente {

    private Integer id;
    private Integer catalogoDocumentoId;
    private Integer orden;
    private Integer unidadId;
    private String cargoFirmante;
    private boolean requiereSello = true;
}
