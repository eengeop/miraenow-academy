package kr.miraenow.management;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class SlackDeletionTest {
    @TempDir Path directory;
    final Clock clock=Clock.fixed(Instant.parse("2026-11-26T10:00:00Z"),ZoneOffset.UTC);
    static class Gateway extends SlackPublicationTest.Gateway {
        int checked;boolean present=true;boolean failCheck;
        public boolean exists(String channel,String timestamp){checked++;if(failCheck)throw new Failure("가상 조회 실패",false);return present;}
    }
    SlackNewsService service(StateDocument document,Gateway gateway){return new SlackNewsService(document,clock,"T0123456789",Map.of("a","C0123456789"),gateway);}
    String submit(SlackNewsService service){var draft=service.open("T0123456789","C0123456789","U0123456789","/보강","test-trigger");return service.submit(draft.id(),"T0123456789","U0123456789","가상 삭제 자료").id();}
    @Test void webDeletionRedactsPersistentContentWithoutDeletingSlackOrReposting()throws Exception{
        Path file=directory.resolve("news.json");var gateway=new Gateway();var service=service(StateDocument.local(file),gateway);String id=submit(service);service.publishNext();
        service.thread("a",id,"");service.delete("a",id);service.delete("a",id);
        assertEquals(0,gateway.checked);assertTrue(gateway.present);
        assertTrue(service.read("a").entries().isEmpty());assertFalse(Files.readString(file).contains("가상 삭제 자료"));assertFalse(Files.readString(file).contains("U0123456789"));
        assertThrows(ResponseStatusException.class,()->service.thread("a",id,""));
        assertThrows(IllegalArgumentException.class,()->service.submit(id,"T0123456789","U0123456789","재전송"));
        var restarted=service(StateDocument.local(file),gateway);restarted.publishNext();assertEquals(1,gateway.posted);assertTrue(restarted.read("a").entries().isEmpty());
    }
    @Test void cancellationBeforePostingNeverPublishesOrCallsSlackDelete(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);String id=submit(service);service.delete("a",id);service.publishNext();
        assertEquals(0,gateway.posted);assertEquals(0,gateway.checked);assertTrue(service.read("a").entries().isEmpty());
    }
    @Test void onlyMatchingParentDeletionEventRemovesWebRecord(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);String id=submit(service);service.publishNext();
        service.remoteDeleted("T9999999999","C0123456789","1795687200.000001");service.remoteDeleted("T0123456789","C9999999999","1795687200.000001");service.remoteDeleted("T0123456789","C0123456789","1795687201.000002");assertEquals(1,service.read("a").entries().size());
        service.remoteDeleted("T0123456789","C0123456789","1795687200.000001");assertTrue(service.read("a").entries().isEmpty());assertEquals(0,gateway.checked);
    }
    @Test void missedDeletionIsReconciledButApiFailuresKeepWebRecord(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);submit(service);service.publishNext();gateway.present=false;service.reconcileNext();assertTrue(service.read("a").entries().isEmpty());
        var another=service(StateDocument.local(null),gateway);submit(another);another.publishNext();gateway.failCheck=true;another.reconcileNext();assertEquals(1,another.read("a").entries().size());
    }
    @Test void persistenceFailureBeforeSlackLeavesRemoteUntouched(){
        class Document implements StateDocument {byte[] bytes;boolean fail;public byte[] read(){return bytes;}public void write(byte[] value){if(fail)throw new IllegalStateException("not saved");bytes=value;}}
        var document=new Document();var gateway=new Gateway();var service=service(document,gateway);String id=submit(service);service.publishNext();document.fail=true;
        assertThrows(IllegalStateException.class,()->service.delete("a",id));assertEquals(0,gateway.checked);assertEquals("PUBLISHED",service.read("a").entries().getFirst().deliveryState());
    }
    @Test void roleAndAcademyAreCheckedBeforeContactingSlack(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);String id=submit(service);service.publishNext();var api=new SlackNewsController(new DemoController(clock),service);
        assertTrue(api.read("owner","a").getBody().canDelete());assertTrue(api.read("manager-a","a").getBody().canDelete());assertFalse(api.read("teacher-minseong-a","a").getBody().canDelete());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.delete("teacher-minseong-a","a",id)).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.delete("manager-a","b",id)).getStatusCode().value());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->api.delete("owner","b",id)).getStatusCode().value());assertEquals(0,gateway.checked);
        assertEquals(204,api.delete("manager-a","a",id).getStatusCode().value());assertEquals(0,gateway.checked);
    }
    @Test void unknownPublicationCanBeHiddenFromWebWithoutDeletingSlack(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);String id=submit(service);gateway.failure=new SlackNewsGateway.Failure("uncertain",true);service.publishNext();
        service.delete("a",id);assertEquals(0,gateway.checked);assertTrue(service.read("a").entries().isEmpty());
    }
}
