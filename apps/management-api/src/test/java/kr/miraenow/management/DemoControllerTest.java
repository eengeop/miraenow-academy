package kr.miraenow.management;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class DemoControllerTest {
    @Test void academiesAreIsolated() {
        var api=new DemoController();
        assertEquals(2,api.academies("owner").size());
        assertEquals(1,api.academies("manager-a").size());
        assertEquals(403,assertThrows(ResponseStatusException.class,
            ()->api.students("manager-a","b")).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,
            ()->api.students("teacher-b","a")).getStatusCode().value());
    }
    @Test void registrationStaysInItsAcademyAndTeacherCannotWrite() {
        var api=new DemoController();
        var input=new DemoController.Enrollment("가상학생 9","고1","국어",2,"15:00","18:00",360000);
        api.create("manager-a","a",input);
        assertEquals(7,api.students("owner","a").size());
        assertEquals(2,api.students("owner","b").size());
        assertEquals(403,assertThrows(ResponseStatusException.class,
            ()->api.create("teacher-b","b",input)).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.create("owner","a",
            new DemoController.Enrollment("가상","고1","국어",2,"18:00","15:00",360000)))
            .getStatusCode().value());
    }
}
