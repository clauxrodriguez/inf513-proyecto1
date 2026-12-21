package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.EstadoCertificado;
import org.example.dato.enums.TipoCertificado;

import java.time.LocalDateTime;
import java.util.UUID;

// RF-15: certificado de legalizacion o constancia de descuento en PDF/A, firmado y con QR
@Setter
@Getter
public class CertificadoOficial {

    private Integer id;
    private Integer tramiteId;
    private Integer firmaId;
    private String numero;              // CL-2026-000001 / CD-2026-000001
    private TipoCertificado tipo;
    private String rutaPdfa;            // relativa al almacen
    private String hashSha256;          // SHA-256 del expediente firmado que se entrega
    private UUID codigoVerificacion;
    private String leyendaFirma;        // calidad del firmante y, si es interino, su resolucion
    private String qrContenido;
    private LocalDateTime fechaEmision;
    private EstadoCertificado estado;
    private LocalDateTime fechaAnulacion;
    private String motivoAnulacion;
    private Integer anuladoPor;
}
