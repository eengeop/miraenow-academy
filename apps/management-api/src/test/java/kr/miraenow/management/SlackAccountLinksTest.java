package kr.miraenow.management;

import java.net.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SlackAccountLinksTest {
    @TempDir Path directory;
    final SlackNewsServiceTest.TestClock clock=new SlackNewsServiceTest.TestClock();
    static SlackOAuthSettings settings(){return new SlackOAuthSettings("123456.789012","fictional-client-secret","https://academy.example/api/slack/oauth/callback",Base64.getEncoder().encodeToString(new byte[32]),"T0123456789");}
    static String state(String url){return URLDecoder.decode(url.substring(url.lastIndexOf("&state=")+7),java.nio.charset.StandardCharsets.UTF_8);}
    static class Provider implements SlackOAuthClient {
        int calls;Runnable duringExchange=()->{};
        Identity identity=new Identity("T0123456789","U0123456789","가상 Slack 사용자","xoxp-fictional-user-token","");
        public Identity exchange(String code,SlackOAuthSettings settings){calls++;duringExchange.run();return identity;}
    }
    SlackAccountLinks links(Path file,Provider provider){return new SlackAccountLinks(StateDocument.local(file),settings(),provider,account->true,clock);}
    @Test void stateIsBoundOneUseAndHashedAndUserTokenIsEncryptedAcrossRestart()throws Exception{
        var file=directory.resolve("links.json");var provider=new Provider();var links=links(file,provider);String url=links.start("teacher-a"),state=state(url);
        assertTrue(url.startsWith("https://slack.com/oauth/v2/authorize?"));assertTrue(url.contains("user_scope=chat%3Awrite"));assertFalse(url.contains("&scope="));assertFalse(Files.readString(file).contains(state));
        links.complete(state,"temporary-code");assertTrue(links.status("teacher-a").connected());assertFalse(links.status("teacher-b").connected());
        String stored=Files.readString(file);assertFalse(stored.contains("xoxp-fictional-user-token"));assertFalse(stored.contains("temporary-code"));
        assertEquals("xoxp-fictional-user-token",links(file,provider).tokenFor("T0123456789","U0123456789","a"));
        assertThrows(IllegalArgumentException.class,()->links.complete(state,"temporary-code"));assertEquals(1,provider.calls);
    }
    @Test void foreignWorkspaceBotTokensAndDuplicateStaffLinksAreRejected(){
        var provider=new Provider();var links=links(null,provider);String state=state(links.start("teacher-a"));
        provider.identity=new SlackOAuthClient.Identity("T9999999999","U0123456789","가상","xoxp-fictional","");assertThrows(IllegalArgumentException.class,()->links.complete(state,"code"));assertFalse(links.status("teacher-a").connected());
        provider.identity=new SlackOAuthClient.Identity("T0123456789","U0123456789","가상","xoxb-fictional","");String next=state(links.start("teacher-a"));assertThrows(IllegalArgumentException.class,()->links.complete(next,"code"));
        provider.identity=new Provider().identity;links.complete(state(links.start("teacher-a")),"code");
        String other=state(links.start("teacher-b"));assertThrows(IllegalArgumentException.class,()->links.complete(other,"code"));assertFalse(links.status("teacher-b").connected());
    }
    @Test void expiredOrInvalidStateNeverExchangesAndExpiredTokensDoNotPost(){
        var provider=new Provider();var links=links(null,provider);String state=state(links.start("teacher-a"));clock.now=clock.now.plusSeconds(601);
        assertThrows(IllegalArgumentException.class,()->links.complete(state,"code"));assertThrows(IllegalArgumentException.class,()->links.complete("unknown","code"));assertEquals(0,provider.calls);
        provider.identity=new SlackOAuthClient.Identity("T0123456789","U0123456789","가상","xoxp-fictional",clock.instant().plusSeconds(10).toString());links.complete(state(links.start("teacher-a")),"code");clock.now=clock.now.plusSeconds(11);
        assertFalse(links.status("teacher-a").connected());assertThrows(SlackNewsGateway.Failure.class,()->links.tokenFor("T0123456789","U0123456789","a"));
    }
    @Test void disconnectDuringExchangeCannotRelinkAndOnlyCurrentRequestCanFinish(){
        var provider=new Provider();var links=links(null,provider);provider.duringExchange=()->links.disconnect("teacher-a");String state=state(links.start("teacher-a"));
        assertThrows(IllegalArgumentException.class,()->links.complete(state,"code"));assertFalse(links.status("teacher-a").connected());
        provider.duringExchange=()->{};String old=state(links.start("teacher-a"));String current=state(links.start("teacher-a"));assertThrows(IllegalArgumentException.class,()->links.complete(old,"code"));links.complete(current,"code");
        links.disconnect("teacher-a");assertFalse(links.status("teacher-a").connected());assertThrows(SlackNewsGateway.Failure.class,()->links.tokenFor("T0123456789","U0123456789","a"));
    }
    @Test void disabledStaffAndForeignAcademyCannotPost(){
        var active=new java.util.concurrent.atomic.AtomicBoolean(true);var provider=new Provider();var links=new SlackAccountLinks(StateDocument.local(null),settings(),provider,account->active.get(),clock,(account,academy)->academy.equals("a"));
        links.complete(state(links.start("teacher-a")),"code");assertTrue(links.connectedActor("T0123456789","U0123456789","a"));assertFalse(links.connectedActor("T0123456789","U0123456789","b"));
        assertThrows(SlackNewsGateway.Failure.class,()->links.tokenFor("T0123456789","U0123456789","b"));active.set(false);assertFalse(links.status("teacher-a").connected());assertThrows(SlackNewsGateway.Failure.class,()->links.tokenFor("T0123456789","U0123456789","a"));
    }
    @Test void wrongEncryptionKeyNeverReturnsToken()throws Exception{
        Path file=directory.resolve("links.json");var provider=new Provider();var links=links(file,provider);links.complete(state(links.start("teacher-a")),"code");
        byte[] key=new byte[32];Arrays.fill(key,(byte)1);var settings=new SlackOAuthSettings("123456.789012","fictional-secret",settings().redirectUri(),Base64.getEncoder().encodeToString(key),"T0123456789");
        var wrongKey=new SlackAccountLinks(StateDocument.local(file),settings,provider,account->true,clock);assertFalse(wrongKey.status("teacher-a").connected());assertThrows(SlackNewsGateway.Failure.class,()->wrongKey.tokenFor("T0123456789","U0123456789","a"));
        Files.writeString(file,Files.readString(file).replace("teacher-a","teacher-b"));assertFalse(links(file,provider).status("teacher-b").connected());
    }
    @Test void configurationAndIdentityStringsNeverRevealSecrets(){
        assertFalse(settings().toString().contains("fictional-client-secret"));assertFalse(new Provider().identity.toString().contains("xoxp"));
        assertThrows(IllegalArgumentException.class,()->new SlackOAuthSettings("1.2","secret","http://localhost/api/slack/oauth/callback",settings().encryptionKey(),"T0123456789"));
    }
    @Test void failedStatePersistenceDoesNotCallProvider(){
        var provider=new Provider();StateDocument broken=new StateDocument(){public byte[] read(){return null;}public void write(byte[] bytes){throw new IllegalStateException("not saved");}};
        var links=new SlackAccountLinks(broken,settings(),provider,account->true,clock);assertThrows(IllegalStateException.class,()->links.start("teacher-a"));assertEquals(0,provider.calls);
    }
}
