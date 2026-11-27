package kr.miraenow.management;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SlackAccountControllerTest {
    @Test void callbackRequiresSameBrowserStateAndNeverLeaksCodeOrFailure(){
        var links=mock(SlackAccountLinks.class);var controller=new SlackAccountController(mock(StaffDirectory.class),links);
        var rejected=controller.callback("a".repeat(43),"private-code","");assertEquals(303,rejected.getStatusCode().value());assertEquals("/?slack=failed",rejected.getHeaders().getLocation().toString());verifyNoInteractions(links);
        assertEquals("no-referrer",rejected.getHeaders().getFirst("Referrer-Policy"));assertTrue(rejected.getHeaders().getFirst("Set-Cookie").contains("Max-Age=0"));
        var accepted=controller.callback("a".repeat(43),"private-code","a".repeat(43));assertEquals("/?slack=connected",accepted.getHeaders().getLocation().toString());verify(links).complete("a".repeat(43),"private-code");
    }
    @Test void startCreatesSecureHttpOnlyHostCookieAndExposesNoToken(){
        var links=mock(SlackAccountLinks.class);var staff=mock(StaffDirectory.class);var controller=new SlackAccountController(staff,links);
        when(links.start("teacher-a")).thenReturn("https://slack.com/oauth/v2/authorize?client_id=1.2&state="+"a".repeat(43));
        var response=controller.connect("teacher-a");var cookie=response.getHeaders().getFirst("Set-Cookie");assertTrue(cookie.contains("HttpOnly"));assertTrue(cookie.contains("Secure"));assertTrue(cookie.contains("SameSite=Lax"));assertFalse(cookie.contains("Domain="));verify(staff).byAccount("teacher-a");
        assertTrue(((Map<?,?>)response.getBody()).containsKey("url"));
    }
}
