package kr.miraenow.management;

import com.slack.api.methods.MethodsClient;
import com.slack.api.methods.request.chat.ChatPostMessageRequest;
import com.slack.api.methods.request.chat.ChatDeleteRequest;
import com.slack.api.methods.response.chat.ChatDeleteResponse;
import com.slack.api.methods.request.conversations.ConversationsRepliesRequest;
import com.slack.api.methods.request.users.UsersInfoRequest;
import com.slack.api.methods.response.chat.ChatPostMessageResponse;
import com.slack.api.methods.response.conversations.ConversationsRepliesResponse;
import com.slack.api.methods.response.users.UsersInfoResponse;
import com.slack.api.model.Message;
import com.slack.api.model.User;
import com.slack.api.model.block.SectionBlock;
import com.slack.api.model.block.composition.PlainTextObject;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SlackWebApiTest {
    @Test void deletionTreatsAlreadyAbsentMessageAsSuccessAndKeepsFailuresSafe()throws Exception{
        var client=mock(MethodsClient.class);var response=new ChatDeleteResponse();response.setOk(false);response.setError("message_not_found");
        when(client.chatDelete(any(ChatDeleteRequest.class))).thenReturn(response);var api=new SlackWebApi(client);api.delete("C0123456789","1795687200.000001");
        var request=ArgumentCaptor.forClass(ChatDeleteRequest.class);verify(client).chatDelete(request.capture());assertEquals("C0123456789",request.getValue().getChannel());assertEquals("1795687200.000001",request.getValue().getTs());
        response.setError("cant_delete_message");assertThrows(SlackNewsGateway.Failure.class,()->api.delete("C0123456789","1795687200.000001"));
        when(client.chatDelete(any(ChatDeleteRequest.class))).thenThrow(new IOException("private detail"));
        var failure=assertThrows(SlackNewsGateway.Failure.class,()->api.delete("C0123456789","1795687200.000001"));assertTrue(failure.uncertain);assertFalse(failure.getMessage().contains("private detail"));
    }
    SlackNewsService.Saved entry(){return new SlackNewsService.Saved("id","a","T0123456789","C0123456789","U0123456789","보강","<!channel> <script>가상 내용</script>","2026-11-26T10:00:00Z","","","PENDING","");}
    @Test void postsAsBotWithAuthorAndPlainTextAndCachesName() throws Exception {
        var client=mock(MethodsClient.class);var user=new User();user.setRealName("가상 선생님");
        var info=new UsersInfoResponse();info.setOk(true);info.setUser(user);when(client.usersInfo(any(UsersInfoRequest.class))).thenReturn(info);
        var posted=new ChatPostMessageResponse();posted.setOk(true);posted.setTs("1795687200.000001");when(client.chatPostMessage(any(ChatPostMessageRequest.class))).thenReturn(posted);
        var api=new SlackWebApi(client);assertEquals("가상 선생님",api.publish(entry()).authorName());api.authorName(entry().actor());
        var request=ArgumentCaptor.forClass(ChatPostMessageRequest.class);verify(client).chatPostMessage(request.capture());
        assertEquals("C0123456789",request.getValue().getChannel());assertTrue(request.getValue().getText().contains("작성자: 가상 선생님"));
        assertInstanceOf(PlainTextObject.class,((SectionBlock)request.getValue().getBlocks().getFirst()).getText());
        assertEquals("none",request.getValue().getParse());assertFalse(request.getValue().isMrkdwn());verify(client,times(1)).usersInfo(any(UsersInfoRequest.class));verifyNoMoreInteractions(client);
    }
    @Test void onlyRequestsKnownThreadAndOmitsParentFromComments() throws Exception {
        var client=mock(MethodsClient.class);var root=new Message();root.setTs("1795687200.000001");root.setText("가상 원글");
        var reply=new Message();reply.setTs("1795687201.000002");reply.setThreadTs(root.getTs());reply.setText("가상 댓글");
        var unrelated=new Message();unrelated.setTs("1795687202.000003");unrelated.setThreadTs("1795680000.000001");unrelated.setText("다른 스레드");
        var response=new ConversationsRepliesResponse();response.setOk(true);response.setMessages(List.of(root,reply,unrelated));
        when(client.conversationsReplies(any(ConversationsRepliesRequest.class))).thenReturn(response);
        var page=new SlackWebApi(client).replies("C0123456789",root.getTs(),"next-page");assertEquals(1,page.replies().size());assertEquals("가상 댓글",page.replies().getFirst().text());
        var request=ArgumentCaptor.forClass(ConversationsRepliesRequest.class);verify(client).conversationsReplies(request.capture());
        assertEquals(root.getTs(),request.getValue().getTs());assertEquals("next-page",request.getValue().getCursor());verifyNoMoreInteractions(client);
    }
    @Test void ambiguousNetworkFailureAndDefinitiveApiFailureAreDistinguished() throws Exception {
        var client=mock(MethodsClient.class);when(client.chatPostMessage(any(ChatPostMessageRequest.class))).thenThrow(new IOException("private upstream details"));
        var api=new SlackWebApi(client);var failure=assertThrows(SlackNewsGateway.Failure.class,()->api.publish(entry()));assertTrue(failure.uncertain);assertFalse(failure.getMessage().contains("private"));
        var refused=new ChatPostMessageResponse();refused.setOk(false);refused.setError("missing_scope");
        reset(client);when(client.chatPostMessage(any(ChatPostMessageRequest.class))).thenReturn(refused);
        assertFalse(assertThrows(SlackNewsGateway.Failure.class,()->new SlackWebApi(client).publish(entry())).uncertain);
    }
}
