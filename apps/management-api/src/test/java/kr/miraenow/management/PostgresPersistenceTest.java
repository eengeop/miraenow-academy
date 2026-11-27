package kr.miraenow.management;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="MIRAENOW_TEST_DB_URL",matches=".+")
class PostgresPersistenceTest {
    @TempDir Path directory;
    static String url;
    static final String USER="codex_test",PASSWORD="local-test-only";
    final Clock clock=Clock.fixed(Instant.parse("2026-11-26T10:00:00Z"),ZoneOffset.UTC);
    @BeforeAll static void requireIsolatedLocalDatabase()throws Exception{
        url=System.getenv("MIRAENOW_TEST_DB_URL");
        assertTrue(url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/miraenow_test"),"Only the explicitly created local test database is allowed");
        try(var connection=DriverManager.getConnection(url,USER,PASSWORD);var statement=connection.createStatement()){
            try(var result=statement.executeQuery("SELECT current_user")){assertTrue(result.next());assertEquals(USER,result.getString(1));}
            statement.execute("DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='anon') THEN CREATE ROLE anon NOLOGIN; END IF; IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='authenticated') THEN CREATE ROLE authenticated NOLOGIN; END IF; END $$;");
        }
    }
    StateStorage storage(String namespace){return new StateStorage(directory.toString(),"postgres",url,USER,PASSWORD,namespace);}
    String namespace(){return "test-"+UUID.randomUUID();}
    @Test void encryptedSlackUserConnectionSurvivesPostgresRestart(){
        String namespace=namespace();var original=storage(namespace);var provider=new SlackAccountLinksTest.Provider();
        var links=new SlackAccountLinks(original.document("slack-accounts"),SlackAccountLinksTest.settings(),provider,account->true,clock);
        links.complete(SlackAccountLinksTest.state(links.start("teacher-a")),"temporary-code");original.close();
        var restarted=storage(namespace);var loaded=new SlackAccountLinks(restarted.document("slack-accounts"),SlackAccountLinksTest.settings(),provider,account->true,clock);
        assertTrue(loaded.status("teacher-a").connected());assertEquals("xoxp-fictional-user-token",loaded.tokenFor("T0123456789","U0123456789","a"));loaded.disconnect("teacher-a");
        var finalStorage=storage(namespace);assertFalse(new SlackAccountLinks(finalStorage.document("slack-accounts"),SlackAccountLinksTest.settings(),provider,account->true,clock).status("teacher-a").connected());
    }
    @Test void deletedSlackNewsStaysDeletedInPostgresAndIsNotPublishedAgain(){
        String namespace=namespace();var original=storage(namespace);var gateway=new SlackDeletionTest.Gateway();
        var news=new SlackNewsService(original.document("slack-command-news"),clock,"T0123456789",Map.of("a","C0123456789"),gateway);
        var draft=news.open("T0123456789","C0123456789","U0123456789","/보강","delete-trigger");
        news.submit(draft.id(),"T0123456789","U0123456789","가상 DB 삭제 시험");news.publishNext();news.delete("a",draft.id());original.close();
        var restarted=storage(namespace);var loaded=new SlackNewsService(restarted.document("slack-command-news"),clock,"T0123456789",Map.of("a","C0123456789"),gateway);
        loaded.publishNext();loaded.delete("a",draft.id());assertTrue(loaded.read("a").entries().isEmpty());assertEquals(1,gateway.posted);assertEquals(0,gateway.checked);
    }
    @Test void allSixAggregatesSurviveAWholeApplicationRestartWithoutLocalFiles(){
        String namespace=namespace();var storage=storage(namespace);var api=new DemoController(clock,storage,true);
        var student=api.create("owner","a",new DemoController.Enrollment("가상 DB학생","가상초","초5",List.of(new DemoController.Course("수학",220000)),"000-0000-0000","","가상 메모"));
        String id=(String)student.get("id");api.schedule("owner","a",new DemoController.ScheduleInput(id,"수학",1,"10:00","11:00"));
        api.chooseMyStudent("teacher-dohyeong-a","a",id,new DemoController.RosterChoice("INCLUDE"));
        var note=api.addMyStudentNote("teacher-dohyeong-a","a",id,new DemoController.StudentNote("진도","가상 DB 진도",true));
        var rate=api.tuitionRates("owner","a").getFirst();api.editRate("owner","a",rate.id(),new TuitionCatalog.RateInput(rate.subject(),rate.level(),rate.course(),123456,rate.basis(),"가상 원비 수정",rate.grades(),rate.weeklyLessons()));
        api.createFolder("owner","a","materials",new DemoController.FolderInput("가상 DB폴더",null));
        api.recordTestMessage("owner","a",new DemoController.TestMessage("가상 시험 메시지",List.of(new DemoController.MessageRecipient(id,"학생")),0,null));
        var gateway=new SlackPublicationTest.Gateway();
        var slack=new SlackNewsService(storage.document("slack-command-news"),clock,"T0123456789",Map.of("a","C0123456789"),gateway);
        var draft=slack.open("T0123456789","C0123456789","U0123456789","/보강","fake-trigger");slack.submit(draft.id(),"T0123456789","U0123456789","가상 보강 DB 시험");
        slack.publishNext();assertEquals(1,gateway.posted);
        storage.close();var restartedStorage=storage(namespace);var restarted=new DemoController(clock,restartedStorage,true);
        assertTrue(restarted.students("owner","a").stream().anyMatch(s->id.equals(s.get("id"))));
        assertTrue(restarted.lessons("owner","a").stream().anyMatch(l->l.studentId().equals(id)));
        assertEquals(List.of(note),restarted.myStudentNotes("teacher-dohyeong-a","a",id));assertTrue(restarted.myStudentNotes("owner","a",id).isEmpty());
        assertEquals(123456,restarted.tuitionRates("owner","a").getFirst().amount());
        assertTrue(restarted.library("owner","a","materials").folders().stream().anyMatch(f->f.name().equals("가상 DB폴더")));
        assertEquals(1,restarted.messageHistory("owner","a").size());assertTrue(restarted.messageHistory("teacher-b","b").isEmpty());
        var restartedSlack=new SlackNewsService(restartedStorage.document("slack-command-news"),clock,"T0123456789",Map.of("a","C0123456789"),gateway);
        assertEquals(1,restartedSlack.read("a").entries().size());assertTrue(restartedSlack.read("b").entries().isEmpty());
        restartedSlack.submit(draft.id(),"T0123456789","U0123456789","재전송");assertEquals(1,restartedSlack.read("a").entries().size());
        restartedSlack.publishNext();assertEquals(1,gateway.posted);
        assertEquals("PUBLISHED",restartedSlack.read("a").entries().getFirst().deliveryState());
        assertEquals("가상 작성자",restartedSlack.read("a").entries().getFirst().authorName());
        assertFalse(Files.exists(directory.resolve("timetable.json")));assertFalse(Files.exists(directory.resolve("slack-command-news.json")));
    }
    @Test void staleWriterCannotOverwriteACommittedChangeAndMustRestart(){
        String namespace=namespace();var first=storage(namespace);var second=storage(namespace);
        var a=first.document("messages");var b=second.document("messages");assertNull(a.read());assertNull(b.read());
        a.write("{\"value\":1}".getBytes(StandardCharsets.UTF_8));
        assertThrows(ResponseStatusException.class,()->b.write("{\"value\":2}".getBytes(StandardCharsets.UTF_8)));
        assertThrows(ResponseStatusException.class,second::check);
        var loaded=storage(namespace).document("messages");assertEquals("{\"value\": 1}",new String(loaded.read(),StandardCharsets.UTF_8));
    }
    @Test void noteDeletionIsPersistedInPostgresAndOtherNotesRemain(){
        String namespace=namespace();var originalStorage=storage(namespace);var api=new DemoController(clock,originalStorage,true);
        var note=api.addMyStudentNote("owner","a","a-1",new DemoController.StudentNote("진도","가상 DB 삭제 시험",true));
        var kept=api.addMyStudentNote("owner","a","a-1",new DemoController.StudentNote("기타","가상 DB 유지 시험",false));
        api.removeMyStudentNote("owner","a","a-1",note.id());originalStorage.close();
        try(var restartedStorage=storage(namespace)){
            var restarted=new DemoController(clock,restartedStorage,true);assertEquals(List.of(kept),restarted.myStudentNotes("owner","a","a-1"));
        }
    }
    @Test void unchangedReadsDoNotRewriteDatabaseAndNamespacesAreSeparate()throws Exception{
        String namespace=namespace();var storage=storage(namespace);var document=storage.document("messages");document.read();
        document.write("{\"a\":1,\"b\":2}".getBytes(StandardCharsets.UTF_8));document.write("{\"b\":2,\"a\":1}".getBytes(StandardCharsets.UTF_8));
        try(var connection=DriverManager.getConnection(url,USER,PASSWORD);var statement=connection.prepareStatement("SELECT revision FROM miraenow_private.app_documents WHERE namespace=? AND document_key='messages'")){
            statement.setString(1,namespace);try(var result=statement.executeQuery()){assertTrue(result.next());assertEquals(1,result.getLong(1));}
        }
        assertNull(storage(namespace()).document("messages").read());
    }
    @Test void supabaseBrowserRolesCannotReadPrivateDocuments()throws Exception{
        storage(namespace());try(var connection=DriverManager.getConnection(url,USER,PASSWORD);var statement=connection.createStatement()){
            statement.execute("SET ROLE anon");assertThrows(SQLException.class,()->statement.executeQuery("SELECT * FROM miraenow_private.app_documents"));statement.execute("RESET ROLE");
            statement.execute("SET ROLE authenticated");assertThrows(SQLException.class,()->statement.executeQuery("SELECT * FROM miraenow_private.app_documents"));
        }
    }
    @Test void databaseFailureHasNoLocalFallbackOrCredentialInError(){
        var error=assertThrows(IllegalStateException.class,()->new StateStorage(directory.toString(),"postgres","jdbc:postgresql://127.0.0.1:1/miraenow_test",USER,"private-secret",namespace()));
        assertFalse(error.toString().contains("private-secret"));assertNull(error.getCause());assertFalse(Files.exists(directory.resolve("timetable.json")));
    }
}
