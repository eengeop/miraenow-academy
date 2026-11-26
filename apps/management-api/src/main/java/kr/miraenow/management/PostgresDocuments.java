package kr.miraenow.management;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Optimistic revisions prevent a stale process from overwriting a newer committed aggregate. */
final class PostgresDocuments implements AutoCloseable {
    private final String url,user,password,namespace;
    private final Map<String,String> jdbcSettings;
    private final JsonMapper json=JsonMapper.builder().build();
    private final Map<String,StateDocument> documents=new HashMap<>();
    private boolean failed;
    PostgresDocuments(String url,String user,String password,String namespace){this(url,user,password,namespace,"");}
    PostgresDocuments(String url,String user,String password,String namespace,String rootCertificate){
        validate(url,user,password,namespace);this.url=url;this.user=user;this.password=password;this.namespace=namespace;
        var settings=new HashMap<>(Map.of("connectTimeout","5","socketTimeout","10"));
        if(!rootCertificate.isBlank()){
            try{
                if(url.toLowerCase(Locale.ROOT).contains("sslfactory="))throw new IllegalArgumentException();
                Path certificate=Path.of(rootCertificate).toAbsolutePath().normalize();
                try(var input=Files.newInputStream(certificate)){
                    var parsed=(java.security.cert.X509Certificate)java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(input);
                    parsed.checkValidity();if(parsed.getBasicConstraints()<0)throw new IllegalArgumentException();
                }
                settings.put("sslrootcert",certificate.toString());
            }catch(Exception ignored){throw new IllegalArgumentException("DB 인증서 파일을 확인하세요. 인증서를 지정할 때 URL의 sslfactory 항목은 제거해야 합니다.");}
        }
        jdbcSettings=Map.copyOf(settings);
        try{Flyway.configure().jdbcProperties(jdbcSettings).dataSource(url,user,password).schemas("miraenow_private").defaultSchema("miraenow_private")
                .connectRetries(0)
                .locations("classpath:db/migration").cleanDisabled(true).load().migrate();}
        catch(Exception ignored){throw new IllegalStateException("PostgreSQL 연결 또는 스키마 준비에 실패했습니다. 연결 설정을 확인하세요. 로컬 저장으로 전환하지 않았습니다.");}
    }
    static void validate(String url,String user,String password,String namespace){
        try{
            if(!url.startsWith("jdbc:postgresql://")||user.isBlank()||password.isBlank()||!namespace.matches("[a-z0-9][a-z0-9_-]{0,63}"))throw new IllegalArgumentException();
            URI uri=URI.create(url.substring(5));
            if(uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null)throw new IllegalArgumentException();
            Map<String,List<String>> parameters=new HashMap<>();
            for(String item:Optional.ofNullable(uri.getRawQuery()).orElse("").split("&")){
                String[] pair=item.split("=",2);String key=java.net.URLDecoder.decode(pair[0],StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                if(Set.of("sslmode","sslfactory").contains(key)&&!pair[0].equals(key))throw new IllegalArgumentException();
                String value=pair.length==1?"":java.net.URLDecoder.decode(pair[1],StandardCharsets.UTF_8);parameters.computeIfAbsent(key,k->new ArrayList<>()).add(value);
            }
            if(parameters.containsKey("user")||parameters.containsKey("password"))throw new IllegalArgumentException();
            boolean local=Set.of("localhost","127.0.0.1","[::1]").contains(uri.getHost());
            if(!local&&(!parameters.getOrDefault("sslmode",List.of()).equals(List.of("verify-full"))||
                    (parameters.containsKey("sslfactory")&&!parameters.get("sslfactory").equals(List.of("org.postgresql.ssl.DefaultJavaSSLFactory")))))throw new IllegalArgumentException();
        }catch(Exception ignored){throw new IllegalArgumentException("PostgreSQL 주소·사용자·비밀번호·저장 공간 이름을 확인하세요. 외부 DB는 sslmode=verify-full이 필요합니다.");}
    }
    private Connection connect() throws SQLException {
        Properties props=new Properties();props.setProperty("user",user);props.setProperty("password",password);
        jdbcSettings.forEach(props::setProperty);props.setProperty("ApplicationName","miraenow-demo");
        return DriverManager.getConnection(url,props);
    }
    synchronized void check(){if(failed)throw unavailable();}
    private ResponseStatusException unavailable(){return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"DB 저장을 완료하지 못했습니다. 변경을 중단했습니다. 연결을 확인하고 서버를 다시 실행하세요.");}
    synchronized StateDocument document(String key){return documents.computeIfAbsent(key,k->new StateDocument(){
        private long revision;
        private JsonNode committed;
        private boolean loaded;
        public byte[] read(){synchronized(PostgresDocuments.this){
            check();if(loaded)throw new IllegalStateException("같은 저장 영역을 중복으로 초기화할 수 없습니다.");
            try(var connection=connect();var statement=connection.prepareStatement("SELECT revision,payload::text FROM miraenow_private.app_documents WHERE namespace=? AND document_key=?")){
                statement.setString(1,namespace);statement.setString(2,k);
                try(var result=statement.executeQuery()){loaded=true;if(!result.next())return null;revision=result.getLong(1);String value=result.getString(2);committed=json.readTree(value);return value.getBytes(StandardCharsets.UTF_8);}
            }catch(Exception ignored){failed=true;throw unavailable();}
        }}
        public void write(byte[] value){synchronized(PostgresDocuments.this){
            check();if(!loaded)throw new IllegalStateException("저장 영역을 먼저 불러오세요.");
            try{
                var parsed=json.readTree(value);if(parsed.equals(committed))return;
                String sql=revision==0?"INSERT INTO miraenow_private.app_documents(namespace,document_key,revision,payload) VALUES(?,?,1,?::jsonb) ON CONFLICT DO NOTHING RETURNING revision":
                        "UPDATE miraenow_private.app_documents SET payload=?::jsonb,revision=revision+1,updated_at=now() WHERE namespace=? AND document_key=? AND revision=? RETURNING revision";
                try(var connection=connect();var statement=connection.prepareStatement(sql)){
                    if(revision==0){statement.setString(1,namespace);statement.setString(2,k);statement.setString(3,new String(value,StandardCharsets.UTF_8));}
                    else{statement.setString(1,new String(value,StandardCharsets.UTF_8));statement.setString(2,namespace);statement.setString(3,k);statement.setLong(4,revision);}
                    try(var result=statement.executeQuery()){if(!result.next())throw new SQLException("stale aggregate");revision=result.getLong(1);committed=parsed;}
                }
            }catch(Exception ignored){failed=true;throw unavailable();}
        }}
        public void check(){PostgresDocuments.this.check();}
    });}
    public void close(){/* No pooled connections or secrets are written to disk. */}
}
