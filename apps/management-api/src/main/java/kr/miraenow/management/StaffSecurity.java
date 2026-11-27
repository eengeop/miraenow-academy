package kr.miraenow.management;

import java.util.UUID;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class StaffSecurity {
    static OAuth2TokenValidator<Jwt> claims(AuthSettings settings){
        return new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(settings.issuer()),jwt->{
            boolean valid=jwt.getExpiresAt()!=null&&jwt.getIssuedAt()!=null&&jwt.getAudience().contains("authenticated")
                &&"authenticated".equals(jwt.getClaimAsString("role"))&&!Boolean.TRUE.equals(jwt.getClaim("is_anonymous"));
            try{UUID.fromString(jwt.getSubject());}catch(Exception e){valid=false;}
            return valid?OAuth2TokenValidatorResult.success():OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","직원 로그인이 필요합니다.",null));
        });
    }
    @Bean @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="miraenow.auth.mode",havingValue="supabase")
    JwtDecoder staffJwtDecoder(AuthSettings settings){
        var decoder=NimbusJwtDecoder.withJwkSetUri(settings.issuer()+"/.well-known/jwks.json")
            .jwsAlgorithm(SignatureAlgorithm.ES256).jwsAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(claims(settings));return decoder;
    }
    @Bean SecurityFilterChain staffFilterChain(HttpSecurity http,AuthSettings settings,org.springframework.beans.factory.ObjectProvider<JwtDecoder> decoders) throws Exception {
        http.csrf(c->c.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(c->c.disable()).formLogin(c->c.disable()).httpBasic(c->c.disable())
            .headers(h->h.cacheControl(c->{}).contentSecurityPolicy(c->c.policyDirectives("frame-ancestors 'none'")))
            .exceptionHandling(e->e.authenticationEntryPoint((request,response,error)->json(response,401,"로그인이 필요합니다."))
                .accessDeniedHandler((request,response,error)->json(response,403,"접근 권한이 없습니다.")));
        if(settings.real()){
            http.authorizeHttpRequests(a->a.requestMatchers("/api/auth/config","/api/health").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET,"/api/slack/oauth/callback").permitAll().requestMatchers("/api/**").authenticated().anyRequest().permitAll());
            http.oauth2ResourceServer(o->o.jwt(j->j.decoder(decoders.getObject())).authenticationEntryPoint((request,response,error)->json(response,401,"로그인이 만료됐거나 유효하지 않습니다. 다시 로그인해 주세요.")));
        }else http.authorizeHttpRequests(a->a.anyRequest().permitAll());
        return http.build();
    }
    private static void json(jakarta.servlet.http.HttpServletResponse response,int status,String message)throws java.io.IOException{
        response.setStatus(status);response.setContentType("application/json;charset=UTF-8");response.getWriter().write("{\"message\":\""+message+"\"}");
    }
}
