package kr.miraenow.management;

import java.nio.file.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Only authenticated Socket Mode command submissions enter this store. No channel-history API. */
@Service
public class SlackNewsService {
    static final Map<String,String> COMMANDS=Map.of("/공지","공지","/보강","보강","/결석","결석","/신규","신규 문의");
    record Entry(String id,String category,String text,String postedAt,String url,int replyCount,boolean attachments,
                 String authorName,String deliveryState,String deliveryMessage,boolean hasThread) {}
    record Feed(String state,String message,String weekStart,String weekEnd,String fetchedAt,boolean truncated,List<Entry> entries,boolean canDelete) {
        Feed deletionAllowed(boolean allowed){return new Feed(state,message,weekStart,weekEnd,fetchedAt,truncated,entries,allowed);}
    }
    record Saved(String id,String academyId,String team,String channel,String actor,String category,String text,String postedAt,
                 String authorName,String slackTs,String deliveryState,String deliveryMessage) {
        Saved {
            authorName=authorName==null?"":authorName;slackTs=slackTs==null?"":slackTs;
            deliveryState=deliveryState==null?"LEGACY":deliveryState;deliveryMessage=deliveryMessage==null?"":deliveryMessage;
        }
        Saved delivery(String state,String timestamp,String author,String message){
            return new Saved(id,academyId,team,channel,actor,category,text,postedAt,author,timestamp,state,message);
        }
    }
    record ThreadPage(List<SlackNewsGateway.Reply> replies,String nextCursor,String fetchedAt) {}
    private record CachedThread(ThreadPage page,Instant expires) {}
    record Draft(String id,String academyId,String team,String channel,String actor,String category,Instant expires) {}
    private final Clock clock;
    private final StateDocument document;
    private final String team;
    private final SlackNewsGateway gateway;
    private final Map<String,String> channels;
    private final Map<String,Draft> drafts=new HashMap<>();
    private final Map<String,String> triggers=new HashMap<>();
    private final Map<String,CachedThread> threads=new HashMap<>();
    private final JsonMapper json=JsonMapper.builder().build();
    private List<Saved> saved=new ArrayList<>();
    private volatile boolean connected;
    private volatile String connectionMessage="명령어 연결 설정이 필요합니다. 일반 채널 글은 수집하지 않습니다.";

