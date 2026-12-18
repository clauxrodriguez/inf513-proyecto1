package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

// RF-13: firma PAdES de un expediente dentro de un lote
@Setter
@Getter
public class FirmaDigital {

    private Integer id;
    private Integer loteId;
    private Integer tramiteId;
    private Integer expedienteId;
    private String hashDocumento;   // SHA-256 del expediente firmado (el PDF sin la firma)
    private String firmaValor;      // CMS (ETSI.CAdES.detached) en Base64
    private LocalDateTime fechaFirma;
    private boolean valida;
}
