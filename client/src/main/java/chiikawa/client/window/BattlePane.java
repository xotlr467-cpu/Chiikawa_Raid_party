package chiikawa.client.window;
import chiikawa.common.model.RunRegion;

import chiikawa.common.protocol.BattleEntries;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Ellipse;
import javafx.util.Duration;

/**
 * 전투 화면. 왼쪽에 우리 편이 함께 서고 오른쪽에 몬스터가 서며, 아래에 손패를 펼친다.
 * HP 막대 옆의 파란 막대가 보호막이다. 전투 기록은 버튼으로 열고 닫으며, 다시 누를 때까지 열린 채로 둔다.
 * Server state rendered on the FX thread; timers only update the countdown display.
 */
public final class BattlePane extends BorderPane implements GameWindow.Screen {
    static final double PLAYER_IMAGE = 130;
    static final double MONSTER_IMAGE = 190;
    static final double PLAYER_GAUGE = 120;
    static final double MONSTER_GAUGE = 220;
    /** 보호막 막대는 HP 막대 길이의 이 비율까지만 늘어난다. */
    static final double SHIELD_MAX_RATIO = 0.6;
    /** 보호막 1당 막대 길이와 가장 짧은 길이. */
    static final double SHIELD_PER_POINT = 5;
    static final double SHIELD_MIN = 34;
    /** 모두 공격 예고 표시를 칸 위 끝에서 올리는 거리와, 대상 표 위로 더 올릴 수 있는 가장 큰 거리. */
    static final double WARNING_RAISE = 8;
    static final double WARNING_LIFT_MAX = 48;

    private final GameSession session;
    private final ImageCatalog images;
    private final ImageView landscape = new ImageView();
    private int landscapeFloor = -1;
    private final Label heading = new Label();
    private final Label clock = new Label();
    /** 머리줄 아래의 차례 순서(살아 있는 사람 → 몬스터). */
    private final HBox turnOrder = new HBox(4);
    private final HBox party = new HBox(6);
    private final StackPane foe = new StackPane();
    private final javafx.scene.layout.Pane comboLayer = new javafx.scene.layout.Pane();
    private BattleSpeed speed = BattleSpeed.NORMAL;
    private final Button speedButton = new Button();
    private final Button endTurn = new Button("턴 종료");
    private final ToggleButton logToggle = new ToggleButton("전투 기록");
    private final ListView<String> logs = new ListView<>();
    private final VBox history;
    private final HandPane hand;
    private final EffectLayer effects = new EffectLayer();
    private final Map<String, StackPane> targets = new HashMap<>();
    private final Map<String, Double> displayedHp = new HashMap<>();
    private final Map<String, CharacterSprite> sprites = new HashMap<>();
    /** 이름별 그림(움직이는 그림 또는 그림이 없을 때의 대신 그림). 다가가기 연출의 기준 자리다. */
    private final Map<String, Node> pictures = new HashMap<>();
    /** 지금 상대에게 다가갔다 돌아오는 그림과 그 공격자 이름. */
    private final Map<Node, Lunge> lunges = new IdentityHashMap<>();
    private CharacterSprite monsterSprite;
    /** 몬스터 종류를 모를 때의 정지 그림. 다시 그려도 같은 그림을 써서 다가가던 움직임이 끊기지 않는다. */
    private Node legacyMonster;
    private String legacyName;
    /** 마지막 다가가기가 끝나면 한 번 부를 일(전투가 끝나 다음 화면으로 넘어가기). */
    private Runnable afterApproaches;
    private chiikawa.common.model.MonsterKind spriteKind;
    private final Timeline countdown;
    private Timeline hpAnimation;
    private List<String> shownLogs = List.of();
    /** 지난번에 그린 대상 고르기. 새로 열렸는지·닫혔는지 보고 초점을 옮긴다. */
    private TargetSelection shownSelection;
    /** 아군 칸의 userData 앞머리. 다시 그린 뒤 같은 칸에 초점을 돌려 줄 때 쓴다. */
    static final String TARGET_KEY = "target:";

