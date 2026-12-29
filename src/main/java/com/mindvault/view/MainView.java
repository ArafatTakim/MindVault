package com.mindvault.view;
import com.mindvault.repository.Store;
import com.mindvault.service.SettingsService;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.*;
import javafx.animation.*;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Line;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;

public class MainView extends BorderPane {
    private record Field(String key, String label, String kind) {}
    private static final Map<String, List<Field>> FORMS = Map.of(
        "subjects", List.of(f("code","Subject code","required"), f("name","Name","required"), f("description","Course description","area")),
        "notes", List.of(f("title","Title","required"), f("subject","Subject","subject"), f("tags","Tags (comma separated)",""), f("body","Markdown (link notes with [[Title]])","area")),
        "research", List.of(f("title","Title","required"), f("authors","Authors",""), f("year","Year",""), f("subject","Subject","subject"), f("status","Reading status","Unread,Reading,Completed"), f("tags","Keywords and tags",""), f("abstract","Abstract","area"), f("summary","My summary","area")),
        "assignments", List.of(f("title","Title","required"), f("subject","Subject","subject"), f("due","Deadline","date"), f("priority","Priority","Medium,High,Low"), f("status","Status","Not Started,In Progress,Completed"), f("description","Description","area")));
    private static Field f(String k, String l, String kind) { return new Field(k, l, kind); }

    private final Store store;
    private final SettingsService settings;
    private final Consumer<String> opener;
    private final Label message = new Label(), clock = new Label("00:00");
    private final ComboBox<String> studySubject = new ComboBox<>();
    private final TextField studyNote = new TextField();
    private final Spinner<Integer> minutes = new Spinner<>(1, 180, 25);
    private final Button timerButton = new Button("Start session");
    private Instant started;
    private final Timeline ticker = new Timeline(new KeyFrame(javafx.util.Duration.seconds(1), e -> tick()));

    public MainView(Store store, SettingsService settings, Consumer<String> opener) {
        this.store = store; this.settings = settings; this.opener = opener;
        getStyleClass().add("shell");
        if (settings.isDark()) getStyleClass().add("dark");
        VBox nav = new VBox(4, title("MindVault"));
        nav.getStyleClass().add("nav");
        for (String page : List.of("Dashboard","Subjects","Knowledge Base","Research Library","Assignments","Study Tracker","Knowledge Graph","Search","Settings")) {
            Button b = new Button(page); b.setMaxWidth(Double.MAX_VALUE); b.setOnAction(e -> show(page)); nav.getChildren().add(b);
        }
        message.getStyleClass().add("message");
        setLeft(nav); setBottom(message);
        ticker.setCycleCount(Animation.INDEFINITE);
        timerButton.setOnAction(e -> { if (started == null) startTimer(); else stopTimer(); });
        show("Dashboard");
    }

    public void show(String page) {
        message.setText("");
        VBox body = switch (page) {
            case "Dashboard" -> dashboard();
            case "Subjects" -> editor("subjects", null);
            case "Knowledge Base" -> editor("notes", null);
            case "Research Library" -> editor("research", null);
            case "Assignments" -> editor("assignments", null);
            case "Study Tracker" -> study();
            case "Knowledge Graph" -> graph();
            case "Search" -> search();
            default -> settingsPage();
        };
        body.getChildren().add(0, title(page));
        body.getStyleClass().add("page");
        ScrollPane scroll = new ScrollPane(body); scroll.setFitToWidth(true); scroll.setFitToHeight(true);
        setCenter(scroll);
    }

    private static Label title(String s) { Label l = new Label(s); l.getStyleClass().add("title"); return l; }
    private static String name(Properties p) {
        return p.containsKey("code") ? p.getProperty("code") + "  " + p.getProperty("name") : p.getProperty("title", "Untitled");
    }
    private String subjectName(String id) {
        return store.all("subjects").stream().filter(s -> s.getProperty("id").equals(id)).map(MainView::name).findFirst().orElse("No subject");
    }
    private ComboBox<String> subjectBox(ComboBox<String> box) {
        String old = box.getValue();
        box.getItems().setAll("");
        store.all("subjects").forEach(s -> box.getItems().add(s.getProperty("id")));
        box.setConverter(new javafx.util.StringConverter<>() {
            public String toString(String id) { return id == null || id.isEmpty() ? "No subject" : subjectName(id); }
            public String fromString(String s) { return s; }
        });
        box.setValue(old == null ? "" : old);
        return box;
    }

