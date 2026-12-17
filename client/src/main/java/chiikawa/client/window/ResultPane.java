package chiikawa.client.window;

import chiikawa.client.BattleLogText;
import chiikawa.client.ResultStatsText;
import chiikawa.common.model.Character;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.ResultStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/**
 * 1280×680 결과 화면 · 원정 기록장. 승리는 노을 축제, 패배는 밤하늘 야영 배경 위에
 * 종이 기록장을 펼쳐 통계 표·부문 1등·마지막 전투·최근 기록·다시 하기를 스크롤 없이 그린다.
 * 수치와 1등은 서버가 보낸 그대로 표시만 한다.
 * 좌우 페이지와 표 열은 고정폭이 아니라 기록장 폭에 비례해 나누므로 1100×590에서도 7열·3인 전투 상태가 모두 보인다.
 */
final class ResultPane implements GameWindow.Screen {
    private static final double W = 1280, H = 680;
    private static final double PORTRAIT = 40, MINI_PORTRAIT = 28;
    /** 반응형 배치: 오른쪽(마지막 전투) 몫과 최소폭, 왼쪽 최대폭, 표 이름 열 비율·범위. */
    static final double RIGHT_RATIO = 0.34, RIGHT_MIN = 330, LEFT_MAX = 780;
    static final double NAME_RATIO = 0.31, NAME_MIN = 176, NAME_MAX = 232, NUMBER_MAX = 84;
    /** 왼쪽 페이지 오른쪽 여백(24) + 표 줄 좌우 여백(12+12) + 표 테두리. */
    static final double TABLE_CHROME = 50;
    /** 숫자 열이 이보다 좁으면 1등 표시를 촘촘하게 줄인다. */
    static final double NARROW_NUMBER = 80;
    private static final double CONTENT_PAD_X = 56, JOURNAL_PAD_X = 46;
    private static final double STAMP = 84, STAMP_COMPACT = 70;
    private static final int NUMBER_COLUMNS = 6;
    /** 서버 통계 열 순서(ResultStatsText.HEADERS)에서 부문 1등이 표시되는 열. */
    private static final int DAMAGE_COLUMN = 1, SHIELD_COLUMN = 2, HEAL_COLUMN = 4;

    private final GameSession session;
    private final ImageCatalog images;
    private final StackPane root = new StackPane();
    private final ImageView background = new ImageView();
    private final Region scrim = new Region();
    private final Label outcome = new Label();
    private final Label tagline = new Label();
    private final HBox chips = new HBox(8);
    private final FlowPane path = new FlowPane(4, 4);
    private final Label stampTop = new Label();
    private final Label stampBottom = new Label();
    private final Label rematchStatus = new Label();
    private final Button rematch = new Button("다시 하기");
    private final VBox statsBox = new VBox(0);
    private final HBox awards = new HBox(10);
    private final VBox combatants = new VBox(6);
    private final VBox logLines = new VBox(6);
    private final VictoryPortraits portraits;
    private final Map<String, Node> portraitCache = new HashMap<>();
    private final VBox leftPage = new VBox(10);
    private final HBox spread = new HBox(0);
    private final StackPane stampBox = new StackPane();
    private final List<Region> nameCells = new ArrayList<>();
    private final List<Region> numberCells = new ArrayList<>();
    private final List<Label> nameLabels = new ArrayList<>();
    private double nameColumn = NAME_MAX, numberColumn = NUMBER_MAX;
    private boolean compact;
    private Boolean shownVictory;

    ResultPane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        this.images = images;
        portraits = new VictoryPortraits(images);
        root.getStyleClass().add("results-root");
        root.setMinSize(0, 0);

        background.setPreserveRatio(false);
        background.setSmooth(true);
        background.setManaged(false);
        scrim.getStyleClass().add("results-scrim");
        scrim.setMouseTransparent(true);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(root.widthProperty());
        clip.heightProperty().bind(root.heightProperty());
        root.setClip(clip);
        root.widthProperty().addListener(observable -> { fitBackground(); applyDensity(); });
        root.heightProperty().addListener(observable -> { fitBackground(); applyDensity(); });

