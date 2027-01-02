package mindvault;
import mindvault.repository.Store;
import mindvault.service.SettingsService;
import mindvault.view.MainView;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
public class Main extends Application {
    @Override public void start(Stage stage) {
        Path root = Path.of(System.getProperty("user.home"), "MindVault");
        Scene scene = new Scene(new MainView(new Store(root), new SettingsService(root), url -> getHostServices().showDocument(url)), 1100, 720);
        scene.getStylesheets().add(Main.class.getResource("/mindvault.css").toExternalForm());
        stage.setTitle("MindVault"); stage.setScene(scene); stage.show();
    }
    public static void main(String[] args) { launch(args); }
}
