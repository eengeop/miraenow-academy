package kr.miraenow.management;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class StudentEnrollmentTest {
 @TempDir Path directory;
 TimetableArchiveTest.MovingClock clock(){return new TimetableArchiveTest.MovingClock("2026-11-26T00:00:00Z");}
 DemoController.Course course(String subject,int fee){return new DemoController.Course(subject,fee);}
 @Test void courseChangesAndWithdrawalCleanCurrentAndFutureButPreserveHistoricalSnapshots(){
  var time=new TimetableArchiveTest.MovingClock("2026-10-31T14:59:59Z");var file=directory.resolve("timetable.json");var api=new DemoController(time,file);api.archiveMonth();
  var historical=api.archivedTimetable("owner","a","2026-10");time.at("2026-11-26T00:00:00Z");
  api.updateContact("owner","a","a-1",new DemoController.ContactInput("000-0000-0001","","가상 비고","가상고","000-0000-0002","000-0000-0003"));
  api.updateCourses("owner","a","a-1",new DemoController.CourseUpdate(List.of(course("국어",360000),course("영어",150000))));
  api.schedule("owner","a",new DemoController.ScheduleInput("a-1","영어",1,"13:00","14:00"));
  api.createPlan("owner","a",new DemoController.PlanInput("2026-12",true));
  var changed=api.updateCourses("manager-a","a","a-1",new DemoController.CourseUpdate(List.of(course("영어",75000),course("과학",120000))));
  assertEquals(2,((List<?>)changed.get("courses")).size());assertTrue(changed.get("courses").toString().contains("75000"));
  assertFalse(api.lessons("owner","a").stream().anyMatch(lesson->lesson.studentId().equals("a-1")&&lesson.subject().equals("국어")));
  assertTrue(api.lessons("owner","a").stream().anyMatch(lesson->lesson.studentId().equals("a-1")&&lesson.subject().equals("영어")));
  var plan=(List<DemoController.Lesson>)api.planView("owner","a","2026-12").get("lessons");assertFalse(plan.stream().anyMatch(lesson->lesson.studentId().equals("a-1")&&lesson.subject().equals("국어")));assertEquals(6,plan.size());
  api.recordTestMessage("owner","a",new DemoController.TestMessage("가상 기록",List.of(new DemoController.MessageRecipient("a-1","학생")),0,null));
  var withdrawn=api.withdrawStudent("owner","a","a-1");assertEquals("WITHDRAWN",withdrawn.get("status"));assertEquals(changed.get("courses"),withdrawn.get("courses"));assertEquals("000-0000-0003",withdrawn.get("motherPhone"));
  assertFalse(api.lessons("owner","a").stream().anyMatch(lesson->lesson.studentId().equals("a-1")));
  assertFalse(((List<DemoController.Lesson>)api.planView("owner","a","2026-12").get("lessons")).stream().anyMatch(lesson->lesson.studentId().equals("a-1")));
  assertEquals(historical,api.archivedTimetable("owner","a","2026-10"));assertEquals(1,api.messageHistory("owner","a").size());
  assertEquals(withdrawn,api.withdrawStudent("owner","a","a-1"));
  assertThrows(ResponseStatusException.class,()->api.schedule("owner","a",new DemoController.ScheduleInput("a-1","영어",1,"13:00","14:00")));
  assertThrows(ResponseStatusException.class,()->api.recordTestMessage("owner","a",new DemoController.TestMessage("가상",List.of(new DemoController.MessageRecipient("a-1","학생")),0,null)));
  var restored=new DemoController(time,file);assertEquals("WITHDRAWN",restored.students("owner","a").getFirst().get("status"));
  time.at("2026-11-30T15:00:00Z");assertFalse(restored.lessons("owner","a").stream().anyMatch(lesson->lesson.studentId().equals("a-1")));assertEquals("고1",restored.students("owner","a").getFirst().get("grade"));
 }
 @Test void failedChangesDoNotPartiallyUpdateAndPermissionsApplyToBothEndpoints(){
  var api=new DemoController(clock(),directory.resolve("timetable.json"));var original=api.students("owner","a").getFirst();
  var invalid=new DemoController.CourseUpdate(List.of(course("국어",100000),new DemoController.Course("영어",100000,"unknown",null,null)));
  assertThrows(ResponseStatusException.class,()->api.updateCourses("owner","a","a-1",invalid));assertEquals(original,api.students("owner","a").getFirst());assertEquals(6,api.lessons("owner","a").size());
  assertThrows(ResponseStatusException.class,()->api.updateCourses("owner","a","a-1",new DemoController.CourseUpdate(List.of(course("국어",100000),course("국어",200000)))));
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.updateCourses("teacher-b","b","b-1",new DemoController.CourseUpdate(List.of(course("수학",1))))).getStatusCode().value());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.withdrawStudent("teacher-b","b","b-1")).getStatusCode().value());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.withdrawStudent("manager-a","b","b-1")).getStatusCode().value());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.withdrawStudent("owner","b","a-1")).getStatusCode().value());
  api.withdrawStudent("owner","a","a-1");assertThrows(ResponseStatusException.class,()->api.updateCourses("owner","a","a-1",new DemoController.CourseUpdate(List.of(course("국어",123000)))));
 }
 @Test void unchangedLegacyRateMetadataSurvivesCatalogRestartWhileNewRatesAreValidated()throws Exception{
  var file=directory.resolve("legacy-timetable.json");var api=new DemoController(clock(),file);var rate=api.tuitionRates("owner","a").stream().filter(item->item.subject().equals("수학")&&item.grades().contains("초3")&&Integer.valueOf(2).equals(item.weeklyLessons())).findFirst().orElseThrow();
  var student=api.create("owner","a",new DemoController.Enrollment("가상 과목 시험","가상초","초3",List.of(new DemoController.Course("수학",75000,rate.id(),null,null))));
  String id=(String)student.get("id");
  Files.writeString(file,Files.readString(file).replace(rate.id(),"legacy-rate-id"));api=new DemoController(clock(),file);
  var updated=api.updateCourses("owner","a",id,new DemoController.CourseUpdate(List.of(new DemoController.Course("수학",60000,"legacy-rate-id",null,null),course("국어",100000))));
  assertTrue(updated.get("courses").toString().contains("weeklyLessons=2"));assertTrue(updated.get("courses").toString().contains("60000"));
  try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){
   var validator=factory.getValidator();assertFalse(validator.validate(new DemoController.CourseUpdate(List.of())).isEmpty());
   assertFalse(validator.validate(new DemoController.CourseUpdate(Arrays.asList((DemoController.Course)null))).isEmpty());
   assertFalse(validator.validate(new DemoController.CourseUpdate(List.of(new DemoController.Course("국어",-1)))).isEmpty());
  }
 }
 @Test void oldGraduatesMigrateAndWithdrawnStudentsStopAutomaticPromotion(){
  assertEquals("WITHDRAWN",AcademicProgression.apply("가상고","고3",2026,"GRADUATED",LocalDate.of(2027,12,1)).status());
  var result=AcademicProgression.apply("가상초","초5",2026,"WITHDRAWN",LocalDate.of(2027,12,1));assertEquals("초5",result.grade());assertEquals(2026,result.academicYear());
 }
 @Test void lastSecondWithdrawalUpdatesThatMonthsSnapshotBeforePersistence(){
  var time=new TimetableArchiveTest.MovingClock("2026-11-30T14:59:59Z");var file=directory.resolve("boundary.json");var api=new DemoController(time,file);api.archiveMonth();api.withdrawStudent("owner","a","a-1");
  var stored=new TimetableStore(file).snapshots("a").getFirst();assertEquals("2026-11",stored.month());assertEquals(5,stored.students().size());assertFalse(stored.lessons().stream().anyMatch(lesson->lesson.studentId().equals("a-1")));
 }
}
