package com.mindvault.service;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
/** One open PDF. Not thread-safe: use it from a single thread. */
public class PdfService implements AutoCloseable {
    private final PDDocument document;
    private final PDFRenderer renderer;
    public PdfService(Path file) throws IOException {
        document = PDDocument.load(file.toFile());
        renderer = new PDFRenderer(document);
    }
    public int pageCount() { return document.getNumberOfPages(); }
    /** Page index starts at 0; scale 1 means 72 DPI. */
    public BufferedImage render(int page, float scale) throws IOException { return renderer.renderImage(page, scale); }
    @Override public void close() throws IOException { document.close(); }
}
