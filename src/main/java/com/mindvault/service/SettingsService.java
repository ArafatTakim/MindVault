package com.mindvault.service;
import com.mindvault.util.FileManager;
import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
public class SettingsService {
    private final Path file;
    public SettingsService(Path root) { file = root.resolve("data/settings/app.properties"); }
    public boolean isDark() {
        try { return Files.exists(file) && "dark".equals(FileManager.read(file).getProperty("theme")); }
        catch (IOException | IllegalArgumentException e) { return false; }
    }
    public void setDark(boolean dark) throws IOException {
        Properties p = new Properties();
        p.setProperty("theme", dark ? "dark" : "light");
        FileManager.write(file, p);
    }
}
