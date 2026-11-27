package kr.miraenow.management;

import java.net.URI;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
record SlackOAuthSettings(String clientId,String clientSecret,String redirectUri,String encryptionKey,String team) {
    @org.springframework.beans.factory.annotation.Autowired
    SlackOAuthSettings(@Value("${miraenow.slack.oauth.client-id:}") String clientId,
            @Value("${miraenow.slack.oauth.client-secret:}") String clientSecret,
            @Value("${miraenow.slack.oauth.redirect-uri:}") String redirectUri,
            @Value("${miraenow.slack.oauth.encryption-key:}") String encryptionKey,
            @Value("${miraenow.slack.team-id:}") String team){
        this.clientId=clientId.strip();this.clientSecret=clientSecret.strip();this.redirectUri=redirectUri.strip();this.encryptionKey=encryptionKey.strip();this.team=team.strip();
        if(!this.encryptionKey.isEmpty())try{if(Base64.getDecoder().decode(this.encryptionKey).length!=32)throw new IllegalArgumentException();}
        catch(Exception ignored){throw new IllegalArgumentException("Slack 사용자 토큰 암호화 키는 Base64 32바이트여야 합니다.");}
        if(!this.redirectUri.isBlank())try{
            URI uri=URI.create(this.redirectUri);
            if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null||!uri.getPath().equals("/api/slack/oauth/callback"))throw new IllegalArgumentException();
        }catch(Exception ignored){throw new IllegalArgumentException("Slack OAuth HTTPS 콜백 주소를 확인하세요.");}
    }
    boolean ready(){return clientId.matches("[0-9]+\\.[0-9]+")&&!clientSecret.isBlank()&&!redirectUri.isBlank()&&!encryptionKey.isBlank()&&team.matches("T[A-Z0-9]{7,}");}
    @Override public String toString(){return "SlackOAuthSettings[redacted]";}
}
