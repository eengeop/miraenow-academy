package kr.miraenow.management;

import com.slack.api.Slack;
import com.slack.api.SlackConfig;
import com.slack.api.methods.MethodsClient;
import com.slack.api.methods.request.oauth.OAuthV2AccessRequest;
import com.slack.api.methods.request.auth.AuthTestRequest;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Component;

interface SlackOAuthClient {
    record Identity(String team,String actor,String name,String token,String expiresAt){@Override public String toString(){return "SlackIdentity[redacted]";}}
    Identity exchange(String code,SlackOAuthSettings settings);
}

@Component
class SlackOAuthApi implements SlackOAuthClient {
    private final MethodsClient client;
    SlackOAuthApi(){var config=new SlackConfig();config.setHttpClientCallTimeoutMillis(5000);config.setPrettyResponseLoggingEnabled(false);client=Slack.getInstance(config).methods();}
    SlackOAuthApi(MethodsClient client){this.client=client;}
    public Identity exchange(String code,SlackOAuthSettings settings){
        try{
            var response=client.oauthV2Access(OAuthV2AccessRequest.builder().clientId(settings.clientId()).clientSecret(settings.clientSecret()).redirectUri(settings.redirectUri()).code(code).build());
            var user=response.getAuthedUser();
            if(!response.isOk()||user==null||response.getTeam()==null||!"user".equals(user.getTokenType())||user.getAccessToken()==null||
                    !Arrays.asList(Optional.ofNullable(user.getScope()).orElse("").split(",")).contains("chat:write"))throw new IllegalArgumentException();
            var proof=client.authTest(AuthTestRequest.builder().token(user.getAccessToken()).build());
            if(!proof.isOk()||!user.getId().equals(proof.getUserId())||!response.getTeam().getId().equals(proof.getTeamId())||
                    (proof.getBotId()!=null&&!proof.getBotId().isBlank()))throw new IllegalArgumentException();
            String expires=user.getExpiresIn()==null?"":Instant.now().plusSeconds(user.getExpiresIn()).toString();
            return new Identity(proof.getTeamId(),proof.getUserId(),Optional.ofNullable(proof.getUser()).orElse("Slack 계정"),user.getAccessToken(),expires);
        }catch(Exception ignored){throw new IllegalArgumentException("Slack 계정 연결을 완료하지 못했습니다. 설정에서 다시 연결해 주세요.");}
    }
}
