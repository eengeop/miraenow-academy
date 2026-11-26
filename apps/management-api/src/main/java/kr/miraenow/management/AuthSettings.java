package kr.miraenow.management;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
record AuthSettings(String mode,String projectUrl,String publishableKey,String initialOwnerUserId,String namespace) {
    @org.springframework.beans.factory.annotation.Autowired
    AuthSettings(@Value("${miraenow.auth.mode:demo}") String mode,
            @Value("${miraenow.auth.project-url:}") String projectUrl,
            @Value("${miraenow.auth.publishable-key:}") String publishableKey,
            @Value("${miraenow.auth.initial-owner-user-id:}") String initialOwnerUserId,
            @Value("${miraenow.postgres.namespace:demo}") String namespace,
            @Value("${server.address:}") String address,
            @Value("${miraenow.persistence:file}") String persistence) {
        this(mode,projectUrl,publishableKey,initialOwnerUserId,namespace);
        if(!mode.equals("demo")&&!mode.equals("supabase"))throw new IllegalArgumentException("인증 방식을 확인하세요.");
        if(mode.equals("demo")&&!java.util.Set.of("127.0.0.1","::1").contains(address))
            throw new IllegalArgumentException("계정 선택 데모는 로컬 주소에서만 실행할 수 있습니다.");
        if(mode.equals("supabase")) {
            if(!persistence.equals("postgres"))throw new IllegalArgumentException("직원 인증에는 PostgreSQL이 필요합니다.");
            if(!projectUrl.matches("https://[a-z0-9-]+\\.supabase\\.co")||!publishableKey.matches("sb_publishable_[A-Za-z0-9_-]+"))
                throw new IllegalArgumentException("Supabase 프로젝트 URL과 공개용 publishable key를 확인하세요.");
            if(!initialOwnerUserId.isBlank())try{UUID.fromString(initialOwnerUserId);}catch(IllegalArgumentException e){throw new IllegalArgumentException("초기 원장 계정의 사용자 ID를 확인하세요.");}
        }
    }
    boolean real(){return mode.equals("supabase");}
    String issuer(){return projectUrl+"/auth/v1";}
}
