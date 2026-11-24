package kr.miraenow.management;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class TimetableArchiveTest {
    @TempDir Path directory;
    static class MovingClock extends Clock {
        private Instant time;
        MovingClock(String value){time=Instant.parse(value);}
        void at(String value){time=Instant.parse(value);}
        public ZoneId getZone(){return ZoneId.of("Asia/Seoul");}
        public Clock withZone(ZoneId zone){return Clock.fixed(time,zone);}
        public Instant instant(){return time;}
    }
    @Test void capturesLastSecondAndPreservesPrePromotionSnapshotAcrossRestart(){
        var clock=new MovingClock("2026-11-30T14:59:58Z");var file=directory.resolve("timetable.json");var api=new DemoController(clock,file);
        assertTrue(((List<?>)api.timetableMonths("owner","a").get("archives")).isEmpty());
        clock.at("2026-11-30T14:59:59Z");api.archiveMonth();api.archiveMonth();
        assertEquals(1,((List<?>)api.timetableMonths("owner","a").get("archives")).size());
        var snapshot=api.archivedTimetable("owner","a","2026-11");
        assertEquals("2026년 11월 시간표",snapshot.name());assertEquals("SCHEDULED",snapshot.source());assertEquals(6,snapshot.lessons().size());assertEquals("#d9d2e9",snapshot.lessons().getFirst().color());assertFalse(snapshot.capturedAt().contains("["));
        clock.at("2026-11-30T15:00:00Z");
        assertEquals("2026년 12월 시간표",api.timetableMonths("owner","a").get("name"));
        assertEquals("고2",api.students("owner","a").getFirst().get("grade"));
        assertEquals("고1",api.archivedTimetable("owner","a","2026-11").students().getFirst().grade());
        api.editLesson("owner","a","lesson-a-1",new DemoController.ScheduleInput("a-1","국어",3,"19:00","20:00"));
        assertEquals(2,api.archivedTimetable("owner","a","2026-11").lessons().getFirst().day());
        var restarted=new DemoController(clock,file);
        assertEquals(3,restarted.lessons("owner","a").getFirst().day());
        assertEquals(snapshot,restarted.archivedTimetable("owner","a","2026-11"));
        assertFalse(snapshot.toString().contains("monthlyFee"));assertFalse(snapshot.toString().contains("parentPhone"));
    }
    @Test void offlineRolloverRecoversLastSavedMonthWithoutInventingMissingMonths(){
        var clock=new MovingClock("2026-11-29T12:00:00Z");var file=directory.resolve("timetable.json");
        var api=new DemoController(clock,file);api.lessons("owner","a");
        clock.at("2027-01-02T00:00:00Z");var restarted=new DemoController(clock,file);
        var history=(List<?>)restarted.timetableMonths("owner","a").get("archives");assertEquals(1,history.size());
        var snapshot=restarted.archivedTimetable("owner","a","2026-11");assertEquals("RECOVERED",snapshot.source());assertEquals("고1",snapshot.students().getFirst().grade());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->restarted.archivedTimetable("owner","a","2026-12")).getStatusCode().value());
    }
    @Test void lastSecondChangesAreCapturedAndAcademiesStayIsolated(){
        var clock=new MovingClock("2026-02-28T14:59:59Z");var api=new DemoController(clock,directory.resolve("timetable.json"));api.archiveMonth();
        api.editLesson("owner","a","lesson-a-1",new DemoController.ScheduleInput("a-1","국어",1,"19:00","20:00"));
        assertEquals(1,api.archivedTimetable("owner","a","2026-02").lessons().getFirst().day());
        assertEquals(2,api.archivedTimetable("teacher-b","b","2026-02").lessons().size());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.archivedTimetable("teacher-b","a","2026-02")).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.timetableMonths("manager-a","b")).getStatusCode().value());
    }
    @Test void editKeepsIdentityAndRejectsConflictWithoutChangingOriginal(){
        var api=new DemoController(Clock.fixed(Instant.parse("2026-11-25T00:00:00Z"),ZoneId.of("Asia/Seoul")));
        var moved=api.editLesson("owner","a","lesson-a-1",new DemoController.ScheduleInput("a-1","국어",1,"19:00","20:00"));
        assertEquals("lesson-a-1",moved.id());assertEquals("원장님",moved.primaryTeacher());assertEquals(6,api.lessons("owner","a").size());
        api.schedule("owner","a",new DemoController.ScheduleInput("a-1","국어",3,"14:00","15:00"));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->api.editLesson("owner","a",moved.id(),new DemoController.ScheduleInput("a-1","국어",3,"14:30","16:00"))).getStatusCode().value());
        assertEquals(moved,api.lessons("owner","a").getFirst());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->api.editLesson("teacher-b","b",moved.id(),new DemoController.ScheduleInput("a-1","국어",1,"12:00","13:00"))).getStatusCode().value());
    }
    @Test void unreadableStorageIsNotSilentlyReplaced()throws Exception{
        Path file=directory.resolve("timetable.json");Files.writeString(file,"broken data");
        assertThrows(IllegalStateException.class,()->new TimetableStore(file));assertEquals("broken data",Files.readString(file));
    }
}
