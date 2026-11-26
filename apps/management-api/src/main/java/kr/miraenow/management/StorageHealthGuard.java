package kr.miraenow.management;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.servlet.HandlerInterceptor;

@Configuration
class StorageHealthGuard implements WebMvcConfigurer {
    private final StateStorage storage;
    StorageHealthGuard(StateStorage storage){this.storage=storage;}
    public void addInterceptors(InterceptorRegistry registry){registry.addInterceptor(new HandlerInterceptor(){
        @Override public boolean preHandle(jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,Object handler){storage.check();return true;}
    }).addPathPatterns("/api/**");}
}
