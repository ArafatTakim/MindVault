package com.mindvault.repository;
import com.mindvault.model.Subject;
import com.mindvault.util.FileManager;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
public class SubjectRepository implements Repository<Subject> {
    private final Path folder;
    public SubjectRepository(Path root) { folder = root.resolve("data/subjects"); }
    private Path file(UUID id) { return folder.resolve(id + ".properties"); }
    @Override public void save(Subject s) throws IOException {
        Properties p = new Properties();
        p.setProperty("id", s.id().toString());
        p.setProperty("code", s.code());
        p.setProperty("name", s.name());
        p.setProperty("description", s.description());
        FileManager.write(file(s.id()), p);
    }
    /** Unreadable or corrupted files are logged and skipped, never deleted. */
    @Override public List<Subject> findAll() throws IOException {
        List<Subject> found = new ArrayList<>();
        if (Files.notExists(folder)) return found;
        try (var files = Files.newDirectoryStream(folder, "*.properties")) {
            for (Path f : files) {
                try {
                    Properties p = FileManager.read(f);
                    found.add(new Subject(UUID.fromString(p.getProperty("id", "")),
                        p.getProperty("code"), p.getProperty("name"), p.getProperty("description")));
                } catch (IOException | IllegalArgumentException e) {
                    System.getLogger("mindvault").log(System.Logger.Level.WARNING, "Skipped " + f + ": " + e);
                }
            }
        }
        found.sort(Comparator.comparing(Subject::code));
        return found;
    }
    @Override public boolean delete(UUID id) throws IOException { return Files.deleteIfExists(file(id)); }
}
