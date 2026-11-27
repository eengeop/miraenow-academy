package kr.miraenow.management;

import java.util.List;

interface SlackNewsGateway {
    record Publication(String timestamp,String authorName) {}
    record Reply(String id,String authorName,String text,String postedAt,boolean attachments) {}
    record Page(List<Reply> replies,String nextCursor) {}
    Publication publish(SlackNewsService.Saved entry);
    Page replies(String channel,String timestamp,String cursor);
    default boolean exists(String channel,String timestamp){return true;}
    default String authorName(String actor){return "Slack 사용자";}

    /** A request may have reached Slack even when the response never reached us. */
    class Failure extends RuntimeException {
        final boolean uncertain;
        Failure(String message,boolean uncertain){super(message);this.uncertain=uncertain;}
    }
}
