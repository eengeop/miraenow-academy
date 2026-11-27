package kr.miraenow.management;

import java.net.URI;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/slack")
class SlackAccountController {
    static final String COOKIE="__Host-miraenow-slack-state";
    private final StaffDirectory staff;
    private final SlackAccountLinks links;
    SlackAccountController(StaffDirectory staff,SlackAccountLinks links){this.staff=staff;this.links=links;}
    @GetMapping("/account") ResponseEntity<?> status(@StaffAccount String account){staff.byAccount(account);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(links.status(account));}
    @PostMapping("/account/connect") ResponseEntity<?> connect(@StaffAccount String account){
        staff.byAccount(account);String url=links.start(account);String state=url.substring(url.lastIndexOf("&state=")+7);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.SET_COOKIE,cookie(state,600)).body(Map.of("url",url));
    }
    @DeleteMapping("/account") ResponseEntity<Void> disconnect(@StaffAccount String account){staff.byAccount(account);links.disconnect(account);return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();}
    @GetMapping("/oauth/callback") ResponseEntity<Void> callback(@RequestParam(defaultValue="") String state,@RequestParam(defaultValue="") String code,
            @CookieValue(name=COOKIE,defaultValue="") String browserState){
        String outcome="connected";
        try{
            if(state.isBlank()||!java.security.MessageDigest.isEqual(state.getBytes(java.nio.charset.StandardCharsets.UTF_8),browserState.getBytes(java.nio.charset.StandardCharsets.UTF_8)))throw new IllegalArgumentException();
            links.complete(state,code);
        }catch(Exception ignored){outcome="failed";}
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/?slack="+outcome)).cacheControl(CacheControl.noStore()).header("Referrer-Policy","no-referrer").header(HttpHeaders.SET_COOKIE,cookie("",0)).build();
    }
    private static String cookie(String value,int seconds){return ResponseCookie.from(COOKIE,value).secure(true).httpOnly(true).sameSite("Lax").path("/").maxAge(seconds).build().toString();}
    @ExceptionHandler({IllegalArgumentException.class,IllegalStateException.class}) ResponseEntity<?> error(RuntimeException ignored){return ResponseEntity.status(HttpStatus.BAD_REQUEST).cacheControl(CacheControl.noStore()).body(Map.of("message","Slack 계정 연결 상태를 확인하고 다시 시도해 주세요."));}
}
