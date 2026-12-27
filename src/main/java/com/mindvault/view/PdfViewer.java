package com.mindvault.view;
import com.mindvault.service.PdfService;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;

public class PdfViewer extends BorderPane {
    private final ImageView image = new ImageView();
    private final Label position = new Label(), status = new Label("Opening PDF...");
    private final Button previous = new Button("Previous"), next = new Button("Next"),
        smaller = new Button("Zoom out"), larger = new Button("Zoom in");
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "pdf"); t.setDaemon(true); return t;
    });
    private PdfService pdf; // used only on the worker thread
    private int page, pages;
    private float zoom = 1.25f;
    private volatile int latest;

    public PdfViewer(Path file, Runnable back, Runnable external) {
        Button backButton = new Button("Back"), outside = new Button("Open externally");
        backButton.setOnAction(e -> back.run());
        outside.setOnAction(e -> external.run());
        previous.setOnAction(e -> { page--; render(); });
        next.setOnAction(e -> { page++; render(); });
        smaller.setOnAction(e -> { zoom = Math.max(0.5f, zoom - 0.25f); render(); });
        larger.setOnAction(e -> { zoom = Math.min(3f, zoom + 0.25f); render(); });
        ToolBar bar = new ToolBar(backButton, previous, position, next, smaller, larger, outside, status);
        setTop(bar);
        ScrollPane scroll = new ScrollPane(image);
        setCenter(scroll);
        enable(false);
        worker.execute(() -> {
            try {
                pdf = new PdfService(file);
                int count = pdf.pageCount();
                Platform.runLater(() -> {
                    pages = count;
                    if (count == 0) status.setText("This PDF has no pages."); else render();
                });
            } catch (IOException | RuntimeException e) {
                fail("Cannot open this PDF. It may be damaged or password protected.");
            }
        });
        // Close the file when the viewer leaves the window.
        sceneProperty().addListener((o, before, after) -> { if (before != null && after == null) close(); });
    }

    private void render() {
        int wanted = page, request = ++latest;
        float scale = zoom;
        enable(true);
        position.setText("Page " + (page + 1) + " of " + pages);
        status.setText("Loading...");
        worker.execute(() -> {
            if (request != latest) return; // a newer page or zoom was asked for
            try {
                WritableImage picture = convert(pdf.render(wanted, scale));
                Platform.runLater(() -> {
                    if (request == latest) { image.setImage(picture); status.setText(Math.round(scale * 100) + "%"); }
                });
            } catch (IOException | RuntimeException e) {
                fail("This page could not be displayed.");
            }
        });
    }
    private static WritableImage convert(BufferedImage source) {
        int w = source.getWidth(), h = source.getHeight();
        WritableImage result = new WritableImage(w, h);
        result.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(),
            source.getRGB(0, 0, w, h, null, 0, w), 0, w);
        return result;
    }
    private void fail(String text) { Platform.runLater(() -> { image.setImage(null); status.setText(text); }); }
    private void enable(boolean ready) {
        previous.setDisable(!ready || page <= 0);
        next.setDisable(!ready || page >= pages - 1);
        smaller.setDisable(!ready || zoom <= 0.5f);
        larger.setDisable(!ready || zoom >= 3f);
    }
    private void close() {
        latest++;
        worker.execute(() -> {
            try { if (pdf != null) pdf.close(); } catch (IOException e) { System.err.println("Could not close PDF: " + e); }
        });
        worker.shutdown();
    }
}