        BorderPane content = new BorderPane();
        content.setTop(banner());
        content.setCenter(journal());
        content.setBottom(footer(requestLeave));
        BorderPane.setMargin(content.getCenter(), new Insets(10, 0, 10, 0));
        content.setPadding(new Insets(14, 28, 12, 28));
        root.getChildren().addAll(background, scrim, content);
        applyColumns(journalInner(W));
    }

    // ---------- 반응형 폭 계산 (순수 함수) ----------

    /** 기록장 안쪽 폭을 {왼쪽 페이지, 오른쪽 페이지}로 나눈다. 오른쪽은 3인 전투 상태가 들어갈 최소폭을 지킨다. */
    static double[] journalSplit(double inner) {
        double width = Math.max(0, inner);
        double right = Math.min(width, Math.max(RIGHT_MIN, width * RIGHT_RATIO));
        double left = Math.max(0, Math.min(LEFT_MAX, width - right));
        return new double[] {left, width - left};
    }

    /** 왼쪽 페이지 폭에서 표 {이름 열, 숫자 열 하나} 폭을 구한다. 7개 열이 항상 페이지 안에 들어간다. */
    static double[] tableColumns(double leftPage) {
        double cells = Math.max(0, leftPage - TABLE_CHROME);
        double name = Math.min(cells, Math.max(NAME_MIN, Math.min(NAME_MAX, cells * NAME_RATIO)));
        double number = Math.min(NUMBER_MAX, (cells - name) / NUMBER_COLUMNS);
        return new double[] {name, Math.max(0, number)};
    }

    /** 창 폭에서 기록장 안쪽 폭(바깥 여백과 기록장 여백 제외)을 어림한다. 배치 전 초기값에만 쓴다. */
    static double journalInner(double windowWidth) {
        return Math.max(0, windowWidth - CONTENT_PAD_X - JOURNAL_PAD_X);
    }

    // ---------- 배치 ----------

    private Node banner() {
        outcome.getStyleClass().add("results-title");
        outcome.setMinWidth(Region.USE_PREF_SIZE);
        tagline.getStyleClass().add("results-tagline");
        tagline.setTextOverrun(OverrunStyle.ELLIPSIS);
        tagline.setMinWidth(0);
        HBox titleLine = new HBox(14, outcome, tagline);
        titleLine.setAlignment(Pos.BASELINE_LEFT);

        chips.setAlignment(Pos.CENTER_LEFT);
        chips.setMinWidth(Region.USE_PREF_SIZE);
        Label pathTitle = new Label("지나온 길");
        pathTitle.getStyleClass().add("results-path-title");
        pathTitle.setMinWidth(Region.USE_PREF_SIZE);
        path.getStyleClass().add("results-path");
        path.setPrefWrapLength(620);
        path.setAlignment(Pos.CENTER_LEFT);
        path.setRowValignment(javafx.geometry.VPos.CENTER);
        HBox.setHgrow(path, Priority.ALWAYS);
        HBox pathLine = new HBox(8, pathTitle, path);
        pathLine.setAlignment(Pos.CENTER_LEFT);
        HBox meta = new HBox(16, chips, pathLine);
        meta.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(pathLine, Priority.ALWAYS);

        VBox text = new VBox(8, titleLine, meta);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);

        portraits.getStyleClass().add("results-celebration");
        HBox banner = new HBox(18, text, portraits, stamp());
        banner.setAlignment(Pos.CENTER_LEFT);
        banner.getStyleClass().add("results-banner");
        return banner;
    }

    private Node stamp() {
        stampTop.getStyleClass().add("results-stamp-top");
        stampBottom.getStyleClass().add("results-stamp-bottom");
        Region ring = new Region();
        ring.getStyleClass().add("results-stamp-ring");
        ring.setMouseTransparent(true);
        VBox words = new VBox(0, stampTop, stampBottom);
        words.setAlignment(Pos.CENTER);
        stampBox.getChildren().setAll(ring, words);
        stampBox.getStyleClass().add("results-stamp");
        fixSize(stampBox, STAMP);
        stampBox.setRotate(-9);
        return stampBox;
    }

    private Node journal() {
        Label statsTitle = sectionTitle("이번 판 통계");
        Label statsHint = new Label("부문 1등은 금박으로 표시");
        statsHint.getStyleClass().add("results-hint");
        HBox statsHead = new HBox(10, statsTitle, statsHint);
        statsHead.setAlignment(Pos.BASELINE_LEFT);
        statsBox.getStyleClass().add("results-table");
        awards.setAlignment(Pos.CENTER_LEFT);
        Label note = new Label("피해는 몬스터 HP 감소 · 준 보호막은 자신 포함 · 막음은 본인 보호막 · 회복은 카드 실제 회복");
        note.getStyleClass().add("results-note");
        note.setWrapText(true);
        note.setMinHeight(Region.USE_PREF_SIZE);
        statsBox.setMinWidth(0);
        awards.setMinWidth(0);
        leftPage.getChildren().setAll(statsHead, statsBox, awards, note);
        leftPage.getStyleClass().add("results-page-left");

        Label battleTitle = sectionTitle("마지막 전투");
        Label logTitle = sectionTitle("전투 기록 · 최근 3개");
        logTitle.getStyleClass().add("results-subsection");
        VBox right = new VBox(8, battleTitle, combatants, logTitle, logLines);
        right.getStyleClass().add("results-page-right");
        right.setMinWidth(0);
        HBox.setHgrow(right, Priority.ALWAYS);

        spread.getChildren().setAll(leftPage, right);
        spread.getStyleClass().add("results-journal");
        spread.setMinHeight(0);
        spread.setMinWidth(0);
        spread.widthProperty().addListener(observable -> {
            double inner = spread.getWidth() - spread.snappedLeftInset() - spread.snappedRightInset();
            if (inner > 0) applyColumns(inner);
        });
        return spread;
    }

    /** 기록장 폭에 맞춰 좌우 페이지와 표 열 폭을 다시 나눈다. 이미 그려진 표 칸도 바로 고친다. */
    private void applyColumns(double inner) {
        double left = journalSplit(inner)[0];
        leftPage.setMinWidth(left); leftPage.setPrefWidth(left); leftPage.setMaxWidth(left);
        double[] columns = tableColumns(left);
        if (columns[0] == nameColumn && columns[1] == numberColumn) return;
        nameColumn = columns[0];
        numberColumn = columns[1];
        nameCells.forEach(cell -> fixWidth(cell, nameColumn));
        numberCells.forEach(cell -> fixWidth(cell, numberColumn));
        nameLabels.forEach(label -> label.setMaxWidth(nameLabelWidth()));
        markNarrow();
    }

    private double nameLabelWidth() { return Math.max(0, nameColumn - PORTRAIT - 12); }

    private void markNarrow() {
        statsBox.getStyleClass().remove("results-table-narrow");
        if (numberColumn < NARROW_NUMBER) statsBox.getStyleClass().add("results-table-narrow");
    }

    /** 낮거나 좁은 창(예: 1100×590)에서는 여백·글자·도장을 한 단계 줄여 스크롤 없이 담는다. */
    private void applyDensity() {
        double width = root.getWidth(), height = root.getHeight();
        if (width <= 0 || height <= 0) return;
        boolean dense = width < 1200 || height < 650;
        if (dense == compact) return;
        compact = dense;
        root.getStyleClass().remove("results-compact");
        if (dense) root.getStyleClass().add("results-compact");
        fixSize(stampBox, dense ? STAMP_COMPACT : STAMP);
    }

    private Node footer(Runnable requestLeave) {
        Button leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        rematch.getStyleClass().addAll("primary-button", "results-rematch");
        leave.setOnAction(event -> requestLeave.run());
        rematch.setOnAction(event -> session.rematch());
        rematch.setAccessibleText("다시 하기 · 모두 동의하면 로비로 돌아갑니다");
        rematch.setMinWidth(Region.USE_PREF_SIZE);
        leave.setMinWidth(Region.USE_PREF_SIZE);

        Region dot = new Region();
        dot.getStyleClass().add("results-status-dot");
        rematchStatus.getStyleClass().add("results-status");
        rematchStatus.setTextOverrun(OverrunStyle.ELLIPSIS);
        rematchStatus.setMinWidth(0);
        HBox status = new HBox(8, dot, rematchStatus);
        status.setAlignment(Pos.CENTER_LEFT);
        status.getStyleClass().add("results-status-box");
        status.setMinWidth(0);
        status.setMaxWidth(Region.USE_PREF_SIZE);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(12, status, spacer, rematch, leave);
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    @Override public Node node() { return root; }

    // ---------- 갱신 ----------

    @Override public void refresh() {
        rematch.setDisable(!session.canRematch());
        rematchStatus.setText(session.rematchPending() ? "다시 하기 요청을 확인하는 중입니다"
                : !session.rematchWaiting().isEmpty() ? "다시 하기 대기: " + String.join(", ", session.rematchWaiting())
                : "모두 다시 하기를 누르면 연결을 유지한 채 로비로 돌아갑니다");
        rematchStatus.setTooltip(new Tooltip(rematchStatus.getText()));

        var run = session.run();
        boolean victory = run.phase().orElse(null) == RunPhase.VICTORY;
        applyOutcome(victory);
        portraits.refresh(session, victory);
        outcome.setText(victory ? "최종 승리!" : run.floor() + "층에서 패배");
        tagline.setText(victory ? "모두 함께 마지막 층을 넘었어요. 오늘은 축제!"
                : "모닥불 곁에서 숨을 고르고, 다음 원정을 준비해요");
        stampTop.setText("원정");
        stampBottom.setText(victory ? "완수" : "중단");

        chips.getChildren().setAll(
                chip("총 " + run.totalRounds() + "라운드", "results-chip-round"),
                chip(victory ? run.floor() + "층 돌파" : run.floor() + "층에서 멈춤", "results-chip-floor"));
        refreshPath(run.path());

        var battle = session.battle();
        Map<String, Character> characters = new HashMap<>();
        for (var player : battle.players()) characters.put(player.nickname(), player.character());

        statsBox.getChildren().clear();
        awards.getChildren().clear();
        nameCells.clear(); numberCells.clear(); nameLabels.clear();
        markNarrow();
        run.stats().ifPresentOrElse(stats -> refreshStats(stats, characters), () -> {
            Label waiting = new Label("통계를 기다리고 있습니다");
            waiting.getStyleClass().add("results-empty");
            statsBox.getChildren().add(waiting);
        });

        var monster = battle.monster();
        combatants.getChildren().clear();
        if (monster != null) combatants.getChildren().add(monsterLine(monster.name(), monster.hp(), monster.maxHp()));
        for (var player : battle.players()) {
            combatants.getChildren().add(playerLine(player.nickname(), player.character(),
                    player.hp(), player.maxHp(), player.state()));
        }
        logLines.getChildren().clear();
        var logs = battle.logs();
        for (var log : logs.subList(Math.max(0, logs.size() - 3), logs.size())) {
            logLines.getChildren().add(logLine(BattleLogText.format(log, monster == null ? null : monster.name())));
        }
        if (logs.isEmpty()) {
            Label none = new Label("남은 기록이 없습니다");
            none.getStyleClass().add("results-empty");
            logLines.getChildren().add(none);
        }
    }

    private void applyOutcome(boolean victory) {
        if (shownVictory != null && shownVictory == victory) return;
        shownVictory = victory;
        root.getStyleClass().removeAll("results-victory", "results-defeat");
        root.getStyleClass().add(victory ? "results-victory" : "results-defeat");
        Image image = images.image(victory ? "backgrounds/victory.jpg" : "backgrounds/defeat.jpg").orElse(null);
        background.setImage(image);
        background.setVisible(image != null);
        fitBackground();
    }

    /** 배경을 비율을 지키며 화면을 가득 채우도록 가운데를 잘라 쓴다. */
    private void fitBackground() {
        double width = root.getWidth() > 0 ? root.getWidth() : W;
        double height = root.getHeight() > 0 ? root.getHeight() : H;
        background.setFitWidth(width);
        background.setFitHeight(height);
        background.resizeRelocate(0, 0, width, height);
        Image image = background.getImage();
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) return;
        double target = width / height, source = image.getWidth() / image.getHeight();
        double vw = image.getWidth(), vh = image.getHeight();
        if (source > target) vw = vh * target; else vh = vw / target;
        background.setViewport(new Rectangle2D((image.getWidth() - vw) / 2, (image.getHeight() - vh) / 2, vw, vh));
    }

    private void refreshPath(List<String> steps) {
        path.getChildren().clear();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) {
                Region arrow = new Region();
                arrow.getStyleClass().add("results-step-arrow");
                path.getChildren().add(arrow);
            }
            Label step = new Label(steps.get(i));
            step.getStyleClass().add("results-step");
            if (i == steps.size() - 1) step.getStyleClass().add("results-step-last");
            step.setMinWidth(Region.USE_PREF_SIZE);
            path.getChildren().add(step);
        }
        if (steps.isEmpty()) {
            Label none = new Label("기록 없음");
            none.getStyleClass().add("results-step");
            path.getChildren().add(none);
        }
        Tooltip.install(path, new Tooltip(String.join(", ", steps)));
    }

    private void refreshStats(ResultStats stats, Map<String, Character> characters) {
        HBox head = new HBox();
        head.getStyleClass().add("results-row-head");
        for (int column = 0; column < ResultStatsText.HEADERS.size(); column++) {
            Label cell = new Label(ResultStatsText.HEADERS.get(column));
            cell.getStyleClass().add("results-head-cell");
            cell.setTextOverrun(OverrunStyle.CLIP);
            (column == 0 ? nameCells : numberCells).add(cell);
            fixWidth(cell, column == 0 ? nameColumn : numberColumn);
            cell.setAlignment(column == 0 ? Pos.CENTER_LEFT : Pos.CENTER);
            head.getChildren().add(cell);
        }
        statsBox.getChildren().add(head);

        for (int i = 0; i < stats.players().size(); i++) {
            int seat = i + 1;
            var row = stats.players().get(i);
            List<String> cells = ResultStatsText.cells(row);
            HBox line = new HBox();
            line.setAlignment(Pos.CENTER_LEFT);
            line.getStyleClass().add("results-row");
            if (i % 2 == 1) line.getStyleClass().add("results-row-alt");
            if (row.left()) line.getStyleClass().add("results-row-left");
            boolean leader = stats.damageLeader() == seat || stats.shieldLeader() == seat || stats.healLeader() == seat;
            if (leader) line.getStyleClass().add("results-row-leader");

            line.getChildren().add(nameCell(row.nickname(), cells.get(0), characters.get(row.nickname()), row.left()));
            for (int column = 1; column < cells.size(); column++) {
                boolean first = (column == DAMAGE_COLUMN && stats.damageLeader() == seat)
                        || (column == SHIELD_COLUMN && stats.shieldLeader() == seat)
                        || (column == HEAL_COLUMN && stats.healLeader() == seat);
                line.getChildren().add(numberCell(cells.get(column), first, ResultStatsText.HEADERS.get(column)));
            }
            statsBox.getChildren().add(line);
        }

        award(stats, stats.damageLeader(), "가장 많은 피해", "results-award-damage", characters);
        award(stats, stats.shieldLeader(), "가장 잘 지킴", "results-award-shield", characters);
        award(stats, stats.healLeader(), "가장 많이 회복", "results-award-heal", characters);
        if (awards.getChildren().isEmpty()) {
            Label none = new Label("이번 판은 부문 1등이 없습니다");
            none.getStyleClass().add("results-empty");
            awards.getChildren().add(none);
        }
    }

    private Node nameCell(String nickname, String shown, Character character, boolean left) {
        Label name = new Label(shown);
        name.getStyleClass().add("results-name");
        name.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        name.setMinWidth(0);
        name.setMaxWidth(nameLabelWidth());
        name.setTooltip(new Tooltip(shown));
        nameLabels.add(name);
        HBox cell = new HBox(10, portrait("table", nickname, character, PORTRAIT, left), name);
        cell.setAlignment(Pos.CENTER_LEFT);
        nameCells.add(cell);
        fixWidth(cell, nameColumn);
        return cell;
    }

    private Node numberCell(String value, boolean first, String header) {
        Label number = new Label(value);
        number.getStyleClass().add("results-number");
        number.setMinWidth(Region.USE_PREF_SIZE);
        HBox cell = new HBox(2, number);
        cell.setAlignment(Pos.CENTER);
        if (first) {
            number.getStyleClass().add("results-number-first");
            Label tag = new Label("1등");
            tag.getStyleClass().add("results-first-tag");
            tag.setMinWidth(Region.USE_PREF_SIZE);
            cell.getChildren().add(tag);
            Tooltip.install(cell, new Tooltip(header + " 1등 · " + value));
        } else {
            Tooltip.install(cell, new Tooltip(header + " · " + value));
        }
        numberCells.add(cell);
        fixWidth(cell, numberColumn);
        return cell;
    }

    private void award(ResultStats stats, int seat, String title, String style, Map<String, Character> characters) {
        if (seat <= 0 || seat > stats.players().size()) return;
        String nickname = stats.players().get(seat - 1).nickname();
        Region medal = new Region();
        medal.getStyleClass().add("results-award-medal");
        Label rank = new Label("1");
        rank.getStyleClass().add("results-award-rank");
        StackPane badge = new StackPane(medal, rank);
        badge.setMinSize(30, 30); badge.setPrefSize(30, 30); badge.setMaxSize(30, 30);

        Label caption = new Label(title);
        caption.getStyleClass().add("results-award-title");
        Label name = new Label(nickname);
        name.getStyleClass().add("results-award-name");
        name.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        VBox words = new VBox(1, caption, name);
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        HBox card = new HBox(8, badge, words, portrait(style, nickname, characters.get(nickname), MINI_PORTRAIT, false));
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().addAll("results-award", style);
        Tooltip.install(card, new Tooltip(title + ": " + nickname));
        // 세 장이 왼쪽 페이지 폭을 똑같이 나눠 쓴다(최대 238). 좁아져도 표 밖으로 밀려나지 않는다.
        card.setMinWidth(0); card.setPrefWidth(238); card.setMaxWidth(238);
        HBox.setHgrow(card, Priority.ALWAYS);
        awards.getChildren().add(card);
    }

    private Node monsterLine(String name, int hp, int maxHp) {
        Label title = new Label(name);
        title.getStyleClass().add("results-monster-name");
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        Label value = new Label("HP " + hp + " / " + maxHp);
        value.getStyleClass().add("results-hp-text");
        value.setMinWidth(Region.USE_PREF_SIZE);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(8, title, spacer, value);
        top.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(5, top, hpBar(hp, maxHp, "results-hp-monster"));
        box.getStyleClass().add("results-monster");
        Tooltip.install(box, new Tooltip(name + " · HP " + hp + " / " + maxHp));
        return box;
    }

    private Node playerLine(String nickname, Character character, int hp, int maxHp, String state) {
        String stateText = switch (state) { case "LEFT" -> "나감"; case "DOWN" -> "쓰러짐"; default -> "생존"; };
        Label name = new Label(nickname);
        name.getStyleClass().add("results-player-name");
        name.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        // 동료 이름 7글자는 온전히: 이름 몫을 먼저 잡고 기력 막대가 남은 폭을 채운다.
        name.setMinWidth(0);
        name.setPrefWidth(112);
        name.setMaxWidth(118);
        Region bar = hpBar(hp, maxHp, "results-hp-player");
        bar.setPrefWidth(40);
        bar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bar, Priority.ALWAYS);
        Label value = new Label(hp + "/" + maxHp);
        value.getStyleClass().add("results-hp-text");
        value.setMinWidth(Region.USE_PREF_SIZE);
        Label pill = new Label(stateText);
        pill.getStyleClass().addAll("results-state", switch (state) {
            case "LEFT" -> "results-state-left"; case "DOWN" -> "results-state-down"; default -> "results-state-alive"; });
        pill.setMinWidth(Region.USE_PREF_SIZE);
        HBox line = new HBox(6, portrait("battle", nickname, character, MINI_PORTRAIT, "LEFT".equals(state)), name, bar, value, pill);
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("results-player");
        Tooltip.install(line, new Tooltip(nickname + " · HP " + hp + " / " + maxHp + " · " + stateText));
        return line;
    }

    private static Region hpBar(int hp, int maxHp, String style) {
        double ratio = maxHp <= 0 ? 0 : Math.max(0, Math.min(1, hp / (double) maxHp));
        Region fill = new Region();
        fill.getStyleClass().addAll("results-hp-fill", style);
        StackPane track = new StackPane(fill) {
            @Override protected void layoutChildren() {
                double inset = 2;
                double width = Math.max(0, (getWidth() - inset * 2) * ratio);
                fill.resizeRelocate(inset, inset, width, Math.max(0, getHeight() - inset * 2));
            }
        };
        track.getStyleClass().add("results-hp-track");
        track.setMinSize(40, 12); track.setPrefSize(160, 12); track.setMaxHeight(12);
        fill.setManaged(false);
        fill.setVisible(ratio > 0);
        return track;
    }

    private static Node logLine(String text) {
        Region mark = new Region();
        mark.getStyleClass().add("results-log-mark");
        Label label = new Label(text);
        label.getStyleClass().add("results-log");
        label.setWrapText(true);
        label.setMinWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setMaxHeight(44);
        label.setTooltip(new Tooltip(text));
        HBox.setHgrow(label, Priority.ALWAYS);
        HBox line = new HBox(8, mark, label);
        line.setAlignment(Pos.TOP_LEFT);
        line.getStyleClass().add("results-log-line");
        return line;
    }

    /** 초상화 테두리 안의 캐릭터 그림. 같은 크기·닉네임이면 다시 그리지 않는다. */
    private Node portrait(String slot, String nickname, Character character, double size, boolean faded) {
        String key = slot + ":" + size + ":" + nickname + ":" + character;
        Node picture = portraitCache.computeIfAbsent(key, k -> character == null ? initial(nickname, size)
                : images.character(character, size - 6));
        StackPane frame = new StackPane(picture);
        frame.getStyleClass().add(size >= PORTRAIT ? "results-portrait" : "results-portrait-small");
        if (faded) frame.getStyleClass().add("results-portrait-faded");
        frame.setMinSize(size, size); frame.setPrefSize(size, size); frame.setMaxSize(size, size);
        return frame;
    }

    private static Node initial(String nickname, double size) {
        Label letter = new Label(nickname == null || nickname.isEmpty() ? "?" : nickname.substring(0, 1));
        letter.getStyleClass().add("results-portrait-initial");
        letter.setStyle("-fx-font-size: " + Math.round(size * 0.42) + "px;");
        return letter;
    }

    private static Label chip(String text, String style) {
        Label chip = new Label(text);
        chip.getStyleClass().addAll("results-chip", style);
        chip.setMinWidth(Region.USE_PREF_SIZE);
        return chip;
    }

    private static Label sectionTitle(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("results-section");
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    private static void fixWidth(Region region, double width) {
        region.setMinWidth(width); region.setPrefWidth(width); region.setMaxWidth(width);
    }

    private static void fixSize(Region region, double size) {
        region.setMinSize(size, size); region.setPrefSize(size, size); region.setMaxSize(size, size);
    }
}
