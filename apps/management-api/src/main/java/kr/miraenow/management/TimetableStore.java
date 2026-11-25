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
    record Plan(String academyId,String month,List<DemoController.Lesson> lessons) {}
    record State(String month,List<DemoController.Student> students,List<DemoController.Lesson> lessons,List<Snapshot> snapshots,List<Plan> plans) {}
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

    synchronized List<DemoController.Lesson> checkpoint(Clock clock,List<DemoController.Student> students,List<DemoController.Lesson> lessons){
        var now=seoul(clock);String month=YearMonth.from(now).toString();
        List<Plan> plans=new ArrayList<>(state==null||state.plans()==null?List.of():state.plans());
        List<DemoController.Lesson> active=new ArrayList<>(lessons);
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
        if(state!=null&&state.month().compareTo(month)<0){
            for(Plan plan:plans.stream().filter(item->item.month().equals(month)).toList()){
                var ids=students.stream().filter(student->student.academyId().equals(plan.academyId())).map(DemoController.Student::id).collect(java.util.stream.Collectors.toSet());
                active.removeIf(lesson->ids.contains(lesson.studentId()));active.addAll(plan.lessons());
            }
            plans.removeIf(plan->plan.month().equals(month));
        }
        State next=new State(month,List.copyOf(students),List.copyOf(active),List.copyOf(archives),List.copyOf(plans));
        write(next);state=next;return next.lessons();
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
    synchronized List<Plan> plans(String academy){return state==null||state.plans()==null?List.of():state.plans().stream().filter(plan->plan.academyId().equals(academy)).sorted(Comparator.comparing(Plan::month)).toList();}
    synchronized Plan plan(String academy,String month){return plans(academy).stream().filter(plan->plan.month().equals(month)).findFirst().orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"계획 시간표가 없습니다."));}
    synchronized Plan createPlan(String academy,String month,boolean copy){
        if(plans(academy).stream().anyMatch(plan->plan.month().equals(month)))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"이미 생성한 월의 시간표입니다.");
        var ids=state.students().stream().filter(student->student.academyId().equals(academy)&&student.status().equals("ACTIVE")).map(DemoController.Student::id).collect(java.util.stream.Collectors.toSet());
        var lessons=copy?state.lessons().stream().filter(lesson->ids.contains(lesson.studentId())).map(lesson->new DemoController.Lesson(UUID.randomUUID().toString(),lesson.studentId(),lesson.subject(),lesson.day(),lesson.start(),lesson.end(),lesson.sector(),lesson.primaryTeacher(),lesson.facilitator(),lesson.color())).toList():List.<DemoController.Lesson>of();
        Plan result=new Plan(academy,month,lessons);var plans=new ArrayList<>(state.plans()==null?List.of():state.plans());plans.add(result);savePlans(plans);return result;
    }
    synchronized void updatePlan(String academy,String month,List<DemoController.Lesson> lessons){plan(academy,month);savePlans(state.plans().stream().map(plan->plan.academyId().equals(academy)&&plan.month().equals(month)?new Plan(academy,month,List.copyOf(lessons)):plan).toList());}
    private void savePlans(List<Plan> plans){State next=new State(state.month(),state.students(),state.lessons(),state.snapshots(),List.copyOf(plans));write(next);state=next;}
    // Persist enrollment and affected current/future assignments together, preserving historical snapshots.
    synchronized void saveEnrollment(Clock clock,List<DemoController.Student> students,List<DemoController.Lesson> lessons,String studentId,Set<String> retainedSubjects){
        var plans=(state.plans()==null?List.<Plan>of():state.plans()).stream().map(plan->plan.month().compareTo(state.month())>0?
            new Plan(plan.academyId(),plan.month(),plan.lessons().stream().filter(lesson->!lesson.studentId().equals(studentId)||retainedSubjects.contains(lesson.subject())).toList()):plan).toList();
        var archives=new ArrayList<>(state.snapshots());var now=seoul(clock);
        if(now.getDayOfMonth()==now.toLocalDate().lengthOfMonth()&&now.toLocalTime().compareTo(LocalTime.of(23,59,59))>=0){
            archives.removeIf(snapshot->snapshot.month().equals(state.month()));capture(archives,state.month(),now.toOffsetDateTime().toString(),"SCHEDULED",students,lessons);
        }
        State next=new State(state.month(),List.copyOf(students),List.copyOf(lessons),List.copyOf(archives),plans);write(next);state=next;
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