    public BattlePane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        this.images = images;
        hand = new HandPane(session, images);
        setPadding(new Insets(10, 12, 6, 12));
        heading.getStyleClass().add("battle-heading");
        heading.setWrapText(true);
        var leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        leave.setOnAction(event -> requestLeave.run());
        endTurn.getStyleClass().add("primary-button");
        endTurn.setOnAction(event -> session.endTurn());
        logToggle.setAccessibleText("전투 기록 보기");
        logToggle.selectedProperty().addListener((observable, was, open) -> showHistory(open));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        speedButton.setId("battle-speed");
        speedButton.setMinWidth(90);
        speedButton.setOnAction(event -> setSpeed(speed.next()));
        setSpeed(speed);
        var toolbar = new HBox(10, heading, spacer, clock, speedButton, logToggle, endTurn, leave);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(0, 0, 1, 0));
        turnOrder.getStyleClass().add("turn-order");
        turnOrder.setAlignment(Pos.CENTER_LEFT);
        turnOrder.setPadding(new Insets(0, 0, 3, 0));
        turnOrder.setFocusTraversable(false);
        setTop(new VBox(toolbar, turnOrder));

        party.setAlignment(Pos.BOTTOM_LEFT);
        foe.setAlignment(Pos.BOTTOM_CENTER);
        var middle = new Region();
        HBox.setHgrow(middle, Priority.ALWAYS);
        var stage = new HBox(20, party, middle, foe);
        stage.setAlignment(Pos.BOTTOM_CENTER);
        stage.setPadding(new Insets(6, 40, 6, 40));
        stage.getStyleClass().add("battle-stage");
        landscape.setManaged(false);
        landscape.setMouseTransparent(true);
        landscape.setPreserveRatio(true);
        comboLayer.setMouseTransparent(true);
        var arena = new StackPane(landscape, stage, comboLayer);
        var bounds = new javafx.scene.shape.Rectangle();
        bounds.widthProperty().bind(arena.widthProperty());
        bounds.heightProperty().bind(arena.heightProperty());
        bounds.setArcWidth(28);
        bounds.setArcHeight(28);
        arena.setClip(bounds);
        arena.widthProperty().addListener(observable -> fitBackground(arena));
        arena.heightProperty().addListener(observable -> fitBackground(arena));
        landscape.imageProperty().addListener(observable -> fitBackground(arena));
        setCenter(arena);

        logs.setPrefWidth(300);
        VBox.setVgrow(logs, Priority.ALWAYS);
        var historyTitle = new Label("전투 기록 · 최근 10줄");
        historyTitle.getStyleClass().add("side-title");
        history = new VBox(6, historyTitle, logs);
        history.setPadding(new Insets(0, 0, 0, 10));
        setBottom(hand);
        // 대상을 고르는 동안: Esc는 취소, 숫자키는 P 번호의 아군을 고른다. 고를 수 없는 번호는 무시한다.
        addEventHandler(KeyEvent.KEY_PRESSED, this::targetKey);
        countdown = new Timeline(new KeyFrame(Duration.millis(250), event -> refreshClock()));
        countdown.setCycleCount(Timeline.INDEFINITE);
        sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene == null) {
                countdown.stop();
                effects.clear();
                effects.clearCombos();
                if (hpAnimation != null) hpAnimation.stop();
                displayedHp.clear();
                stopApproaches();
                sprites.values().forEach(CharacterSprite::idle);
                if (monsterSprite != null) monsterSprite.idle();
            } else countdown.play();
        });
    }

    @Override public Node node() { return this; }

    /** 기록 창은 버튼을 다시 누를 때까지 열린 채로 둔다. 화면을 다시 그려도 바뀌지 않는다. */
    private void showHistory(boolean open) {
        setRight(open ? history : null);
        logToggle.setText(open ? "전투 기록 닫기" : "전투 기록");
    }

    @Override public void refresh() {
        refreshBackground();
        var battle = session.battle();
        String focused = focusKey();
        var owner = getScene() == null ? null : getScene().getFocusOwner();
        boolean keyboard = owner != null && owner.isFocusVisible();
        var selection = session.targetSelection().orElse(null);
        String effect = selection == null ? "" : battle.hand().stream()
                .filter(card -> card.id().equals(selection.cardId())).findFirst()
                .map(card -> CardChoice.from(card, battle).description())
                .orElse("");
        String location = session.run().mapNode(session.run().node()).map(node -> RunRegion.at(session.run().floor()).title() + " " + session.run().floor() + "층 · "
                + switch (node.kind()) {
                    case MID_BOSS -> "중간보스";
                    case FINAL_BOSS -> "최종보스";
                    default -> "일반";
                } + " · " + (battle.monster() == null ? "" : battle.monster().name()) + " · ").orElse("");
        // 누구 차례인지는 아래 차례 순서 줄이 보여 준다.
        heading.setText(location + "라운드 " + battle.round() + (session.canAct() ? " · 내 차례!" : ""));
        heading.getStyleClass().remove("my-turn-text");
        if (session.canAct()) heading.getStyleClass().add("my-turn-text");
        refreshClock();
        endTurn.setDisable(!session.canAct());
        effects.clear();
        if (hpAnimation != null) hpAnimation.stop();
        hpAnimation = new Timeline();
        targets.clear();
        pictures.clear();
        party.getChildren().clear();
        foe.getChildren().clear();

        int order = 0;
        for (var player : battle.players()) {
            order += 1;
            boolean acting = player.nickname().equals(battle.turn());
            String state = switch (player.state()) {
                case "DOWN" -> " · 쓰러짐";
                case "LEFT" -> " · 연결 끊김";
                default -> "";
            };
            var name = new Label("P" + order + " " + player.nickname() + state);
            name.getStyleClass().add(acting ? "fighter-name-acting" : "fighter-name");
            var energy = new Label("기력 " + player.energy());
            energy.getStyleClass().add("energy-pill");
            var line = new HBox(6, energy, buff(player.buff()));
            if ("DOWN".equals(player.state()) && battle.rescueAvailable()) {
                var revive = new Button("부활 · 기력 " + chiikawa.common.protocol.Message.RESCUE_COST);
                revive.setId("rescue-" + order);
                revive.setAccessibleText(player.nickname() + " 부활 · 기력 2 · 팀 1회");
                revive.setTooltip(new javafx.scene.control.Tooltip("한 판에 팀 1회 · 최대 HP의 30%로 부활"));
                revive.setDisable(!session.canRescue(player.nickname()));
                revive.setOnAction(event -> session.rescue(player.nickname()));
                line.getChildren().setAll(revive);
            }
            line.setAlignment(Pos.CENTER);
            var sprite = sprites.compute(player.nickname(), (nickname, existing) ->
                    existing != null && existing.character() == player.character() ? existing
                            : images.sprite(player.character(), PLAYER_IMAGE));
            sprite.setRate(speed.rate());
            sprite.setActive("ALIVE".equals(player.state()));
            sprite.setOpacity("ALIVE".equals(player.state()) ? 1 : 0.4);
            pictures.put(player.nickname(), sprite);
            var body = new VBox(3, standing(sprite, acting, 110),
                    name, gauge(player.nickname(), player.hp(), player.maxHp(), player.shield(), PLAYER_GAUGE), line,
                    small("손패 " + player.handSize() + " · 덱 " + player.deckSize() + " · 버림 " + player.discardSize()));
            body.setAlignment(Pos.BOTTOM_CENTER);
            var spot = fighter(player.nickname(), body);
            markTarget(spot, player, order, selection, effect);
            party.getChildren().add(spot);
        }

        var monster = battle.monster();
        if (monster != null) {
            if (battle.monsterKind() != null && (monsterSprite == null || spriteKind != battle.monsterKind())) {
                spriteKind = battle.monsterKind();
                monsterSprite = images.monsterSprite(spriteKind, monster.name(), MONSTER_IMAGE);
                monsterSprite.setRate(speed.rate());
            }
            if (monsterSprite != null) monsterSprite.setActive(monster.hp() > 0);
            if (battle.monsterKind() == null && (legacyMonster == null || !monster.name().equals(legacyName))) {
                legacyName = monster.name();
                legacyMonster = images.monster(monster.name(), MONSTER_IMAGE);
            }
            var picture = battle.monsterKind() == null ? legacyMonster : monsterSprite;
            pictures.put(BattleEntries.MONSTER_TARGET, picture);
            var intent = intentLabel(BattleReadout.intent(battle).orElse(null));
            var name = new Label(monster.name() + (battle.bossPhase() == 2 ? " · 2페이즈" : ""));
            name.getStyleClass().add("fighter-name");
            if (battle.bossPhase() == 2) name.getStyleClass().add("boss-phase-two");
            var body = new VBox(3, intent,
                    standing(picture, BattleEntries.MONSTER_TARGET.equals(battle.turn()), 170), name,
                    gauge(BattleEntries.MONSTER_TARGET, monster.hp(), monster.maxHp(), monster.shield(), MONSTER_GAUGE),
                    buff(monster.buff()));
            body.setAlignment(Pos.BOTTOM_CENTER);
            foe.getChildren().add(fighter(BattleEntries.MONSTER_TARGET, body));
        }
        showTurnOrder(BattleReadout.turnOrder(battle));
        BattleReadout.intent(battle).ifPresent(this::warnAllies);
        hpAnimation.setRate(speed.rate());
        hpAnimation.play();
        var lines = session.battleLogLines();
        if (!shownLogs.equals(lines)) {
            logs.getItems().setAll(lines);
            if (!lines.isEmpty()) logs.scrollTo(lines.size() - 1);
            shownLogs = lines;
        }
        hand.refresh();
        restoreFocus(focused, keyboard, selection);
        shownSelection = selection;
        sprites.keySet().retainAll(battle.players().stream().map(player -> player.nickname()).toList());
        dropDetachedApproaches();
        var started = approach(session.takeApproaches());
        var byTarget = new HashMap<String, Lunge>();
        started.forEach(lunge -> lunge.targets().forEach(target -> byTarget.put(target, lunge)));
        for (var event : session.takeMotions()) {
            // 다가가는 동안에는 때리지도 맞지도 않는다. 공격자가 앞에 닿을 때 공격·맞음 동작을 함께 낸다.
            Lunge lunge = null;
            if (event.motion() == CharacterMotion.ATTACK) {
                lunge = started.stream().filter(each -> each.attacker().equals(event.target())).reduce((a, b) -> b).orElse(null);
            } else if (event.motion() == CharacterMotion.HIT) {
                lunge = byTarget.get(event.target());
            }
            if (lunge != null) lunge.arrivals().add(() -> play(event.target(), event.motion()));
            else play(event.target(), event.motion());
        }
        raiseApproaches();
        effects.show(session.takeChanges(), targets, endTurn);
        for (var burst : session.takeCombos()) {
            effects.combo(comboLayer, burst, comboBounds(burst.giver()), comboBounds(burst.striker()),
                    comboBounds(BattleEntries.MONSTER_TARGET));
        }
    }

    private Bounds comboBounds(String key) {
        var node = pictures.get(key);
        return node == null ? null : home(node, comboLayer);
    }

    private void setSpeed(BattleSpeed next) {
        speed = next;
        speedButton.setText("속도 " + speed.label());
        speedButton.setAccessibleText(speed.accessibleText());
        speedButton.setTooltip(new javafx.scene.control.Tooltip("연출만 변경 · 턴 제한 시간은 그대로입니다"));
        effects.setRate(speed.rate());
        sprites.values().forEach(sprite -> sprite.setRate(speed.rate()));
        if (monsterSprite != null) monsterSprite.setRate(speed.rate());
        if (hpAnimation != null) hpAnimation.setRate(speed.rate());
        lunges.values().forEach(lunge -> lunge.timeline().setRate(speed.rate()));
    }

    private void refreshBackground() {
        int floor = session.run().floor();
        int backgroundFloor = floor;
        if (backgroundFloor == landscapeFloor) return;
        landscapeFloor = backgroundFloor;
        var meadow = "backgrounds/meadow-v1.png";
        var path = RunRegion.at(floor).background();
        landscape.setImage(images.image(path).or(() -> images.image(meadow)).orElse(null));
    }

    private void fitBackground(StackPane arena) {
        var image = landscape.getImage();
        if (image == null) return;
        double factor = Math.max(arena.getWidth() / image.getWidth(),
                arena.getHeight() / image.getHeight());
        double width = image.getWidth() * factor;
        landscape.setFitWidth(width);
        landscape.setLayoutX((arena.getWidth() - width) / 2);
        // Crop from the sky side, keeping ground beneath the fighters.
        landscape.setLayoutY(arena.getHeight() - image.getHeight() * factor);
    }

    /**
     * 대상 고르기 중이면 아군 칸을 고를 수 있는 칸(밝은 테두리, HP와 카드 효과 표)과 고를 수 없는 칸으로 나눈다.
     * 결과는 미리 셈하지 않고 카드 설명만 보여 준다. 대상 고르기가 아니면 칸은 눌러도 아무 일도 없다.
     */
    private void markTarget(StackPane spot, BattleEntries.BattlePlayerEntry player, int order,
                            TargetSelection selection, String effect) {
        spot.setUserData(TARGET_KEY + player.nickname());
        if (selection == null) return;
        boolean eligible = selection.candidates().contains(player.nickname());
        var tag = new Label(eligible ? "P" + order + " · HP " + player.hp() + "/" + player.maxHp()
                + (effect.isEmpty() ? "" : " · " + effect) : "선택 불가");
        tag.getStyleClass().add(eligible ? "target-tag" : "target-tag-off");
        tag.setMouseTransparent(true);
        tag.setWrapText(true);
        tag.setMaxWidth(PLAYER_GAUGE + 30);
        StackPane.setAlignment(tag, Pos.TOP_CENTER);
        spot.getChildren().add(tag);
        if (!eligible) {
            spot.getStyleClass().add("fighter-target-off");
            return;
        }
        spot.getStyleClass().add("fighter-target");
        spot.setFocusTraversable(true);
        spot.setCursor(Cursor.HAND);
        spot.setAccessibleRole(AccessibleRole.BUTTON);
        spot.setAccessibleText("P" + order + " " + player.nickname() + " 대상으로 고르기, HP " + player.hp() + "/"
                + player.maxHp() + (effect.isEmpty() ? "" : ", " + effect));
        String nickname = player.nickname();
        spot.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.isStillSincePress()) pick(spot, selection, nickname);
            event.consume();
        });
        spot.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                pick(spot, selection, nickname);
                event.consume();
            }
        });
    }

    /**
     * 화면에 붙어 있는 지금의 칸이고, 그 칸을 만든 대상 고르기가 아직 그대로일 때만 GameSession에 넘긴다.
     * GameSession이 가장 새 전투 상태로 다시 확인한 뒤 요청을 보낸다.
     */
    private void pick(Node node, TargetSelection shown, String nickname) {
        if (node.getScene() == null || targets.get(nickname) != node) return;
        if (!session.targetSelection().map(shown::equals).orElse(false)) return;
        session.chooseTarget(nickname);
    }

    private void targetKey(KeyEvent event) {
        var selection = session.targetSelection().orElse(null);
        if (selection == null || session.screen() != ScreenState.BATTLE) return;
        if (event.getCode() == KeyCode.ESCAPE) {
            session.cancelTarget();
            event.consume();
            return;
        }
        int number = event.getCode().isDigitKey() ? digit(event.getCode()) : -1;
        var players = session.battle().players();
        if (number < 1 || number > players.size()) return;
        String nickname = players.get(number - 1).nickname();
        if (selection.candidates().contains(nickname)) session.chooseTarget(nickname);
        event.consume();
    }

    private static int digit(KeyCode code) {
        String name = code.getName();
        char last = name.charAt(name.length() - 1);
        return Character.isDigit(last) ? last - '0' : -1;
    }

    /** 이 판 안에서 초점을 가진 칸·버튼의 이름표(userData). 판 안이지만 이름표가 없으면 "", 판 밖이면 null. */
    private String focusKey() {
        var owner = getScene() == null ? null : getScene().getFocusOwner();
        for (var node = owner; node != null; node = node.getParent()) {
            if (node == this) return owner.getUserData() instanceof String key ? key : "";
        }
        return null;
    }

    /**
     * 다시 그리면 칸과 버튼이 새로 만들어지므로, 초점이 있던 것과 같은 이름표의 새 칸에 초점을 돌려준다.
     * 대상 고르기가 막 열리면 키보드로 연 경우 첫 아군에, 아니면 판에 초점을 두어 Esc·숫자키가 먹게 한다.
     * 고르기가 닫히면 고르던 카드로 돌아간다.
     */
    private void restoreFocus(String focused, boolean keyboard, TargetSelection selection) {
        if (getScene() == null) return;
        boolean opened = selection != null && (shownSelection == null
                || !shownSelection.cardId().equals(selection.cardId()));
        boolean closed = selection == null && shownSelection != null;
        if (opened) {
            var first = selection.candidates().isEmpty() ? null : find(this, TARGET_KEY + selection.candidates().get(0));
            if (keyboard && focused != null && focused.startsWith(HandPane.CARD_KEY) && first != null) first.requestFocus();
            else requestFocus();
            return;
        }
        if (closed && focused != null && !focused.startsWith(HandPane.CARD_KEY)) {
            focused = HandPane.CARD_KEY + shownSelection.cardId();
        }
        var node = find(this, focused);
        if (focusable(node)) node.requestFocus();
        else if (selection != null && focused != null) requestFocus();
    }

    private static boolean focusable(Node node) {
        return node != null && node.isFocusTraversable() && !node.isDisabled() && node.isVisible();
    }

    private static Node find(Node from, String key) {
        if (key == null) return null;
        if (key.equals(from.getUserData()) && from.isFocusTraversable()) return from;
        if (from instanceof Parent parent) {
            for (var child : parent.getChildrenUnmodifiable()) {
                var found = find(child, key);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void play(String target, CharacterMotion motion) {
        var sprite = BattleEntries.MONSTER_TARGET.equals(target) ? monsterSprite : sprites.get(target);
        if (sprite != null) sprite.play(motion);
    }

    /** 한 번의 다가가기. 도착 때 낼 동작들은 timeline 안에 있어서, 멈추거나 새 공격으로 바뀌면 함께 취소된다. */
    private record Lunge(String attacker, List<String> targets, Timeline timeline, List<Runnable> arrivals) {}

    /** 시험용: 지금 상대에게 다가가는 중인 공격자 수와 이름별 그림. */
    int approachingCount() { return lunges.size(); }

    /**
     * 다가가기가 남아 있으면, 모두 돌아온 뒤 then을 한 번 부르기로 하고 true를 돌려준다(앞서 맡긴 일은 바뀐다).
     * 남은 다가가기가 없으면 기다리지 않고 false다. 화면을 떠나 멈추면 맡긴 일은 버린다.
     */
    boolean runAfterApproaches(Runnable then) {
        afterApproaches = lunges.isEmpty() ? null : then;
        return afterApproaches != null;
    }
    Node picture(String name) { return pictures.get(name); }

    /**
     * 확정된 공격마다 공격자 그림만 가로로 옮겨 상대 앞에 섰다가 제자리로 돌아온다. 이름표·막대·그림자는 그대로다.
     * 화면 밖이거나 자리를 잴 수 없으면 움직이지 않고 제자리에서 바로 동작을 낸다. 시작한 다가가기들을 돌려준다.
     */
    private List<Lunge> approach(List<AttackApproach> approaches) {
        var started = new ArrayList<Lunge>();
        if (approaches.isEmpty() || getScene() == null) return started;
        applyCss();
        layout();
        for (var each : approaches) {
            var mover = pictures.get(each.attacker());
            if (mover == null || mover.getParent() == null || !mover.isVisible()) continue;
            if (mover instanceof CharacterSprite sprite && !sprite.isActive()) continue;
            Bounds home = home(mover, mover.getParent());
            Bounds foes = null;
            double front = Double.MAX_VALUE;
            for (String target : each.targets()) {
                var picture = pictures.get(target);
                if (picture == null || picture == mover || picture.getParent() == null) continue;
                var spot = home(picture, mover.getParent());
                if (spot == null) continue;
                foes = union(foes, spot);
                front = Math.min(front, spot.getWidth());
            }
            if (home == null || foes == null) continue;
            double distance;
            if (BattleEntries.MONSTER_TARGET.equals(each.attacker())) {
                // 실제 피격자는 그대로 두고 이동만 파티 전체의 바깥쪽에서 멈춘다.
                // 쓰러진 동료와 이름표, 공격 GIF가 칸을 넘어오는 폭도 확보한다.
                var group = home(party, mover.getParent());
                if (group == null) continue;
                double overhang = mover instanceof CharacterSprite sprite ? sprite.attackOverhang() : 0;
                distance = AttackApproach.monsterTravel(home.getMinX(), group.getMaxX(), 12 + overhang);
            } else {
                distance = AttackApproach.travel(home.getMinX(), home.getMaxX(), foes.getMinX(), foes.getMaxX(), front);
            }
            if (Math.abs(distance) < 1) continue;
            var previous = lunges.remove(mover);
            if (previous != null) previous.timeline().stop(); // 이어지는 공격은 지금 자리에서 다시 출발한다.
            // 공격 GIF 끝자락에 돌아오기 시작해, GIF가 끝나 대기로 바뀔 때 제자리에 닿는다.
            double hold = AttackApproach.hold(mover instanceof CharacterSprite sprite
                    ? sprite.clipMillis(CharacterMotion.ATTACK) : 0);
            var x = mover.translateXProperty();
            var arrivals = new ArrayList<Runnable>();
            var timeline = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(x, mover.getTranslateX())),
                    new KeyFrame(Duration.millis(AttackApproach.OUT_MS),
                            event -> List.copyOf(arrivals).forEach(Runnable::run),
                            new KeyValue(x, distance, Interpolator.EASE_OUT)),
                    new KeyFrame(Duration.millis(AttackApproach.OUT_MS + hold), new KeyValue(x, distance)),
                    new KeyFrame(Duration.millis(AttackApproach.OUT_MS + hold + AttackApproach.BACK_MS),
                            new KeyValue(x, 0, Interpolator.EASE_BOTH)));
            var lunge = new Lunge(each.attacker(), each.targets(), timeline, arrivals);
            timeline.setOnFinished(event -> {
                settle(mover);
                if (lunges.get(mover) == lunge) lunges.remove(mover);
                raiseApproaches();
                if (lunges.isEmpty() && afterApproaches != null) {
                    var then = afterApproaches;
                    afterApproaches = null;
                    then.run();
                }
            });
            lunges.put(mover, lunge);
            // 상대 위를 지나는 동안 바로 다음 대상 고르기 누름을 가로채지 않는다.
            mover.setMouseTransparent(true);
            timeline.setRate(speed.rate());
            timeline.play();
            started.add(lunge);
        }
        return started;
    }

    /**
     * 그림 칸(GIF가 칸 밖으로 삐져나온 부분은 빼고)의 원래 자리를 to 좌표로 옮긴다. 움직이는 중인 값은 뺀다.
     * 화면 배율이 달라도 같은 계산이 된다.
     */
    static Bounds home(Node node, Node to) {
        if (node.getParent() == null || node.getLayoutBounds().isEmpty()) return null;
        var bounds = node.localToParent(node.getLayoutBounds());
        var standing = new BoundingBox(bounds.getMinX() - node.getTranslateX(), bounds.getMinY(),
                bounds.getWidth(), bounds.getHeight());
        return to.sceneToLocal(node.getParent().localToScene(standing));
    }

    private static void settle(Node mover) {
        mover.setTranslateX(0);
        mover.setMouseTransparent(false);
    }

    private static Bounds union(Bounds a, Bounds b) {
        if (b == null) return a;
        if (a == null) return b;
        double minX = Math.min(a.getMinX(), b.getMinX()), minY = Math.min(a.getMinY(), b.getMinY());
        return new BoundingBox(minX, minY, Math.max(a.getMaxX(), b.getMaxX()) - minX,
                Math.max(a.getMaxY(), b.getMaxY()) - minY);
    }

    /** 다가가는 쪽을 맨 앞에 그린다. 다시 그린 칸에도 적용하고, 다 돌아오면 원래대로 둔다. */
    private void raiseApproaches() {
        party.setViewOrder(0);
        foe.setViewOrder(0);
        targets.values().forEach(box -> box.setViewOrder(0));
        for (var lunge : lunges.values()) {
            var box = targets.get(lunge.attacker());
            if (box != null) box.setViewOrder(-1);
            if (BattleEntries.MONSTER_TARGET.equals(lunge.attacker())) foe.setViewOrder(1);
            else party.setViewOrder(-1);
        }
    }

    /** 바뀌거나 사라진 그림(새 몬스터, 나간 사람)은 움직임을 멈추고 제자리에 둔다. */
    private void dropDetachedApproaches() {
        var iterator = lunges.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (pictures.get(entry.getValue().attacker()) == entry.getKey()) continue;
            entry.getValue().timeline().stop();
            settle(entry.getKey());
            iterator.remove();
        }
    }

    /** 화면을 떠나면 모든 다가가기와 도착 때 낼 동작을 멈추고 제자리로 돌린다. */
    private void stopApproaches() {
        lunges.forEach((node, lunge) -> {
            lunge.timeline().stop();
            settle(node);
        });
        lunges.clear();
        afterApproaches = null;
        raiseApproaches();
    }

    private void refreshClock() {
        clock.setText("남은 시간 " + ((session.battle().timeLeftMs() + 999) / 1000) + "초");
    }

    /** 차례 순서 줄을 다시 채운다. 지금 차례는 글자("지금")와 테두리로, 나는 "(나)"로 구별한다. */
    private void showTurnOrder(List<BattleReadout.TurnSlot> slots) {
        turnOrder.getChildren().clear();
        var title = new Label("차례 순서");
        title.getStyleClass().add("turn-order-title");
        turnOrder.getChildren().add(title);
        boolean first = true;
        for (var slot : slots) {
            if (!first) {
                var arrow = new Label("›");
                arrow.getStyleClass().add("turn-order-arrow");
                turnOrder.getChildren().add(arrow);
            }
            first = false;
            turnOrder.getChildren().add(turnSlot(slot));
        }
        boolean ended = !"ONGOING".equals(session.battle().result());
        if (ended) {
            var over = new Label("전투 끝");
            over.getStyleClass().add("turn-order-over");
            turnOrder.getChildren().add(over);
        }
        turnOrder.setVisible(!slots.isEmpty());
        turnOrder.setManaged(!slots.isEmpty());
    }

    private Node turnSlot(BattleReadout.TurnSlot slot) {
        var name = new Label((slot.current() ? "지금 " : "") + slot.name() + (slot.self() ? " (나)" : ""));
        name.getStyleClass().add("turn-slot-name");
        var chip = new HBox(4, portrait(slot), name);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("turn-slot");
        if (slot.current()) chip.getStyleClass().add("turn-slot-current");
        if (slot.self()) chip.getStyleClass().add("turn-slot-self");
        if (slot.monster()) chip.getStyleClass().add("turn-slot-monster");
        chip.setAccessibleText((slot.current() ? "지금 차례: " : "차례: ") + slot.name() + (slot.self() ? ", 나" : ""));
        chip.setMouseTransparent(true);
        return chip;
    }

    /** 차례 순서의 작은 얼굴. 그림이 없으면 같은 색의 대신 그림에 이름 첫 글자를 쓴다. */
    private Node portrait(BattleReadout.TurnSlot slot) {
        final double size = 20;
        var kind = session.battle().monsterKind();
        String path = slot.monster()
                ? (kind == null ? ImagePaths.monster() : ImagePaths.monster(kind))
                : ImagePaths.character(slot.character());
        var image = images.image(path);
        if (image.isPresent()) {
            return slot.monster()
                    ? (kind == null ? images.monster(slot.name(), size) : images.monster(kind, slot.name(), size))
                    : images.character(slot.character(), size);
        }
        var letter = new Label(slot.name().isEmpty() ? "?" : slot.name().substring(0, 1));
        letter.getStyleClass().add("turn-slot-initial");
        var box = new StackPane(letter);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.getStyleClass().addAll("image-fallback", "turn-slot-portrait", slot.monster() ? "image-fallback-monster"
                : "image-fallback-" + slot.character().name().toLowerCase());
        return box;
    }

    /** 몬스터 머리 위 예고. 닿는 범위(모두·무작위 한 명·공격 안 함)마다 다른 모양을 쓴다. */
    private static Label intentLabel(BattleReadout.Intent intent) {
        var label = new Label(intent == null ? "" : intent.text());
        label.getStyleClass().add("monster-intent");
        if (intent != null) label.getStyleClass().add(switch (intent.reach()) {
            case ALL -> "monster-intent-all";
            case RANDOM_ONE -> "monster-intent-one";
            case NONE -> "monster-intent-utility";
        });
        label.setVisible(intent != null);
        label.setManaged(intent != null);
        label.setWrapText(true);
        label.setMaxWidth(320);
        label.setMinHeight(Region.USE_PREF_SIZE); // 가장 짧은 글도 넘치면 줄임표 대신 줄을 바꾼다.
        if (intent != null) {
            label.setAccessibleText(intent.text());
            // 몬스터 칸 너비가 정해지면 한 줄에 드는 가장 긴 글로 바꾼다(기록을 열거나 이름이 길면 칸이 좁아진다).
            label.parentProperty().addListener((observable, old, parent) -> {
                if (parent instanceof Region region) {
                    region.widthProperty().addListener(width -> fitIntent(label, intent, region));
                }
            });
        }
        return label;
    }

    private static void fitIntent(Label label, BattleReadout.Intent intent, Region parent) {
        double room = Math.min(label.getMaxWidth(), parent.getWidth() - parent.getInsets().getLeft()
                - parent.getInsets().getRight()) - label.getInsets().getLeft() - label.getInsets().getRight() - 1;
        var probe = new javafx.scene.text.Text();
        probe.setFont(label.getFont());
        var texts = intent.texts();
        String chosen = texts.get(texts.size() - 1);
        for (String text : texts) {
            probe.setText(text);
            if (probe.getLayoutBounds().getWidth() <= room) {
                chosen = text;
                break;
            }
        }
        if (!chosen.equals(label.getText())) label.setText(chosen);
    }

    /**
     * 모두 공격 예고면 맞을 우리 편마다 머리 위에 표시를 단다. 칸을 다시 만들지 않고 이미 만든 칸 위에 얹으며,
     * 누름·초점을 가로채지 않는다. 한 명 공격은 대상이 무작위라 표시하지 않는다.
     */
    private void warnAllies(BattleReadout.Intent intent) {
        for (String nickname : intent.warned()) {
            var box = targets.get(nickname);
            if (box == null) continue;
            var marker = new Label(intent.warning());
            marker.getStyleClass().add("intent-warning");
            marker.setAccessibleText(nickname + " 다음 몬스터 공격에 맞음, 피해 " + intent.effective());
            marker.setMouseTransparent(true);
            marker.setFocusTraversable(false);
            marker.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            StackPane.setAlignment(marker, Pos.TOP_CENTER);
            liftAboveTargetTag(box, marker);
            box.getChildren().add(marker);
        }
    }

    /**
     * 대상 고르기 중에는 같은 칸 위쪽에 대상 표(target-tag, target-tag-off)가 붙는다. 둘 다 보이도록 예고 표시를
     * 대상 표 높이만큼 위로 올리되, 무대 위로 잘리지 않게 WARNING_LIFT_MAX까지만 올린다.
     */
    private void liftAboveTargetTag(StackPane box, Label marker) {
        marker.setTranslateY(-WARNING_RAISE);
        if (session.targetSelection().isEmpty()) return;
        for (var child : box.getChildren()) {
            if (!child.getStyleClass().contains("target-tag") && !child.getStyleClass().contains("target-tag-off")) continue;
            marker.translateYProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(() ->
                    -WARNING_RAISE - Math.min(WARNING_LIFT_MAX, child.getLayoutBounds().getHeight() + 2),
                    child.layoutBoundsProperty()));
            return;
        }
    }

    /** 그림 아래에 그림자를 깔아 바닥에 서 있는 것처럼 보이게 한다. 차례인 쪽은 그림자가 노랗게 빛난다. */
    private static Node standing(Node picture, boolean acting, double shadowWidth) {
        var shadow = new Ellipse(shadowWidth / 2, 6);
        shadow.getStyleClass().add(acting ? "ground-shadow-acting" : "ground-shadow");
        var spot = new StackPane(shadow, picture);
        StackPane.setAlignment(shadow, Pos.BOTTOM_CENTER);
        StackPane.setAlignment(picture, Pos.BOTTOM_CENTER);
        StackPane.setMargin(picture, Insets.EMPTY);
        return spot;
    }

    /** HP 막대(빨강) 오른쪽에 보호막 막대(파랑)를 붙인다. 보호막이 없으면 파란 막대는 없다. */
    private Node gauge(String target, int hp, int maxHp, int shield, double width) {
        double value = maxHp <= 0 ? 0 : Math.max(0, Math.min(1, (double) hp / maxHp));
        var track = bar("gauge-track", width);
        var fill = bar("gauge-hp", width * displayedHp.getOrDefault(target, value));
        hpAnimation.getKeyFrames().add(new KeyFrame(Duration.millis(180),
                new KeyValue(fill.prefWidthProperty(), width * value),
                new KeyValue(fill.minWidthProperty(), width * value),
                new KeyValue(fill.maxWidthProperty(), width * value)));
        displayedHp.put(target, value);
        var hpBar = new StackPane(track, fill);
        StackPane.setAlignment(fill, Pos.CENTER_LEFT);
        hpBar.setMaxWidth(Region.USE_PREF_SIZE);
        var bars = new HBox(2, hpBar);
        bars.setAlignment(Pos.CENTER);
        var text = new Label(hp + " / " + maxHp);
        text.getStyleClass().add("hp-text");
        var numbers = new HBox(6, text);
        numbers.setAlignment(Pos.CENTER);
        if (shield > 0) {
            // 작은 보호막도 눈에 띄게 최소 길이를 두고, 막대 안에 숫자를 쓴다.
            double length = Math.max(SHIELD_MIN, Math.min(width * SHIELD_MAX_RATIO, SHIELD_PER_POINT * shield));
            var amount = new Label(String.valueOf(shield));
            amount.getStyleClass().add("gauge-shield-number");
            var shieldBar = new StackPane(bar("gauge-shield", length), amount);
            shieldBar.setMaxWidth(Region.USE_PREF_SIZE);
            bars.getChildren().add(shieldBar);
            var shieldText = new Label("보호막 " + shield);
            shieldText.getStyleClass().add("shield-text");
            numbers.getChildren().add(shieldText);
        }
        return new VBox(1, bars, numbers);
    }

    private static Region bar(String style, double width) {
        var region = new Region();
        region.getStyleClass().add(style);
        region.setMinSize(width, 16);
        region.setPrefSize(width, 16);
        region.setMaxSize(width, 16);
        return region;
    }

    private static Node buff(int buff) {
        var label = new Label("강화 +" + buff);
        label.getStyleClass().add("buff-pill");
        label.setVisible(buff > 0);
        label.setManaged(buff > 0);
        return label;
    }

    /** 한 명(또는 몬스터)의 자리. 상자 없이 서 있고, 효과 숫자와 흔들림이 이 칸에 붙는다. */
    private StackPane fighter(String target, VBox body) {
        body.setPadding(new Insets(4, 6, 0, 6));
        var box = new StackPane(body);
        box.getStyleClass().add("fighter");
        box.setMaxHeight(Region.USE_PREF_SIZE);
        targets.put(target, box);
        return box;
    }

    private static Label small(String value) {
        var label = new Label(value);
        label.getStyleClass().add("fighter-stat");
        return label;
    }
}