    @org.springframework.beans.factory.annotation.Autowired
    public SlackNewsService(StateStorage storage,
            @Value("${miraenow.slack.team-id:}") String team,
            @Value("${miraenow.slack.a.channel:}") String channelA,
            @Value("${miraenow.slack.b.channel:}") String channelB,SlackWebApi gateway){
        this(storage.document("slack-command-news"),Clock.systemUTC(),team.strip(),Map.of("a",channelA.strip(),"b",channelB.strip()),gateway);
    }
    SlackNewsService(Path file,Clock clock,String team,Map<String,String> channels){this(StateDocument.local(file),clock,team,channels,true);}
    SlackNewsService(StateDocument document,Clock clock,String team,Map<String,String> channels,boolean backed){
        this(document,clock,team,channels,(SlackNewsGateway)null);
    }
    SlackNewsService(StateDocument document,Clock clock,String team,Map<String,String> channels,SlackNewsGateway gateway){
        this.document=document;this.clock=clock;this.team=team;this.channels=Map.copyOf(channels);this.gateway=gateway;
        byte[] value=document.read();if(value!=null)try{saved=new ArrayList<>(Arrays.asList(json.readValue(value,Saved[].class)));}
        catch(Exception ignored){throw new IllegalStateException("Slack 소식 기록을 읽지 못했습니다. 기존 파일을 보존하고 확인하세요.");}
    }
    void connection(boolean connected,String message){this.connected=connected;this.connectionMessage=message;}
    synchronized String academyFor(String eventTeam,String channel){
        document.check();if(!team.equals(eventTeam))throw new IllegalArgumentException("등록할 수 없는 요청입니다.");
        var matches=channels.entrySet().stream().filter(entry->!entry.getValue().isBlank()&&entry.getValue().equals(channel)).map(Map.Entry::getKey).toList();
        if(matches.size()!=1)throw new IllegalArgumentException("지정된 학원 채널에서 실행하세요.");return matches.getFirst();
    }
    synchronized Draft open(String team,String channel,String actor,String command,String trigger){
        document.check();
        if(!this.team.matches("T[A-Z0-9]{7,}")||!this.team.equals(team)||actor==null||!actor.matches("[UW][A-Z0-9]{7,}")||!COMMANDS.containsKey(command)||trigger==null||trigger.isBlank())
            throw new IllegalArgumentException("등록할 수 없는 요청입니다.");
        var academy=channels.entrySet().stream().filter(e->!e.getValue().isBlank()&&e.getValue().equals(channel)).map(Map.Entry::getKey).toList();
        if(academy.size()!=1)throw new IllegalArgumentException("이 채널은 명령어 등록 대상이 아닙니다. 지정된 학원 채널에서 실행하세요.");
        drafts.values().removeIf(d->clock.instant().isAfter(d.expires()));triggers.values().removeIf(id->!drafts.containsKey(id));
        if(triggers.containsKey(trigger)){
            var previous=drafts.get(triggers.get(trigger));
            if(!previous.actor().equals(actor)||!previous.channel().equals(channel)||!previous.category().equals(COMMANDS.get(command)))throw new IllegalArgumentException("등록할 수 없는 요청입니다.");
            return previous;
        }
        if(drafts.size()>=1000)throw new IllegalArgumentException("열린 입력창이 너무 많습니다. 잠시 후 다시 시도하세요.");
        var draft=new Draft(UUID.randomUUID().toString(),academy.getFirst(),team,channel,actor,COMMANDS.get(command),clock.instant().plusSeconds(3600));
        drafts.put(draft.id(),draft);triggers.put(trigger,draft.id());return draft;
    }
    synchronized Saved submit(String id,String team,String actor,String text){
        document.check();
        var existing=saved.stream().filter(s->s.id().equals(id)).findFirst();
        if(existing.isPresent()){
            if(!existing.get().team().equals(team)||!existing.get().actor().equals(actor))throw new IllegalArgumentException("등록할 수 없는 요청입니다.");
            return existing.get();
        }
        var draft=drafts.get(id);
        if(draft==null||clock.instant().isAfter(draft.expires())||!draft.team().equals(team)||!draft.actor().equals(actor))
            throw new IllegalArgumentException("입력창이 만료됐습니다. 명령어를 다시 실행하세요.");
        if(!this.team.equals(team)||!channels.getOrDefault(draft.academyId(),"").equals(draft.channel()))throw new IllegalArgumentException("채널 연결 설정을 확인하세요.");
        if(text==null||text.isBlank()||text.length()>2000)throw new IllegalArgumentException("내용을 1~2,000자로 입력하세요.");
        var entry=new Saved(id,draft.academyId(),team,draft.channel(),actor,draft.category(),text.strip(),clock.instant().toString(),"","","PENDING","");
        var next=new ArrayList<>(saved);next.add(entry);persist(next);saved=next;return entry;
    }
    /** Commits an outbox item before calling Slack. Unknown results are never blindly replayed. */
    void publishNext(){
        if(gateway==null)return;
        Saved entry;
        synchronized(this){
            document.check();
            // A previous process may have posted successfully before it stopped. Preserve for manual inspection.
            for(var interrupted:new ArrayList<>(saved))if(interrupted.deliveryState().equals("SENDING"))
                replace(interrupted.delivery("UNKNOWN",interrupted.slackTs(),interrupted.authorName(),"Slack 게시 결과를 확인하세요. 중복 방지를 위해 자동 재전송하지 않습니다."));
            entry=saved.stream().filter(s->s.deliveryState().equals("PENDING")&&team.equals(s.team())&&
                    channels.getOrDefault(s.academyId(),"").equals(s.channel())).findFirst().orElse(null);
            if(entry!=null)replace(entry.delivery("SENDING","",entry.authorName(),""));
        }
        if(entry==null){resolvePreviousAuthor();return;}
        try{
            var publication=gateway.publish(entry);
            synchronized(this){replace(entry.delivery("PUBLISHED",publication.timestamp(),publication.authorName(),""));}
        }catch(SlackNewsGateway.Failure failure){
            synchronized(this){replace(entry.delivery(failure.uncertain?"UNKNOWN":"FAILED","",entry.authorName(),failure.getMessage()));}
        }
    }
    private void resolvePreviousAuthor(){
        Saved entry;
        synchronized(this){entry=saved.stream().filter(s->!Set.of("DELETED","DELETING").contains(s.deliveryState())&&s.authorName().isBlank()&&team.equals(s.team())&&channels.getOrDefault(s.academyId(),"").equals(s.channel())).findFirst().orElse(null);}
        if(entry==null)return;
        String author=gateway.authorName(entry.actor());
        if(author==null||author.isBlank()||author.equals("Slack 사용자"))return;
        synchronized(this){
            var current=saved.stream().filter(s->s.id().equals(entry.id())).findFirst().orElseThrow();
            if(!current.deliveryState().equals("DELETED"))replace(current.delivery(current.deliveryState(),current.slackTs(),author,current.deliveryMessage()));
        }
    }
    synchronized void delete(String academy,String id){
        document.check();
        var entry=saved.stream().filter(s->s.id().equals(id)&&s.academyId().equals(academy)).findFirst()
                .orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"소식을 찾지 못했습니다."));
        if(entry.deliveryState().equals("DELETED"))return;
        if(entry.deliveryState().equals("SENDING"))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"게시 중입니다. 잠시 후 다시 시도하세요.");
        tombstone(entry);
    }
    private void tombstone(Saved entry){
        replace(new Saved(entry.id(),entry.academyId(),entry.team(),entry.channel(),"","","",entry.postedAt(),"",entry.slackTs(),"DELETED",""));
        drafts.remove(entry.id());triggers.values().removeIf(value->value.equals(entry.id()));threads.keySet().removeIf(key->key.startsWith(entry.id()+":"));
    }
    synchronized void remoteDeleted(String eventTeam,String channel,String timestamp){
        document.check();
        if(!team.equals(eventTeam)||timestamp==null)return;
        for(var entry:new ArrayList<>(saved))if(!entry.deliveryState().equals("DELETED")&&entry.team().equals(team)&&
                channels.getOrDefault(entry.academyId(),"").equals(channel)&&entry.channel().equals(channel)&&timestamp.equals(entry.slackTs()))tombstone(entry);
    }
    private final Map<String,Instant> checkedPosts=new HashMap<>();
    void reconcileNext(){
        if(gateway==null)return;
        Saved entry;
        synchronized(this){
            document.check();
            entry=saved.stream().filter(s->Set.of("PUBLISHED","DELETING").contains(s.deliveryState())&&team.equals(s.team())&&channels.getOrDefault(s.academyId(),"").equals(s.channel())&&
                    s.slackTs().matches("[0-9]+\\.[0-9]+")&&!checkedPosts.getOrDefault(s.id(),Instant.EPOCH).plusSeconds(60).isAfter(clock.instant())).min(Comparator.comparing(s->checkedPosts.getOrDefault(s.id(),Instant.EPOCH))).orElse(null);
            if(entry==null)return;checkedPosts.put(entry.id(),clock.instant());
        }
        try{if(!gateway.exists(entry.channel(),entry.slackTs()))remoteDeleted(entry.team(),entry.channel(),entry.slackTs());}
        catch(SlackNewsGateway.Failure ignored){/* Missing permission, rate limits and network errors never imply deletion. */}
    }
    private void replace(Saved entry){
        var next=new ArrayList<>(saved);for(int i=0;i<next.size();i++)if(next.get(i).id().equals(entry.id())){next.set(i,entry);persist(next);saved=next;return;}
        throw new IllegalStateException("저장한 소식을 찾지 못했습니다.");
    }
    ThreadPage thread(String academy,String id,String cursor){
        if(cursor==null)cursor="";
        if(cursor.length()>1024||cursor.contains("\n")||cursor.contains("\r"))throw new IllegalArgumentException("댓글 페이지 값을 확인하세요.");
        String key=id+":"+cursor;Saved entry;
        synchronized(this){
        document.check();
        entry=saved.stream().filter(s->s.academyId().equals(academy)&&s.id().equals(id)).findFirst()
                .orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"소식을 찾지 못했습니다."));
        if(entry.deliveryState().equals("DELETED")||entry.deliveryState().equals("DELETING"))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"삭제됐거나 삭제 중인 소식입니다.");
        if(!team.equals(entry.team())||!channels.getOrDefault(academy,"").equals(entry.channel())||!entry.slackTs().matches("[0-9]+\\.[0-9]+")||gateway==null)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Slack에 게시된 소식의 댓글만 볼 수 있습니다.");
        var cached=threads.get(key);
        if(cached!=null&&cached.expires().isAfter(clock.instant()))return cached.page();
        }
        try{
            var page=gateway.replies(entry.channel(),entry.slackTs(),cursor);
            var view=new ThreadPage(page.replies(),page.nextCursor(),clock.instant().toString());
            synchronized(this){
                if(saved.stream().anyMatch(s->s.id().equals(id)&&Set.of("DELETED","DELETING").contains(s.deliveryState())))
                    throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"삭제됐거나 삭제 중인 소식입니다.");
                if(threads.size()>=500)threads.clear();threads.put(key,new CachedThread(view,clock.instant().plusSeconds(30)));}return view;
        }catch(SlackNewsGateway.Failure failure){throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY,failure.getMessage());}
    }
    synchronized Feed read(String academy){
        document.check();
        var start=clock.instant().atZone(ZoneId.of("Asia/Seoul")).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var startInstant=start.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant();
        var endInstant=start.plusDays(7).atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant();
        var entries=saved.reversed().stream().filter(e->!e.deliveryState().equals("DELETED")&&e.academyId().equals(academy)&&!Instant.parse(e.postedAt()).isBefore(startInstant)&&Instant.parse(e.postedAt()).isBefore(endInstant)&&!Instant.parse(e.postedAt()).isAfter(clock.instant()))
                .map(e->new Entry(e.id(),e.category(),e.text(),e.postedAt(),e.slackTs().isBlank()?"":"https://slack.com/app_redirect?team="+e.team()+"&channel="+e.channel(),0,false,
                        e.authorName().isBlank()?"작성자 확인 전":e.authorName(),e.deliveryState(),e.deliveryMessage(),!e.slackTs().isBlank())).toList();
        boolean configured=!channels.getOrDefault(academy,"").isBlank();
        String state=!configured?"DISCONNECTED":connected?"CONNECTED":"SETUP";
        String message=!configured?"이 학원은 Slack 명령어가 연결되지 않았습니다.":connected?"명령어로 등록한 소식과 해당 게시글의 댓글만 표시합니다. 일반 채널 글은 수집하지 않습니다.":connectionMessage;
        return new Feed(state,message,start.toString(),start.plusDays(6).toString(),clock.instant().toString(),false,entries,false);
    }
    private void persist(List<Saved> next){
        document.write(json.writeValueAsBytes(next));
    }
}
