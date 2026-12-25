package com.mindvault.repository;
import com.mindvault.util.FileManager;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
/** One text file per item under data/<type>/. */
public class Store {
    public final Path root;
    public Store(Path root) { this.root = root; }
    private Path dir(String type) { return root.resolve("data").resolve(type); }
    public void save(String type, Properties p) throws IOException {
        if (p.getProperty("id") == null) p.setProperty("id", UUID.randomUUID().toString());
        FileManager.write(dir(type).resolve(p.getProperty("id") + ".properties"), p);
    }
    public List<Properties> all(String type) {
        List<Properties> found = new ArrayList<>();
        try (var files = Files.newDirectoryStream(dir(type), "*.properties")) {
            for (Path f : files) {
                try { Properties p = FileManager.read(f); if (p.getProperty("id") != null) found.add(p); }
                catch (IOException | IllegalArgumentException e) { System.err.println("Skipped " + f); }
            }
        } catch (NoSuchFileException e) { return found; }
        catch (IOException e) { System.err.println("Cannot read " + type + ": " + e); }
        return found;
    }
    public void delete(String type, String id) throws IOException { Files.deleteIfExists(dir(type).resolve(id + ".properties")); }
}
