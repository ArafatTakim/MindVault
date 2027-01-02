package mindvault.view;

import mindvault.repository.Store;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.*;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;

/** The countdown on the Timer tab. Study time is saved as a session; breaks are not. */
class StudyTimer extends VBox {
    private static final long MAX_SECONDS = 180 * 60;
    private static final String TYPABLE = "\\d{0,3}(:\\d{0,2})?";
    private static final Pattern TIME = Pattern.compile("(\\d{0,3})(?::(\\d{0,2}))?");

    private final Store store;
    private final ComboBox<String> subject;
    private final Consumer<String> notify;
    private final Runnable saved;

    private final ToggleButton study = new ToggleButton("Study time"), rest = new ToggleButton("Break");
    private final TextField clock = new TextField(), note = new TextField();
    private final Button start = new Button("START");
    private final Label todayTime = new Label(), todayCount = new Label();
    private final Timeline ticker = new Timeline(new KeyFrame(javafx.util.Duration.millis(200), e -> tick()));

    private long studySeconds = 25 * 60, breakSeconds = 5 * 60;
    private Instant started; // null while the timer is stopped

    StudyTimer(Store store, ComboBox<String> subject, Consumer<String> notify, Runnable saved) {
        super(10);
        this.store = store; this.subject = subject; this.notify = notify; this.saved = saved;
        getStyleClass().add("study-timer");
        setAlignment(Pos.TOP_CENTER);

        ToggleGroup modes = new ToggleGroup();
        for (ToggleButton mode : List.of(study, rest)) {
            mode.setToggleGroup(modes);
            mode.getStyleClass().add("timer-mode");
        }
        study.setSelected(true);
        // Clicking the selected mode again must not leave both unselected.
        modes.selectedToggleProperty().addListener((o, before, after) -> {
            if (after == null) before.setSelected(true);
            else showTime(length());
        });

        clock.getStyleClass().add("timer-clock");
        clock.setAlignment(Pos.CENTER);
        clock.setTooltip(new Tooltip("Type a time, such as 45 or 12:30"));
        clock.setTextFormatter(new TextFormatter<>(change -> change.getControlNewText().matches(TYPABLE) ? change : null));
        clock.focusedProperty().addListener((o, was, focused) -> {
            if (started != null) return;
            if (focused) Platform.runLater(clock::selectAll); else applyTypedTime();
        });
        clock.setOnAction(e -> requestFocus());
        clock.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) { showTime(length()); requestFocus(); }
        });
        showTime(length());

        start.getStyleClass().add("timer-start");
        start.setOnAction(e -> { if (started == null) startTimer(); else finish(); });
        ticker.setCycleCount(Animation.INDEFINITE);

        HBox modeRow = new HBox(6, study, rest);
        modeRow.setAlignment(Pos.CENTER);
        VBox card = new VBox(4, modeRow, clock, start);
        card.getStyleClass().add("timer-card");
        card.setAlignment(Pos.CENTER);
        card.setMaxWidth(600);

        VBox today = new VBox(2, text("Today's study time", "timer-caption"), todayTime, todayCount);
        today.setAlignment(Pos.CENTER);
        todayTime.getStyleClass().addAll("timer-text", "timer-today");
        todayCount.getStyleClass().addAll("timer-text", "timer-caption");

        Region line = new Region();
        line.getStyleClass().add("timer-line");
        subject.getStyleClass().add("timer-subject");
        subject.setMaxWidth(Double.MAX_VALUE);
        note.getStyleClass().add("timer-note");
        note.setPromptText("What are you working on?");
        VBox details = new VBox(8, text("Subject", "timer-heading"), line, subject, note);
        details.setMaxWidth(600);

        getChildren().addAll(card, today, details);
        // A click on empty space ends typing in the clock.
        setOnMousePressed(e -> { if (e.getTarget() == this || e.getTarget() == card) requestFocus(); });
    }

    /** Recounts today's saved study time. */
    void refresh() {
        String date = LocalDate.now().toString();
        List<Properties> sessions = store.all("sessions").stream().filter(s -> date.equals(s.getProperty("date"))).toList();
        long total = sessions.stream().mapToLong(StudyHistory::seconds).sum();
        todayTime.setText(total == 0 ? "0 min" : StudyHistory.duration(total));
        todayCount.setText(sessions.size() + (sessions.size() == 1 ? " session" : " sessions"));
    }

    private static Label text(String s, String style) {
        Label label = new Label(s);
        label.getStyleClass().addAll("timer-text", style);
        return label;
    }

    private long length() { return rest.isSelected() ? breakSeconds : studySeconds; }

    private void showTime(long seconds) { clock.setText(String.format("%02d:%02d", seconds / 60, seconds % 60)); }

    /** "45" means 45 minutes and "12:30" means 12 minutes 30 seconds. Empty or zero keeps the old time. */
    private void applyTypedTime() {
        Matcher m = TIME.matcher(clock.getText());
        if (m.matches()) {
            long typed = number(m.group(1)) * 60 + number(m.group(2));
            if (typed > MAX_SECONDS) notify.accept("The longest timer is 180 minutes.");
            if (typed > 0) {
                if (rest.isSelected()) breakSeconds = Math.min(typed, MAX_SECONDS);
                else studySeconds = Math.min(typed, MAX_SECONDS);
            }
        }
        showTime(length());
    }

    private static long number(String digits) { return digits == null || digits.isEmpty() ? 0 : Long.parseLong(digits); }

    private void startTimer() {
        notify.accept("");
        applyTypedTime();
        if (clock.isFocused()) requestFocus();
        started = Instant.now();
        setRunning(true);
        ticker.play();
    }

    private void tick() {
        long elapsed = Duration.between(started, Instant.now()).getSeconds();
        if (elapsed >= length()) finish();
        else showTime(length() - elapsed);
    }

    /** Runs when the countdown reaches zero or the user stops it. */
    private void finish() {
        ticker.stop();
        long elapsed = Duration.between(started, Instant.now()).getSeconds();
        boolean completed = elapsed >= length();
        // Capped, so time spent asleep after the countdown ended is not counted.
        long seconds = Math.min(elapsed, length());
        LocalDateTime begin = LocalDateTime.ofInstant(started, ZoneId.systemDefault());
        started = null;
        setRunning(false);
        showTime(length());
        if (rest.isSelected()) {
            notify.accept(completed ? "Break finished." : "Break stopped.");
            return;
        }
        Properties p = new Properties();
        p.setProperty("date", begin.toLocalDate().toString());
        p.setProperty("start", begin.toLocalTime().withNano(0).toString());
        p.setProperty("seconds", "" + seconds);
        p.setProperty("subject", subject.getValue() == null ? "" : subject.getValue());
        p.setProperty("description", note.getText());
        try {
            store.save("sessions", p);
        } catch (IOException e) {
            notify.accept("File operation failed: " + e.getMessage());
            return;
        }
        note.clear();
        refresh();
        saved.run();
        notify.accept(completed ? "Study time saved. Time for a break." : "Study time saved.");
    }

    private void setRunning(boolean running) {
        start.setText(!running ? "START" : rest.isSelected() ? "STOP" : "STOP & SAVE");
        study.setDisable(running && !study.isSelected());
        rest.setDisable(running && !rest.isSelected());
        clock.setEditable(!running);
        clock.setMouseTransparent(running);
        clock.setFocusTraversable(!running);
    }
}
