package kr.miraenow.management;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class TeacherRosterTest {
 @TempDir Path directory;
 static final String MIN="teacher-minseong-a",DOH="teacher-dohyeong-a",SEO="teacher-seona-a";
 TimetableArchiveTest.MovingClock clock(){return new TimetableArchiveTest.MovingClock("2026-11-26T00:00:00Z");}
 String enroll(DemoController api,String grade,String...subjects){return (String)api.create("owner","a",new DemoController.Enrollment("가상 담당 시험","가상학교",grade,Arrays.stream(subjects).map(subject->new DemoController.Course(subject,100000)).toList())).get("id");}
 List<Map<String,Object>> entries(DemoController api,String teacher){return (List<Map<String,Object>>)api.myStudents(teacher,"a").get("entries");}
 Map<String,Object> entry(DemoController api,String teacher,String student){return entries(api,teacher).stream().filter(value->((Map<?,?>)value.get("student")).get("id").equals(student)).findFirst().orElseThrow();}
 boolean included(DemoController api,String teacher,String student){return (boolean)entry(api,teacher,student).get("included");}
 @Test void allGradeBoundariesAndMultipleSubjectsUseCurrentEnrollmentWithoutLessonAssignment(){
  var api=new DemoController(new TimetableArchiveTest.MovingClock("2026-08-01T00:00:00Z"));
  for(String grade:List.of("초1","초6","중1")){String id=enroll(api,grade,"수학");assertTrue(included(api,MIN,id));assertFalse(included(api,DOH,id));}
  for(String grade:List.of("중2","중3","고1","고3")){String id=enroll(api,grade,"수학");assertTrue(included(api,DOH,id));assertFalse(included(api,MIN,id));}
  for(String grade:List.of("초1","초2","초4","고1","고3")){String id=enroll(api,grade,"국어");assertTrue(included(api,"owner",id));assertFalse(included(api,SEO,id));}
  for(String grade:List.of("초5","초6","중1","중3")){String id=enroll(api,grade,"국어");assertTrue(included(api,SEO,id));assertFalse(included(api,"owner",id));}
  String both=enroll(api,"중1","국어","수학");assertTrue(included(api,MIN,both));assertTrue(included(api,SEO,both));assertEquals(List.of("수학"),entry(api,MIN,both).get("automaticSubjects"));
  assertEquals(api.students(MIN,"a").size(),api.students(SEO,"a").size());assertFalse(entry(api,MIN,both).toString().contains("monthlyFee"));
  assertFalse(api.lessons("owner","a").stream().anyMatch(lesson->lesson.studentId().equals(both)));
 }
 @Test void manualExceptionsArePrivateAndDoNotChangeSharedStudentsOrLessons(){
  var api=new DemoController(clock());var students=api.students("owner","a");var lessons=api.lessons("owner","a");
  assertFalse(included(api,MIN,"a-1"));api.chooseMyStudent(MIN,"a","a-1",new DemoController.RosterChoice("INCLUDE"));assertTrue(included(api,MIN,"a-1"));assertTrue(included(api,"owner","a-1"));
  api.chooseMyStudent("owner","a","a-1",new DemoController.RosterChoice("EXCLUDE"));assertFalse(included(api,"owner","a-1"));assertTrue(included(api,MIN,"a-1"));
  api.chooseMyStudent("owner","a","a-1",new DemoController.RosterChoice("AUTO"));assertTrue(included(api,"owner","a-1"));
  api.chooseMyStudent(MIN,"a","a-1",new DemoController.RosterChoice("AUTO"));assertFalse(included(api,MIN,"a-1"));assertEquals(students,api.students("owner","a"));assertEquals(lessons,api.lessons("owner","a"));
 }
 @Test void decemberTransfersAutomaticListsButKeepsOverridesAndPrivateHistoryAcrossRestart(){
  var time=new TimetableArchiveTest.MovingClock("2026-11-30T14:59:58Z");var file=directory.resolve("timetable.json");var api=new DemoController(time,file);
  String math=enroll(api,"중1","수학"),korean=enroll(api,"중3","국어"),elementary=enroll(api,"초4","국어"),exception=enroll(api,"고1","국어"),excluded=enroll(api,"초6","수학");
  api.chooseMyStudent(MIN,"a",exception,new DemoController.RosterChoice("INCLUDE"));api.chooseMyStudent(MIN,"a",excluded,new DemoController.RosterChoice("EXCLUDE"));
  var note=api.addMyStudentNote(MIN,"a",math,new DemoController.StudentNote("진도","가상 진도 기록",true));
  assertTrue(included(api,MIN,math));assertTrue(included(api,SEO,korean));assertTrue(included(api,"owner",elementary));
  time.at("2026-11-30T15:00:00Z");var restarted=new DemoController(time,file);
  assertFalse(included(restarted,MIN,math));assertTrue(included(restarted,DOH,math));assertFalse(included(restarted,SEO,korean));assertTrue(included(restarted,"owner",korean));assertFalse(included(restarted,"owner",elementary));assertTrue(included(restarted,SEO,elementary));
  assertTrue(included(restarted,MIN,exception));assertFalse(included(restarted,MIN,excluded));assertEquals("EXCLUDE",entry(restarted,MIN,excluded).get("mode"));
  assertEquals(List.of(note),restarted.myStudentNotes(MIN,"a",math));assertEquals(1,entry(restarted,MIN,math).get("noteCount"));assertEquals(0,entry(restarted,DOH,math).get("noteCount"));
  assertEquals("중2",((Map<?,?>)entry(restarted,DOH,math).get("student")).get("grade"));assertTrue(included(restarted,DOH,math));
 }
 @Test void notesBelongOnlyToTheirAuthorEvenForOwnerAndRemainAvailableAfterExclusionOrWithdrawal(){
  var time=clock();var file=directory.resolve("timetable.json");var api=new DemoController(time,file);
  api.chooseMyStudent(MIN,"a","a-1",new DemoController.RosterChoice("INCLUDE"));api.chooseMyStudent(SEO,"a","a-1",new DemoController.RosterChoice("INCLUDE"));
  var note=api.addMyStudentNote(MIN,"a","a-1",new DemoController.StudentNote("특이사항","가상 학생 확인 사항",true));
  assertTrue(api.myStudentNotes(SEO,"a","a-1").isEmpty());assertTrue(api.myStudentNotes("owner","a","a-1").isEmpty());assertEquals(0,entry(api,SEO,"a-1").get("noteCount"));
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.resolveMyStudentNote(SEO,"a","a-1",note.id(),new DemoController.FollowUpInput(true))).getStatusCode().value());
  api.chooseMyStudent(MIN,"a","a-1",new DemoController.RosterChoice("EXCLUDE"));assertThrows(ResponseStatusException.class,()->api.addMyStudentNote(MIN,"a","a-1",new DemoController.StudentNote("진도","가상",false)));
  var completed=api.resolveMyStudentNote(MIN,"a","a-1",note.id(),new DemoController.FollowUpInput(true));assertTrue(completed.done());assertNotNull(completed.resolvedAt());assertEquals(0L,entry(api,MIN,"a-1").get("pendingCount"));
  api.withdrawStudent("owner","a","a-1");assertFalse(included(api,MIN,"a-1"));assertEquals(List.of(completed),new DemoController(time,file).myStudentNotes(MIN,"a","a-1"));
 }
 @Test void courseChangesAreReflectedAndUnknownAcademyRulesStayManual(){
  var api=new DemoController(clock());String id=enroll(api,"초5","영어");assertFalse(included(api,MIN,id));
  api.updateCourses("owner","a",id,new DemoController.CourseUpdate(List.of(new DemoController.Course("수학",100000))));assertTrue(included(api,MIN,id));
  api.updateCourses("owner","a",id,new DemoController.CourseUpdate(List.of(new DemoController.Course("국어",100000))));assertFalse(included(api,MIN,id));assertTrue(included(api,SEO,id));
  var b=(List<Map<String,Object>>)api.myStudents("teacher-b","b").get("entries");assertTrue(b.stream().noneMatch(value->(boolean)value.get("included")));api.chooseMyStudent("teacher-b","b","b-1",new DemoController.RosterChoice("INCLUDE"));
  assertTrue((boolean)((List<Map<String,Object>>)api.myStudents("teacher-b","b").get("entries")).getFirst().get("included"));
 }
 @Test void deletingOneOwnNoteUpdatesCountsAndSurvivesRestartWithoutChangingOthers(){
  var time=clock();var file=directory.resolve("timetable.json");var api=new DemoController(time,file);
  api.chooseMyStudent(MIN,"a","a-1",new DemoController.RosterChoice("INCLUDE"));
  var removed=api.addMyStudentNote(MIN,"a","a-1",new DemoController.StudentNote("진도","가상 삭제 대상",true));
  var kept=api.addMyStudentNote(MIN,"a","a-1",new DemoController.StudentNote("기타","가상 유지 대상",false));
  var other=api.addMyStudentNote("owner","a","a-1",new DemoController.StudentNote("상담","다른 작성자의 가상 기록",true));
  var students=api.students("owner","a");var lessons=api.lessons("owner","a");
  api.removeMyStudentNote(MIN,"a","a-1",removed.id());
  assertEquals(List.of(kept),api.myStudentNotes(MIN,"a","a-1"));assertEquals(List.of(other),api.myStudentNotes("owner","a","a-1"));
  assertEquals(1,entry(api,MIN,"a-1").get("noteCount"));assertEquals(0L,entry(api,MIN,"a-1").get("pendingCount"));assertEquals(kept.createdAt(),entry(api,MIN,"a-1").get("lastNoteAt"));
  var restarted=new DemoController(time,file);assertEquals(List.of(kept),restarted.myStudentNotes(MIN,"a","a-1"));assertTrue(included(restarted,MIN,"a-1"));
  assertEquals(students,restarted.students("owner","a"));assertEquals(lessons,restarted.lessons("owner","a"));
 }
 @Test void evenOwnerCannotDeleteAnotherAuthorsNoteAndWrongScopeDoesNotModifyIt(){
  var api=new DemoController(clock());var note=api.addMyStudentNote("owner","a","a-1",new DemoController.StudentNote("진도","가상 개인 기록",true));
  for(String teacher:List.of(MIN,SEO))assertEquals(404,assertThrows(ResponseStatusException.class,()->api.removeMyStudentNote(teacher,"a","a-1",note.id())).getStatusCode().value());
  api.chooseMyStudent(MIN,"a","a-1",new DemoController.RosterChoice("INCLUDE"));var teacherNote=api.addMyStudentNote(MIN,"a","a-1",new DemoController.StudentNote("진도","가상 교사 기록",false));
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.removeMyStudentNote("owner","a","a-1",teacherNote.id())).getStatusCode().value());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.removeMyStudentNote("owner","a","a-2",note.id())).getStatusCode().value());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.removeMyStudentNote("teacher-b","a","a-1",note.id())).getStatusCode().value());
  assertEquals(List.of(note),api.myStudentNotes("owner","a","a-1"));assertEquals(List.of(teacherNote),api.myStudentNotes(MIN,"a","a-1"));
  api.removeMyStudentNote("owner","a","a-1",note.id());assertEquals(404,assertThrows(ResponseStatusException.class,()->api.removeMyStudentNote("owner","a","a-1",note.id())).getStatusCode().value());
 }
 @Test void archivedOwnNotesCanBeRemovedAfterExclusionAndWithdrawal(){
  var time=clock();var file=directory.resolve("timetable.json");var api=new DemoController(time,file);
  var first=api.addMyStudentNote("owner","a","a-1",new DemoController.StudentNote("진도","가상 제외 후 삭제",true));
  var second=api.addMyStudentNote("owner","a","a-1",new DemoController.StudentNote("기타","가상 퇴원 후 삭제",true));
  api.chooseMyStudent("owner","a","a-1",new DemoController.RosterChoice("EXCLUDE"));api.removeMyStudentNote("owner","a","a-1",first.id());
  api.withdrawStudent("owner","a","a-1");api.removeMyStudentNote("owner","a","a-1",second.id());
  var restarted=new DemoController(time,file);assertTrue(restarted.myStudentNotes("owner","a","a-1").isEmpty());assertEquals(0,entry(restarted,"owner","a-1").get("noteCount"));assertEquals("",entry(restarted,"owner","a-1").get("lastNoteAt"));
 }
 @Test void failedStorageDoesNotRemoveNoteFromMemory(){
  var fail=new java.util.concurrent.atomic.AtomicBoolean();
  var store=new TeacherRosterStore(new StateDocument(){public byte[] read(){return null;}public void write(byte[] value){if(fail.get())throw new IllegalStateException("가상 저장 실패");}},true);
  var note=store.add("a",MIN,"a-1","진도","가상 저장 검증",false,"2026-11-27T10:00:00+09:00");fail.set(true);
  assertThrows(IllegalStateException.class,()->store.remove("a",MIN,"a-1",note.id()));assertEquals(List.of(note),store.notes("a",MIN,"a-1"));
 }
 @Test void academyIsolationInputValidationAndCorruptStorageAreEnforced()throws Exception{
  var api=new DemoController(clock());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.myStudents(MIN,"b")).getStatusCode().value());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.chooseMyStudent(MIN,"a","b-1",new DemoController.RosterChoice("INCLUDE"))).getStatusCode().value());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.myStudentNotes(MIN,"a","b-1")).getStatusCode().value());
  try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){
   var validator=factory.getValidator();assertFalse(validator.validate(new DemoController.StudentNote("없는구분","",false)).isEmpty());assertFalse(validator.validate(new DemoController.RosterChoice("invalid")).isEmpty());
  }
  var file=directory.resolve("teacher-rosters.json");Files.writeString(file,"broken");assertThrows(IllegalStateException.class,()->new TeacherRosterStore(file));assertEquals("broken",Files.readString(file));
 }
}
