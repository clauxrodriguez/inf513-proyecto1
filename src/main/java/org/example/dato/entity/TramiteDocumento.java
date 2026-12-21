package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.EstadoDocumento;

import java.math.BigDecimal;

@Setter
@Getter
public class TramiteDocumento {

    private Integer id;
    private Integer tramiteId;
    private Integer catalogoDocumentoId;
    private Integer cantidadPaginas;
    private Integer cantidadMaterias;      // solo documentos con arancel por MATERIA
    private boolean emitidoPorUagrm = true;
    private boolean firmasVerificadas;     // RN-04
    private String nroValorado;            // RF-07 / RN-01: valorado de caja que adjunta el documento
    private BigDecimal importeValorado;
    private BigDecimal arancelEsperado;    // trigger: arancel referencial x unidad de cobro
    private String archivoRuta;            // PDF escaneado, relativo al almacen
    private Integer folioInicio;
    private Integer folioFin;
    private EstadoDocumento estado;
}
