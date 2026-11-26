package kr.miraenow.management;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/academies/{academyId}/weekly-news")
class SlackNewsController {
    private final DemoController accounts;
    private final SlackNewsService slack;
    SlackNewsController(DemoController accounts,SlackNewsService slack){this.accounts=accounts;this.slack=slack;}
    @GetMapping
    ResponseEntity<SlackNewsService.Feed> read(@RequestHeader("X-Demo-Account") String account,@PathVariable String academyId){
        accounts.authorize(account,academyId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(slack.read(academyId));
    }
}
