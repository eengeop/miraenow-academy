package kr.miraenow.management;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class TuitionCatalogTest {
    @Test void correctedKoreanRateAndRequestedRemovalsAreApplied() {
        var rates=new DemoController().tuitionRates("owner","a");
        assertEquals(21,rates.size());
        var korean=rates.stream().filter(r->r.subject().equals("국어")&&r.level().equals("중등")&&r.course().equals("정규")).findFirst().orElseThrow();
        assertEquals(220000,korean.amount());
        assertFalse(rates.stream().anyMatch(r->r.course().equals("매일")||r.course().equals("논술")||(r.course().equals("특강")&&(r.subject().equals("과학")||r.level().equals("중등")))));
        assertTrue(rates.stream().anyMatch(r->r.subject().equals("수학")&&r.level().equals("고등")&&r.course().equals("특강")&&r.amount()==220000));
    }
    @Test void tableBelongsOnlyToAcademyAAndFinancialStaff() {
        var api=new DemoController();
        assertFalse(api.tuitionRates("manager-a","a").isEmpty());
        assertTrue(api.tuitionRates("owner","b").isEmpty());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.tuitionRates("teacher-b","b")).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.tuitionRates("manager-a","b")).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.tuitionRates("teacher-b","a")).getStatusCode().value());
    }
}
