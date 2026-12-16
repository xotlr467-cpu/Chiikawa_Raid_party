import chiikawa.client.window.ScreenState;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RunEntries.MemberState;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.server.GameServer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 013 지도 동료 HP를 실제 TCP 서버와 창 세션(GameSession)으로 확인한다. 화면 입력 없이 WindowRunSmoke.Peer가 판을 끝까지 진행한다.
 * 확인: 투표 RUN_STATE마다 party가 있고, 모든 창이 같은 값을 받으며, 서버가 따로 보낸 값(BATTLE_STATE의 HP, REVIVE·HEAL 기록)과
 * 맞고, 휴식 회복은 최대 HP의 30%(내림, 최대 HP 넘지 않음)이며, 투표 밖 단계엔 party가 없고, 줄은 1024바이트 안이다.
 * 인자: 인원(1~3) [drop]. drop이면 두 번째 지도에서 마지막 사람의 연결을 끊고 남은 창이 LEFT로 보는지 확인한다.
 */
public final class MapPartyTcpSmoke {
    private static final MessageCodec CODEC = new MessageCodec();

    /** 한 창이 서버 메시지만으로 따라가는 기대 HP. 지도 화면 값이 아니라 다른 메시지에서 모은다. */
    static final class Expect {
        final Map<String, Integer> hp = new HashMap<>();
        final Map<String, Integer> max = new HashMap<>();
        final Set<String> left = new HashSet<>();
        final List<String> order = new ArrayList<>();
        int maxBytes, voteStates, rests, restAfterCombat, revives, battles;
        boolean afterBattle;
        TeamOffer eventOffer, relic;
    }

