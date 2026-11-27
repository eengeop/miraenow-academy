package kr.miraenow.management;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.*;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.bind.support.WebDataBinderFactory;

@Configuration
class StaffAccountResolver implements WebMvcConfigurer,HandlerMethodArgumentResolver {
    static final String CURRENT=StaffAccountResolver.class.getName()+".current";
    private final StaffDirectory staff;
    StaffAccountResolver(StaffDirectory staff){this.staff=staff;}
    @Override public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers){resolvers.add(this);}
    @Override public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry){
        if(staff.settings.real())registry.addInterceptor(new org.springframework.web.servlet.HandlerInterceptor(){
            @Override public boolean preHandle(jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,Object handler){
                var authentication=SecurityContextHolder.getContext().getAuthentication();
                if(!(authentication instanceof JwtAuthenticationToken jwt))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
                request.setAttribute(CURRENT,staff.byUser(jwt.getToken().getSubject()));return true;
            }
        }).addPathPatterns("/api/**").excludePathPatterns("/api/auth/config","/api/health","/api/slack/oauth/callback");
    }
    @Override public boolean supportsParameter(MethodParameter p){return p.hasParameterAnnotation(StaffAccount.class)&&p.getParameterType()==String.class;}
    @Override public Object resolveArgument(MethodParameter p,ModelAndViewContainer container,NativeWebRequest request,WebDataBinderFactory factory){
        DemoController.Account account;
        if(staff.settings.real()){
            var verified=request.getAttribute(CURRENT,org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            if(!(verified instanceof DemoController.Account))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
            account=(DemoController.Account)verified;
        }else account=StaffDirectory.demo(request.getHeader("X-Demo-Account"));
        request.setAttribute(CURRENT,account,org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        return account.id();
    }
}
