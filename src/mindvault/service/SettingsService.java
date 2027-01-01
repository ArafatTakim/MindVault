package mindvault.service;
import mindvault.util.FileManager;
import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
public class SettingsService {
    private final Path file;
    public SettingsService(Path root) { file = root.resolve("data/settings/app.properties"); }
}
