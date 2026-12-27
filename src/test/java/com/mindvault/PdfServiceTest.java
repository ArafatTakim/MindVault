package com.mindvault;
import com.mindvault.service.PdfService;
import java.io.IOException;
import java.nio.file.*;
import org.apache.pdfbox.pdmodel.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
class PdfServiceTest {
    @TempDir Path root;
    @Test void countsAndRendersPages() throws Exception {
        Path file = root.resolve("a.pdf");
        try (PDDocument d = new PDDocument()) { d.addPage(new PDPage()); d.addPage(new PDPage()); d.save(file.toFile()); }
        try (PdfService pdf = new PdfService(file)) {
            assertEquals(2, pdf.pageCount());
            assertEquals(612, pdf.render(1, 1f).getWidth());
        }
    }
    @Test void damagedFileThrows() throws Exception {
        Path file = Files.writeString(root.resolve("bad.pdf"), "not a pdf");
        assertThrows(IOException.class, () -> new PdfService(file));
    }
}
