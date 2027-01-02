package mindvault.view;

import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

/** Shows how long each subject was studied, when, and what was studied. */
class StudyHistory extends VBox {
    private record Session(LocalDate date, LocalTime start, long seconds, String subject, String note) {}
    private record Total(String subject, long seconds, int count) {}

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy, EEE", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    StudyHistory(List<Properties> saved, Function<String, String> subjectName) {
        super(8);
        Map<String, String> names = new HashMap<>();
        List<Session> sessions = new ArrayList<>();
        for (Properties p : saved) {
            try {
                String start = p.getProperty("start", "");
                sessions.add(new Session(LocalDate.parse(p.getProperty("date", "")),
                    start.isEmpty() ? null : LocalTime.parse(start),
                    Long.parseLong(p.getProperty("seconds", "0")),
                    names.computeIfAbsent(p.getProperty("subject", ""), subjectName),
                    p.getProperty("description", "")));
            } catch (DateTimeParseException | NumberFormatException e) {
                System.err.println("Bad session skipped");
            }
        }
        sessions.sort(Comparator.comparing(Session::date)
            .thenComparing(s -> s.start() == null ? LocalTime.MIN : s.start()).reversed());

        TableView<Total> totals = table("No study sessions in this period.", 180);
        totals.getColumns().add(column("Subject", 300, Total::subject));
        totals.getColumns().add(column("Total time", 140, t -> duration(t.seconds())));
        totals.getColumns().add(column("Sessions", 100, t -> String.valueOf(t.count())));

        TableView<Session> history = table("No study sessions in this period.", 300);
        history.getColumns().add(column("Date", 150, s -> s.date().format(DATE)));
        history.getColumns().add(column("Started", 90, s -> s.start() == null ? "-" : s.start().format(TIME)));
        history.getColumns().add(column("Subject", 200, Session::subject));
        history.getColumns().add(column("Duration", 100, s -> duration(s.seconds())));
        history.getColumns().add(column("What you studied", 280, Session::note));

        ComboBox<String> period = new ComboBox<>();
        period.getItems().setAll("Today", "Last 7 days", "Last 30 days", "All time");
        period.setValue("Last 7 days");
        Runnable refresh = () -> {
            LocalDate from = switch (period.getValue()) {
                case "Today" -> LocalDate.now();
                case "Last 7 days" -> LocalDate.now().minusDays(6);
                case "Last 30 days" -> LocalDate.now().minusDays(29);
                default -> LocalDate.MIN;
            };
            List<Session> shown = sessions.stream().filter(s -> !s.date().isBefore(from)).toList();
            Map<String, Total> bySubject = new HashMap<>();
            for (Session s : shown)
                bySubject.merge(s.subject(), new Total(s.subject(), s.seconds(), 1),
                    (a, b) -> new Total(a.subject(), a.seconds() + b.seconds(), a.count() + b.count()));
            totals.getItems().setAll(bySubject.values().stream()
                .sorted(Comparator.comparingLong(Total::seconds).reversed()).toList());
            history.getItems().setAll(shown);
        };
        period.setOnAction(e -> refresh.run());
        refresh.run();
        getChildren().addAll(new Label("Show"), period, new Label("Time per subject"), totals,
            new Label("Study history"), history);
    }

    /** Length of a saved session; 0 if the file holds something that is not a number. */
    static long seconds(Properties session) {
        try { return Long.parseLong(session.getProperty("seconds", "0")); }
        catch (NumberFormatException e) { return 0; }
    }

    static String duration(long seconds) {
        if (seconds < 60) return seconds + " sec";
        long minutes = seconds / 60;
        return minutes < 60 ? minutes + " min" : minutes / 60 + " h " + minutes % 60 + " min";
    }

    private static <T> TableView<T> table(String empty, double height) {
        TableView<T> table = new TableView<>();
        table.setPlaceholder(new Label(empty));
        table.setPrefHeight(height);
        table.setMinHeight(height);
        return table;
    }

    // Columns are not sortable: text order would put "9 min" above "1 h".
    private static <T> TableColumn<T, String> column(String title, double width, Function<T, String> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(c -> new ReadOnlyStringWrapper(value.apply(c.getValue())));
        column.setPrefWidth(width);
        column.setSortable(false);
        return column;
    }
}