    private VBox editor(String type, String openId) {
        ListView<Properties> list = new ListView<>();
        list.setPlaceholder(new Label("Nothing here yet. Fill in the form and save."));
        list.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Properties p, boolean empty) {
                super.updateItem(p, empty);
                setText(empty || p == null ? null : name(p) + (p.containsKey("due") && !p.getProperty("due").isEmpty() ? "  (due " + p.getProperty("due") + ", " + p.getProperty("status") + ")" : ""));
            }
        });
        TextField filter = new TextField(); filter.setPromptText("Filter by any text, such as a status or priority");
        Properties[] current = { new Properties() };
        VBox form = new VBox(6); HBox.setHgrow(form, Priority.ALWAYS);
        Map<String, Control> inputs = new LinkedHashMap<>();
        Label links = new Label(); links.setWrapText(true);
        for (Field field : FORMS.get(type)) {
            Control c = switch (field.kind()) {
                case "area" -> { TextArea a = new TextArea(); a.setPrefRowCount(type.equals("notes") ? 14 : 3); a.setWrapText(true); yield a; }
                case "subject" -> subjectBox(new ComboBox<>());
                case "date" -> new DatePicker();
                case "", "required" -> new TextField();
                default -> { ComboBox<String> box = new ComboBox<>(); box.getItems().setAll(field.kind().split(",")); yield box; }
            };
            inputs.put(field.key(), c);
            form.getChildren().addAll(new Label(field.label()), c);
        }
        Consumer<Properties> load = p -> {
            current[0] = p;
            for (Field field : FORMS.get(type)) {
                String v = p.getProperty(field.key(), "");
                Control c = inputs.get(field.key());
                if (c instanceof TextInputControl t) t.setText(v);
                else if (c instanceof DatePicker d) {
                    try { d.setValue(v.isEmpty() ? null : LocalDate.parse(v)); } catch (java.time.format.DateTimeParseException e) { d.setValue(null); }
                } else {
                    @SuppressWarnings("unchecked") ComboBox<String> box = (ComboBox<String>) c;
                    box.setValue(v.isEmpty() && !field.kind().equals("subject") ? box.getItems().get(0) : v);
                }
            }
            String title = p.getProperty("title", "");
            links.setText(!type.equals("notes") || title.isEmpty() ? "" : "Backlinks: " + String.join(", ",
                store.all("notes").stream().filter(n -> n.getProperty("body", "").toLowerCase().contains("[[" + title.toLowerCase() + "]]")).map(MainView::name).toList()));
        };
        Runnable refresh = () -> list.getItems().setAll(store.all(type).stream()
            .filter(p -> (p.values() + " " + subjectName(p.getProperty("subject"))).toLowerCase().contains(filter.getText().toLowerCase()))
            .sorted(Comparator.comparing((Properties p) -> p.getProperty("due", "")).thenComparing(MainView::name)).toList());
        filter.textProperty().addListener((o, a, b) -> refresh.run());
        list.getSelectionModel().selectedItemProperty().addListener((o, a, p) -> { if (p != null) load.accept(p); });
        Button add = new Button("New"), save = new Button("Save"), delete = new Button("Delete");
        add.setOnAction(e -> { list.getSelectionModel().clearSelection(); load.accept(new Properties()); });
        save.setOnAction(e -> {
            Properties p = (Properties) current[0].clone();
            for (Field field : FORMS.get(type)) {
                Control c = inputs.get(field.key());
                Object v = c instanceof TextInputControl t ? t.getText() : c instanceof DatePicker d ? d.getValue() : ((ComboBox<?>) c).getValue();
                String s = v == null ? "" : v.toString();
                if (field.kind().equals("required") && s.isBlank()) { message.setText(field.label() + " is required."); return; }
                p.setProperty(field.key(), s);
            }
            if (!p.containsKey("created")) p.setProperty("created", LocalDateTime.now().toString());
            p.setProperty("modified", LocalDateTime.now().toString());
            attempt(() -> { store.save(type, p); current[0] = p; refresh.run(); message.setText("Saved."); });
        });
        delete.setOnAction(e -> {
            String id = current[0].getProperty("id");
            if (id == null) { message.setText("Select an item to delete."); return; }
            if (new Alert(Alert.AlertType.CONFIRMATION, "Delete " + name(current[0]) + "?").showAndWait().filter(ButtonType.OK::equals).isPresent())
                attempt(() -> { store.delete(type, id); load.accept(new Properties()); refresh.run(); message.setText("Deleted."); });
        });
        HBox buttons = new HBox(8, add, save, delete);
        if (type.equals("research")) {
            Button attach = new Button("Import PDF"), open = new Button("Open PDF");
            attach.setOnAction(e -> {
                FileChooser chooser = new FileChooser();
                chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
                File file = chooser.showOpenDialog(getScene().getWindow());
                if (file != null) attempt(() -> {
                    Path target = store.root.resolve("attachments").resolve(UUID.randomUUID() + ".pdf");
                    Files.createDirectories(target.getParent()); Files.copy(file.toPath(), target);
                    current[0].setProperty("pdf", target.toString()); message.setText("PDF copied. Press Save to keep it with this paper.");
                });
            });
            open.setOnAction(e -> {
                Path pdf = Path.of(current[0].getProperty("pdf", ""));
                if (!Files.isRegularFile(pdf)) {
                    message.setText("No PDF file found for this paper.");
                    return;
                }

                javafx.scene.Node previous = getCenter();
                message.setText("");

                setCenter(new PdfViewer(
                    pdf,
                    () -> setCenter(previous),
                    () -> opener.accept(pdf.toUri().toString())
                ));
            });
            buttons.getChildren().addAll(attach, open);
        }
        form.getChildren().addAll(buttons, links);
        VBox left = new VBox(8, filter, list); left.setPrefWidth(300); VBox.setVgrow(list, Priority.ALWAYS);
        refresh.run();
        load.accept(store.all(type).stream().filter(p -> p.getProperty("id").equals(openId)).findFirst().orElseGet(Properties::new));
        return new VBox(12, new HBox(20, left, form));
    }

    private interface Action { void run() throws IOException; }
    private void attempt(Action a) {
        try { a.run(); } catch (IOException e) { message.setText("File operation failed: " + e.getMessage()); }
    }

    private Map<LocalDate, Double> week() {
        Map<LocalDate, Double> hours = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) hours.put(LocalDate.now().minusDays(i), 0.0);
        for (Properties s : store.all("sessions")) {
            try { hours.computeIfPresent(LocalDate.parse(s.getProperty("date", "")), (d, h) -> h + Long.parseLong(s.getProperty("seconds", "0")) / 3600.0); }
            catch (RuntimeException e) { System.err.println("Bad session skipped"); }
        }
        return hours;
    }
    private BarChart<String, Number> chart() {
        BarChart<String, Number> chart = new BarChart<>(new CategoryAxis(), new NumberAxis());
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        week().forEach((d, h) -> series.getData().add(new XYChart.Data<>(d.getDayOfWeek().name().substring(0, 3), h)));
        chart.getData().add(series); chart.setLegendVisible(false); chart.setAnimated(false); chart.setTitle("Study hours, last 7 days"); chart.setPrefHeight(260);
        return chart;
    }
    private VBox dashboard() {
        List<Properties> pending = store.all("assignments").stream().filter(a -> !"Completed".equals(a.getProperty("status")))
            .sorted(Comparator.comparing((Properties a) -> a.getProperty("due", ""))).toList();
        FlowPane cards = new FlowPane(12, 12,
            card("Subjects", store.all("subjects").size(), "Subjects"), card("Notes", store.all("notes").size(), "Knowledge Base"),
            card("Research papers", store.all("research").size(), "Research Library"), card("Pending assignments", pending.size(), "Assignments"),
            card("Hours this week", String.format("%.1f", week().values().stream().mapToDouble(d -> d).sum()), "Study Tracker"));
        VBox box = new VBox(12, cards, chart(), new Label("Upcoming and overdue deadlines"));
        pending.stream().filter(a -> !a.getProperty("due", "").isEmpty()).limit(5).forEach(a -> box.getChildren().add(new Label(a.getProperty("due") + "   " + name(a))));
        box.getChildren().add(new Label("Recently edited"));
        java.util.stream.Stream.of("notes", "research", "assignments").flatMap(t -> store.all(t).stream())
            .sorted(Comparator.comparing((Properties p) -> p.getProperty("modified", "")).reversed()).limit(5)
            .forEach(p -> box.getChildren().add(new Label(name(p))));
        return box;
    }
    private Button card(String label, Object value, String page) {
        Button b = new Button(value + "\n" + label); b.getStyleClass().add("card"); b.setOnAction(e -> show(page)); return b;
    }

    private void startTimer() {
        started = Instant.now(); timerButton.setText("Stop and save"); ticker.play();
    }
    private void tick() {
        long s = Duration.between(started, Instant.now()).getSeconds();
        clock.setText(String.format("%02d:%02d", s / 60, s % 60));
        if (s >= minutes.getValue() * 60L) { stopTimer(); message.setText("Pomodoro finished. Time for a break."); }
    }
    private void stopTimer() {
        ticker.stop();
        Properties p = new Properties();
        LocalDateTime begin = LocalDateTime.ofInstant(started, ZoneId.systemDefault());
        p.setProperty("date", begin.toLocalDate().toString());
        p.setProperty("start", begin.toLocalTime().withNano(0).toString());
        p.setProperty("seconds", "" + Duration.between(started, Instant.now()).getSeconds());
        p.setProperty("subject", studySubject.getValue() == null ? "" : studySubject.getValue());
        p.setProperty("description", studyNote.getText());
        started = null; timerButton.setText("Start session"); clock.setText("00:00");
        attempt(() -> { store.save("sessions", p); studyNote.clear(); show("Study Tracker"); });
    }
    private VBox study() {
        subjectBox(studySubject); studyNote.setPromptText("What are you working on?"); clock.getStyleClass().add("clock");
        double total = store.all("sessions").stream().mapToLong(s -> Long.parseLong(s.getProperty("seconds", "0"))).sum() / 3600.0;
        return new VBox(12, clock, new HBox(8, studySubject, new Label("Pomodoro minutes"), minutes), studyNote, timerButton,
            new Label(String.format("Total: %.1f h    Today: %.1f h", total, week().get(LocalDate.now()))), chart(),
            new StudyHistory(store.all("sessions"), this::subjectName));
    }

    private VBox graph() {
        List<Properties> notes = store.all("notes");
        Pane pane = new Pane(); pane.setMinSize(640, 480);
        Set<Integer> linked = new HashSet<>(); int edges = 0, n = notes.size();
        double[][] at = new double[n][];
        for (int i = 0; i < n; i++) at[i] = new double[]{320 + 210 * Math.cos(2 * Math.PI * i / n), 240 + 190 * Math.sin(2 * Math.PI * i / n)};
        for (int i = 0; i < n; i++) {
            Matcher m = Pattern.compile("\\[\\[(.+?)]]").matcher(notes.get(i).getProperty("body", ""));
            while (m.find()) for (int j = 0; j < n; j++) if (j != i && notes.get(j).getProperty("title", "").equalsIgnoreCase(m.group(1))) {
                Line line = new Line(at[i][0], at[i][1], at[j][0], at[j][1]); line.getStyleClass().add("edge");
                pane.getChildren().add(line); linked.add(i); linked.add(j); edges++;
            }
        }
        for (int i = 0; i < n; i++) {
            Properties note = notes.get(i);
            Button b = new Button(name(note)); b.relocate(at[i][0] - 45, at[i][1] - 14); b.setMaxWidth(130);
            b.setTooltip(new Tooltip(subjectName(note.getProperty("subject")) + "\nTags: " + note.getProperty("tags", "")));
            b.setOnAction(e -> { VBox v = editor("notes", note.getProperty("id")); v.getStyleClass().add("page"); setCenter(new ScrollPane(v)); });
            pane.getChildren().add(b);
        }
        return new VBox(8, new Label(n == 0 ? "Create notes and link them with [[Title]] to see the graph."
            : n + " notes, " + edges + " links, " + (n - linked.size()) + " isolated. Select a note to open it."), pane);
    }

    private VBox search() {
        TextField query = new TextField(); query.setPromptText("Search titles, text and tags");
        ComboBox<String> type = new ComboBox<>(); type.getItems().setAll("All", "subjects", "notes", "research", "assignments"); type.setValue("All");
        ComboBox<String> subject = subjectBox(new ComboBox<>());
        VBox results = new VBox(4);
        Runnable run = () -> {
            results.getChildren().clear();
            for (String t : type.getValue().equals("All") ? List.of("subjects", "notes", "research", "assignments") : List.of(type.getValue()))
                for (Properties p : store.all(t)) {
                    String wanted = subject.getValue();
                    if (!wanted.isEmpty() && !wanted.equals(p.getProperty(t.equals("subjects") ? "id" : "subject"))) continue;
                    if (!p.values().toString().toLowerCase().contains(query.getText().toLowerCase())) continue;
                    Hyperlink hit = new Hyperlink(t + ": " + name(p));
                    hit.setOnAction(e -> { VBox v = editor(t, p.getProperty("id")); v.getStyleClass().add("page"); setCenter(new ScrollPane(v)); });
                    results.getChildren().add(hit);
                }
            if (results.getChildren().isEmpty()) results.getChildren().add(new Label("No matches."));
        };
        query.textProperty().addListener((o, a, b) -> run.run()); type.setOnAction(e -> run.run()); subject.setOnAction(e -> run.run());
        run.run();
        return new VBox(12, query, new HBox(8, type, subject), results);
    }

    private VBox settingsPage() {
        CheckBox dark = new CheckBox("Use dark theme"); dark.setSelected(getStyleClass().contains("dark"));
        dark.setOnAction(e -> {
            getStyleClass().remove("dark"); if (dark.isSelected()) getStyleClass().add("dark");
            attempt(() -> settings.setDark(dark.isSelected()));
        });
        return new VBox(12, dark, new Label("Your data is stored in " + store.root));
    }
}
