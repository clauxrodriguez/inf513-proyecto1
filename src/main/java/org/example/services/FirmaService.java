package org.example.services;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.apache.pdfbox.pdmodel.interactive.form.PDSignatureField;
import org.bouncycastle.asn1.ASN1EncodableVector;
import org.bouncycastle.asn1.DERSet;
import org.bouncycastle.asn1.cms.Attribute;
import org.bouncycastle.asn1.cms.AttributeTable;
import org.bouncycastle.asn1.cms.CMSAttributes;
import org.bouncycastle.asn1.ess.ESSCertIDv2;
import org.bouncycastle.asn1.ess.SigningCertificateV2;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.DefaultSignedAttributeTableGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Hashtable;
import java.util.Map;

/**
 * RF-13 / RF-14: firma digital PAdES (ETSI.CAdES.detached) de los expedientes con el certificado PKCS#12 de la
 * autoridad. El .p12 queda en el servidor y solo se abre con el PIN que la autoridad envia al firmar, asi puede
 * firmar desde cualquier lugar (firma remota) sin que el sistema conozca su clave.
 */
public class FirmaService {

    /** Clave privada y cadena de certificados abiertas con el PIN. */
    public record Credencial(PrivateKey clave, Certificate[] cadena) {
        public X509Certificate certificado() {
            return (X509Certificate) cadena[0];
        }
    }

    /** PDF con la firma incrustada y la firma CMS sola (para firma_digital.firma_valor). */
    public record PdfFirmado(byte[] pdf, byte[] cms) {
    }

    /** Datos visibles en el panel de firmas del lector PDF. */
    public record DatosFirma(String nombre, String razon, String ubicacion, String contacto) {
    }

    // IllegalArgumentException si el archivo no es un PKCS#12, el PIN es incorrecto o no tiene clave privada
    public Credencial abrir(byte[] p12, String pin) {
        char[] clave = pin.toCharArray();
        try {
            KeyStore almacen = KeyStore.getInstance("PKCS12");
            almacen.load(new ByteArrayInputStream(p12), clave);
            for (String alias : Collections.list(almacen.aliases())) {
                if (almacen.isKeyEntry(alias)) {
                    PrivateKey privada = (PrivateKey) almacen.getKey(alias, clave);
                    Certificate[] cadena = almacen.getCertificateChain(alias);
                    if (privada != null && cadena != null && cadena.length > 0
                            && cadena[0] instanceof X509Certificate) {
                        return new Credencial(privada, cadena);
                    }
                }
            }
            throw new IllegalArgumentException("El certificado .p12 no contiene una clave privada de firma.");
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo abrir el certificado .p12: el PIN es incorrecto o el "
                    + "archivo esta dañado.");
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("No se pudo leer el certificado .p12: " + e.getMessage());
        } finally {
            Arrays.fill(clave, '\0');
        }
    }

    public PdfFirmado firmar(byte[] pdf, Credencial credencial, DatosFirma datos) throws IOException {
        byte[][] cms = new byte[1][];
        try (PDDocument documento = Loader.loadPDF(pdf);
             SignatureOptions opciones = new SignatureOptions()) {
            PDSignature firma = new PDSignature();
            firma.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            firma.setSubFilter(PDSignature.SUBFILTER_ETSI_CADES_DETACHED);
            firma.setName(datos.nombre());
            firma.setReason(datos.razon());
            firma.setLocation(datos.ubicacion());
            firma.setContactInfo(datos.contacto());
            firma.setSignDate(Calendar.getInstance());
            // Espacio para la firma con la cadena de certificados completa
            opciones.setPreferredSignatureSize(SignatureOptions.DEFAULT_SIGNATURE_SIZE * 2);
            documento.addSignature(firma, contenido -> {
                cms[0] = generarCms(contenido.readAllBytes(), credencial);
                return cms[0];
            }, opciones);
            // PDF/A exige que las anotaciones (el campo de firma) tengan la marca de impresion
            for (PDSignatureField campo : documento.getSignatureFields()) {
                for (PDAnnotationWidget widget : campo.getWidgets()) {
                    widget.setPrinted(true);
                }
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            documento.saveIncremental(salida);
            return new PdfFirmado(salida.toByteArray(), cms[0]);
        }
    }

    public static LocalDate fecha(java.util.Date fecha) {
        return fecha.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /*
     * CMS desacoplado con el atributo signing-certificate-v2 que exige PAdES baseline; sin signing-time
     * (en PAdES la hora va en el diccionario de la firma, /M).
     */
    private byte[] generarCms(byte[] contenido, Credencial credencial) throws IOException {
        try {
            X509Certificate certificado = credencial.certificado();
            byte[] huella = MessageDigest.getInstance("SHA-256").digest(certificado.getEncoded());
            ESSCertIDv2 id = new ESSCertIDv2(new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256), huella);
            ASN1EncodableVector atributos = new ASN1EncodableVector();
            atributos.add(new Attribute(PKCSObjectIdentifiers.id_aa_signingCertificateV2,
                    new DERSet(new SigningCertificateV2(new ESSCertIDv2[]{id}))));

            DefaultSignedAttributeTableGenerator generadorAtributos =
                    new DefaultSignedAttributeTableGenerator(new AttributeTable(atributos)) {
                        @Override
                        @SuppressWarnings({"rawtypes", "unchecked"})
                        protected Hashtable createStandardAttributeTable(Map parametros) {
                            Hashtable tabla = super.createStandardAttributeTable(parametros);
                            tabla.remove(CMSAttributes.signingTime);
                            return tabla;
                        }
                    };

            ContentSigner firmante = new JcaContentSignerBuilder(algoritmo(credencial.clave()))
                    .build(credencial.clave());
            CMSSignedDataGenerator generador = new CMSSignedDataGenerator();
            generador.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(
                    new JcaDigestCalculatorProviderBuilder().build())
                    .setSignedAttributeGenerator(generadorAtributos)
                    .build(firmante, certificado));
            generador.addCertificates(new JcaCertStore(Arrays.asList(credencial.cadena())));
            return generador.generate(new CMSProcessableByteArray(contenido), false).getEncoded();
        } catch (GeneralSecurityException | OperatorCreationException | CMSException e) {
            throw new IOException("No se pudo generar la firma CMS: " + e.getMessage(), e);
        }
    }

    private static String algoritmo(PrivateKey clave) {
        return switch (clave.getAlgorithm()) {
            case "RSA" -> "SHA256withRSA";
            case "EC" -> "SHA256withECDSA";
            default -> throw new IllegalArgumentException("Algoritmo de clave no soportado: " + clave.getAlgorithm());
        };
    }
}
