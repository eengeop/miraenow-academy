import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.net.URI;

/** Creates private runtime settings only. Never exports staff user tokens or prints secrets. */
class PrepareSlackOAuthEnvironment {
    public static void main(String[] args)throws Exception{
        Path directory=Path.of("apps/management-api/private");Path file=directory.resolve("slack-oauth.properties");
        if(args.length>0&&args[0].equals("--init")){
            if(Files.exists(file)){System.out.println("기존 Slack OAuth 설정과 암호화 키를 유지했습니다.");return;}
            if(args.length!=3)throw new IllegalArgumentException("--init 다음에 Client ID와 HTTPS 콜백 주소를 지정하세요.");
            byte[] key=new byte[32];new SecureRandom().nextBytes(key);var values=new Properties();
            values.setProperty("miraenow.slack.oauth.client-id",args[1]);values.setProperty("miraenow.slack.oauth.client-secret","");
            values.setProperty("miraenow.slack.oauth.redirect-uri",args[2]);values.setProperty("miraenow.slack.oauth.encryption-key",Base64.getEncoder().encodeToString(key));
            try(var writer=Files.newBufferedWriter(file,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW)){values.store(writer,"Private Slack OAuth settings. Do not share or commit.");}
            System.out.println("private/slack-oauth.properties를 준비했습니다. Client Secret만 직접 입력하세요. 암호화 키는 재생성하지 마세요.");return;
        }
        var values=new Properties();try(var reader=Files.newBufferedReader(file,StandardCharsets.UTF_8)){values.load(reader);}
        var text=new StringBuilder("# Slack OAuth secrets. Never share in chat, Git or screenshots.\n");
        for(String suffix:List.of("client-id","client-secret","redirect-uri","encryption-key")){
            String value=values.getProperty("miraenow.slack.oauth."+suffix,"").strip();if(value.isBlank()||value.contains("\n")||value.contains("\r"))throw new IllegalArgumentException("Slack OAuth 필수 설정을 확인하세요: "+suffix);
            if(suffix.equals("client-id")&&!value.matches("[0-9]+\\.[0-9]+"))throw new IllegalArgumentException("Client ID를 확인하세요.");
            if(suffix.equals("encryption-key")&&Base64.getDecoder().decode(value).length!=32)throw new IllegalArgumentException("암호화 키를 확인하세요.");
            if(suffix.equals("redirect-uri")){URI uri=URI.create(value);if(!"https".equals(uri.getScheme())||uri.getHost()==null||!uri.getPath().equals("/api/slack/oauth/callback")||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null)throw new IllegalArgumentException("콜백 주소를 확인하세요.");}
            text.append("MIRAENOW_SLACK_OAUTH_").append(suffix.replace('-','_').toUpperCase(Locale.ROOT)).append('=').append('"').append(value.replace("\\","\\\\").replace("\"","\\\"")).append('"').append('\n');
        }
        Files.writeString(directory.resolve("render-slack-oauth.env"),text,StandardCharsets.UTF_8);
        System.out.println("private/render-slack-oauth.env를 준비했습니다. 비밀 값은 출력하지 않았습니다.");
    }
}
