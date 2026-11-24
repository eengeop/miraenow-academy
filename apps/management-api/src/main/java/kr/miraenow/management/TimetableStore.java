package kr.miraenow.management;

import java.nio.file.*;
import java.io.IOException;
import java.time.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

/** Local prototype persistence; never served as static web content. */
final class TimetableStore {
    record SnapshotStudent(String id,String name,String school,String grade) {}
    record Snapshot(String academyId,String month,String name,String capturedAt,String source,
                    List<SnapshotStudent> students,List<DemoController.Lesson> lessons,List<TeachingAssignments.WeeklyDay> week) {}
    record State(String month,List<DemoController.Student> students,List<DemoController.Lesson> lessons,List<Snapshot> snapshots) {}
    private final Path file;
    private final JsonMapper json=JsonMapper.builder().build();
    private State state;

    TimetableStore(Path file){
        this.file=file;
        if(file!=null&&Files.exists(file)){
            try{state=json.readValue(Files.readAllBytes(file),State.class);}
            catch(Exception error){throw new IllegalStateException("저장된 시간표를 읽지 못했습니다. 원본 파일을 보존하고 확인하세요.",error);}
        }
    }
    State loaded(){return state;}
    static String name(String month){var value=YearMonth.parse(month);return "%d년 %02d월 시간표".formatted(value.getYear(),value.getMonthValue());}
    static ZonedDateTime seoul(Clock clock){return clock.instant().atZone(ZoneId.of("Asia/Seoul"));}

    synchronized void checkpoint(Clock clock,List<DemoController.Student> students,List<DemoController.Lesson> lessons){
        var now=seoul(clock);String month=YearMonth.from(now).toString();
        List<Snapshot> archives=new ArrayList<>(state==null?List.of():state.snapshots());
        if(state!=null&&state.month().compareTo(month)<0){
            // Preserve pre-promotion state even when the process missed the month boundary.
            if(archives.stream().noneMatch(snapshot->snapshot.month().equals(state.month())))
                capture(archives,state.month(),now.toOffsetDateTime().toString(),"RECOVERED",state.students(),state.lessons());
        }
        if(now.getDayOfMonth()==now.toLocalDate().lengthOfMonth()&&now.toLocalTime().compareTo(LocalTime.of(23,59,59))>=0){
            archives.removeIf(snapshot->snapshot.month().equals(month));
            capture(archives,month,now.toOffsetDateTime().toString(),"SCHEDULED",students,lessons);
        }
        State next=new State(month,List.copyOf(students),List.copyOf(lessons),List.copyOf(archives));
        write(next);state=next;
    }
    private void capture(List<Snapshot> output,String month,String capturedAt,String source,List<DemoController.Student> students,List<DemoController.Lesson> lessons){
        for(String academy:List.of("a","b")){
            var members=students.stream().filter(s->s.academyId().equals(academy)&&s.status().equals("ACTIVE")).toList();
            var ids=members.stream().map(DemoController.Student::id).collect(java.util.stream.Collectors.toSet());
            output.add(new Snapshot(academy,month,name(month),capturedAt,source,
                members.stream().map(s->new SnapshotStudent(s.id(),s.name(),s.school(),s.grade())).toList(),
                lessons.stream().filter(l->ids.contains(l.studentId())).map(l->new DemoController.Lesson(l.id(),l.studentId(),l.subject(),l.day(),l.start(),l.end(),l.sector(),l.primaryTeacher(),l.facilitator(),l.color()==null?defaultColor(l):l.color())).toList(),TeachingAssignments.week(academy)));
        }
    }
    private String defaultColor(DemoController.Lesson lesson){
        return switch(lesson.subject()){
            case "수학" -> lesson.sector().equals("민성T")?"#ffe599":"#cfe2f3";
            case "국어" -> lesson.sector().equals("국어클")?"#ead1dc":"#d9d2e9";
            case "영어" -> "#d9ead3";
            default -> "#ea9999";
        };
    }
    synchronized List<Snapshot> snapshots(String academy){
        return state==null?List.of():state.snapshots().stream().filter(s->s.academyId().equals(academy)).sorted(Comparator.comparing(Snapshot::month).reversed()).toList();
    }
    private void write(State next){
        if(file==null)return;
        Path temporary=null;
        try{
            Files.createDirectories(file.toAbsolutePath().getParent());
            temporary=Files.createTempFile(file.toAbsolutePath().getParent(),"timetable-",".tmp");
            Files.write(temporary,json.writeValueAsBytes(next));
            try{Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException error){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception error){throw new IllegalStateException("시간표 저장에 실패했습니다. 저장 위치를 확인하세요.",error);}
        finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(IOException ignored){}}
    }
}
