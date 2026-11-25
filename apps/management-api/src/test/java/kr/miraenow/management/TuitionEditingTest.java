package kr.miraenow.management;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class TuitionEditingTest {
    private TuitionCatalog.RateInput input(String subject,int amount,List<String> grades,Integer weekly){
        return new TuitionCatalog.RateInput(subject,String.join(" · ",grades),"정규",amount,"월 원비","",grades,weekly);
    }
    @Test void ratesAreEditableAndDoNotChangeStudentSnapshots(){
        var api=new DemoController();
        var rate=api.tuitionRates("owner","a").stream().filter(r->r.subject().equals("수학")&&Integer.valueOf(2).equals(r.weeklyLessons())).findFirst().orElseThrow();
        assertEquals(List.of("초3","초4"),rate.grades());
        var student=api.create("manager-a","a",new DemoController.Enrollment("가상학생","가상초","초3",List.of(new DemoController.Course("수학",75000,rate.id(),null,null))));
        var edited=api.editRate("manager-a","a",rate.id(),input("수학",160000,List.of("초3","초4"),2));
        assertEquals(160000,edited.amount());
        var stored=api.students("owner","a").stream().filter(s->s.get("id").equals(student.get("id"))).findFirst().orElseThrow();
        assertTrue(stored.get("courses").toString().contains("monthlyFee=75000"));
        assertTrue(stored.get("courses").toString().contains("weeklyLessons=2"));
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.create("owner","a",new DemoController.Enrollment("가상","가상고","고1",List.of(new DemoController.Course("수학",75000,rate.id(),null,null))))).getStatusCode().value());
    }
    @Test void additionsAndEditsRespectAcademyAndRole(){
        var api=new DemoController();
        var rate=api.addRate("owner","b",input("국어",120000,List.of("초1","초2"),1));
        assertEquals(1,api.tuitionRates("owner","b").size());
        assertEquals(21,api.tuitionRates("owner","a").size());
        assertEquals(409,assertThrows(ResponseStatusException.class,()->api.addRate("owner","b",input("국어",150000,List.of("초1"),1))).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.editRate("teacher-b","b",rate.id(),input("국어",100000,List.of("초1"),1))).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.addRate("manager-a","b",input("수학",100000,List.of("초1"),2))).getStatusCode().value());
        assertEquals(404,assertThrows(ResponseStatusException.class,()->api.editRate("owner","a",rate.id(),input("국어",100000,List.of("초1"),1))).getStatusCode().value());
    }
    @Test void seedIdsSurviveRestartsAndStaleSelectionCannotCreateStudent(){
        var api=new DemoController();
        var rate=api.tuitionRates("owner","a").stream().filter(r->r.subject().equals("수학")&&r.grades().contains("초5")).findFirst().orElseThrow();
        String expected=java.util.UUID.nameUUIDFromBytes("miraenow-tuition-v1:수학:초등 5~6학년:정규".getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        assertEquals(expected,rate.id());assertEquals(21,api.tuitionRates("owner","a").stream().map(TuitionCatalog.Rate::id).distinct().count());
        var first=new TuitionCatalog.Rate("수학","초등 5~6학년","정규",220000,"월 원비","");
        var afterRestart=new TuitionCatalog.Rate("수학","초등 5~6학년","정규",230000,"월 원비","변경");
        assertEquals(first.id(),afterRestart.id());
        var restarted=new DemoController();
        restarted.create("owner","a",new DemoController.Enrollment("가상 재시작 시험","가상초","초5",List.of(new DemoController.Course("수학",110000,rate.id(),null,null))));
        assertEquals(7,restarted.students("owner","a").size());
        var error=assertThrows(DemoController.TuitionSelectionException.class,()->api.create("owner","a",new DemoController.Enrollment("가상 오래된 선택","가상초","초5",List.of(new DemoController.Course("수학",220000,"outdated-rate-id",null,null)))));
        assertEquals("TUITION_RATE_CHANGED",api.businessError(error).getBody().get("code"));assertEquals(6,api.students("owner","a").size());
    }
}
