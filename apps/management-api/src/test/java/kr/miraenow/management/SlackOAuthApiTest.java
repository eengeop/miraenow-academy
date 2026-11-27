package kr.miraenow.management;

import com.slack.api.methods.MethodsClient;
import com.slack.api.methods.request.oauth.OAuthV2AccessRequest;
import com.slack.api.methods.request.auth.AuthTestRequest;
import com.slack.api.methods.response.oauth.OAuthV2AccessResponse;
import com.slack.api.methods.response.auth.AuthTestResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SlackOAuthApiTest {
    OAuthV2AccessResponse response(){
        var response=new OAuthV2AccessResponse();response.setOk(true);response.setAccessToken("xoxb-never-use-bot");
        var user=new OAuthV2AccessResponse.AuthedUser();user.setId("U0123456789");user.setScope("chat:write");user.setTokenType("user");user.setAccessToken("xoxp-fictional-user");response.setAuthedUser(user);
        var team=new OAuthV2AccessResponse.Team();team.setId("T0123456789");response.setTeam(team);return response;
    }
    @Test void exchangeUsesVerifiedAuthedUserTokenInsteadOfTopLevelBotToken()throws Exception{
        var client=mock(MethodsClient.class);when(client.oauthV2Access(any(OAuthV2AccessRequest.class))).thenReturn(response());
        var proof=new AuthTestResponse();proof.setOk(true);proof.setUserId("U0123456789");proof.setTeamId("T0123456789");proof.setUser("가상 사용자");when(client.authTest(any(AuthTestRequest.class))).thenReturn(proof);
        var identity=new SlackOAuthApi(client).exchange("temporary-code",SlackAccountLinksTest.settings());assertEquals("xoxp-fictional-user",identity.token());assertEquals("U0123456789",identity.actor());
        var check=ArgumentCaptor.forClass(AuthTestRequest.class);verify(client).authTest(check.capture());assertEquals(identity.token(),check.getValue().getToken());
        var request=ArgumentCaptor.forClass(OAuthV2AccessRequest.class);verify(client).oauthV2Access(request.capture());assertEquals(SlackAccountLinksTest.settings().redirectUri(),request.getValue().getRedirectUri());
        proof.setUserId("U9999999999");assertThrows(IllegalArgumentException.class,()->new SlackOAuthApi(client).exchange("code",SlackAccountLinksTest.settings()));
    }
    @Test void missingUserScopeOrBotIdentityIsRejected()throws Exception{
        var client=mock(MethodsClient.class);var response=response();response.getAuthedUser().setScope("commands");when(client.oauthV2Access(any(OAuthV2AccessRequest.class))).thenReturn(response);
        assertThrows(IllegalArgumentException.class,()->new SlackOAuthApi(client).exchange("code",SlackAccountLinksTest.settings()));verify(client,never()).authTest(any(AuthTestRequest.class));
    }
    @Test void unlinkedPublisherNeverFallsBackToBot()throws Exception{
        var client=mock(MethodsClient.class);var failure=assertThrows(SlackNewsGateway.Failure.class,()->new SlackWebApi(client).publish(new SlackWebApiTest().entry()));assertFalse(failure.uncertain);verifyNoInteractions(client);
    }
}
