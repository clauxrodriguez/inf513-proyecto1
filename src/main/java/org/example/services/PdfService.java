package org.example.services;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** RF-05: lectura, union y foliacion de PDFs del expediente. */
public class PdfService {

    private static final float TAMANIO_FOLIO = 10f;
    private static final float MARGEN = 20f;

    /** Numero de paginas; IllegalArgumentException si no es un PDF legible. */
    public int contarPaginas(byte[] pdf, String nombre) {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return documento.getNumberOfPages();
        } catch (IOException e) {
            throw new IllegalArgumentException("El archivo '" + nombre + "' no es un PDF valido o esta protegido.");
        }
    }

    /**
     * Une los PDFs en el orden dado y estampa la foliacion continua ("Foja N") en la esquina inferior
     * derecha de cada pagina, empezando en 1.
     */
    public byte[] compilar(List<byte[]> partes) throws IOException {
        List<PDDocument> fuentes = new ArrayList<>();
        try (PDDocument destino = new PDDocument()) {
            PDFMergerUtility union = new PDFMergerUtility();
            for (byte[] parte : partes) {
                PDDocument fuente = Loader.loadPDF(parte);
                fuentes.add(fuente);   // debe seguir abierto hasta guardar el destino
                union.appendDocument(destino, fuente);
            }
            foliar(destino);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            destino.save(salida);
            return salida.toByteArray();
        } finally {
            for (PDDocument fuente : fuentes) {
                fuente.close();
            }
        }
    }

    /**
     * RF-12: copia de las paginas desde..hasta (1 = primera) para previsualizar un legajo extenso sin descargarlo
     * completo. La copia no conserva la firma digital: es solo para lectura.
     */
    public byte[] extraerPaginas(byte[] pdf, int desde, int hasta) throws IOException {
        try (PDDocument origen = Loader.loadPDF(pdf); PDDocument destino = new PDDocument()) {
            int total = origen.getNumberOfPages();
            if (desde < 1 || hasta < desde || hasta > total) {
                throw new IllegalArgumentException("Rango de paginas invalido: " + desde + "-" + hasta
                        + " (el expediente tiene " + total + " fojas).");
            }
            for (int i = desde - 1; i < hasta; i++) {
                destino.importPage(origen.getPage(i));
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            destino.save(salida);
            return salida.toByteArray();
        }
    }

    public String sha256(byte[] contenido) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private void foliar(PDDocument documento) throws IOException {
        PDType1Font fuente = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        int numero = 1;
        for (PDPage pagina : documento.getPages()) {
            String texto = "Foja " + numero++;
            PDRectangle caja = pagina.getCropBox();
            float ancho = fuente.getStringWidth(texto) / 1000 * TAMANIO_FOLIO;
            try (PDPageContentStream contenido = new PDPageContentStream(documento, pagina,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                contenido.beginText();
                contenido.setFont(fuente, TAMANIO_FOLIO);
                contenido.newLineAtOffset(caja.getUpperRightX() - MARGEN - ancho, caja.getLowerLeftY() + MARGEN);
                contenido.showText(texto);
                contenido.endText();
            }
        }
    }
}
