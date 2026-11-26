package kr.miraenow.management;

import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api")
class AuthController {
    private final StaffDirectory staff;
    AuthController(StaffDirectory staff){this.staff=staff;}
    @GetMapping("/auth/config") ResponseEntity<?> config(){
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(staff.settings.real()
            ?Map.of("mode","supabase","projectUrl",staff.settings.projectUrl(),"publishableKey",staff.settings.publishableKey())
            :Map.of("mode","demo"));
    }
    @GetMapping("/auth/me") DemoController.Account me(@StaffAccount String id){return staff.byAccount(id);}
    @GetMapping("/health") Map<String,String> health(){return Map.of("status","ok");}
}
