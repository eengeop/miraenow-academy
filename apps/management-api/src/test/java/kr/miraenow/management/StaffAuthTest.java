package kr.miraenow.management;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import static org.junit.jupiter.api.Assertions.*;

class StaffAuthTest {
    private final AuthSettings settings=new AuthSettings("supabase","https://fictional-project.supabase.co","sb_publishable_fake","","auth-test","127.0.0.1","postgres");
    @Test void demoCannotBindToPublicOrUnspecifiedAddress(){
        for(String address:List.of("","0.0.0.0","::","192.168.0.1"))assertThrows(IllegalArgumentException.class,()->new AuthSettings("demo","","","","demo",address,"file"));
        assertDoesNotThrow(()->new AuthSettings("demo","","","","demo","127.0.0.1","file"));
    }
    @Test void realAuthRequiresPostgresAndPublishableKeyWithoutSecretOrArbitraryIssuer(){
        assertThrows(IllegalArgumentException.class,()->new AuthSettings("supabase",settings.projectUrl(),settings.publishableKey(),"","demo","0.0.0.0","file"));
        for(String key:List.of("sb_secret_private","eyJhb.service-role",""))assertThrows(IllegalArgumentException.class,()->new AuthSettings("supabase",settings.projectUrl(),key,"","demo","0.0.0.0","postgres"));
        assertThrows(IllegalArgumentException.class,()->new AuthSettings("supabase","https://attacker.example",settings.publishableKey(),"","demo","0.0.0.0","postgres"));
    }
    Jwt token(Map<String,Object> overrides){
        var claims=new HashMap<String,Object>();claims.put("sub",UUID.randomUUID().toString());claims.put("iss",settings.issuer());claims.put("aud",List.of("authenticated"));claims.put("role","authenticated");
        claims.put("iat",Instant.now().minusSeconds(3600));claims.put("exp",Instant.now().plusSeconds(600));claims.putAll(overrides);
        claims.values().removeIf(Objects::isNull);return Jwt.withTokenValue("test").header("alg","RS256").claims(c->c.putAll(claims)).build();
    }
    @Test void validatesIssuerAudienceRoleAnonymousSubjectAndExpiry(){
        assertFalse(StaffSecurity.claims(settings).validate(token(Map.of())).hasErrors());
        for(var invalid:List.<Map<String,Object>>of(Map.of("iss","https://attacker.example"),Map.of("aud",List.of("anon")),Map.of("role","service_role"),Map.of("is_anonymous",true),Map.of("sub","owner"),Map.of("exp",Instant.now().minusSeconds(120))))
            assertTrue(StaffSecurity.claims(settings).validate(token(invalid)).hasErrors());
        var noExpiry=new HashMap<String,Object>();noExpiry.put("exp",null);assertTrue(StaffSecurity.claims(settings).validate(token(noExpiry)).hasErrors());
    }
}
