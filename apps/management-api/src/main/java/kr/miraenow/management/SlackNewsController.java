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
    ResponseEntity<SlackNewsService.Feed> read(@StaffAccount String account,@PathVariable String academyId){
        var staff=accounts.authorize(account,academyId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(slack.read(academyId).deletionAllowed(java.util.Set.of("OWNER","MANAGER").contains(staff.role())));
    }
    @GetMapping("/{entryId}/thread")
    ResponseEntity<SlackNewsService.ThreadPage> thread(@StaffAccount String account,@PathVariable String academyId,
            @PathVariable String entryId,@RequestParam(defaultValue="") String cursor){
        accounts.authorize(account,academyId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(slack.thread(academyId,entryId,cursor));
    }
    @DeleteMapping("/{entryId}")
    ResponseEntity<Void> delete(@StaffAccount String account,@PathVariable String academyId,@PathVariable String entryId){
        var staff=accounts.authorize(account,academyId);
        if(!java.util.Set.of("OWNER","MANAGER").contains(staff.role()))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,"원장님과 실장님만 소식을 삭제할 수 있습니다.");
        slack.delete(academyId,entryId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    ResponseEntity<java.util.Map<String,String>> error(org.springframework.web.server.ResponseStatusException error){
        return ResponseEntity.status(error.getStatusCode()).cacheControl(CacheControl.noStore()).body(java.util.Map.of("message",error.getReason()==null?"소식 요청을 완료하지 못했습니다.":error.getReason()));
    }
}
