package kr.miraenow.management;

import java.nio.file.Path;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class StateStorage implements AutoCloseable {
    private static final Set<String> KEYS=Set.of("timetable","tuition-rates","library","messages","teacher-rosters","slack-command-news","slack-accounts");
    private final Path directory;
    private final PostgresDocuments postgres;
    private final Map<String,StateDocument> documents=new HashMap<>();
    @org.springframework.beans.factory.annotation.Autowired
    StateStorage(@Value("${miraenow.data-dir:private/management}") String directory,
            @Value("${miraenow.persistence:file}") String mode,
            @Value("${miraenow.postgres.url:}") String url,
            @Value("${miraenow.postgres.username:}") String username,
            @Value("${miraenow.postgres.password:}") String password,
            @Value("${miraenow.postgres.namespace:demo}") String namespace,
            @Value("${miraenow.postgres.ssl-root-cert:}") String rootCertificate){
        this.directory=Path.of(directory);
        if(!Set.of("file","postgres").contains(mode))throw new IllegalArgumentException("저장 방식은 file 또는 postgres로 지정하세요.");
        postgres=mode.equals("postgres")?new PostgresDocuments(url,username,password,namespace,rootCertificate):null;
    }
    StateStorage(String directory,String mode,String url,String username,String password,String namespace){this(directory,mode,url,username,password,namespace,"");}
    // Existing isolated tests keep their in-memory/file behavior, without loading private configuration.
    StateStorage(Path timetable){directory=timetable==null?null:timetable.toAbsolutePath().getParent();postgres=null;if(timetable!=null)documents.put("timetable",StateDocument.local(timetable));}
    synchronized StateDocument document(String key){
        if(!KEYS.contains(key))throw new IllegalArgumentException("알 수 없는 저장 영역입니다.");
        return documents.computeIfAbsent(key,k->postgres==null?StateDocument.local(directory==null?null:directory.resolve(k+".json")):postgres.document(k));
    }
    void check(){if(postgres!=null)postgres.check();}
    java.sql.Connection connection() throws java.sql.SQLException {
        if(postgres==null)throw new IllegalStateException("직원 인증에는 PostgreSQL 저장 설정이 필요합니다.");
        check();return postgres.connect();
    }
    @jakarta.annotation.PreDestroy public void close(){if(postgres!=null)postgres.close();}
}
