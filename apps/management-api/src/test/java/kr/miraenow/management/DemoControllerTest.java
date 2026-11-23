package kr.miraenow.management;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class DemoControllerTest {
 @Test void academyIsolationAndFinanceProjection(){
  var api=new DemoController();
  assertEquals(2,api.academies("owner").size());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.students("manager-a","b")).getStatusCode().value());
  assertFalse(api.students("teacher-b","b").toString().contains("monthlyFee"));
  assertTrue(api.students("owner","b").toString().contains("monthlyFee"));
  assertTrue(api.students("manager-a","a").toString().contains("monthlyFee"));
 }
 @Test void registrationAllowsSeveralCoursesWithoutSchedule(){
  var api=new DemoController();
  var input=new DemoController.Enrollment("가상학생9","가상고","고1",List.of(new DemoController.Course("국어",300000),new DemoController.Course("과학",200000)));
  var student=api.create("owner","a",input);
  assertEquals(2,((List<?>)student.get("courses")).size());
  assertEquals(6,api.lessons("owner","a").size());
  assertEquals(403,assertThrows(ResponseStatusException.class,()->api.create("teacher-b","b",input)).getStatusCode().value());
  assertEquals(400,assertThrows(ResponseStatusException.class,()->api.create("owner","a",new DemoController.Enrollment("가상","가상고","고1",List.of(new DemoController.Course("국어",1),new DemoController.Course("국어",2))))).getStatusCode().value());
 }
 @Test void teachersCanScheduleOnlyTheirAcademyAndEnrolledSubjects(){
  var api=new DemoController();
  var input=new DemoController.ScheduleInput("b-1","과학",7,"09:45","10:45");
  var lesson=api.schedule("teacher-b","b",input);
  assertEquals(7,lesson.day());
  assertEquals(409,assertThrows(ResponseStatusException.class,()->api.schedule("teacher-b","b",input)).getStatusCode().value());
  assertEquals(404,assertThrows(ResponseStatusException.class,()->api.schedule("teacher-b","b",new DemoController.ScheduleInput("a-1","국어",7,"09:00","10:00"))).getStatusCode().value());
  assertEquals(400,assertThrows(ResponseStatusException.class,()->api.schedule("teacher-b","b",new DemoController.ScheduleInput("b-1","국어",7,"09:00","10:00"))).getStatusCode().value());
  assertEquals(400,assertThrows(ResponseStatusException.class,()->api.schedule("teacher-b","b",new DemoController.ScheduleInput("b-1","과학",1,"18:00","14:00"))).getStatusCode().value());
  api.unschedule("teacher-b","b",lesson.id());
  assertEquals(2,api.lessons("owner","b").size());
 }
}
