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
    record Entry(String id,String category,String text,String postedAt,String url,int replyCount,boolean attachments) {}
    record Feed(String state,String message,String weekStart,String weekEnd,String fetchedAt,boolean truncated,List<Entry> entries) {}
    record Saved(String id,String academyId,String team,String channel,String actor,String category,String text,String postedAt) {}
    record Draft(String id,String academyId,String team,String channel,String actor,String category,Instant expires) {}
    private final Clock clock;
    private final Path file;
    private final String team;
    private final Map<String,String> channels;
    private final Map<String,Draft> drafts=new HashMap<>();
    private final Map<String,String> triggers=new HashMap<>();
    private final JsonMapper json=JsonMapper.builder().build();
    private List<Saved> saved=new ArrayList<>();
    private volatile boolean connected;
    private volatile String connectionMessage="명령어 연결 설정이 필요합니다. 일반 채널 글은 수집하지 않습니다.";

    @org.springframework.beans.factory.annotation.Autowired
    public SlackNewsService(@Value("${miraenow.data-dir:private/management}") String directory,
            @Value("${miraenow.slack.team-id:}") String team,
            @Value("${miraenow.slack.a.channel:}") String channelA,
            @Value("${miraenow.slack.b.channel:}") String channelB){
        this(Path.of(directory,"slack-command-news.json"),Clock.systemUTC(),team.strip(),Map.of("a",channelA.strip(),"b",channelB.strip()));
    }
    SlackNewsService(Path file,Clock clock,String team,Map<String,String> channels){
        this.file=file;this.clock=clock;this.team=team;this.channels=Map.copyOf(channels);
        if(file!=null&&Files.exists(file))try{saved=new ArrayList<>(Arrays.asList(json.readValue(Files.readAllBytes(file),Saved[].class)));}
        catch(Exception ignored){throw new IllegalStateException("Slack 소식 기록을 읽지 못했습니다. 기존 파일을 보존하고 확인하세요.");}
    }
    void connection(boolean connected,String message){this.connected=connected;this.connectionMessage=message;}
    synchronized Draft open(String team,String channel,String actor,String command,String trigger){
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
        var entry=new Saved(id,draft.academyId(),team,draft.channel(),actor,draft.category(),text.strip(),clock.instant().toString());
        var next=new ArrayList<>(saved);next.add(entry);persist(next);saved=next;return entry;
    }
    synchronized Feed read(String academy){
        var start=clock.instant().atZone(ZoneId.of("Asia/Seoul")).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var startInstant=start.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant();
        var endInstant=start.plusDays(7).atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant();
        var entries=saved.reversed().stream().filter(e->e.academyId().equals(academy)&&!Instant.parse(e.postedAt()).isBefore(startInstant)&&Instant.parse(e.postedAt()).isBefore(endInstant)&&!Instant.parse(e.postedAt()).isAfter(clock.instant()))
                .map(e->new Entry(e.id(),e.category(),e.text(),e.postedAt(),"",0,false)).toList();
        boolean configured=!channels.getOrDefault(academy,"").isBlank();
        String state=!configured?"DISCONNECTED":connected?"CONNECTED":"SETUP";
        String message=!configured?"이 학원은 Slack 명령어가 연결되지 않았습니다.":connected?"명령어로 등록한 소식만 표시합니다. 일반 채널 글은 수집하지 않습니다.":connectionMessage;
        return new Feed(state,message,start.toString(),start.plusDays(6).toString(),clock.instant().toString(),false,entries);
    }
    private void persist(List<Saved> next){
        if(file==null)return;
        Path temporary=null;
        try{Files.createDirectories(file.toAbsolutePath().getParent());temporary=Files.createTempFile(file.toAbsolutePath().getParent(),"slack-news-",".tmp");Files.write(temporary,json.writeValueAsBytes(next));
            try{Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException ignored){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}}
        catch(Exception ignored){throw new IllegalStateException("소식 저장에 실패했습니다. 잠시 후 다시 등록하세요.");}
        finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(Exception ignored){}}
    }
}
