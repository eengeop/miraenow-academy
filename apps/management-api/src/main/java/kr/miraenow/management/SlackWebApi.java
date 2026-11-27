package kr.miraenow.management;

import com.slack.api.Slack;
import com.slack.api.SlackConfig;
import com.slack.api.methods.MethodsClient;
import com.slack.api.methods.request.chat.ChatPostMessageRequest;
import com.slack.api.methods.request.conversations.ConversationsRepliesRequest;
import com.slack.api.methods.request.users.UsersInfoRequest;
import com.slack.api.model.block.SectionBlock;
import com.slack.api.model.block.composition.PlainTextObject;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Reads only a known command post's thread, never channel history or the user directory. */
@Component
class SlackWebApi implements SlackNewsGateway {
    private final MethodsClient client;
    private final java.util.function.Function<SlackNewsService.Saved,String> postingToken;
    private record Name(String value,Instant expires) {}
    private final Map<String,Name> names=new HashMap<>();
    @org.springframework.beans.factory.annotation.Autowired
    SlackWebApi(@Value("${miraenow.slack.a.token:}") String token,SlackAccountLinks links){
        var config=new SlackConfig();config.setHttpClientCallTimeoutMillis(4000);config.setPrettyResponseLoggingEnabled(false);
        client=Slack.getInstance(config).methods(token.strip());
        postingToken=entry->links.tokenFor(entry.team(),entry.actor(),entry.academyId());
    }
    SlackWebApi(MethodsClient client){this(client,entry->{throw new Failure("본인의 Slack 계정을 연결해 주세요.",false);});}
    SlackWebApi(MethodsClient client,java.util.function.Function<SlackNewsService.Saved,String> postingToken){this.client=client;this.postingToken=postingToken;}
    public String authorName(String actor){return name(actor);}
    private synchronized String name(String actor){
        if(actor==null||!actor.matches("[UW][A-Z0-9]{7,}"))return "Slack 사용자";
        var cached=names.get(actor);if(cached!=null&&cached.expires().isAfter(Instant.now()))return cached.value();
        String value="Slack 사용자";boolean resolved=false;
        try{
            var result=client.usersInfo(UsersInfoRequest.builder().user(actor).build());
            if(result.isOk()&&result.getUser()!=null){
                var user=result.getUser();var profile=user.getProfile();
                value=profile!=null?profile.getDisplayName():null;
                if(value==null||value.isBlank())value=user.getRealName();
                if(value==null||value.isBlank())value=user.getName();
                resolved=value!=null&&!value.isBlank();
            }
        }catch(Exception ignored){}
        if(!resolved)value="Slack 사용자";
        if(names.size()>=500)names.clear();
        names.put(actor,new Name(value,Instant.now().plusSeconds(resolved?21600:60)));
        return value;
    }
    public Publication publish(SlackNewsService.Saved entry){
        String userToken=postingToken.apply(entry);
        String author=name(entry.actor());
        // Plain-text blocks do not execute user supplied @channel mentions or Slack markup.
        String content="["+entry.category()+"]\n"+entry.text();
        try{
            var result=client.chatPostMessage(ChatPostMessageRequest.builder().token(userToken).channel(entry.channel()).text(content).parse("none").mrkdwn(false)
                    .unfurlLinks(false).unfurlMedia(false).blocks(List.of(SectionBlock.builder()
                            .text(PlainTextObject.builder().text(content).emoji(false).build()).build())).build());
            if(!result.isOk())throw new Failure("Slack 게시 권한·채널 설정을 확인하세요. 웹에는 저장되어 있습니다.",false);
            if(result.getTs()==null||!result.getTs().matches("[0-9]+\\.[0-9]+"))
                throw new Failure("Slack 게시 결과를 확인하지 못했습니다. 중복 방지를 위해 자동 재전송하지 않습니다.",true);
            return new Publication(result.getTs(),author);
        }catch(Failure failure){throw failure;}
        catch(Exception ignored){throw new Failure("Slack 전송 결과가 불확실합니다. 채널을 확인하세요. 중복 방지를 위해 자동 재전송하지 않습니다.",true);}
    }
    public Page replies(String channel,String timestamp,String cursor){
        try{
            var result=client.conversationsReplies(ConversationsRepliesRequest.builder().channel(channel).ts(timestamp).cursor(cursor.isBlank()?null:cursor).limit(50).build());
            if(!result.isOk())throw new Failure("댓글을 불러오지 못했습니다. Slack 조회 권한과 채널을 확인하고 잠시 후 다시 시도하세요.",false);
            var replies=new ArrayList<Reply>();
            if(result.getMessages()!=null)for(var message:result.getMessages()){
                if(timestamp.equals(message.getTs())||!timestamp.equals(message.getThreadTs()))continue;
                String text=message.getText()==null?"":message.getText();
                if(text.length()>40000)text=text.substring(0,40000);
                boolean files=message.getFiles()!=null&&!message.getFiles().isEmpty();
                replies.add(new Reply(message.getTs(),name(message.getUser()),text,postedAt(message.getTs()),files));
            }
            String next=result.getResponseMetadata()==null?"":result.getResponseMetadata().getNextCursor();
            return new Page(List.copyOf(replies),next==null?"":next);
        }catch(Failure failure){throw failure;}
        catch(Exception ignored){throw new Failure("댓글 연결에 실패했습니다. 잠시 후 다시 시도하세요.",false);}
    }
    static String postedAt(String timestamp){
        try{return Instant.ofEpochSecond(Long.parseLong(timestamp.split("\\.")[0])).toString();}
        catch(Exception ignored){return "";}
    }
    public boolean exists(String channel,String timestamp){
        try{
            var response=client.conversationsReplies(ConversationsRepliesRequest.builder().channel(channel).ts(timestamp).limit(1).build());
            if(!response.isOk()){
                if(Set.of("message_not_found","thread_not_found").contains(response.getError()))return false;
                throw new Failure("Slack 게시 상태를 확인하지 못했습니다.",false);
            }
            return response.getMessages()!=null&&response.getMessages().stream().anyMatch(message->timestamp.equals(message.getTs())&&!"tombstone".equals(message.getSubtype()));
        }catch(Failure failure){throw failure;}
        catch(Exception ignored){throw new Failure("Slack 게시 상태 연결에 실패했습니다.",false);}
    }
}
