package kr.miraenow.management;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class TuitionCatalogTest {
    @Test void correctedKoreanRateAndMathSurchargeAreDistinct() {
        var rates=new DemoController().tuitionRates("owner","a");
        assertEquals(26,rates.size());
        var korean=rates.stream().filter(r->r.subject().equals("국어")&&r.level().equals("중등")&&r.course().equals("정규")).findFirst().orElseThrow();
        assertEquals(220000,korean.amount());
        var daily=rates.stream().filter(r->r.subject().equals("수학")&&r.course().equals("매일")).findFirst().orElseThrow();
        assertEquals(100000,daily.amount());
        assertEquals("기존 교습비에 추가",daily.basis());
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
