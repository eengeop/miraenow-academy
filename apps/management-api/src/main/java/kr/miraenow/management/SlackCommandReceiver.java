package kr.miraenow.management;

import com.slack.api.bolt.App;
import com.slack.api.Slack;
import com.slack.api.SlackConfig;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.socket_mode.SocketModeApp;
import com.slack.api.model.block.ContextBlock;
import com.slack.api.model.block.InputBlock;
import com.slack.api.model.block.composition.PlainTextObject;
import com.slack.api.model.block.element.PlainTextInputElement;
import com.slack.api.model.view.*;
import com.slack.api.model.event.MessageDeletedEvent;
import com.slack.api.socket_mode.SocketModeClient;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Socket Mode is the only input transport. No public callback endpoint is exposed. */
@Component
class SlackCommandReceiver {
    private final SlackNewsService news;
    private final SlackAccountLinks links;
    private final boolean enabled;
    private final String appToken,botToken,team;
    private SocketModeApp socket;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"slack-command-connection");t.setDaemon(true);return t;});
    SlackCommandReceiver(SlackNewsService news,SlackAccountLinks links,@Value("${miraenow.slack.commands-enabled:false}") boolean enabled,
            @Value("${miraenow.slack.app-token:}") String appToken,@Value("${miraenow.slack.a.token:}") String botToken,
            @Value("${miraenow.slack.team-id:}") String team){this.news=news;this.links=links;this.enabled=enabled;this.appToken=appToken.strip();this.botToken=botToken.strip();this.team=team.strip();}
    @PostConstruct void start(){if(enabled){worker.scheduleWithFixedDelay(this::connect,0,30,TimeUnit.SECONDS);
        worker.scheduleWithFixedDelay(()->{try{news.publishNext();}catch(Exception ignored){/* Committed status remains available in the web UI. */}},3,3,TimeUnit.SECONDS);
        worker.scheduleWithFixedDelay(()->{try{news.reconcileNext();}catch(Exception ignored){}},5,5,TimeUnit.SECONDS);}}
    private void connect(){
        if(!appToken.startsWith("xapp-")||!botToken.startsWith("xoxb-")||!team.matches("T[A-Z0-9]{7,}")){
            news.connection(false,"Socket Mode의 앱 토큰·봇 토큰·워크스페이스 ID 설정을 확인하세요.");return;}
        try{
            if(socket!=null){boolean ready=socket.getClient().verifyConnection();news.connection(ready,ready?"":"Slack 명령어 연결을 복구하는 중입니다. 이전 등록 내역은 볼 수 있습니다.");return;}
            var sdkConfig=new SlackConfig();sdkConfig.setHttpClientCallTimeoutMillis(2000);sdkConfig.setPrettyResponseLoggingEnabled(false);
            var app=new App(AppConfig.builder().slack(Slack.getInstance(sdkConfig)).singleTeamBotToken(botToken).build());
            app.event(MessageDeletedEvent.class,(request,context)->{
                var payload=request;var event=payload.getEvent();
                news.remoteDeleted(payload.getTeamId(),event.getChannel(),event.getDeletedTs());return context.ack();
            });
            for(String command:SlackNewsService.COMMANDS.keySet())app.command(command,(request,context)->{
                var payload=request.getPayload();
                try{
                    if(!links.connectedActor(payload.getTeamId(),payload.getUserId(),news.academyFor(payload.getTeamId(),payload.getChannelId())))return context.ack("학원 웹의 설정 → Slack 계정 연결에서 본인 계정을 연결하고 소속 학원 채널에서 실행해 주세요.");
                    var draft=news.open(payload.getTeamId(),payload.getChannelId(),payload.getUserId(),payload.getCommand(),payload.getTriggerId());
                    var result=context.client().viewsOpen(r->r.triggerId(payload.getTriggerId()).view(modal(draft,payload.getText())));
                    return result.isOk()?context.ack():context.ack("입력창을 열지 못했습니다. 명령어를 다시 실행하세요.");
                }catch(IllegalArgumentException error){return context.ack(error.getMessage());}
                catch(Exception ignored){return context.ack("입력창 연결에 실패했습니다. 잠시 후 다시 실행하세요.");}
            });
            app.viewSubmission("miraenow_news",(request,context)->{
                try{
                    var payload=request.getPayload();
                    var values=payload.getView().getState().getValues();
                    String text=values.get("content").get("text").getValue();
                    news.submit(payload.getView().getPrivateMetadata(),payload.getTeam().getId(),payload.getUser().getId(),text);
                    return context.ackWithUpdate(View.builder().type("modal").title(new ViewTitle("plain_text","등록 완료",false)).close(new ViewClose("plain_text","닫기",false))
                            .blocks(List.of(ContextBlock.builder().elements(List.of(plain("웹에 저장했습니다. Slack 채널 게시를 진행합니다. 웹에서 게시 상태를 확인할 수 있습니다."))).build())).build());
                }catch(IllegalArgumentException|IllegalStateException error){return context.ackWithErrors(Map.of("content",error.getMessage()));}
                catch(Exception ignored){return context.ackWithErrors(Map.of("content","저장하지 못했습니다. 내용을 확인하고 다시 등록하세요."));}
            });
            var candidate=new SocketModeApp(appToken,SocketModeClient.Backend.JavaWebSocket,app);
            try{candidate.startAsync();socket=candidate;news.connection(socket.getClient().verifyConnection(),"Slack 명령어 연결을 확인 중입니다.");}
            catch(Exception error){try{candidate.close();}catch(Exception ignored){}throw error;}
        }catch(Exception ignored){news.connection(false,"Slack 명령어에 연결하지 못했습니다. 앱 설정을 확인하세요. 30초 후 다시 연결합니다.");}
    }
    static PlainTextObject plain(String text){return PlainTextObject.builder().text(text).build();}
    static View modal(SlackNewsService.Draft draft,String initial){
        var input=PlainTextInputElement.builder().actionId("text").multiline(true).maxLength(2000);
        if(initial!=null&&!initial.isBlank())input.initialValue(initial.substring(0,Math.min(initial.length(),2000)));
        return View.builder().type("modal").callbackId("miraenow_news").privateMetadata(draft.id()).title(new ViewTitle("plain_text",draft.category()+" 등록",false))
                .submit(new ViewSubmit("plain_text","등록",false)).close(new ViewClose("plain_text","취소",false)).blocks(List.of(
                    InputBlock.builder().blockId("content").label(plain("내용")).element(input.build()).build(),
                    ContextBlock.builder().elements(List.of(plain("웹에 저장하고 본인의 Slack 계정으로 현재 채널에 게시합니다. Slack에서 원글을 삭제하면 웹에도 반영됩니다. 웹에서만 삭제하면 Slack 메시지는 유지됩니다."))).build())).build();
    }
    @PreDestroy void close(){worker.shutdownNow();if(socket!=null)try{socket.close();}catch(Exception ignored){}}
}
