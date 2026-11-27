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
        int removed;String removedChannel,removedTs;boolean failDelete;
        public void delete(String channel,String timestamp){removed++;removedChannel=channel;removedTs=timestamp;if(failDelete)throw new Failure("가상 삭제 실패",true);}
    }
    SlackNewsService service(StateDocument document,Gateway gateway){return new SlackNewsService(document,clock,"T0123456789",Map.of("a","C0123456789"),gateway);}
    String submit(SlackNewsService service){var draft=service.open("T0123456789","C0123456789","U0123456789","/보강","test-trigger");return service.submit(draft.id(),"T0123456789","U0123456789","가상 삭제 자료").id();}
    @Test void deletesOnlyStoredMessageAndRedactsPersistentContentWithoutReposting()throws Exception{
        Path file=directory.resolve("news.json");var gateway=new Gateway();var service=service(StateDocument.local(file),gateway);String id=submit(service);service.publishNext();
        service.thread("a",id,"");service.delete("a",id);service.delete("a",id);
        assertEquals(1,gateway.removed);assertEquals("C0123456789",gateway.removedChannel);assertEquals("1795687200.000001",gateway.removedTs);
        assertTrue(service.read("a").entries().isEmpty());assertFalse(Files.readString(file).contains("가상 삭제 자료"));assertFalse(Files.readString(file).contains("U0123456789"));
        assertThrows(ResponseStatusException.class,()->service.thread("a",id,""));
        assertThrows(IllegalArgumentException.class,()->service.submit(id,"T0123456789","U0123456789","재전송"));
        var restarted=service(StateDocument.local(file),gateway);restarted.publishNext();assertEquals(1,gateway.posted);assertTrue(restarted.read("a").entries().isEmpty());
    }
    @Test void cancellationBeforePostingNeverPublishesOrCallsSlackDelete(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);String id=submit(service);service.delete("a",id);service.publishNext();
        assertEquals(0,gateway.posted);assertEquals(0,gateway.removed);assertTrue(service.read("a").entries().isEmpty());
    }
    @Test void slackFailureKeepsRecordAndCanBeRetriedAfterRestart(){
        Path file=directory.resolve("news.json");var gateway=new Gateway();var service=service(StateDocument.local(file),gateway);String id=submit(service);service.publishNext();gateway.failDelete=true;
        assertThrows(ResponseStatusException.class,()->service.delete("a",id));assertEquals("DELETING",service.read("a").entries().getFirst().deliveryState());
        assertThrows(ResponseStatusException.class,()->service.thread("a",id,""));
        gateway.failDelete=false;var restarted=service(StateDocument.local(file),gateway);restarted.delete("a",id);assertTrue(restarted.read("a").entries().isEmpty());assertEquals(2,gateway.removed);
    }
    @Test void persistenceFailureBeforeSlackLeavesRemoteUntouched(){
        class Document implements StateDocument {byte[] bytes;boolean fail;public byte[] read(){return bytes;}public void write(byte[] value){if(fail)throw new IllegalStateException("not saved");bytes=value;}}
        var document=new Document();var gateway=new Gateway();var service=service(document,gateway);String id=submit(service);service.publishNext();document.fail=true;
        assertThrows(IllegalStateException.class,()->service.delete("a",id));assertEquals(0,gateway.removed);assertEquals("PUBLISHED",service.read("a").entries().getFirst().deliveryState());
    }
    @Test void roleAndAcademyAreCheckedBeforeContactingSlack(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);String id=submit(service);service.publishNext();var api=new SlackNewsController(new DemoController(clock),service);
        assertTrue(api.read("owner","a").getBody().canDelete());assertTrue(api.read("manager-a","a").getBody().canDelete());assertFalse(api.read("teacher-minseong-a","a").getBody().canDelete());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.delete("teacher-minseong-a","a",id)).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.delete("manager-a","b",id)).getStatusCode().value());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->api.delete("owner","b",id)).getStatusCode().value());assertEquals(0,gateway.removed);
        assertEquals(204,api.delete("manager-a","a",id).getStatusCode().value());assertEquals(1,gateway.removed);
    }
    @Test void unknownPublicationCannotBeHiddenBeforeRemoteMessageIsIdentified(){
        var gateway=new Gateway();var service=service(StateDocument.local(null),gateway);String id=submit(service);gateway.failure=new SlackNewsGateway.Failure("uncertain",true);service.publishNext();
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.delete("a",id)).getStatusCode().value());assertEquals(0,gateway.removed);assertEquals(1,service.read("a").entries().size());
    }
}