    public static void main(String[] args) throws Exception {
        int count = Integer.parseInt(args[0]);
        boolean drop = args.length > 1 && args[1].equals("drop");
        WindowRunSmoke.events.clear();
        var server = new GameServer(0, ignored -> {});
        server.start();
        var peers = new ArrayList<WindowRunSmoke.Peer>();
        var expects = new HashMap<WindowRunSmoke.Peer, Expect>();
        var closed = new HashSet<WindowRunSmoke.Peer>();
        String dropped = null;
        boolean sawDroppedLeft = false;
        int maps = 0;
        String lastMapKey = "";
        try {
            for (int i = 0; i < count; i++) {
                var peer = new WindowRunSmoke.Peer(i, server.getPort());
                peers.add(peer);
                expects.put(peer, new Expect());
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(180);
            while (System.nanoTime() < deadline) {
                var event = WindowRunSmoke.events.poll(10, TimeUnit.MILLISECONDS);
                while (event != null) {
                    if (!closed.contains(event.peer())) {
                        check(event.peer(), expects.get(event.peer()), event.message());
                        event.peer().accept(event.message());
                        if (dropped != null && event.message().type() == MessageType.RUN_STATE
                                && event.peer().session.run().party().isPresent()) {
                            String name = dropped;
                            var member = event.peer().session.run().party().get().stream()
                                    .filter(entry -> entry.nickname().equals(name)).findFirst().orElseThrow();
                            if (member.state() == MemberState.LEFT) sawDroppedLeft = true;
                        }
                    }
                    event = WindowRunSmoke.events.poll();
                }
                var alive = peers.stream().filter(peer -> !closed.contains(peer)).toList();
                if (alive.stream().allMatch(peer -> peer.session.screen() == ScreenState.RESULT)) break;
                // 모든 창이 같은 지도 상태를 보고 있으면 동료 값도 같아야 한다.
                if (alive.stream().allMatch(peer -> peer.session.screen() == ScreenState.MAP)) {
                    var first = alive.getFirst().session.run();
                    String key = first.node() + first.path() + first.votes();
                    boolean same = alive.stream().allMatch(peer -> (peer.session.run().node() + peer.session.run().path()
                            + peer.session.run().votes()).equals(key));
                    if (same) {
                        for (var peer : alive) {
                            if (!peer.session.run().party().equals(first.party()))
                                throw new AssertionError("창마다 동료 값이 다름: " + first.party() + " / " + peer.session.run().party());
                        }
                        String mapKey = first.node() + first.path();
                        if (!mapKey.equals(lastMapKey)) { lastMapKey = mapKey; maps++; }
                        if (drop && dropped == null && maps == 2 && count >= 2) {
                            var victim = alive.getLast();
                            dropped = victim.session.room().nickname();
                            victim.close();
                            closed.add(victim);
                            continue;
                        }
                    }
                }
                boolean joined = peers.stream().allMatch(peer -> peer.session.room().players().size() == count);
                for (var peer : alive) peer.act(joined);
            }
            var alive = peers.stream().filter(peer -> !closed.contains(peer)).toList();
            for (var peer : alive) {
                var e = expects.get(peer);
                if (peer.session.screen() != ScreenState.RESULT)
                    throw new AssertionError("판 미완료: " + peer.session.screen() + " " + peer.session.run().phase());
                if (e.voteStates == 0) throw new AssertionError("투표 상태 없음");
                System.out.println(peer.session.room().nickname() + " " + peer.session.run().phase()
                        + " voteStates=" + e.voteStates + " battles=" + e.battles + " rests=" + e.rests
                        + " restAfterCombat=" + e.restAfterCombat + " revives=" + e.revives + " maxRunStateBytes=" + e.maxBytes);
            }
            if (drop && count >= 2 && !sawDroppedLeft) throw new AssertionError("끊긴 사람이 LEFT로 안 보임: " + dropped);
            System.out.println("PASS[" + count + "p" + (drop ? ",drop=" + dropped : "") + "]: party on every vote RUN_STATE, "
                    + "same on all windows, matches battle and healing, absent outside map and merchant voting");
        } finally {
            peers.forEach(WindowRunSmoke.Peer::close);
            server.stop();
        }
    }

    private static void check(WindowRunSmoke.Peer peer, Expect e, Message message) {
        switch (message.type()) {
            case GAME_START -> {
                for (var player : chiikawa.common.protocol.PlayerEntry.decodeList(message.field(Message.PLAYERS).orElseThrow())) {
                    e.hp.put(player.nickname(), player.character().maxHp());
                    e.max.put(player.nickname(), player.character().maxHp());
                    e.order.add(player.nickname());
                }
            }
            case BATTLE_STATE -> {
                for (var player : BattleEntries.BattlePlayerEntry.decodeList(message.field(Message.PLAYERS).orElseThrow())) {
                    e.hp.put(player.nickname(), player.hp());
                    if (player.state().equals("LEFT")) e.left.add(player.nickname());
                }
            }
            case BATTLE_END -> { e.battles++; e.afterBattle = true; }
            case RUN_LOG -> {
                String event = message.field(Message.EVENT).orElseThrow();
                String target = message.field(Message.TARGET).orElseThrow();
                String value = message.field(Message.VALUE).orElseThrow();
                if (event.equals("MOVE")) e.eventOffer = null;
                if (event.equals("EVENT_RESULT")) {
                    e.eventOffer = TeamOffer.valueOf(value);
                    if (e.eventOffer.isRelic()) e.relic = e.eventOffer;
                    if (e.eventOffer == TeamOffer.RELIC_ACORN) {
                        e.max.replaceAll((name, max) -> e.left.contains(name) ? max : max + 10);
                    }
                }
                if (event.equals("REVIVE")) { e.hp.put(target, Integer.parseInt(value)); e.revives++; }
                if (event.equals("HP_COST")) {
                    int paid = Integer.parseInt(value);
                    if (e.eventOffer == null || paid != e.eventOffer.hpAmount(e.max.get(target)) || e.hp.get(target) <= paid)
                        throw new AssertionError("이벤트 비용이 올바르지 않음: " + message);
                    e.hp.compute(target, (name, hp) -> hp - paid);
                }
                if (event.equals("HEAL")) {
                    int before = e.hp.get(target), max = e.max.get(target), heal = Integer.parseInt(value);
                    boolean herbs = e.eventOffer == TeamOffer.HERBS;
                    int restPercent = e.relic == TeamOffer.RELIC_REST ? 40 : 30;
                    int want = Math.min(herbs ? TeamOffer.HERBS.hpAmount(max) : max * restPercent / 100, max - before);
                    // 회복을 더하는 팀 유물(약초 주머니·약초 지도·지름길·텐트·도토리)은 서버 단위 시험에서 확인한다.
                    boolean extraHeal = e.relic != null && e.relic != TeamOffer.RELIC_SHIELD && e.relic != TeamOffer.RELIC_REST
                            && e.relic != TeamOffer.RELIC_BELL && e.relic != TeamOffer.RELIC_WHETSTONE
                            && e.relic != TeamOffer.RELIC_BANNER;
                    if (extraHeal ? heal < 0 || before + heal > max : heal != want) throw new AssertionError("회복 " + heal + " != " + want + " (" + before + "/" + max + ")");
                    e.hp.put(target, before + heal);
                    if (!herbs) {
                        e.rests++;
                        if (e.afterBattle) e.restAfterCombat++;
                    }
                }
            }
            case RUN_STATE -> {
                int bytes = CODEC.encode(message).getBytes(StandardCharsets.UTF_8).length;
                if (bytes > Protocol.MAX_LINE_BYTES) throw new AssertionError("줄이 너무 김: " + bytes);
                e.maxBytes = Math.max(e.maxBytes, bytes);
                boolean vote = RunPhase.valueOf(message.field(Message.PHASE).orElseThrow()).isVoting();
                var party = message.field(Message.PARTY);
                if (!message.field(Message.RELIC).equals(Optional.ofNullable(e.relic).map(TeamOffer::name)))
                    throw new AssertionError("유물 상태가 투표 결과와 다름: " + message);
                if (vote != party.isPresent()) throw new AssertionError("party는 투표 단계에만: " + message);
                if (!vote) return;
                e.voteStates++;
                var members = PartyMember.decodeList(party.get());
                if (!members.stream().map(PartyMember::nickname).toList().equals(e.order))
                    throw new AssertionError("들어온 순서가 아님: " + members);
                for (var member : members) {
                    String name = member.nickname();
                    if (member.hp() != e.hp.get(name) || member.maxHp() != e.max.get(name))
                        throw new AssertionError("HP 불일치 " + name + ": party=" + member + " expected=" + e.hp.get(name) + "/" + e.max.get(name));
                    if (member.state() == MemberState.DOWN && member.hp() != 0) throw new AssertionError("DOWN인데 HP>0");
                    if (e.left.contains(name) && member.state() != MemberState.LEFT) throw new AssertionError("끊긴 사람이 LEFT 아님: " + member);
                }
            }
            default -> {}
        }
    }
}
