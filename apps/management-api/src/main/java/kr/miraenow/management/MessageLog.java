package kr.miraenow.management;
import java.nio.file.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

final class MessageLog {
    record Entry(String id,String academyId,String senderName,String senderPhone,String recipientName,String recipientPhone,
                 String createdAt,String scheduledAt,String deliveredAt,String status,String method,String message,int attachmentCount) {}
    record State(List<Entry> entries) {}
    private final Path path;
    private final JsonMapper json=JsonMapper.builder().build();
    private List<Entry> entries=List.of();
    MessageLog(Path path){this.path=path;if(path!=null&&Files.exists(path))try{entries=List.copyOf(json.readValue(Files.readAllBytes(path),State.class).entries());}catch(Exception error){throw new IllegalStateException("메시지 내역을 읽지 못했습니다. 저장 파일을 보존하고 확인하세요.",error);}}
    synchronized List<Entry> list(String academy){return entries.stream().filter(entry->entry.academyId().equals(academy)).sorted(Comparator.comparing(Entry::createdAt).reversed()).toList();}
    synchronized void add(List<Entry> batch){
        var next=new ArrayList<>(entries);next.addAll(batch);
        if(path!=null){Path temporary=null;try{
            Files.createDirectories(path.toAbsolutePath().getParent());temporary=Files.createTempFile(path.toAbsolutePath().getParent(),"messages-",".tmp");Files.write(temporary,json.writeValueAsBytes(new State(next)));
            try{Files.move(temporary,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException error){Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception error){throw new IllegalStateException("메시지 시험 기록을 저장하지 못했습니다.",error);}finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(Exception ignored){}}}
        entries=List.copyOf(next);
    }
}
