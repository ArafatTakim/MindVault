package com.mindvault.util;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;
public final class FileManager {
    private FileManager() {}
    /** Writes to a temp file, then moves it into place, so a failed save keeps the old file. */
    public static void write(Path target, Properties data) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), "save", ".tmp");
        try {
            try (Writer out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) { data.store(out, null); }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
    public static Properties read(Path source) throws IOException {
        Properties data = new Properties();
        try (Reader in = Files.newBufferedReader(source, StandardCharsets.UTF_8)) { data.load(in); }
        return data;
    }
}
