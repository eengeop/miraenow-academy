package kr.miraenow.management;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class SlackNewsServiceTest {
    @TempDir Path directory;
    static class TestClock extends Clock {
        Instant now=Instant.parse("2026-11-26T10:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return this;}
        public Instant instant(){return now;}
    }
    final TestClock clock=new TestClock();
    final String team="T0123456789",channel="C0123456789",actor="U0123456789";
    SlackNewsService service(Path file){return new SlackNewsService(file,clock,team,Map.of("a",channel,"b","C9876543210"));}
    SlackNewsService.Draft open(SlackNewsService service,String command,String trigger){return service.open(team,channel,actor,command,trigger);}

    @Test void emptyFeedDoesNotImportAnyChannelHistoryAndOnlySubmissionsAppear(){
        var service=service(null);service.connection(true,"");assertTrue(service.read("a").entries().isEmpty());
        var draft=open(service,"/보강","trigger1");assertTrue(service.read("a").entries().isEmpty());
        service.submit(draft.id(),team,actor,"가상학생 보강 확인");
        var feed=service.read("a");assertEquals("CONNECTED",feed.state());assertEquals(1,feed.entries().size());assertEquals("보강",feed.entries().getFirst().category());
        assertTrue(service.read("b").entries().isEmpty());assertEquals("2026-11-23",feed.weekStart());assertEquals("2026-11-29",feed.weekEnd());
    }
    @Test void categoriesAreDerivedFromServerDraftAndUnknownCommandsAreRejected(){
        var service=service(null);
        for(var command:SlackNewsService.COMMANDS.entrySet()){
            var draft=open(service,command.getKey(),command.getKey());
            assertEquals(command.getValue(),service.submit(draft.id(),team,actor,"[다른 분류] <script>가상 글</script>").category());
        }
        assertThrows(IllegalArgumentException.class,()->open(service,"/unknown","trigger"));
        assertEquals(4,service.read("a").entries().size());
    }
    @Test void foreignWorkspaceChannelAndActorAreRejected(){
        var service=service(null);
        assertThrows(IllegalArgumentException.class,()->service.open("T9999999999",channel,actor,"/공지","t1"));
        assertThrows(IllegalArgumentException.class,()->service.open(team,"C9999999999",actor,"/공지","t1"));
        var draft=open(service,"/공지","t1");
        assertThrows(IllegalArgumentException.class,()->service.submit(draft.id(),team,"U9999999999","가상 글"));
        assertThrows(IllegalArgumentException.class,()->service.submit(draft.id(),"T9999999999",actor,"가상 글"));
        assertThrows(IllegalArgumentException.class,()->service.submit("made-up",team,actor,"가상 글"));
        assertTrue(service.read("a").entries().isEmpty());
    }
    @Test void duplicateDeliveryIsIdempotentAcrossRestartsAndDoesNotAcceptAnotherActor(){
        Path file=directory.resolve("news.json");var service=service(file);var draft=open(service,"/공지","t1");
        assertEquals(draft,open(service,"/공지","t1"));
        assertThrows(IllegalArgumentException.class,()->service.open(team,channel,"U9999999999","/공지","t1"));
        service.submit(draft.id(),team,actor,"첫 내용");service.submit(draft.id(),team,actor,"재전송 내용");
        var restarted=service(file);assertEquals(1,restarted.read("a").entries().size());assertEquals("첫 내용",restarted.read("a").entries().getFirst().text());
        restarted.submit(draft.id(),team,actor,"재전송");assertEquals(1,restarted.read("a").entries().size());
        assertThrows(IllegalArgumentException.class,()->restarted.submit(draft.id(),team,"U9999999999","변경"));
    }
    @Test void expiredDraftAndInvalidContentNeverCreateRecords(){
        var service=service(null);var draft=open(service,"/신규","t1");
        assertThrows(IllegalArgumentException.class,()->service.submit(draft.id(),team,actor," "));
        assertThrows(IllegalArgumentException.class,()->service.submit(draft.id(),team,actor,"a".repeat(2001)));
        clock.now=clock.now.plusSeconds(3601);
        assertThrows(IllegalArgumentException.class,()->service.submit(draft.id(),team,actor,"가상 글"));assertTrue(service.read("a").entries().isEmpty());
    }
    @Test void weeklyBoundaryUsesSeoulTimeAndStoredHistorySurvives(){
        Path file=directory.resolve("news.json");var service=service(file);var draft=open(service,"/결석","t1");service.submit(draft.id(),team,actor,"가상 결석");
        clock.now=Instant.parse("2026-11-29T14:59:59Z");assertEquals(1,service.read("a").entries().size());
        clock.now=clock.now.plusSeconds(1);assertTrue(service.read("a").entries().isEmpty());assertEquals("2026-11-30",service.read("a").weekStart());
        assertTrue(Files.exists(file));
    }
    @Test void diskFailureDoesNotReportARecordAsSavedAndCorruptionIsNotOverwritten() throws Exception {
        Path bad=directory.resolve("not-directory");Files.writeString(bad,"keep");var service=service(bad.resolve("news.json"));var draft=open(service,"/보강","t1");
        assertThrows(IllegalStateException.class,()->service.submit(draft.id(),team,actor,"가상 글"));assertTrue(service.read("a").entries().isEmpty());
        Path corrupt=directory.resolve("bad.json");Files.writeString(corrupt,"corrupt");assertThrows(IllegalStateException.class,()->service(corrupt));assertEquals("corrupt",Files.readString(corrupt));
    }
    @Test void permissionsAreCheckedAndResponseIsNotBrowserCached(){
        var service=service(null);var api=new SlackNewsController(new DemoController(clock),service);
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.read("teacher-b","a")).getStatusCode().value());
        assertEquals(401,assertThrows(ResponseStatusException.class,()->api.read("unknown","a")).getStatusCode().value());
        assertEquals("no-store",api.read("teacher-b","b").getHeaders().getCacheControl());
    }
    @Test void ambiguousAcademyChannelIsRejectedAndSetupDoesNotHideSavedEntries(){
        var duplicate=new SlackNewsService(null,clock,team,Map.of("a",channel,"b",channel));
        assertThrows(IllegalArgumentException.class,()->open(duplicate,"/공지","t1"));
        var service=service(null);var draft=open(service,"/공지","t1");service.submit(draft.id(),team,actor,"가상 글");
        assertEquals("SETUP",service.read("a").state());assertEquals(1,service.read("a").entries().size());
        assertEquals("DISCONNECTED",service.read("unknown").state());
    }
    @Test void modalContainsOnlyOpaqueDraftIdAndPlainTextInput(){
        var service=service(null);var draft=open(service,"/신규","t1");var view=SlackCommandReceiver.modal(draft,"가상 신규 문의");
        assertEquals(draft.id(),view.getPrivateMetadata());assertEquals("miraenow_news",view.getCallbackId());assertEquals("신규 문의 등록",view.getTitle().getText());
        assertFalse(view.getPrivateMetadata().contains(team));assertEquals("content",view.getBlocks().getFirst().getBlockId());
    }
}
