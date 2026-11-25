package kr.miraenow.management;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class LessonBlockTest {
 @TempDir Path directory;
 TimetableArchiveTest.MovingClock clock(){return new TimetableArchiveTest.MovingClock("2026-11-26T00:00:00Z");}
 @Test void colorAndRemovalAffectOnlyTheSelectedDayAndPreserveStudentsAndArchivesAcrossRestart(){
  var clock=new TimetableArchiveTest.MovingClock("2026-10-31T14:59:59Z");var file=directory.resolve("timetable.json");var api=new DemoController(clock,file);api.archiveMonth();var snapshot=api.archivedTimetable("owner","a","2026-10");clock.at("2026-11-26T00:00:00Z");
  var monday=api.schedule("owner","a",new DemoController.ScheduleInput("a-1","국어",1,"14:30","18:00"));
  var block=api.lessons("owner","a").stream().filter(lesson->lesson.day()==2).toList();var students=api.students("owner","a");api.createPlan("owner","a",new DemoController.PlanInput("2026-12",true));
  var colored=api.changeBlockColor("owner","a",new DemoController.BlockInput(block,"#FFe599"));assertEquals(6,colored.size());assertTrue(colored.stream().allMatch(lesson->lesson.color().equals("#ffe599")));assertEquals(block.stream().map(DemoController.Lesson::id).toList(),colored.stream().map(DemoController.Lesson::id).toList());assertEquals(monday,api.lessons("owner","a").stream().filter(lesson->lesson.day()==1).findFirst().orElseThrow());
  var restarted=new DemoController(clock,file);assertEquals(colored,restarted.lessons("owner","a").stream().filter(lesson->lesson.day()==2).toList());restarted.removeBlock("owner","a",new DemoController.BlockInput(colored,null));
  assertEquals(List.of(monday),restarted.lessons("owner","a"));assertEquals(students,restarted.students("owner","a"));assertEquals(snapshot,restarted.archivedTimetable("owner","a","2026-10"));assertEquals(7,((List<?>)restarted.planView("owner","a","2026-12").get("lessons")).size());assertEquals(List.of(monday),new DemoController(clock,file).lessons("owner","a"));
 }
 @Test void staleOrMissingMemberRejectsTheWholeRequestAndScopeCannotCrossAcademies(){
  var api=new DemoController(clock());var original=api.lessons("owner","a");var moved=api.editLesson("owner","a","lesson-a-6",new DemoController.ScheduleInput("a-6","국어",2,"15:30","18:30"));var before=api.lessons("owner","a");
  assertEquals(409,assertThrows(ResponseStatusException.class,()->api.changeBlockColor("owner","a",new DemoController.BlockInput(original,"#ffe599"))).getStatusCode().value());assertEquals(before,api.lessons("owner","a"));
  assertEquals(409,assertThrows(ResponseStatusException.class,()->api.removeBlock("owner","a",new DemoController.BlockInput(original,null))).getStatusCode().value());assertEquals(before,api.lessons("owner","a"));
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.removeBlock("teacher-b","a",new DemoController.BlockInput(before,null))).getStatusCode().value());
  var foreign=api.lessons("owner","b").getFirst();assertEquals(404,assertThrows(ResponseStatusException.class,()->api.removeBlock("owner","a",new DemoController.BlockInput(List.of(before.getFirst(),foreign),null))).getStatusCode().value());assertEquals(before,api.lessons("owner","a"));
  assertThrows(ResponseStatusException.class,()->api.changeBlockColor("owner","a",new DemoController.BlockInput(before,"red")));assertEquals(before,api.lessons("owner","a"));
  assertThrows(ResponseStatusException.class,()->api.removeBlock("owner","a",new DemoController.BlockInput(List.of(moved,moved),null)));
 }
 @Test void filteredSubsetAndDefaultColorWorkButUnrelatedBlocksCannotBeCombined(){
  var api=new DemoController(clock());var all=api.lessons("owner","a");var subset=all.subList(0,2);
  var colored=api.changeBlockColor("owner","a",new DemoController.BlockInput(subset,"#ffe599"));assertNull(api.lessons("owner","a").get(2).color());
  var defaults=api.changeBlockColor("owner","a",new DemoController.BlockInput(colored,null));assertTrue(defaults.stream().allMatch(lesson->lesson.color()==null));
  var monday=api.schedule("owner","a",new DemoController.ScheduleInput("a-1","국어",1,"14:30","18:00"));
  assertThrows(ResponseStatusException.class,()->api.removeBlock("owner","a",new DemoController.BlockInput(List.of(monday,all.getFirst()),null)));
  var late=api.schedule("owner","a",new DemoController.ScheduleInput("a-1","국어",2,"19:00","20:00"));
  assertThrows(ResponseStatusException.class,()->api.removeBlock("owner","a",new DemoController.BlockInput(List.of(all.getFirst(),late),null)));
 }
 @Test void planActionsStayInTheirOwnMonthAndRoleScopeAndValidateRequests(){
  var api=new DemoController(clock(),directory.resolve("timetable.json"));var current=api.lessons("owner","a");var dec=api.createPlan("owner","a",new DemoController.PlanInput("2026-12",true));var jan=api.createPlan("owner","a",new DemoController.PlanInput("2027-01",true));
  var colored=api.changePlanBlockColor("manager-a","a","2026-12",new DemoController.BlockInput(dec.lessons(),"#d9ead3"));assertEquals(current,api.lessons("owner","a"));
  assertEquals(jan.lessons(),api.planView("owner","a","2027-01").get("lessons"));
  api.removePlanBlock("owner","a","2026-12",new DemoController.BlockInput(colored,null));assertTrue(((List<?>)api.planView("owner","a","2026-12").get("lessons")).isEmpty());assertEquals(current,api.lessons("owner","a"));
  assertThrows(ResponseStatusException.class,()->api.changePlanBlockColor("owner","a","2026-11",new DemoController.BlockInput(current,"#ffe599")));
  try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){
   var validator=factory.getValidator();assertFalse(validator.validate(new DemoController.BlockInput(List.of(),null)).isEmpty());assertFalse(validator.validate(new DemoController.BlockInput(current,"wrong")).isEmpty());
  }
 }
}
