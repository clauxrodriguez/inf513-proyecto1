package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

// RF-05: PDF unico compilado con foliacion continua
@Setter
@Getter
public class Expediente {

    private Integer id;
    private Integer tramiteId;
    private int version;
    private String rutaPdf;
    private int totalFojas;
    private String hashSha256;
    private Integer compiladoPor;
    private boolean vigente;
}
