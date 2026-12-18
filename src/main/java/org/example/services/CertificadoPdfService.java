package org.example.services;

import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.color.PDOutputIntent;
import org.apache.xmpbox.XMPMetadata;
import org.apache.xmpbox.schema.AdobePDFSchema;
import org.apache.xmpbox.schema.DublinCoreSchema;
import org.apache.xmpbox.schema.PDFAIdentificationSchema;
import org.apache.xmpbox.type.BadFieldValueException;
import org.apache.xmpbox.xml.XmpSerializer;

import javax.xml.transform.TransformerException;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * RF-15: genera el Certificado Oficial de Legalización o la Constancia de Descuento en PDF/A-2B (fuentes DejaVu
 * incrustadas, perfil de color sRGB y metadatos XMP) con el código QR de verificación dibujado como vector.
 * La firma digital se agrega después con FirmaService (actualización incremental, admitida por PDF/A-2).
 */
public class CertificadoPdfService {

    private static final String PRODUCTOR = "Sistema de Legalizaciones - Vicerrectorado UAGRM";
    private static final float MARGEN = 56f;
    private static final float ANCHO = PDRectangle.A4.getWidth() - 2 * MARGEN;
    private static final float TAMANIO = 10.5f;
    private static final float INTERLINEA = 15f;
    private static final float LADO_QR = 112f;
    private static final float[] AZUL = {0.05f, 0.20f, 0.45f};
    private static final float[] GRIS = {0.90f, 0.92f, 0.95f};

    /** Lo que se imprime en el certificado; el negocio arma los textos. */
    public record Contenido(String titulo, String numero, List<String> parrafos, List<String> cabeceras,
                            List<Float> anchos, List<List<String>> filas, List<String> notas, String lugarFecha,
                            String leyendaFirma, String qr, String codigoVerificacion, String hashExpediente,
                            String instruccionVerificacion) {
    }

    public byte[] generar(Contenido c) throws IOException {
        try (PDDocument documento = new PDDocument()) {
            PDFont normal = fuente(documento, "fonts/DejaVuSans.ttf");
            PDFont negrita = fuente(documento, "fonts/DejaVuSans-Bold.ttf");
            Lienzo lienzo = new Lienzo(documento, normal, negrita);

            lienzo.centrado("UNIVERSIDAD AUTÓNOMA GABRIEL RENÉ MORENO", negrita, 13, AZUL);
            lienzo.centrado("VICERRECTORADO - ÁREA DE LEGALIZACIONES", negrita, 10, AZUL);
            lienzo.centrado("Santa Cruz de la Sierra - Bolivia", normal, 9, null);
            lienzo.linea(AZUL, 1.5f);
            lienzo.espacio(14);
            lienzo.centrado(c.titulo(), negrita, 15, null);
            lienzo.centrado("N° " + c.numero(), negrita, 12, AZUL);
            lienzo.espacio(12);

            for (String parrafo : c.parrafos()) {
                lienzo.parrafo(parrafo, normal, TAMANIO);
            }
            if (!c.filas().isEmpty()) {
                lienzo.tabla(c.cabeceras(), c.anchos(), c.filas());
            }
            for (String nota : c.notas()) {
                lienzo.parrafo(nota, normal, TAMANIO);
            }
            lienzo.espacio(6);
            lienzo.derecha(c.lugarFecha(), normal, TAMANIO);
            lienzo.bloqueFirma(c);
            lienzo.cerrar();
            lienzo.piesDePagina("Certificado N° " + c.numero() + " - Código de verificación " + c.codigoVerificacion());

            hacerPdfA(documento, c.titulo() + " N° " + c.numero());
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        }
    }

    // ===================== PDF/A =====================

    private static PDFont fuente(PDDocument documento, String recurso) throws IOException {
        try (InputStream entrada = CertificadoPdfService.class.getClassLoader().getResourceAsStream(recurso)) {
            if (entrada == null) {
                throw new IOException("No se encontró la fuente " + recurso + " en el classpath.");
            }
            return PDType0Font.load(documento, entrada);
        }
    }

    private static void hacerPdfA(PDDocument documento, String titulo) throws IOException {
        PDDocumentInformation info = documento.getDocumentInformation();
        info.setTitle(titulo);
        info.setAuthor("Vicerrectorado UAGRM");
        info.setProducer(PRODUCTOR);

        XMPMetadata xmp = XMPMetadata.createXMPMetadata();
        try {
            PDFAIdentificationSchema pdfa = xmp.createAndAddPDFAIdentificationSchema();
            pdfa.setPart(2);
            pdfa.setConformance("B");
            DublinCoreSchema dc = xmp.createAndAddDublinCoreSchema();
            dc.setTitle(titulo);
            dc.addCreator("Vicerrectorado UAGRM");
            AdobePDFSchema adobe = xmp.createAndAddAdobePDFSchema();
            adobe.setProducer(PRODUCTOR);
            ByteArrayOutputStream xml = new ByteArrayOutputStream();
            new XmpSerializer().serialize(xmp, xml, true);
            PDMetadata metadatos = new PDMetadata(documento);
            metadatos.importXMPMetadata(xml.toByteArray());
            documento.getDocumentCatalog().setMetadata(metadatos);
        } catch (BadFieldValueException | TransformerException e) {
            throw new IOException("No se pudieron generar los metadatos PDF/A: " + e.getMessage(), e);
        }

        byte[] icc = ICC_Profile.getInstance(ColorSpace.CS_sRGB).getData();
        PDOutputIntent intento = new PDOutputIntent(documento, new ByteArrayInputStream(icc));
        intento.setInfo("sRGB IEC61966-2.1");
        intento.setOutputCondition("sRGB IEC61966-2.1");
        intento.setOutputConditionIdentifier("sRGB IEC61966-2.1");
        intento.setRegistryName("http://www.color.org");
        documento.getDocumentCatalog().addOutputIntent(intento);
    }

