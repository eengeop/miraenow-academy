import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Exports Slack settings only; never prints tokens or copies local news records. */
class PrepareRenderSlackEnvironment {
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args.length==0?".":args[0]).toAbsolutePath().normalize();
        Path directory=root.resolve("apps/management-api/private");
        Properties properties=new Properties();
        try(var reader=Files.newBufferedReader(directory.resolve("slack.properties"),StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        var env=new LinkedHashMap<String,String>();
        env.put("MIRAENOW_SLACK_COMMANDS_ENABLED","true");
        env.put("MIRAENOW_SLACK_APP_TOKEN",required(properties,"app-token","xapp-[A-Za-z0-9-]+"));
        env.put("MIRAENOW_SLACK_A_TOKEN",required(properties,"a.token","xoxb-[A-Za-z0-9-]+"));
        env.put("MIRAENOW_SLACK_TEAM_ID",required(properties,"team-id","T[A-Z0-9]{7,}"));
        String channelA=required(properties,"a.channel","[CG][A-Z0-9]{7,}");
        env.put("MIRAENOW_SLACK_A_CHANNEL",channelA);
        String channelB=properties.getProperty("miraenow.slack.b.channel","").strip();
        if(!channelB.isEmpty()) {
            if(!channelB.matches("[CG][A-Z0-9]{7,}")||channelA.equals(channelB))
                throw new IllegalStateException("학원별 Slack 채널 설정을 확인하세요.");
            env.put("MIRAENOW_SLACK_B_CHANNEL",channelB);
        }
        StringBuilder output=new StringBuilder("# Slack 비밀 설정입니다. 채팅·Git·PR에 첨부하지 마세요.\n");
        env.forEach((key,value)->output.append(key).append('=').append(value).append('\n'));
        Files.writeString(directory.resolve("render-slack.env"),output,StandardCharsets.UTF_8);
        System.out.println("private/render-slack.env를 준비했습니다. 토큰 값과 기존 내역은 출력·복사하지 않습니다.");
    }
    static String required(Properties properties,String suffix,String pattern) {
        String value=properties.getProperty("miraenow.slack."+suffix,"").strip();
        if(!value.matches(pattern))throw new IllegalStateException("Slack 필수 설정을 확인하세요: "+suffix);
        return value;
    }
}
