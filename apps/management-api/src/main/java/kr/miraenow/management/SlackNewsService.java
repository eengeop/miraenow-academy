package kr.miraenow.management;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Outbound, read-only integration. Tokens and channel text never enter logs or disk caches. */
@Service
public class SlackNewsService {
    record Connection(String token,String channel) {
        boolean empty(){return token.isBlank()&&channel.isBlank();}
        boolean valid(){return token.startsWith("xoxb-")&&channel.matches("[CG][A-Z0-9]{7,}");}
        @Override public String toString(){return "SlackConnection[redacted]";}
    }
    record Entry(String id,String category,String text,String postedAt,String url,int replyCount,boolean attachments) {}
    record Feed(String state,String message,String weekStart,String weekEnd,String fetchedAt,
                boolean truncated,List<Entry> entries) {}
    record Reply(int status,String retryAfter,String body) {}
    interface Gateway {Reply get(String method,Map<String,String> query,String token) throws Exception;}
    private record Cached(Feed feed,Instant nextFetch) {}
    private final Map<String,Connection> connections;
    private final Map<String,Cached> cache=new HashMap<>();
    private final Clock clock;
    private final Gateway gateway;
    private final JsonMapper json=JsonMapper.builder().build();

    @org.springframework.beans.factory.annotation.Autowired
    public SlackNewsService(@Value("${miraenow.slack.a.token:}") String tokenA,
            @Value("${miraenow.slack.a.channel:}") String channelA,
            @Value("${miraenow.slack.b.token:}") String tokenB,
            @Value("${miraenow.slack.b.channel:}") String channelB){
        this(Map.of("a",new Connection(tokenA.strip(),channelA.strip()),"b",new Connection(tokenB.strip(),channelB.strip())),
                Clock.systemUTC(),httpGateway());
    }
    SlackNewsService(Map<String,Connection> connections,Clock clock,Gateway gateway){
        this.connections=Map.copyOf(connections);this.clock=clock;this.gateway=gateway;
    }
    private static Gateway httpGateway(){
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).followRedirects(HttpClient.Redirect.NEVER).build();
        return (method,query,token)->{
            String parameters=query.entrySet().stream().map(e->e.getKey()+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
            var request=HttpRequest.newBuilder(URI.create("https://slack.com/api/"+method+"?"+parameters))
                    .timeout(Duration.ofSeconds(8)).header("Authorization","Bearer "+token).GET().build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Reply(response.statusCode(),response.headers().firstValue("Retry-After").orElse("60"),response.body());
        };
    }
    synchronized Feed read(String academy){
        var now=clock.instant();
        var monday=now.atZone(ZoneId.of("Asia/Seoul")).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var end=monday.plusDays(7);
        var connection=connections.getOrDefault(academy,new Connection("",""));
        if(connection.empty())return feed("DISCONNECTED","아직 Slack 채널이 연결되지 않았습니다.",monday,end,"",false,List.of());
        if(!connection.valid())return feed("ERROR","서버의 Slack 봇 토큰과 채널 ID 설정을 확인하세요.",monday,end,"",false,List.of());
        if(connections.entrySet().stream().anyMatch(e->!e.getKey().equals(academy)&&!e.getValue().empty()&&e.getValue().channel().equals(connection.channel())))
            return feed("ERROR","학원별로 서로 다른 Slack 채널을 지정하세요.",monday,end,"",false,List.of());
        var previous=cache.get(academy);
        if(previous!=null&&now.isBefore(previous.nextFetch())&&previous.feed().weekStart().equals(monday.toString()))return previous.feed();
        try {
            // auth.test supplies the canonical workspace URL without requesting users:read.
            var auth=call("auth.test",Map.of(),connection.token());
            var workspace=URI.create(auth.path("url").asString(""));
            if(!"https".equals(workspace.getScheme())||workspace.getHost()==null||!workspace.getHost().endsWith(".slack.com")||workspace.getUserInfo()!=null)
                throw new SlackFailure("Slack 워크스페이스 주소를 확인하지 못했습니다.",30);
            String oldest=Long.toString(monday.atStartOfDay(ZoneId.of("Asia/Seoul")).toEpochSecond());
            var history=call("conversations.history",Map.of("channel",connection.channel(),"oldest",oldest,"latest",Long.toString(now.getEpochSecond()),"inclusive","true","limit","100"),connection.token());
            var entries=new ArrayList<Entry>();
            for(var message:history.path("messages")){
                String subtype=message.path("subtype").asString("");
                if(!message.path("type").asString("").equals("message")||(!subtype.isEmpty()&&!Set.of("bot_message","file_share","thread_broadcast").contains(subtype)))continue;
                String ts=message.path("ts").asString("");
                if(!ts.matches("[0-9]{1,12}\\.[0-9]{6}"))continue;
                var posted=Instant.ofEpochSecond(Long.parseLong(ts.substring(0,ts.indexOf('.'))),Long.parseLong(ts.substring(ts.indexOf('.')+1))*1000);
                if(posted.isBefore(monday.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant())||posted.isAfter(now))continue;
                boolean files=message.path("files").isArray()&&!message.path("files").isEmpty();
                String text=message.path("text").asString("").replace("&lt;","<").replace("&gt;",">").replace("&amp;","&");
                if(text.isBlank()&&!files)continue;
                entries.add(new Entry(ts,category(text),text.isBlank()?"첨부파일이 있는 게시글입니다.":text,posted.toString(),
                        "https://"+workspace.getHost()+"/archives/"+connection.channel()+"/p"+ts.replace(".",""),message.path("reply_count").asInt(0),files));
            }
            entries.sort(Comparator.comparing(Entry::id).reversed());
            boolean more=history.path("has_more").asBoolean(false)||!history.path("response_metadata").path("next_cursor").asString("").isBlank();
            var result=feed("CONNECTED","이번 주 채널 게시글입니다. 분류는 글 첫머리의 [공지]·[보강]·[결석]·[신규 문의] 표기를 기준으로 합니다.",monday,end,now.toString(),more,List.copyOf(entries));
            cache.put(academy,new Cached(result,now.plusSeconds(30)));return result;
        } catch(Exception error){
            if(error instanceof InterruptedException)Thread.currentThread().interrupt();
            String message=error instanceof SlackFailure failure?failure.getMessage():"Slack에 연결하지 못했습니다. 잠시 후 다시 시도하세요.";
            long delay=error instanceof SlackFailure failure?failure.delay:30;
            var result=feed("ERROR",message,monday,end,"",false,List.of());
            cache.put(academy,new Cached(result,now.plusSeconds(delay)));return result;
        }
    }
    private JsonNode call(String method,Map<String,String> query,String token) throws Exception {
        var response=gateway.get(method,query,token);
        if(response.status()==429){long delay=60;try{delay=Math.max(30,Math.min(3600,Long.parseLong(response.retryAfter())));}catch(NumberFormatException ignored){}
            throw new SlackFailure("Slack 요청 한도에 도달했습니다. 잠시 후 새로고침해 주세요.",delay);}
        if(response.status()!=200)throw new SlackFailure("Slack 서버에 연결하지 못했습니다. 잠시 후 다시 시도하세요.",30);
        var body=json.readTree(response.body());
        if(!body.path("ok").asBoolean(false)){
            String message=switch(body.path("error").asString("")){
                case "invalid_auth","token_revoked","account_inactive","not_authed"->"Slack 봇 토큰이 유효하지 않습니다. 서버 설정을 확인하세요.";
                case "channel_not_found","not_in_channel"->"채널 ID를 확인하고 해당 채널에 Slack 앱을 초대하세요.";
                case "missing_scope"->"Slack 앱의 채널 읽기 권한을 확인한 뒤 다시 설치하세요.";
                default->"Slack에서 게시글을 가져오지 못했습니다. 앱 설정을 확인하세요.";
            };throw new SlackFailure(message,30);
        }return body;
    }
    static String category(String text){
        String stripped=text.stripLeading();
        for(String category:List.of("공지","보강","결석","신규 문의"))if(stripped.startsWith("["+category+"]"))return category;
        return "기타";
    }
    private Feed feed(String state,String message,LocalDate start,LocalDate end,String fetched,boolean more,List<Entry> entries){return new Feed(state,message,start.toString(),end.minusDays(1).toString(),fetched,more,entries);}
    private static class SlackFailure extends Exception {final long delay;SlackFailure(String message,long delay){super(message);this.delay=delay;}}
}
