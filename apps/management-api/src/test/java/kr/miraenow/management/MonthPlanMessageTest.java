package kr.miraenow.management;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class MonthPlanMessageTest {
 @TempDir Path directory;
 TimetableArchiveTest.MovingClock clock(){return new TimetableArchiveTest.MovingClock("2026-11-26T00:00:00Z");}
 DemoController.GroupInput group(List<String> students,int day){return new DemoController.GroupInput(students,List.of(new DemoController.ScheduleInput(students.getFirst(),"국어",day,"15:30","18:00")));}
 @Test void groupSaveIsAtomicAndAcademyScoped(){
  var api=new DemoController(clock());
  var ids=List.of("a-1","a-2","a-3","a-4","a-5","a-6");
  assertEquals(6,api.scheduleGroup("owner","a",group(ids,1)).size());assertEquals(12,api.lessons("owner","a").size());
  api.schedule("owner","a",new DemoController.ScheduleInput("a-6","국어",3,"16:00","17:00"));
  assertEquals(409,assertThrows(ResponseStatusException.class,()->api.scheduleGroup("owner","a",group(ids,3))).getStatusCode().value());assertEquals(13,api.lessons("owner","a").size());
  assertThrows(ResponseStatusException.class,()->api.scheduleGroup("owner","a",group(List.of("a-1","b-1"),4)));assertEquals(13,api.lessons("owner","a").size());
  assertThrows(ResponseStatusException.class,()->api.scheduleGroup("owner","a",group(List.of("a-1","a-1"),4)));
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.scheduleGroup("teacher-b","a",group(ids,4))).getStatusCode().value());
 }
 @Test void futurePlanStaysSeparateThenActivatesAfterSnapshotAcrossRestart(){
  var time=clock();var file=directory.resolve("timetable.json");var api=new DemoController(time,file);
  var plan=api.createPlan("owner","a",new DemoController.PlanInput("2026-12",true));
  assertEquals(6,plan.lessons().size());assertNotEquals("lesson-a-1",plan.lessons().getFirst().id());
  var old=plan.lessons().getFirst();api.editPlanLesson("owner","a","2026-12",old.id(),new DemoController.ScheduleInput(old.studentId(),"국어",1,"19:00","20:00"));
  assertEquals(2,api.lessons("owner","a").getFirst().day());
  assertEquals(409,assertThrows(ResponseStatusException.class,()->api.createPlan("owner","a",new DemoController.PlanInput("2026-12",false))).getStatusCode().value());
  assertThrows(ResponseStatusException.class,()->api.createPlan("owner","a",new DemoController.PlanInput("2026-11",false)));
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.createPlan("teacher-b","b",new DemoController.PlanInput("2026-12",false))).getStatusCode().value());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.planView("teacher-b","b","2026-12")).getStatusCode().value());
  var restarted=new DemoController(time,file);assertEquals(6,((List<?>)restarted.planView("owner","a","2026-12").get("lessons")).size());
  time.at("2026-11-30T15:00:00Z");var active=restarted.lessons("owner","a");
  assertEquals(1,active.getFirst().day());assertEquals(2,restarted.archivedTimetable("owner","a","2026-11").lessons().getFirst().day());
  assertEquals("고1",restarted.archivedTimetable("owner","a","2026-11").students().getFirst().grade());
  assertEquals("고2",restarted.students("owner","a").getFirst().get("grade"));
  assertTrue(((List<?>)restarted.timetableMonths("owner","a").get("plans")).isEmpty());assertEquals(2,restarted.lessons("owner","b").size());
 }
 @Test void blankPlanCanBeFilledAndEditedWithoutTouchingCurrent(){
  var api=new DemoController(clock(),directory.resolve("timetable.json"));api.createPlan("owner","a",new DemoController.PlanInput("2026-12",false));
  var saved=api.schedulePlanGroup("owner","a","2026-12",group(List.of("a-1","a-2"),1));
  assertEquals(6,api.lessons("owner","a").size());assertEquals(2,saved.size());
  api.removePlanLesson("owner","a","2026-12",saved.getFirst().id());assertEquals(1,((List<?>)api.planView("owner","a","2026-12").get("lessons")).size());
  assertThrows(ResponseStatusException.class,()->api.schedulePlanGroup("owner","a","2026-12",group(List.of("a-2","a-3"),1)));assertEquals(1,((List<?>)api.planView("owner","a","2026-12").get("lessons")).size());
 }
 @Test void recordsAreExplicitlyUnsentAndPersistWithAuthoritativeRecipientData(){
  var time=clock();var file=directory.resolve("timetable.json");var api=new DemoController(time,file);
  api.updateContact("owner","a","a-1",new DemoController.ContactInput("000-0000-0001","","","가상고","000-0000-0002","000-0000-0003"));
  var student=new DemoController.MessageRecipient("a-1","학생");var mother=new DemoController.MessageRecipient("a-1","모");
  var result=api.recordTestMessage("manager-a","a",new DemoController.TestMessage("가상 시험 메시지",List.of(student,mother,student),1,null));
  assertEquals(2,result.size());assertEquals("000-0000-0003",result.get(1).recipientPhone());assertEquals("시험 저장(미발송)",result.getFirst().status());assertNull(result.getFirst().deliveredAt());assertEquals("",result.getFirst().senderPhone());
  assertEquals(2,new DemoController(time,file).messageHistory("owner","a").size());assertTrue(api.messageHistory("teacher-b","b").isEmpty());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.messageHistory("teacher-b","a")).getStatusCode().value());
  assertThrows(ResponseStatusException.class,()->api.recordTestMessage("owner","a",new DemoController.TestMessage("시험",List.of(student,new DemoController.MessageRecipient("a-2","모")),0,null)));assertEquals(2,api.messageHistory("owner","a").size());
  assertThrows(ResponseStatusException.class,()->api.recordTestMessage("owner","a",new DemoController.TestMessage("시험",List.of(new DemoController.MessageRecipient("b-1","학생")),0,null)));
  assertThrows(ResponseStatusException.class,()->api.recordTestMessage("owner","a",new DemoController.TestMessage("시험",List.of(student),0,"2026-11-25T10:00:00+09:00")));
  var reserved=api.recordTestMessage("owner","a",new DemoController.TestMessage("시험 예약",List.of(student),0,"2026-12-01T10:00:00+09:00"));assertEquals("시험 예약(미발송)",reserved.getFirst().status());
  time.at("2026-12-02T00:00:00Z");assertNull(api.messageHistory("owner","a").stream().filter(entry->entry.id().equals(reserved.getFirst().id())).findFirst().orElseThrow().deliveredAt());
 }
 @Test void nestedValidationRejectsMissingGroupAndRecipients(){
  try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){
   var validator=factory.getValidator();assertFalse(validator.validate(new DemoController.GroupInput(List.of(),List.of())).isEmpty());
   assertFalse(validator.validate(new DemoController.GroupInput(List.of("a-1"),List.of(new DemoController.ScheduleInput("a-1","국어",0,"15:00","16:00",null,null,"red")))).isEmpty());
   assertFalse(validator.validate(new DemoController.TestMessage("",List.of(new DemoController.MessageRecipient("","없는대상")),4,null)).isEmpty());
  }
 }
 @Test void legacyTimetableWithoutPlansStillLoads()throws Exception{
  var file=directory.resolve("timetable.json");var api=new DemoController(clock(),file);api.lessons("owner","a");
  String data=Files.readString(file).replace(",\"plans\":[]","");Files.writeString(file,data);
  var legacy=new DemoController(clock(),file);assertEquals(6,legacy.lessons("owner","a").size());legacy.createPlan("owner","a",new DemoController.PlanInput("2026-12",false));
 }
}
