import chiikawa.client.ServerConnection;
import chiikawa.client.window.*;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.*;
import chiikawa.server.GameServer;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Actual TCP, same connections, two full runs and consent/disconnect reset. */
public final class RematchSmoke {
    record Event(Peer peer, Message message) {}
    static final BlockingQueue<Event> events = new LinkedBlockingQueue<>();

    static class Peer implements Outbox {
        final ServerConnection connection = new ServerConnection();
        final GameSession session = new GameSession(this);
        final int index;
        int hellos, maps;
        boolean checkedFreshBattle;
        boolean closed, battlePending;
        String stamp = "";
        Peer(int index,int port) {
            this.index=index;
            connection.setMessageListener(message->events.add(new Event(this,message)));
            session.connect("localhost",Integer.toString(port),"again"+index);
        }
        public void connect(String host,int port,Message first) {
            try { connection.connect(host,port); hellos++; connection.send(first); }
            catch(IOException ex){throw new RuntimeException(ex);}
        }
        public void send(Message message) {
            try {
                if(message.type()==MessageType.HELLO)hellos++;
                if(message.type()==MessageType.END_TURN)battlePending=true;
                connection.send(message);
            } catch(IOException ex){throw new RuntimeException(ex);}
        }
        public void close(){closed=true;connection.close();}
        void receive(Message message) {
            session.accept(message);
            if(message.type()==MessageType.RUN_MAP)maps++;
            if(maps==2 && message.type()==MessageType.BATTLE_STATE && !checkedFreshBattle) {
                for(var player:session.battle().players()) {
                    if(player.hp()!=player.maxHp()||player.shield()!=0||player.buff()!=0
                            ||player.handSize()+player.deckSize()+player.discardSize()!=10||player.discardSize()!=0)
                        throw new AssertionError("지난 판 HP/덱/보호막/강화 유입: "+player);
                }
                checkedFreshBattle=true;
            }
            if(message.type()==MessageType.BATTLE_STATE||message.type()==MessageType.REJECT)battlePending=false;
            if(session.notice().map(notice->notice.kind()==Notice.Kind.DISCONNECTED).orElse(false))
                throw new AssertionError("클라이언트 상태 해석 실패: "+message);
        }
        void drive(boolean joined) {
            if(closed||battlePending)return;
            var run=session.run();var battle=session.battle();
            String next=session.screen()+":"+session.room().players()+":"+run.phase()+":"+run.node()+":"+run.votes()
                    +":"+run.waiting()+":"+run.choices()+":"+battle.round()+":"+battle.turn()+":"+battle.players();
            if(stamp.equals(next))return;
            stamp=next;
            switch(session.screen()) {
                case LOBBY -> {
                    if(!joined){stamp="";return;}
                    var me=session.me().orElseThrow();
                    if(me.character()==null)session.select(chiikawa.common.model.Character.values()[index]);
                    else if(!me.ready())session.ready();
                    else if(session.canStart())session.startGame(); // 012: 방장만 확인 뒤 시작
                }
                case MAP -> {
                    if(run.voteOf(session.room().nickname()).isEmpty()&&!run.options().isEmpty())session.vote(run.options().getFirst());
                }
                case EVENT -> {
                    if(run.voteOf(session.room().nickname()).isEmpty())session.vote(run.options().getFirst());
                }
                case BATTLE -> {if(session.canAct())session.endTurn();}
                case CHOICE -> {if(session.canChoose())session.skip();}
                default -> {}
            }
        }
    }

    static void until(List<Peer> peers,BooleanSupplier done,boolean drive) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
        while(!done.getAsBoolean()&&System.nanoTime()<deadline) {
            var event=events.poll(10,TimeUnit.MILLISECONDS);
            while(event!=null) {
                if(peers.contains(event.peer())&&!event.peer().closed)event.peer().receive(event.message());
                event=events.poll();
            }
            if(done.getAsBoolean())break;
            if(drive) {
                boolean joined=peers.stream().allMatch(peer->peer.session.room().players().size()==peers.size());
                peers.forEach(peer->peer.drive(joined));
            }
        }
        if(!done.getAsBoolean())throw new AssertionError("마감 초과: "+peers.stream().map(peer->peer.session.screen()+" "+peer.session.run().phase()).toList());
    }

    static void trial(int count) throws Exception {
        events.clear();var server=new GameServer(0,ignored->{});server.start();
        var peers=new ArrayList<Peer>();
        try {
            for(int i=0;i<count;i++)peers.add(new Peer(i,server.getPort()));
            until(peers,()->peers.stream().allMatch(peer->peer.session.screen()==ScreenState.RESULT),true);
            var seats=peers.getFirst().session.room().players();
            for(int i=0;i<count-1;i++)peers.get(i).session.rematch();
            if(count>1) {
                until(peers,()->peers.getFirst().session.rematchWaiting().size()==1,false);
                if(peers.stream().anyMatch(peer->peer.session.screen()!=ScreenState.RESULT))throw new AssertionError("전원 동의 전에 로비 복귀");
            }
            long started=System.nanoTime();peers.getLast().session.rematch();
            until(peers,()->peers.stream().allMatch(peer->peer.session.screen()==ScreenState.LOBBY),false);
            double lobbyMs=(System.nanoTime()-started)/1_000_000.0;
            if(lobbyMs>1000)throw new AssertionError("로비 승인 1초 초과: "+lobbyMs);
            for(var peer:peers) {
                if(peer.hellos!=1||peer.closed||peer.session.battle().round()!=0||!peer.session.battle().hand().isEmpty()
                        ||!peer.session.battle().logs().isEmpty()||peer.session.run().phase().isPresent())throw new AssertionError("로비 초기화 실패");
                var actual=peer.session.room().players();
                for(int i=0;i<count;i++)if(!actual.get(i).nickname().equals(seats.get(i).nickname())
                        ||actual.get(i).character()!=seats.get(i).character()||actual.get(i).ready())throw new AssertionError("참가자 보존/준비 취소 실패");
            }
            until(peers,()->peers.stream().allMatch(peer->peer.session.screen()==ScreenState.RESULT),true);
            for(var peer:peers)if(peer.maps!=2||peer.hellos!=1||!peer.checkedFreshBattle)throw new AssertionError("새 지도/같은 연결 실패");
            if(count>1) {
                peers.getFirst().session.rematch();
                until(peers,()->!peers.getFirst().session.rematchWaiting().isEmpty(),false);
                for(int i=1;i<count;i++)peers.get(i).close();
                until(peers,()->peers.getFirst().session.screen()==ScreenState.LOBBY,false);
            }
            System.out.printf(Locale.ROOT,"PASS %d players: two full runs, one HELLO per peer, fresh lobby, approval=%.3fms, disconnect=%s%n",count,lobbyMs,count>1?"PASS":"n/a");
        } finally {peers.forEach(Peer::close);server.stop();}
    }
    public static void main(String[] args) throws Exception {for(int count=1;count<=3;count++)trial(count);}
}
