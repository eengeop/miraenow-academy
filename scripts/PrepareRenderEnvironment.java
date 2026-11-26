import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

// Generates only an ignored local file. Never prints configuration values.
class PrepareRenderEnvironment {
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args.length==0?".":args[0]).toAbsolutePath().normalize();
        Path directory=root.resolve("apps/management-api/private");
        Properties db=read(directory.resolve("postgres.properties")),auth=read(directory.resolve("auth.properties"));
        var env=new LinkedHashMap<String,String>();
        env.put("SPRING_PROFILES_ACTIVE","deploy");env.put("MIRAENOW_AUTH_MODE","supabase");env.put("MIRAENOW_PERSISTENCE","postgres");
        env.put("MIRAENOW_POSTGRES_NAMESPACE","cloud-auth-demo");env.put("MIRAENOW_POSTGRES_SSL_ROOT_CERT","/etc/secrets/supabase-ca.crt");
        for(String key:List.of("url","username","password"))env.put("MIRAENOW_POSTGRES_"+key.toUpperCase(Locale.ROOT),required(db,"miraenow.postgres."+key));
        for(String key:List.of("project-url","publishable-key","initial-owner-user-id"))env.put("MIRAENOW_AUTH_"+key.replace('-','_').toUpperCase(Locale.ROOT),required(auth,"miraenow.auth."+key));
        Path certificate=directory.resolve("supabase-ca.crt");if(!Files.isRegularFile(certificate))throw new IllegalStateException("Supabase CA 인증서 파일을 확인하세요.");
        StringBuilder text=new StringBuilder("# 비밀 설정입니다. 채팅·Git·PR에 첨부하지 마세요.\n");
        env.forEach((key,value)->text.append(key).append('=').append(quote(value)).append('\n'));
        Files.writeString(directory.resolve("render.env"),text,StandardCharsets.UTF_8);
        System.out.println("Render 가져오기 파일을 private/render.env에 준비했습니다. 값은 출력하지 않습니다.");
    }
    static Properties read(Path path)throws Exception{var values=new Properties();try(var reader=Files.newBufferedReader(path,StandardCharsets.UTF_8)){values.load(reader);}return values;}
    static String required(Properties properties,String key){String value=properties.getProperty(key,"");if(value.isBlank())throw new IllegalStateException("필수 설정이 비어 있습니다: "+key);return value;}
    static String quote(String value){return "\""+value.replace("\\","\\\\").replace("\"","\\\"").replace("\r","\\r").replace("\n","\\n")+"\"";}
}
