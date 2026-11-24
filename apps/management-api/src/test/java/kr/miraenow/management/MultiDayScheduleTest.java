package kr.miraenow.management;

import jakarta.validation.Validation;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class MultiDayScheduleTest {
    private DemoController api(){return new DemoController(Clock.fixed(Instant.parse("2026-11-25T00:00:00Z"),ZoneId.of("Asia/Seoul")));}
    private DemoController.ScheduleInput slot(int day,String start,String end){
        return new DemoController.ScheduleInput("a-1","국어",day,start,end,"국어정","원장님","#ffe599");
    }

    @Test void savesThreeDaysWithIndependentTimesAndColor(){
        var api=api();
        var saved=api.scheduleBatch("manager-a","a",new DemoController.ScheduleBatch(List.of(
            slot(1,"14:30","16:00"),slot(3,"18:30","20:00"),slot(5,"20:00","22:30"))));
        assertEquals(3,saved.size());assertEquals(9,api.lessons("owner","a").size());
        assertEquals(List.of(1,3,5),saved.stream().map(DemoController.Lesson::day).toList());
        assertEquals(List.of("14:30","18:30","20:00"),saved.stream().map(DemoController.Lesson::start).toList());
        assertEquals(List.of("16:00","20:00","22:30"),saved.stream().map(DemoController.Lesson::end).toList());
        assertTrue(saved.stream().allMatch(l->l.color().equals("#ffe599")));
    }

    @Test void laterConflictDoesNotLeaveEarlierDaySaved(){
        var api=api();
        var error=assertThrows(ResponseStatusException.class,()->api.scheduleBatch("owner","a",new DemoController.ScheduleBatch(List.of(
            slot(1,"14:30","16:00"),slot(2,"15:00","16:00")))));
        assertEquals(409,error.getStatusCode().value());assertTrue(error.getReason().contains("화요일"));
        assertEquals(6,api.lessons("owner","a").size());
    }

    @Test void invalidTimeAndDuplicateDaysSaveNothing(){
        var api=api();
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.scheduleBatch("owner","a",new DemoController.ScheduleBatch(List.of(
            slot(1,"14:30","16:00"),slot(3,"22:00","22:31"))))).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.scheduleBatch("owner","a",new DemoController.ScheduleBatch(List.of(
            slot(1,"14:30","16:00"),slot(1,"18:30","20:00"))))).getStatusCode().value());
        assertEquals(6,api.lessons("owner","a").size());
    }

    @Test void batchKeepsAcademyAndSubjectRestrictions(){
        var api=api();
        var batch=new DemoController.ScheduleBatch(List.of(slot(1,"14:30","16:00")));
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.scheduleBatch("teacher-b","a",batch)).getStatusCode().value());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->api.scheduleBatch("teacher-b","b",batch)).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.scheduleBatch("owner","a",new DemoController.ScheduleBatch(List.of(
            new DemoController.ScheduleInput("a-1","과학",1,"14:30","16:00"))))).getStatusCode().value());
        assertEquals(6,api.lessons("owner","a").size());assertEquals(2,api.lessons("owner","b").size());
    }

    @Test void nestedRequestValidationRejectsEmptyBatchInvalidDayAndColor(){
        try(var factory=Validation.buildDefaultValidatorFactory()){
            var validator=factory.getValidator();
            assertFalse(validator.validate(new DemoController.ScheduleBatch(List.of())).isEmpty());
            var invalid=new DemoController.ScheduleInput("a-1","국어",0,"14:30","16:00",null,null,"red");
            assertEquals(2,validator.validate(new DemoController.ScheduleBatch(List.of(invalid))).size());
        }
    }
}
