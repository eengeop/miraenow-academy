package kr.miraenow.management;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class SlackPublicationTest {
    @TempDir Path directory;
    final SlackNewsServiceTest.TestClock clock=new SlackNewsServiceTest.TestClock();
    final String team="T0123456789",channel="C0123456789",actor="U0123456789";
    static class Gateway implements SlackNewsGateway {
        int posted,queried;String queriedChannel,queriedTs,queriedCursor;Failure failure;
        public Publication publish(SlackNewsService.Saved entry){posted++;if(failure!=null)throw failure;return new Publication("1795687200.000001","가상 작성자");}
        public Page replies(String channel,String ts,String cursor){queried++;queriedChannel=channel;queriedTs=ts;queriedCursor=cursor;
            if(failure!=null)throw failure;return new Page(List.of(new Reply("1795687201.000002","가상 댓글 작성자","가상 댓글", "2026-11-26T10:00:01Z",false)),cursor.isBlank()?"next-page":"");}
    }
    SlackNewsService service(Path file,Gateway gateway){return new SlackNewsService(StateDocument.local(file),clock,team,Map.of("a",channel,"b","C9876543210"),gateway);}
    SlackNewsService.Saved submit(SlackNewsService service){var draft=service.open(team,channel,actor,"/보강","trigger");return service.submit(draft.id(),team,actor,"가상 보강 소식");}

    @Test void commitsBeforePublishingAndDuplicateSubmissionsNeverPostTwice(){
        var gateway=new Gateway();var service=service(directory.resolve("news.json"),gateway);var entry=submit(service);
        assertEquals("PENDING",service.read("a").entries().getFirst().deliveryState());assertEquals(0,gateway.posted);
        service.publishNext();service.submit(entry.id(),team,actor,"재전송");service.publishNext();
        assertEquals(1,gateway.posted);var shown=service.read("a").entries().getFirst();
        assertEquals("PUBLISHED",shown.deliveryState());assertEquals("가상 작성자",shown.authorName());assertTrue(shown.hasThread());
        assertTrue(service.read("b").entries().isEmpty());
        var restarted=service(directory.resolve("news.json"),gateway);restarted.publishNext();assertEquals(1,gateway.posted);
        assertEquals("가상 작성자",restarted.read("a").entries().getFirst().authorName());
    }
    @Test void failedPersistenceDoesNotCallSlack(){
        StateDocument broken=new StateDocument(){public byte[] read(){return null;}public void write(byte[] value){throw new IllegalStateException("not saved");}};
        var gateway=new Gateway();var service=new SlackNewsService(broken,clock,team,Map.of("a",channel),gateway);
        assertThrows(IllegalStateException.class,()->submit(service));service.publishNext();assertEquals(0,gateway.posted);
    }
    @Test void knownAndUncertainFailuresRemainVisibleWithoutBlindRetries(){
        for(boolean uncertain:List.of(false,true)){
            var gateway=new Gateway();gateway.failure=new SlackNewsGateway.Failure("가상 오류",uncertain);var service=service(null,gateway);submit(service);
            service.publishNext();service.publishNext();assertEquals(1,gateway.posted);
            var shown=service.read("a").entries().getFirst();assertEquals(uncertain?"UNKNOWN":"FAILED",shown.deliveryState());
            assertFalse(shown.hasThread());assertEquals("가상 오류",shown.deliveryMessage());
        }
    }
    @Test void legacyRecordsArePreservedAndNotBroadcastRetroactively() throws Exception {
        var file=directory.resolve("legacy.json");Files.writeString(file,"""
            [{"id":"old","academyId":"a","team":"T0123456789","channel":"C0123456789","actor":"U0123456789","category":"보강","text":"가상 이전 기록","postedAt":"2026-11-26T10:00:00Z"}]
            """);
        var gateway=new Gateway();var service=service(file,gateway);service.publishNext();assertEquals(0,gateway.posted);
        var shown=service.read("a").entries().getFirst();assertEquals("가상 이전 기록",shown.text());assertEquals("LEGACY",shown.deliveryState());assertFalse(shown.hasThread());
    }
    @Test void processInterruptedAfterSendIsNotReplayed() throws Exception {
        Path file=directory.resolve("interrupted.json");var gateway=new Gateway();submit(service(file,gateway));
        Files.writeString(file,Files.readString(file).replace("PENDING","SENDING"));
        var restarted=service(file,gateway);restarted.publishNext();assertEquals(0,gateway.posted);
        assertEquals("UNKNOWN",restarted.read("a").entries().getFirst().deliveryState());
    }
    @Test void threadQueriesAreRestrictedToRegisteredParentAndAcademyAndUseCachedPages(){
        var gateway=new Gateway();var service=service(null,gateway);var entry=submit(service);
        assertThrows(ResponseStatusException.class,()->service.thread("a",entry.id(),""));assertEquals(0,gateway.queried);
        service.publishNext();assertThrows(ResponseStatusException.class,()->service.thread("b",entry.id(),""));
        assertThrows(ResponseStatusException.class,()->service.thread("a","unrelated-channel-message",""));assertEquals(0,gateway.queried);
        var first=service.thread("a",entry.id(),"");assertEquals("가상 댓글 작성자",first.replies().getFirst().authorName());
        service.thread("a",entry.id(),"");assertEquals(1,gateway.queried);assertEquals(channel,gateway.queriedChannel);assertEquals("1795687200.000001",gateway.queriedTs);
        service.thread("a",entry.id(),first.nextCursor());assertEquals(2,gateway.queried);assertEquals("next-page",gateway.queriedCursor);
        clock.now=clock.now.plusSeconds(31);service.thread("a",entry.id(),"");assertEquals(3,gateway.queried);
        var controller=new SlackNewsController(new DemoController(clock),service);
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.thread("teacher-b","a",entry.id(),"")).getStatusCode().value());
        assertEquals("no-store",controller.thread("owner","a",entry.id(),"").getHeaders().getCacheControl());
    }
}
