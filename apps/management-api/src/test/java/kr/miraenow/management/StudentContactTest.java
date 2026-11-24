package kr.miraenow.management;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class StudentContactTest {
    @Test void contactAndNotesAreSavedWithoutChangingCourses(){
        var api=new DemoController();
        // 발신·수신에 사용할 수 없는 가상 번호다.
        var student=api.create("owner","a",new DemoController.Enrollment("가상연락처","가상고","고1",List.of(new DemoController.Course("국어",100000)),"000-0000-0000","000-0000-0000","가상학생 1, 가상학생 2 남매"));
        assertEquals("000-0000-0000",student.get("parentPhone"));
        var edited=api.updateContact("manager-a","a",(String)student.get("id"),new DemoController.ContactInput("","","가상 남매 비고 수정"));
        assertEquals("가상 남매 비고 수정",edited.get("notes"));
        assertEquals(student.get("courses"),edited.get("courses"));
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.updateContact("teacher-b","a",(String)student.get("id"),new DemoController.ContactInput("","",""))).getStatusCode().value());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->api.updateContact("owner","b",(String)student.get("id"),new DemoController.ContactInput("","",""))).getStatusCode().value());
    }
    @Test void documentsAreRestrictedToOwnerAndManager(){
        var api=new DemoController();
        assertEquals(5,((List<?>)api.documents("manager-a","a").get("categories")).size());
        assertEquals(5,((List<?>)api.documents("owner","b").get("categories")).size());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.documents("teacher-b","b")).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.documents("manager-a","b")).getStatusCode().value());
    }
}
