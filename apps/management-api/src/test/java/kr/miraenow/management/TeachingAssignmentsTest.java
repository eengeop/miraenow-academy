package kr.miraenow.management;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class TeachingAssignmentsTest {
    private DemoController api(){return new DemoController(Clock.fixed(Instant.parse("2026-11-25T00:00:00Z"),ZoneId.of("Asia/Seoul")));}

    @Test void gradeBoundariesAndAcademyIsolation(){
        for(String grade:List.of("초1","초6","중1"))assertEquals("민성T",TeachingAssignments.primary("a",grade,"수학"));
        for(String grade:List.of("중2","중3","고1","고3"))assertEquals("도형T",TeachingAssignments.primary("a",grade,"수학"));
        for(String grade:List.of("초3","초4","고1","고3"))assertEquals("원장님",TeachingAssignments.primary("a",grade,"국어"));
        for(String grade:List.of("초5","초6","중1","중3"))assertEquals("선아T",TeachingAssignments.primary("a",grade,"국어"));
        assertEquals("담당 미정",TeachingAssignments.primary("a","초2","국어"));
        assertEquals("담당 미정",TeachingAssignments.primary("a","고1","영어"));
        assertEquals("담당 미정",TeachingAssignments.primary("b","초5","수학"));
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api().timetableConfig("teacher-b","a")).getStatusCode().value());
    }

    @Test void clinicFacilitatorDoesNotReplacePrimaryTeacher(){
        var api=api();
        var assistant=api.schedule("owner","a",new DemoController.ScheduleInput("a-1","국어",1,"14:30","16:00","국어클",null));
        assertEquals("원장님",assistant.primaryTeacher());assertEquals("국어 조교",assistant.facilitator());
        var teacher=api.schedule("owner","a",new DemoController.ScheduleInput("a-1","국어",3,"14:30","16:00","국어클","원장님"));
        assertEquals("원장님",teacher.primaryTeacher());assertEquals("원장님",teacher.facilitator());
        assertEquals("국어정",api.lessons("owner","a").getFirst().sector());
    }

    @Test void rejectsWrongSubjectSectorAndPreservesStaggeredAttendance(){
        var api=api();
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.schedule("owner","a",
            new DemoController.ScheduleInput("a-1","국어",1,"09:00","10:00","도형T","원장님"))).getStatusCode().value());
        assertEquals(6,api.lessons("owner","a").size());
        assertEquals("14:30",api.lessons("owner","a").getFirst().start());
        assertEquals("15:00",api.lessons("owner","a").getLast().start());
        assertEquals("18:30",api.lessons("owner","a").getLast().end());
        assertEquals("수학",api.lessons("teacher-b","b").getFirst().sector());
    }

    @Test void weeklyHeadersMatchWeekdayDifferencesAndDoNotLeakToOtherAcademy(){
        var week=TeachingAssignments.week("a");
        assertEquals(List.of(7,7,7,7,8,6,4),week.stream().map(d->d.columns().size()).toList());
        assertEquals("과학특",week.get(3).columns().getLast().label());
        assertEquals("과학",week.get(3).columns().getLast().sector());
        assertEquals("정규",week.get(4).columns().get(2).label());
        assertNull(week.get(4).columns().get(2).sector());
        assertEquals("민성T/정우T",week.get(5).columns().getFirst().label());
        assertEquals("민성T",week.get(5).columns().getFirst().sector());
        assertEquals("도형T",week.getLast().columns().getFirst().sector());
        assertTrue(TeachingAssignments.week("b").stream().allMatch(d->d.columns().size()==6));
        assertFalse(TeachingAssignments.week("b").toString().contains("민성"));
    }

    @Test void lessonColorAndLateEveningBoundaryArePreserved(){
        var api=api();
        var colored=api.schedule("owner","a",new DemoController.ScheduleInput("a-1","국어",1,"22:00","22:30","국어정","원장님","#D9D2E9"));
        assertEquals("#d9d2e9",colored.color());
        assertEquals("22:30",colored.end());
        assertEquals("#d9d2e9",api.lessons("owner","a").getLast().color());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.schedule("owner","a",
            new DemoController.ScheduleInput("a-1","국어",3,"22:00","22:31"))).getStatusCode().value());
    }
}
