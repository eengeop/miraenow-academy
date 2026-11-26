package kr.miraenow.management;
import java.nio.file.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

final class MessageLog {
    record Entry(String id,String academyId,String senderName,String senderPhone,String recipientName,String recipientPhone,
                 String createdAt,String scheduledAt,String deliveredAt,String status,String method,String message,int attachmentCount) {}
    record State(List<Entry> entries) {}
    private final StateDocument document;
    private final JsonMapper json=JsonMapper.builder().build();
    private List<Entry> entries=List.of();
    MessageLog(Path path){this(StateDocument.local(path),true);}
    MessageLog(StateDocument document,boolean backed){this.document=document;byte[] value=document.read();if(value!=null)try{entries=List.copyOf(json.readValue(value,State.class).entries());}catch(Exception error){throw new IllegalStateException("메시지 내역을 읽지 못했습니다. 저장 자료를 보존하고 확인하세요.");}}
    synchronized List<Entry> list(String academy){return entries.stream().filter(entry->entry.academyId().equals(academy)).sorted(Comparator.comparing(Entry::createdAt).reversed()).toList();}
    synchronized void add(List<Entry> batch){
        var next=new ArrayList<>(entries);next.addAll(batch);
        document.write(json.writeValueAsBytes(new State(next)));
        entries=List.copyOf(next);
    }
}
