package kr.miraenow.management;

import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class SlackNewsServiceTest {
    static class TestClock extends Clock {
        Instant now=Instant.parse("2026-11-26T10:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return this;}
        public Instant instant(){return now;}
    }
    private final TestClock clock=new TestClock();
    private final SlackNewsService.Connection connection=new SlackNewsService.Connection("xoxb-fictional","C0123456789");
    private SlackNewsService service(SlackNewsService.Gateway gateway){return new SlackNewsService(Map.of("a",connection),clock,gateway);}
    private SlackNewsService.Reply reply(String body){return new SlackNewsService.Reply(200,"",body);}
    private String message(String at,String text){return "{\"type\":\"message\",\"ts\":\""+Instant.parse(at).getEpochSecond()+".000001\",\"text\":\""+text+"\"}";}
    private SlackNewsService.Reply auth(){return reply("{\"ok\":true,\"url\":\"https://fictional-workspace.slack.com/\"}");}

    @Test void readsSeoulWeekWithBoundedHistoryAndSafePermalinks(){
        var service=service((method,query,token)->{
            assertEquals("xoxb-fictional",token);
            if(method.equals("auth.test"))return auth();
            assertEquals("conversations.history",method);assertEquals("100",query.get("limit"));
            assertEquals("C0123456789",query.get("channel"));
            assertEquals(Long.toString(Instant.parse("2026-11-22T15:00:00Z").getEpochSecond()),query.get("oldest"));
            return reply("{\"ok\":true,\"has_more\":true,\"messages\":["+
                    message("2026-11-23T01:00:00Z","[보강] 가상학생 확인 &lt;test&gt;")+","+
                    message("2026-11-26T09:00:00Z","보강이 아닌 일반 글")+","+
                    message("2026-11-22T14:00:00Z","지난 주 글")+"]}");
        });
        var result=service.read("a");assertEquals("CONNECTED",result.state());
        assertEquals("2026-11-23",result.weekStart());assertEquals("2026-11-29",result.weekEnd());
        assertTrue(result.truncated());assertEquals(2,result.entries().size());
        assertEquals("기타",result.entries().getFirst().category());
        var entry=result.entries().getLast();assertEquals("보강",entry.category());assertTrue(entry.text().contains("<test>"));
        assertTrue(entry.url().startsWith("https://fictional-workspace.slack.com/archives/C0123456789/p"));
    }
    @Test void cachesWithinAcademyAndNeverFetchesAnUnconfiguredAcademy(){
        var calls=new AtomicInteger();var service=service((method,query,token)->{calls.incrementAndGet();return method.equals("auth.test")?auth():reply("{\"ok\":true,\"messages\":[]}");});
        var first=service.read("a");assertSame(first,service.read("a"));assertEquals(2,calls.get());
        assertEquals("DISCONNECTED",service.read("b").state());assertEquals(2,calls.get());
        clock.now=clock.now.plusSeconds(31);service.read("a");assertEquals(4,calls.get());
    }
    @Test void permissionsAreCheckedBeforeCallingSlackAndResponsesAreNotBrowserCached(){
        var calls=new AtomicInteger();var service=service((method,query,token)->{calls.incrementAndGet();return auth();});
        var api=new SlackNewsController(new DemoController(clock),service);
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.read("teacher-b","a")).getStatusCode().value());
        assertEquals(401,assertThrows(ResponseStatusException.class,()->api.read("unknown","a")).getStatusCode().value());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->api.read("owner","missing")).getStatusCode().value());
        assertEquals(0,calls.get());assertEquals("no-store",api.read("teacher-b","b").getHeaders().getCacheControl());
    }
    @Test void duplicateChannelsAreRejectedBeforeReading(){
        var service=new SlackNewsService(Map.of("a",connection,"b",connection),clock,(method,query,token)->{fail("must not call Slack");return null;});
        assertEquals("ERROR",service.read("a").state());assertTrue(service.read("b").entries().isEmpty());
    }
    @Test void rateLimitsHonorRetryAfterAndNeverLeakResponseOrToken(){
        var calls=new AtomicInteger();var service=service((method,query,token)->{calls.incrementAndGet();return new SlackNewsService.Reply(429,"120","xoxb-private-secret");});
        assertEquals("ERROR",service.read("a").state());clock.now=clock.now.plusSeconds(100);
        assertFalse(service.read("a").toString().contains("xoxb"));assertEquals(1,calls.get());
        clock.now=clock.now.plusSeconds(21);service.read("a");assertEquals(2,calls.get());
    }
    @Test void failedRefreshClearsOldMessagesAndSanitizesErrors(){
        var failNow=new java.util.concurrent.atomic.AtomicBoolean();
        var service=service((method,query,token)->{
            if(failNow.get())throw new IllegalStateException("secret token xoxb-private");
            return method.equals("auth.test")?auth():reply("{\"ok\":true,\"messages\":["+message("2026-11-26T09:00:00Z","[공지] 가상 글")+"]}");
        });
        assertEquals(1,service.read("a").entries().size());failNow.set(true);clock.now=clock.now.plusSeconds(31);
        var result=service.read("a");assertEquals("ERROR",result.state());assertTrue(result.entries().isEmpty());assertFalse(result.toString().contains("xoxb"));
    }
    @Test void knownApiErrorsHaveActionableMessagesAndUnexpectedUrlsAreRejected(){
        for(String error:List.of("invalid_auth","missing_scope","not_in_channel")){
            var service=service((method,query,token)->reply("{\"ok\":false,\"error\":\""+error+"\",\"token\":\"xoxb-private\"}"));
            var result=service.read("a");assertEquals("ERROR",result.state());assertFalse(result.toString().contains("xoxb"));
        }
        var service=service((method,query,token)->reply("{\"ok\":true,\"url\":\"https://slack.com.attacker.test/\"}"));
        assertEquals("ERROR",service.read("a").state());
    }
    @Test void weekChangesInvalidateCacheAtSeoulMidnight(){
        clock.now=Instant.parse("2026-11-29T14:59:55Z");var calls=new AtomicInteger();
        var service=service((method,query,token)->{calls.incrementAndGet();return method.equals("auth.test")?auth():reply("{\"ok\":true,\"messages\":[]}");});
        assertEquals("2026-11-23",service.read("a").weekStart());clock.now=clock.now.plusSeconds(10);
        assertEquals("2026-11-30",service.read("a").weekStart());assertEquals(4,calls.get());
    }
    @Test void systemEventsAreSkippedAndFilesAndRepliesAreOnlyMarked(){
        String ts=clock.now.minusSeconds(60).getEpochSecond()+".000001";
        var service=service((method,query,token)->method.equals("auth.test")?auth():reply("{\"ok\":true,\"messages\":[{\"type\":\"message\",\"subtype\":\"channel_join\",\"ts\":\""+ts+"\",\"text\":\"joined\"},{\"type\":\"message\",\"subtype\":\"file_share\",\"ts\":\""+ts+"\",\"files\":[{\"url_private\":\"secret\"}],\"reply_count\":3}] }"));
        var result=service.read("a");assertEquals(1,result.entries().size());assertTrue(result.entries().getFirst().attachments());assertEquals(3,result.entries().getFirst().replyCount());assertFalse(result.toString().contains("secret"));
    }
}
