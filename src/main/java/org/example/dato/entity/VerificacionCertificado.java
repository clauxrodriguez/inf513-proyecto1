package org.example.dato.entity;

import org.example.dato.enums.TipoCertificado;

import java.time.LocalDateTime;

// Resultado de fn_verificar_certificado: VALIDO, ANULADO, HASH_ALTERADO o NO_ENCONTRADO
public record VerificacionCertificado(String resultado, String numero, TipoCertificado tipo, String tramite,
                                      String titular, LocalDateTime fechaEmision, String leyendaFirma) {
}