    private static BitMatrix qr(String contenido) throws IOException {
        try {
            return new QRCodeWriter().encode(contenido, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0,
                            EncodeHintType.CHARACTER_SET, "UTF-8"));
        } catch (WriterException e) {
            throw new IOException("No se pudo generar el código QR: " + e.getMessage(), e);
        }
    }

    // ===================== DIBUJO =====================

    /** Escribe de arriba hacia abajo y abre una página nueva cuando no queda espacio. */
    private static final class Lienzo {

        private final PDDocument documento;
        private final PDFont normal;
        private final PDFont negrita;
        private PDPageContentStream contenido;
        private float y;

        Lienzo(PDDocument documento, PDFont normal, PDFont negrita) throws IOException {
            this.documento = documento;
            this.normal = normal;
            this.negrita = negrita;
            nuevaPagina();
        }

        private void nuevaPagina() throws IOException {
            cerrar();
            PDPage pagina = new PDPage(PDRectangle.A4);
            documento.addPage(pagina);
            contenido = new PDPageContentStream(documento, pagina);
            y = PDRectangle.A4.getHeight() - MARGEN;
        }

        void cerrar() throws IOException {
            if (contenido != null) {
                contenido.close();
                contenido = null;
            }
        }

        private void asegurar(float alto) throws IOException {
            if (y - alto < MARGEN + 20) {
                nuevaPagina();
            }
        }

        void espacio(float alto) {
            y -= alto;
        }

        void centrado(String texto, PDFont fuente, float tamanio, float[] color) throws IOException {
            asegurar(tamanio + 6);
            y -= tamanio + 5;
            float ancho = ancho(texto, fuente, tamanio);
            escribir(texto, fuente, tamanio, MARGEN + (ANCHO - ancho) / 2, y, color);
        }

        void derecha(String texto, PDFont fuente, float tamanio) throws IOException {
            asegurar(INTERLINEA);
            y -= INTERLINEA;
            escribir(texto, fuente, tamanio, MARGEN + ANCHO - ancho(texto, fuente, tamanio), y, null);
        }

        void linea(float[] color, float grosor) throws IOException {
            y -= 8;
            contenido.setStrokingColor(color[0], color[1], color[2]);
            contenido.setLineWidth(grosor);
            contenido.moveTo(MARGEN, y);
            contenido.lineTo(MARGEN + ANCHO, y);
            contenido.stroke();
        }

        void parrafo(String texto, PDFont fuente, float tamanio) throws IOException {
            for (String renglon : cortar(texto, fuente, tamanio, ANCHO)) {
                asegurar(INTERLINEA);
                y -= INTERLINEA;
                escribir(renglon, fuente, tamanio, MARGEN, y, null);
            }
            y -= 6;
        }

        void tabla(List<String> cabeceras, List<Float> pesos, List<List<String>> filas) throws IOException {
            float total = (float) pesos.stream().mapToDouble(Float::doubleValue).sum();
            float[] anchos = new float[pesos.size()];
            for (int i = 0; i < anchos.length; i++) {
                anchos[i] = ANCHO * pesos.get(i) / total;
            }
            y -= 4;
            fila(cabeceras, anchos, negrita, true);
            for (List<String> fila : filas) {
                fila(fila, anchos, normal, false);
            }
            y -= 10;
        }

        private void fila(List<String> celdas, float[] anchos, PDFont fuente, boolean cabecera) throws IOException {
            float tamanio = 9f;
            float interlinea = 12f;
            List<List<String>> renglones = new ArrayList<>();
            int maximo = 1;
            for (int i = 0; i < celdas.size(); i++) {
                List<String> r = cortar(celdas.get(i) == null ? "" : celdas.get(i), fuente, tamanio, anchos[i] - 8);
                renglones.add(r);
                maximo = Math.max(maximo, r.size());
            }
            float alto = maximo * interlinea + 6;
            if (y - alto < MARGEN + 20) {
                nuevaPagina();
            }
            float x = MARGEN;
            if (cabecera) {
                contenido.setNonStrokingColor(GRIS[0], GRIS[1], GRIS[2]);
                contenido.addRect(MARGEN, y - alto, ANCHO, alto);
                contenido.fill();
            }
            contenido.setStrokingColor(0.6f, 0.6f, 0.6f);
            contenido.setLineWidth(0.5f);
            for (int i = 0; i < celdas.size(); i++) {
                contenido.addRect(x, y - alto, anchos[i], alto);
                contenido.stroke();
                float yTexto = y - 3;
                for (String renglon : renglones.get(i)) {
                    yTexto -= interlinea;
                    escribir(renglon, fuente, tamanio, x + 4, yTexto + 3, null);
                }
                x += anchos[i];
            }
            y -= alto;
        }

        // Recuadro final: QR a la izquierda y leyenda de firma, código y hash a la derecha
        void bloqueFirma(Contenido c) throws IOException {
            float alto = LADO_QR + 24;
            asegurar(alto + 12);
            y -= 12;
            float arriba = y;
            contenido.setStrokingColor(AZUL[0], AZUL[1], AZUL[2]);
            contenido.setLineWidth(0.8f);
            contenido.addRect(MARGEN, arriba - alto, ANCHO, alto);
            contenido.stroke();

            BitMatrix matriz = qr(c.qr());
            float modulo = LADO_QR / matriz.getWidth();
            float xQr = MARGEN + 12;
            float yQr = arriba - 12 - LADO_QR;
            contenido.setNonStrokingColor(0f, 0f, 0f);
            for (int fila = 0; fila < matriz.getHeight(); fila++) {
                for (int col = 0; col < matriz.getWidth(); col++) {
                    if (matriz.get(col, fila)) {
                        contenido.addRect(xQr + col * modulo, yQr + (matriz.getHeight() - 1 - fila) * modulo, modulo, modulo);
                    }
                }
            }
            contenido.fill();

            float xTexto = xQr + LADO_QR + 14;
            float anchoTexto = MARGEN + ANCHO - 12 - xTexto;
            float yTexto = arriba - 12;
            for (String r : cortar(c.leyendaFirma(), negrita, 9.5f, anchoTexto)) {
                yTexto -= 13;
                escribir(r, negrita, 9.5f, xTexto, yTexto, AZUL);
            }
            yTexto -= 6;
            List<String> detalle = List.of("Código de verificación: " + c.codigoVerificacion(),
                    "SHA-256 del expediente legalizado: " + c.hashExpediente(), c.instruccionVerificacion());
            for (String linea : detalle) {
                for (String r : cortar(linea, normal, 7.5f, anchoTexto)) {
                    yTexto -= 10;
                    escribir(r, normal, 7.5f, xTexto, yTexto, null);
                }
                yTexto -= 3;
            }
            y = arriba - alto;
        }

        void piesDePagina(String texto) throws IOException {
            int total = documento.getNumberOfPages();
            int numero = 1;
            for (PDPage pagina : documento.getPages()) {
                try (PDPageContentStream pie = new PDPageContentStream(documento, pagina,
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    String linea = texto + " - Página " + numero++ + " de " + total;
                    float ancho = ancho(linea, normal, 7f);
                    pie.beginText();
                    pie.setFont(normal, 7f);
                    pie.setNonStrokingColor(0.4f, 0.4f, 0.4f);
                    pie.newLineAtOffset(MARGEN + (ANCHO - ancho) / 2, MARGEN - 24);
                    pie.showText(linea);
                    pie.endText();
                }
            }
        }

        private void escribir(String texto, PDFont fuente, float tamanio, float x, float yBase, float[] color)
                throws IOException {
            if (color == null) {
                contenido.setNonStrokingColor(0f, 0f, 0f);
            } else {
                contenido.setNonStrokingColor(color[0], color[1], color[2]);
            }
            contenido.beginText();
            contenido.setFont(fuente, tamanio);
            contenido.newLineAtOffset(x, yBase);
            contenido.showText(texto);
            contenido.endText();
        }

        private static float ancho(String texto, PDFont fuente, float tamanio) throws IOException {
            return fuente.getStringWidth(texto) / 1000 * tamanio;
        }

        // Corta por palabras; una palabra más larga que el ancho (ej. un hash) se parte por caracteres
        private static List<String> cortar(String texto, PDFont fuente, float tamanio, float maximo) throws IOException {
            List<String> renglones = new ArrayList<>();
            StringBuilder actual = new StringBuilder();
            for (String palabra : texto.trim().split("\\s+")) {
                String candidato = actual.isEmpty() ? palabra : actual + " " + palabra;
                if (ancho(candidato, fuente, tamanio) <= maximo) {
                    actual.setLength(0);
                    actual.append(candidato);
                    continue;
                }
                if (!actual.isEmpty()) {
                    renglones.add(actual.toString());
                    actual.setLength(0);
                }
                String resto = palabra;
                while (ancho(resto, fuente, tamanio) > maximo) {
                    int corte = resto.length() - 1;
                    while (corte > 1 && ancho(resto.substring(0, corte), fuente, tamanio) > maximo) {
                        corte--;
                    }
                    renglones.add(resto.substring(0, corte));
                    resto = resto.substring(corte);
                }
                actual.append(resto);
            }
            if (!actual.isEmpty()) {
                renglones.add(actual.toString());
            }
            return renglones;
        }
    }
}
