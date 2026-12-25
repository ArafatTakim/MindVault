package com.mindvault;
import com.mindvault.model.Subject;
import com.mindvault.repository.SubjectRepository;
import com.mindvault.service.SettingsService;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
class PersistenceTest {
    @TempDir Path root;
    @Test void subjectSurvivesReloadAndDeletes() throws Exception {
        Subject s = new Subject(UUID.randomUUID(), "CSE101", "Programming", "Line 1\nবাংলা");
        new SubjectRepository(root).save(s);
        var repo = new SubjectRepository(root);
        assertEquals(List.of(s), repo.findAll());
        assertTrue(repo.delete(s.id()));
        assertTrue(repo.findAll().isEmpty());
    }
    @Test void corruptedFileIsSkippedAndKept() throws Exception {
        Path bad = root.resolve("data/subjects/bad.properties");
        Files.createDirectories(bad.getParent());
        Files.writeString(bad, "id=nonsense");
        assertTrue(new SubjectRepository(root).findAll().isEmpty());
        assertTrue(Files.exists(bad));
    }
    @Test void blankNameRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Subject(UUID.randomUUID(), "A", " ", ""));
    }
    @Test void themePersists() throws Exception {
        new SettingsService(root).setDark(true);
        assertTrue(new SettingsService(root).isDark());
    }
}
