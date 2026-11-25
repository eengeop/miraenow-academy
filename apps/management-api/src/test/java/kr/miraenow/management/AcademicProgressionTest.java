package kr.miraenow.management;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AcademicProgressionTest {
    @Test void decemberBoundaryAndRepeatedReads(){
        var before=AcademicProgression.apply("가상초","초5",2026,"ACTIVE",LocalDate.of(2026,11,30));
        assertEquals("초5",before.grade());
        var after=AcademicProgression.apply(before.school(),before.grade(),before.academicYear(),before.status(),LocalDate.of(2026,12,1));
        assertEquals("초6",after.grade());assertEquals("가상초",after.school());assertEquals(2027,after.academicYear());
        assertEquals(after,AcademicProgression.apply(after.school(),after.grade(),after.academicYear(),after.status(),LocalDate.of(2026,12,31)));
    }
    @Test void transitionClearsOldSchool(){
        var middle=AcademicProgression.apply("가상초","초6",2026,"ACTIVE",LocalDate.of(2026,12,1));
        assertEquals("중1",middle.grade());assertEquals("",middle.school());
        var high=AcademicProgression.apply("가상중","중3",2026,"ACTIVE",LocalDate.of(2026,12,1));
        assertEquals("고1",high.grade());assertEquals("",high.school());
    }
    @Test void seniorGraduatesInSeptemberButNewDecemberSeniorDoesNot(){
        assertEquals("ACTIVE",AcademicProgression.apply("가상고","고3",2026,"ACTIVE",LocalDate.of(2026,8,31)).status());
        assertEquals("WITHDRAWN",AcademicProgression.apply("가상고","고3",2026,"ACTIVE",LocalDate.of(2026,9,1)).status());
        var next=AcademicProgression.apply("가상고","고2",2026,"ACTIVE",LocalDate.of(2026,12,1));
        assertEquals("고3",next.grade());assertEquals("ACTIVE",next.status());
        assertEquals("WITHDRAWN",AcademicProgression.apply(next.school(),next.grade(),next.academicYear(),next.status(),LocalDate.of(2027,9,1)).status());
        assertEquals("WITHDRAWN",AcademicProgression.apply("가상고","고2",2026,"ACTIVE",LocalDate.of(2028,1,1)).status());
    }
    @Test void studentArchiveAndSchoolEditWorkWithoutChangingFees(){
        var before=new DemoController(Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"),ZoneId.of("Asia/Seoul")));
        var student=before.students("owner","b").get(0);
        assertEquals("초6",student.get("grade"));
        var api=new DemoController(Clock.fixed(Instant.parse("2026-09-01T00:00:00Z"),ZoneId.of("Asia/Seoul")));
        var senior=api.create("owner","a",new DemoController.Enrollment("가상졸업","가상고","고3",List.of(new DemoController.Course("국어",123000))));
        assertEquals("WITHDRAWN",senior.get("status"));
        var updated=api.updateContact("owner","a",(String)senior.get("id"),new DemoController.ContactInput("","","","가상학교"));
        assertEquals("가상학교",updated.get("school"));assertEquals(senior.get("courses"),updated.get("courses"));
        assertTrue(api.lessons("owner","a").stream().noneMatch(l->l.studentId().equals(senior.get("id"))));
    }
}
