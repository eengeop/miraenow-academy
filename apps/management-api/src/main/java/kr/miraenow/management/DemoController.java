package kr.miraenow.management;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class DemoController {
    record Account(String id, String name, String role, String academyId) {}
    record Academy(String id, String name) {}
    record Course(@NotNull @Pattern(regexp="국어|영어|수학|과학") String subject,
                  @NotNull @Min(0) @Max(1000000) Integer monthlyFee, String rateId, String courseLabel, Integer weeklyLessons) {
        Course(String subject,Integer monthlyFee){this(subject,monthlyFee,null,null,null);}
    }
    record Enrollment(@NotBlank @Size(max=30) String name, @NotBlank @Size(max=30) String school,
        @NotNull @Pattern(regexp="초[1-6]|중[1-3]|고[1-3]") String grade,
        @NotEmpty @Size(max=4) List<@Valid Course> courses,
        @Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String studentPhone,
        @Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String parentPhone,
        @Size(max=1000) String notes, @Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String fatherPhone, @Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String motherPhone) {
        Enrollment(String name,String school,String grade,List<Course> courses,String studentPhone,String parentPhone,String notes){this(name,school,grade,courses,studentPhone,parentPhone,notes,"","");}
        Enrollment(String name,String school,String grade,List<Course> courses){this(name,school,grade,courses,"","","");}
    }
    record Student(String id, String academyId, String name, String school, String grade, List<Course> courses,
                   String studentPhone,String parentPhone,String notes,int academicYear,String status,String fatherPhone,String motherPhone) {
        Student(String id,String academyId,String name,String school,String grade,List<Course> courses,String studentPhone,String parentPhone,String notes,int academicYear,String status){this(id,academyId,name,school,grade,courses,studentPhone,parentPhone,notes,academicYear,status,"","");}
        Student(String id,String academyId,String name,String school,String grade,List<Course> courses){this(id,academyId,name,school,grade,courses,"","","",2026,"ACTIVE");}
    }
    record ContactInput(@Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String studentPhone,
        @Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String parentPhone,@Size(max=1000) String notes,@Size(max=30) String school, @Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String fatherPhone, @Size(max=25) @Pattern(regexp="^$|[0-9+() -]{7,25}") String motherPhone) {
        ContactInput(String studentPhone,String parentPhone,String notes,String school){this(studentPhone,parentPhone,notes,school,null,null);}
        ContactInput(String studentPhone,String parentPhone,String notes){this(studentPhone,parentPhone,notes,null);}
    }
    private String optional(String value){return value==null?"":value.strip();}
    record Lesson(String id, String studentId, String subject, int day, String start, String end,
                  String sector, String primaryTeacher, String facilitator, String color) {
        Lesson(String id,String studentId,String subject,int day,String start,String end){this(id,studentId,subject,day,start,end,null,null,null,null);}
    }
    record ScheduleInput(@NotBlank String studentId, @NotNull @Pattern(regexp="국어|영어|수학|과학") String subject,
        @Min(1) @Max(7) int day,
        @NotNull @Pattern(regexp="(?:[01][0-9]|2[0-3]):[0-5][0-9]") String start,
        @NotNull @Pattern(regexp="(?:[01][0-9]|2[0-3]):[0-5][0-9]") String end, @Size(max=20) String sector, @Size(max=30) String facilitator, @Pattern(regexp="#[0-9a-fA-F]{6}") String color) {
        ScheduleInput(String studentId,String subject,int day,String start,String end,String sector,String facilitator){this(studentId,subject,day,start,end,sector,facilitator,null);}
        ScheduleInput(String studentId,String subject,int day,String start,String end){this(studentId,subject,day,start,end,null,null,null);}
    }
    record ScheduleBatch(@NotEmpty @Size(max=7) List<@NotNull @Valid ScheduleInput> lessons) {}
    private final List<Account> accounts=List.of(new Account("owner","가상 원장","OWNER",null),
        new Account("manager-a","A학원 가상 실장","MANAGER","a"),new Account("teacher-b","B학원 가상 선생님","TEACHER","b"),
        new Account("teacher-minseong-a","민성T · 가상 A학원","TEACHER","a"),
        new Account("teacher-dohyeong-a","도형T · 가상 A학원","TEACHER","a"),
        new Account("teacher-seona-a","선아T · 가상 A학원","TEACHER","a"));
    private final List<Academy> academies=List.of(new Academy("a","가상 A학원"),new Academy("b","가상 B학원"));
    private final TuitionCatalog tuitionCatalog=new TuitionCatalog();
    private final List<Student> students=new CopyOnWriteArrayList<>();
    private volatile List<Lesson> lessons=new CopyOnWriteArrayList<>();
    private final WorkspaceLibrary library;
    private final MessageLog messageLog;
    private final TeacherRosterStore teacherRosters;
    record TagsInput(@NotNull @Size(max=20) List<@NotBlank @Size(max=30) String> tags) {}
    private final Clock clock;
    private final TimetableStore timetableStore;
    public DemoController(){this(Clock.system(ZoneId.of("Asia/Seoul")),null);}
    @org.springframework.beans.factory.annotation.Autowired
    public DemoController(@org.springframework.beans.factory.annotation.Value("${miraenow.data-dir:private/management}") String directory){this(Clock.system(ZoneId.of("Asia/Seoul")),java.nio.file.Path.of(directory,"timetable.json"));}
    DemoController(Clock clock){this(clock,null);}
    DemoController(Clock clock,java.nio.file.Path storage) {
        this.clock=clock;
        this.timetableStore=new TimetableStore(storage);
        this.library=new WorkspaceLibrary(storage==null?null:storage.resolveSibling("library.json"));
        this.messageLog=new MessageLog(storage==null?null:storage.resolveSibling("messages.json"));
        this.teacherRosters=new TeacherRosterStore(storage==null?null:storage.resolveSibling("teacher-rosters.json"));
        for(int i=1;i<=6;i++) {
            students.add(new Student("a-"+i,"a","가상학생 "+i,"가상고","고1",List.of(new Course("국어",360000))));
            lessons.add(new Lesson("lesson-a-"+i,"a-"+i,"국어",2,i==6?"15:00":"14:30",i==6?"18:30":"18:00"));
        }
        students.add(new Student("b-1","b","가상학생 7","가상초","초5",List.of(new Course("수학",200000),new Course("과학",150000))));
        students.add(new Student("b-2","b","가상학생 8","가상중","중2",List.of(new Course("영어",280000))));
        lessons.add(new Lesson("lesson-b-1","b-1","수학",6,"09:00","10:30"));
        lessons.add(new Lesson("lesson-b-2","b-2","영어",7,"10:00","12:00"));
        lessons.replaceAll(l->{
            Student s=students.stream().filter(x->x.id().equals(l.studentId())).findFirst().orElseThrow();
            String sector=TeachingAssignments.defaultSector(s.academyId(),s.grade(),l.subject());
            return new Lesson(l.id(),l.studentId(),l.subject(),l.day(),l.start(),l.end(),sector,
                TeachingAssignments.primary(s.academyId(),s.grade(),l.subject()),TeachingAssignments.defaultFacilitator(s.academyId(),s.grade(),l.subject(),sector),null);
        });
        var loaded=timetableStore.loaded();
        if(loaded!=null){students.clear();students.addAll(loaded.students());lessons.clear();lessons.addAll(loaded.lessons());}
    }
    private void checkpoint(){var saved=timetableStore.checkpoint(clock,students,lessons);if(!lessons.equals(saved))lessons=new CopyOnWriteArrayList<>(saved);}
    @Scheduled(cron="59 59 23 L * *",zone="Asia/Seoul")
    synchronized void archiveMonth(){checkpoint();}
    @Scheduled(cron="0 0 0 * * *",zone="Asia/Seoul")
    synchronized void progressStudents(){
        checkpoint();
        for(int i=0;i<students.size();i++){
            Student s=students.get(i);
            var result=AcademicProgression.apply(s.school(),s.grade(),s.academicYear(),s.status(),LocalDate.now(clock));
            students.set(i,new Student(s.id(),s.academyId(),s.name(),result.school(),result.grade(),s.courses(),s.studentPhone(),s.parentPhone(),s.notes(),result.academicYear(),result.status(),optional(s.fatherPhone()),optional(s.motherPhone())));
        }
        checkpoint();
    }
    private Account account(String id) {return accounts.stream().filter(a->a.id().equals(id)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));}
    private void fail(HttpStatus status,String message) {throw new ResponseStatusException(status,message);}
    @ExceptionHandler(ResponseStatusException.class)
    org.springframework.http.ResponseEntity<Map<String,String>> businessError(ResponseStatusException error){
        String message=error.getReason()==null?"요청을 완료하지 못했습니다. 입력과 접근 권한을 확인하세요.":error.getReason();
        return org.springframework.http.ResponseEntity.status(error.getStatusCode()).body(Map.of("message",message,"code",error instanceof TuitionSelectionException?"TUITION_RATE_CHANGED":"REQUEST_FAILED"));
    }
    static class TuitionSelectionException extends ResponseStatusException {
        TuitionSelectionException(){super(HttpStatus.BAD_REQUEST,"원비표 정보가 변경되었습니다. 학년·과목에 맞는 원비를 다시 확인해 주세요.");}
    }
    private Account authorize(String id,String academyId) {
        Account a=account(id);
        if(!a.role().equals("OWNER")&&!academyId.equals(a.academyId())) fail(HttpStatus.FORBIDDEN,"소속 학원만 접근할 수 있습니다.");
        if(academies.stream().noneMatch(x->x.id().equals(academyId))) fail(HttpStatus.NOT_FOUND,"학원을 찾을 수 없습니다.");
        return a;
    }
    private boolean finance(Account a) {return !a.role().equals("TEACHER");}
    private Map<String,Object> view(Student s,Account a) {
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("id",s.id());result.put("academyId",s.academyId());result.put("name",s.name());result.put("school",s.school());result.put("grade",s.grade());result.put("studentPhone",s.studentPhone());result.put("parentPhone",s.parentPhone());result.put("fatherPhone",optional(s.fatherPhone()));result.put("motherPhone",optional(s.motherPhone()));result.put("notes",s.notes());result.put("status",s.status());result.put("academicYear",s.academicYear());result.put("schoolPending",s.school().isBlank());
        result.put("courses",s.courses().stream().map(c->{Map<String,Object> course=new LinkedHashMap<>();course.put("subject",c.subject());
            course.put("primaryTeacher",TeachingAssignments.primary(s.academyId(),s.grade(),c.subject()));
            course.put("defaultSector",TeachingAssignments.defaultSector(s.academyId(),s.grade(),c.subject()));
            course.put("sectors",TeachingAssignments.options(s.academyId(),c.subject()));
            if(finance(a)){course.put("monthlyFee",c.monthlyFee());course.put("rateId",c.rateId());course.put("courseLabel",c.courseLabel());course.put("weeklyLessons",c.weeklyLessons());}return course;}).toList());
        return result;
    }
    @GetMapping("/demo-accounts") List<Account> accounts(){return accounts;}
    @GetMapping("/academies/{academyId}/tuition-rates")
    List<TuitionCatalog.Rate> tuitionRates(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){
        Account a=authorize(id,academyId);
        if(!finance(a)) fail(HttpStatus.FORBIDDEN,"원비표는 원장·실장만 확인할 수 있습니다.");
        return tuitionCatalog.forAcademy(academyId);
    }
    @PostMapping("/academies/{academyId}/tuition-rates") @ResponseStatus(HttpStatus.CREATED)
    TuitionCatalog.Rate addRate(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody TuitionCatalog.RateInput input){
        requireFinance(id,academyId); return tuitionCatalog.save(academyId,null,input);
    }
    @PutMapping("/academies/{academyId}/tuition-rates/{rateId}")
    TuitionCatalog.Rate editRate(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String rateId,@Valid @RequestBody TuitionCatalog.RateInput input){
        requireFinance(id,academyId); return tuitionCatalog.save(academyId,rateId,input);
    }
    private void requireFinance(String id,String academyId){if(!finance(authorize(id,academyId)))fail(HttpStatus.FORBIDDEN,"원비 변경은 원장·실장만 가능합니다.");}
    @GetMapping("/academies") List<Academy> academies(@RequestHeader("X-Demo-Account") String id){Account a=account(id);return academies.stream().filter(x->a.role().equals("OWNER")||x.id().equals(a.academyId())).toList();}
    @GetMapping("/academies/{academyId}/students") List<Map<String,Object>> students(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){Account a=authorize(id,academyId);progressStudents();return students.stream().filter(s->s.academyId().equals(academyId)).map(s->view(s,a)).toList();}
    @PostMapping("/academies/{academyId}/students") @ResponseStatus(HttpStatus.CREATED)
    synchronized Map<String,Object> create(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody Enrollment input){
        Account a=authorize(id,academyId);
        if(!finance(a)) fail(HttpStatus.FORBIDDEN,"학생 등록은 원장·실장만 가능합니다.");
        List<Course> courses=resolveCourses(academyId,input.grade(),input.courses(),List.of());
        Student s=new Student(UUID.randomUUID().toString(),academyId,input.name().strip(),input.school().strip(),input.grade(),courses,optional(input.studentPhone()),optional(input.parentPhone()),optional(input.notes()),AcademicProgression.academicYear(LocalDate.now(clock)),"ACTIVE",optional(input.fatherPhone()),optional(input.motherPhone()));students.add(s);
        progressStudents();
        return view(students.stream().filter(x->x.id().equals(s.id())).findFirst().orElseThrow(),a);

    }
    record CourseUpdate(@NotEmpty @Size(max=4) List<@NotNull @Valid Course> courses) {}
    private List<Course> resolveCourses(String academyId,String grade,List<Course> input,List<Course> previous){
        if(input.isEmpty())fail(HttpStatus.BAD_REQUEST,"한 과목 이상 선택하세요. 모든 과목을 종료하려면 퇴원 처리하세요.");
        if(input.stream().map(Course::subject).distinct().count()!=input.size())fail(HttpStatus.BAD_REQUEST,"같은 과목은 한 번만 선택하세요.");
        return input.stream().map(course->{
            // Existing saved rate metadata remains authoritative for the same student/subject, even after a catalog reset.
            var old=previous.stream().filter(item->item.subject().equals(course.subject())&&Objects.equals(item.rateId(),course.rateId())).findFirst();
            if(old.isPresent()){var value=old.get();return new Course(course.subject(),course.monthlyFee(),value.rateId(),value.courseLabel(),value.weeklyLessons());}
            if(course.rateId()==null)return new Course(course.subject(),course.monthlyFee());
            var rate=tuitionCatalog.forAcademy(academyId).stream().filter(item->item.id().equals(course.rateId())&&item.subject().equals(course.subject())&&item.grades().contains(grade)).findFirst().orElseThrow(TuitionSelectionException::new);
            return new Course(course.subject(),course.monthlyFee(),rate.id(),rate.course(),rate.weeklyLessons());
        }).toList();
    }
    private Student findStudent(String academyId,String studentId){return students.stream().filter(student->student.academyId().equals(academyId)&&student.id().equals(studentId)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"학생을 찾을 수 없습니다."));}
    private Student withEnrollment(Student student,List<Course> courses,String status){return new Student(student.id(),student.academyId(),student.name(),student.school(),student.grade(),courses,student.studentPhone(),student.parentPhone(),student.notes(),student.academicYear(),status,student.fatherPhone(),student.motherPhone());}
    private void saveEnrollment(Student updated,Set<String> retainedSubjects){
        var nextStudents=students.stream().map(student->student.id().equals(updated.id())?updated:student).toList();
        var nextLessons=lessons.stream().filter(lesson->!lesson.studentId().equals(updated.id())||retainedSubjects.contains(lesson.subject())).toList();
        timetableStore.saveEnrollment(clock,nextStudents,nextLessons,updated.id(),retainedSubjects);
        students.clear();students.addAll(nextStudents);lessons=new CopyOnWriteArrayList<>(nextLessons);
    }
    @PutMapping("/academies/{academyId}/students/{studentId}/courses")
    synchronized Map<String,Object> updateCourses(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String studentId,@Valid @RequestBody CourseUpdate input){
        requireFinance(id,academyId);progressStudents();var previous=findStudent(academyId,studentId);
        if(!previous.status().equals("ACTIVE"))fail(HttpStatus.BAD_REQUEST,"재원생의 수강 과목만 변경할 수 있습니다.");
        var courses=resolveCourses(academyId,previous.grade(),input.courses(),previous.courses());
        var updated=withEnrollment(previous,courses,previous.status());
        saveEnrollment(updated,courses.stream().map(Course::subject).collect(java.util.stream.Collectors.toSet()));return view(updated,account(id));
    }
    @PostMapping("/academies/{academyId}/students/{studentId}/withdraw")
    synchronized Map<String,Object> withdrawStudent(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String studentId){
        requireFinance(id,academyId);progressStudents();var previous=findStudent(academyId,studentId);
        var updated=withEnrollment(previous,previous.courses(),"WITHDRAWN");saveEnrollment(updated,Set.of());return view(updated,account(id));
    }
    @PutMapping("/academies/{academyId}/students/{studentId}/contact")
    synchronized Map<String,Object> updateContact(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String studentId,@Valid @RequestBody ContactInput input){
        requireFinance(id,academyId);progressStudents();
        for(int i=0;i<students.size();i++){
            Student previous=students.get(i);
            if(previous.id().equals(studentId)&&previous.academyId().equals(academyId)){
                Student updated=new Student(previous.id(),previous.academyId(),previous.name(),input.school()==null?previous.school():input.school().strip(),previous.grade(),previous.courses(),optional(input.studentPhone()),optional(input.parentPhone()),optional(input.notes()),previous.academicYear(),previous.status(),input.fatherPhone()==null?optional(previous.fatherPhone()):optional(input.fatherPhone()),input.motherPhone()==null?optional(previous.motherPhone()):optional(input.motherPhone()));
                students.set(i,updated);checkpoint();return view(updated,account(id));
            }
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    @GetMapping("/academies/{academyId}/materials/sample/tags")
    List<String> materialTags(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){
        authorize(id,academyId);return library.tags(academyId);
    }
    @PutMapping("/academies/{academyId}/materials/sample/tags")
    List<String> saveMaterialTags(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody TagsInput input){
        authorize(id,academyId);
        List<String> tags=input.tags().stream().map(t->t.replaceAll("[\\s#]", "").toLowerCase(Locale.ROOT)).distinct().toList();
        if(tags.stream().anyMatch(String::isBlank))fail(HttpStatus.BAD_REQUEST,"태그 내용을 입력하세요.");
        return library.tags(academyId,tags);
    }
    private String teacherAssignmentName(String id){return switch(id){case "owner"->"원장님";case "teacher-minseong-a"->"민성T";case "teacher-dohyeong-a"->"도형T";case "teacher-seona-a"->"선아T";default->"";};}
    private List<String> automaticSubjects(String id,Student student){String teacher=teacherAssignmentName(id);if(teacher.isBlank())return List.of();return student.courses().stream().filter(course->teacher.equals(TeachingAssignments.primary(student.academyId(),student.grade(),course.subject()))).map(Course::subject).toList();}
    private boolean inMyRoster(String id,Student student){String mode=teacherRosters.mode(student.academyId(),id,student.id());return student.status().equals("ACTIVE")&&!mode.equals("EXCLUDE")&&(mode.equals("INCLUDE")||!automaticSubjects(id,student).isEmpty());}
    private Map<String,Object> myRosterEntry(Account teacher,Student student){
        var notes=teacherRosters.notes(student.academyId(),teacher.id(),student.id());
        return Map.of("student",view(student,teacher),"automaticSubjects",automaticSubjects(teacher.id(),student),"mode",teacherRosters.mode(student.academyId(),teacher.id(),student.id()),"included",inMyRoster(teacher.id(),student),"noteCount",notes.size(),"lastNoteAt",notes.isEmpty()?"":notes.getFirst().createdAt(),"pendingCount",notes.stream().filter(note->note.followUp()&&!note.done()).count());
    }
    @GetMapping("/academies/{academyId}/my-students")
    synchronized Map<String,Object> myStudents(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){
        var teacher=authorize(id,academyId);progressStudents();
        return Map.of("teacherName",teacher.name(),"automaticTeacher",teacherAssignmentName(id),"automaticEnabled",academyId.equals("a")&&!teacherAssignmentName(id).isBlank(),"entries",students.stream().filter(student->student.academyId().equals(academyId)).map(student->myRosterEntry(teacher,student)).toList());
    }
    record RosterChoice(@NotNull @Pattern(regexp="AUTO|INCLUDE|EXCLUDE") String mode) {}
    @PutMapping("/academies/{academyId}/my-students/{studentId}/membership")
    synchronized Map<String,Object> chooseMyStudent(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String studentId,@Valid @RequestBody RosterChoice input){
        var teacher=authorize(id,academyId);progressStudents();var student=findStudent(academyId,studentId);
        if(!student.status().equals("ACTIVE"))fail(HttpStatus.BAD_REQUEST,"재원생만 내 학생 명단에 추가하거나 제외할 수 있습니다.");
        teacherRosters.choose(academyId,id,studentId,input.mode());return myRosterEntry(teacher,student);
    }
    @GetMapping("/academies/{academyId}/my-students/{studentId}/notes")
    List<TeacherRosterStore.Note> myStudentNotes(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String studentId){authorize(id,academyId);findStudent(academyId,studentId);return teacherRosters.notes(academyId,id,studentId);}
    record StudentNote(@NotNull @Pattern(regexp="진도|특이사항|상담|기타") String category,@NotBlank @Size(max=2000) String content,boolean followUp) {}
    @PostMapping("/academies/{academyId}/my-students/{studentId}/notes") @ResponseStatus(HttpStatus.CREATED)
    synchronized TeacherRosterStore.Note addMyStudentNote(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String studentId,@Valid @RequestBody StudentNote input){
        authorize(id,academyId);progressStudents();var student=findStudent(academyId,studentId);if(!inMyRoster(id,student))fail(HttpStatus.BAD_REQUEST,"내 학생 명단의 재원생에게만 새 기록을 추가할 수 있습니다.");
        return teacherRosters.add(academyId,id,studentId,input.category(),input.content(),input.followUp(),TimetableStore.seoul(clock).toOffsetDateTime().toString());
    }
    record FollowUpInput(boolean done) {}
    @PutMapping("/academies/{academyId}/my-students/{studentId}/notes/{noteId}/follow-up")
    synchronized TeacherRosterStore.Note resolveMyStudentNote(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String studentId,@PathVariable String noteId,@Valid @RequestBody FollowUpInput input){authorize(id,academyId);findStudent(academyId,studentId);return teacherRosters.followUp(academyId,id,studentId,noteId,input.done(),TimetableStore.seoul(clock).toOffsetDateTime().toString());}
    record MessageRecipient(@NotBlank String studentId,@NotNull @Pattern(regexp="학생|부|모|학부모") String target) {}
    record TestMessage(@NotBlank @Size(max=2000) String text,@NotEmpty @Size(max=450) List<@NotNull @Valid MessageRecipient> recipients,@Min(0) @Max(3) int attachmentCount,@Size(max=40) String scheduledAt) {}
    @GetMapping("/academies/{academyId}/messages")
    List<MessageLog.Entry> messageHistory(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){authorize(id,academyId);return messageLog.list(academyId);}
    @PostMapping("/academies/{academyId}/messages/test") @ResponseStatus(HttpStatus.CREATED)
    synchronized List<MessageLog.Entry> recordTestMessage(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody TestMessage input){
        Account sender=authorize(id,academyId);progressStudents();String schedule=null;
        if(input.scheduledAt()!=null&&!input.scheduledAt().isBlank()){
            try{var time=OffsetDateTime.parse(input.scheduledAt());if(!time.toInstant().isAfter(clock.instant()))fail(HttpStatus.BAD_REQUEST,"시험 예약은 미래 시각을 선택하세요.");schedule=time.toString();}catch(java.time.format.DateTimeParseException error){fail(HttpStatus.BAD_REQUEST,"예약 시각을 확인하세요.");}
        }
        String now=TimetableStore.seoul(clock).toOffsetDateTime().toString();List<MessageLog.Entry> batch=new ArrayList<>();Set<String> unique=new HashSet<>();
        for(MessageRecipient recipient:input.recipients()){
            if(!unique.add(recipient.studentId()+":"+recipient.target()))continue;
            Student student=students.stream().filter(item->item.academyId().equals(academyId)&&item.id().equals(recipient.studentId())&&item.status().equals("ACTIVE")).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"소속 학원의 재원생을 선택하세요."));
            String phone=switch(recipient.target()){case "부"->optional(student.fatherPhone());case "모"->optional(student.motherPhone());case "학부모"->optional(student.parentPhone());default->optional(student.studentPhone());};
            if(phone.isBlank())fail(HttpStatus.BAD_REQUEST,"연락처가 없는 대상이 있습니다. 명단을 다시 추가하세요.");
            String label=student.name()+switch(recipient.target()){case "부"->"(부)";case "모"->"(모)";case "학부모"->"(보)";default->"";};
            batch.add(new MessageLog.Entry(UUID.randomUUID().toString(),academyId,sender.name(),"",label,phone,now,schedule,null,schedule==null?"시험 저장(미발송)":"시험 예약(미발송)",input.attachmentCount()>0?"사진 시험":"문자 시험",input.text(),input.attachmentCount()));
        }
        messageLog.add(batch);return List.copyOf(batch);
    }
    record FolderInput(@NotBlank @Size(max=50) String name,@Size(max=100) String parentId) {}
    record FileLocation(@Size(max=100) String folderId) {}
    private void libraryAccess(String id,String academyId,String scope){authorize(id,academyId);if(scope.equals("documents"))requireFinance(id,academyId);}
    @GetMapping("/academies/{academyId}/library/{scope}")
    WorkspaceLibrary.Library library(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String scope){libraryAccess(id,academyId,scope);return library.get(academyId,scope);}
    @PostMapping("/academies/{academyId}/library/{scope}/folders") @ResponseStatus(HttpStatus.CREATED)
    WorkspaceLibrary.Folder createFolder(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String scope,@Valid @RequestBody FolderInput input){libraryAccess(id,academyId,scope);return library.folder(academyId,scope,null,input.name(),input.parentId());}
    @PutMapping("/academies/{academyId}/library/{scope}/folders/{folderId}")
    WorkspaceLibrary.Folder editFolder(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String scope,@PathVariable String folderId,@Valid @RequestBody FolderInput input){libraryAccess(id,academyId,scope);return library.folder(academyId,scope,folderId,input.name(),input.parentId());}
    @DeleteMapping("/academies/{academyId}/library/{scope}/folders/{folderId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeFolder(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String scope,@PathVariable String folderId){libraryAccess(id,academyId,scope);library.removeFolder(academyId,scope,folderId);}
    @PutMapping("/academies/{academyId}/library/{scope}/files/{fileId}/folder")
    WorkspaceLibrary.Library moveFile(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String scope,@PathVariable String fileId,@Valid @RequestBody FileLocation input){libraryAccess(id,academyId,scope);return library.moveFile(academyId,scope,fileId,input.folderId());}
    @GetMapping("/academies/{academyId}/documents")
    Map<String,Object> documents(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){
        requireFinance(id,academyId);
        return Map.of("categories",List.of("사업자 등록증","날인·인감","계약서","이수증","기타 서류"),"files",List.of());
    }
    @GetMapping("/academies/{academyId}/timetable-config")
    Map<String,Object> timetableConfig(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){
        authorize(id,academyId);return Map.of("sectors",TeachingAssignments.sectors(academyId),"week",TeachingAssignments.week(academyId));
    }
    @GetMapping("/academies/{academyId}/lessons") List<Lesson> lessons(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){
        authorize(id,academyId);progressStudents();Set<String> allowed=new HashSet<>();students.stream().filter(s->s.academyId().equals(academyId)&&s.status().equals("ACTIVE")).forEach(s->allowed.add(s.id()));return lessons.stream().filter(l->allowed.contains(l.studentId())).toList();
    }
    @GetMapping("/academies/{academyId}/timetables")
    Map<String,Object> timetableMonths(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId){
        authorize(id,academyId);progressStudents();
        String month=YearMonth.from(TimetableStore.seoul(clock)).toString();
        return Map.of("month",month,"name",TimetableStore.name(month),"plans",timetableStore.plans(academyId).stream().map(plan->Map.of("month",plan.month(),"name",TimetableStore.name(plan.month()),"count",plan.lessons().size())).toList(),"archives",timetableStore.snapshots(academyId).stream().map(s->Map.of("month",s.month(),"name",s.name(),"capturedAt",s.capturedAt(),"source",s.source())).toList());
    }
    record PlanInput(@NotNull @Pattern(regexp="[0-9]{4}-(0[1-9]|1[0-2])") String month,boolean copyCurrent) {}
    record GroupInput(@NotEmpty @Size(max=150) List<@NotBlank String> studentIds,@NotEmpty @Size(max=7) List<@NotNull @Valid ScheduleInput> times) {}
    private void futureMonth(String month){
        YearMonth current=YearMonth.from(TimetableStore.seoul(clock)),target;
        try{target=YearMonth.parse(month);}catch(Exception error){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"월을 확인하세요.");}
        if(!target.isAfter(current)||target.isAfter(current.plusMonths(12)))fail(HttpStatus.BAD_REQUEST,"다음 달부터 12개월 이내의 계획 시간표를 선택하세요.");
    }
    @PostMapping("/academies/{academyId}/timetables/plans") @ResponseStatus(HttpStatus.CREATED)
    synchronized TimetableStore.Plan createPlan(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody PlanInput input){requireFinance(id,academyId);progressStudents();futureMonth(input.month());return timetableStore.createPlan(academyId,input.month(),input.copyCurrent());}
    @GetMapping("/academies/{academyId}/timetables/plans/{month}")
    Map<String,Object> planView(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String month){
        authorize(id,academyId);progressStudents();var plan=timetableStore.plan(academyId,month);
        var members=students.stream().filter(student->student.academyId().equals(academyId)&&student.status().equals("ACTIVE")).toList();var ids=members.stream().map(Student::id).collect(java.util.stream.Collectors.toSet());
        return Map.of("month",month,"name",TimetableStore.name(month),"source","PLAN","editable",month.compareTo(YearMonth.from(TimetableStore.seoul(clock)).toString())>0,"students",members.stream().map(student->new TimetableStore.SnapshotStudent(student.id(),student.name(),student.school(),student.grade())).toList(),"lessons",plan.lessons().stream().filter(lesson->ids.contains(lesson.studentId())).toList(),"week",TeachingAssignments.week(academyId));
    }
    private List<Lesson> prepareGroup(String academyId,GroupInput input,List<Lesson> existing){
        if(new HashSet<>(input.studentIds()).size()!=input.studentIds().size())fail(HttpStatus.BAD_REQUEST,"학생을 중복 선택하지 마세요.");
        if(input.times().stream().map(ScheduleInput::subject).distinct().count()!=1||input.times().stream().map(ScheduleInput::day).distinct().count()!=input.times().size())fail(HttpStatus.BAD_REQUEST,"한 과목에 요일을 중복 없이 선택하세요.");
        var occupied=new ArrayList<>(existing);List<Lesson> result=new ArrayList<>();
        for(String student:input.studentIds())for(ScheduleInput time:input.times()){
            var lesson=prepareLesson(academyId,new ScheduleInput(student,time.subject(),time.day(),time.start(),time.end(),time.sector(),time.facilitator(),time.color()),occupied);occupied.add(lesson);result.add(lesson);
        }
        return List.copyOf(result);
    }
    @PostMapping("/academies/{academyId}/lessons/group") @ResponseStatus(HttpStatus.CREATED)
    synchronized List<Lesson> scheduleGroup(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody GroupInput input){authorize(id,academyId);progressStudents();var prepared=prepareGroup(academyId,input,lessons);lessons.addAll(prepared);checkpoint();return prepared;}
    @PostMapping("/academies/{academyId}/timetables/plans/{month}/lessons/group") @ResponseStatus(HttpStatus.CREATED)
    synchronized List<Lesson> schedulePlanGroup(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String month,@Valid @RequestBody GroupInput input){authorize(id,academyId);progressStudents();futureMonth(month);var plan=timetableStore.plan(academyId,month);var prepared=prepareGroup(academyId,input,plan.lessons());var next=new ArrayList<>(plan.lessons());next.addAll(prepared);timetableStore.updatePlan(academyId,month,next);return prepared;}
    @PutMapping("/academies/{academyId}/timetables/plans/{month}/lessons/{lessonId}")
    synchronized Lesson editPlanLesson(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String month,@PathVariable String lessonId,@Valid @RequestBody ScheduleInput input){
        authorize(id,academyId);progressStudents();futureMonth(month);var plan=timetableStore.plan(academyId,month);var old=plan.lessons().stream().filter(lesson->lesson.id().equals(lessonId)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(!old.studentId().equals(input.studentId())||!old.subject().equals(input.subject()))fail(HttpStatus.BAD_REQUEST,"기존 학생과 과목만 수정하세요.");
        var value=prepareLesson(academyId,input,plan.lessons().stream().filter(lesson->!lesson.id().equals(lessonId)).toList());var updated=new Lesson(old.id(),old.studentId(),old.subject(),value.day(),value.start(),value.end(),old.sector(),old.primaryTeacher(),old.facilitator(),old.color());timetableStore.updatePlan(academyId,month,plan.lessons().stream().map(lesson->lesson.id().equals(lessonId)?updated:lesson).toList());return updated;
    }
    @DeleteMapping("/academies/{academyId}/timetables/plans/{month}/lessons/{lessonId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    synchronized void removePlanLesson(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String month,@PathVariable String lessonId){authorize(id,academyId);progressStudents();futureMonth(month);var plan=timetableStore.plan(academyId,month);if(plan.lessons().stream().noneMatch(lesson->lesson.id().equals(lessonId)))fail(HttpStatus.NOT_FOUND,"배정이 없습니다.");timetableStore.updatePlan(academyId,month,plan.lessons().stream().filter(lesson->!lesson.id().equals(lessonId)).toList());}
    record BlockInput(@NotEmpty @Size(max=150) List<@NotNull Lesson> lessons,@Pattern(regexp="#[0-9a-fA-F]{6}") String color) {}
    private List<Lesson> checkedBlock(String academyId,BlockInput input,List<Lesson> source){
        if(input.lessons().isEmpty()||input.lessons().size()>150)fail(HttpStatus.BAD_REQUEST,"수업 블록을 다시 선택하세요.");
        Set<String> ids=new HashSet<>();List<Lesson> block=new ArrayList<>();
        var members=students.stream().filter(student->student.academyId().equals(academyId)&&student.status().equals("ACTIVE")).map(Student::id).collect(java.util.stream.Collectors.toSet());
        for(Lesson expected:input.lessons()){
            if(!ids.add(expected.id()))fail(HttpStatus.BAD_REQUEST,"중복된 배정이 있습니다.");
            var actual=source.stream().filter(lesson->Objects.equals(lesson.id(),expected.id())&&members.contains(lesson.studentId())).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"수업 배정이 변경됐습니다. 시간표를 다시 열어 주세요."));
            if(!actual.equals(expected))fail(HttpStatus.CONFLICT,"수업 내용이 변경됐습니다. 시간표를 새로고침한 뒤 다시 선택하세요.");block.add(actual);
        }
        var first=block.getFirst();
        if(block.stream().anyMatch(lesson->lesson.day()!=first.day()||!Objects.equals(lesson.sector(),first.sector())||!Objects.equals(lesson.subject(),first.subject())||!Objects.equals(lesson.primaryTeacher(),first.primaryTeacher())||!Objects.equals(lesson.facilitator(),first.facilitator())||!Objects.equals(lesson.color(),first.color())))fail(HttpStatus.BAD_REQUEST,"같은 수업 블록의 배정만 선택하세요.");
        var sorted=block.stream().sorted(Comparator.comparing(Lesson::start)).toList();String end=sorted.getFirst().end();
        for(int i=1;i<sorted.size();i++){var lesson=sorted.get(i);if(lesson.start().compareTo(end)>=0)fail(HttpStatus.BAD_REQUEST,"시간이 겹치는 하나의 수업 블록만 선택하세요.");if(lesson.end().compareTo(end)>0)end=lesson.end();}
        return block;
    }
    private List<Lesson> colorBlock(List<Lesson> source,List<Lesson> block,String color){
        if(color!=null&&!color.matches("#[0-9a-fA-F]{6}"))fail(HttpStatus.BAD_REQUEST,"수업 색상을 확인하세요.");
        var ids=block.stream().map(Lesson::id).collect(java.util.stream.Collectors.toSet());String normalized=color==null?null:color.toLowerCase(Locale.ROOT);
        return source.stream().map(lesson->ids.contains(lesson.id())?new Lesson(lesson.id(),lesson.studentId(),lesson.subject(),lesson.day(),lesson.start(),lesson.end(),lesson.sector(),lesson.primaryTeacher(),lesson.facilitator(),normalized):lesson).toList();
    }
    @PostMapping("/academies/{academyId}/lessons/block/color")
    synchronized List<Lesson> changeBlockColor(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody BlockInput input){
        authorize(id,academyId);progressStudents();var block=checkedBlock(academyId,input,lessons);var next=colorBlock(lessons,block,input.color());
        var saved=timetableStore.checkpoint(clock,students,next);lessons=new CopyOnWriteArrayList<>(saved);var ids=block.stream().map(Lesson::id).collect(java.util.stream.Collectors.toSet());return next.stream().filter(lesson->ids.contains(lesson.id())).toList();
    }
    @PostMapping("/academies/{academyId}/lessons/block/remove") @ResponseStatus(HttpStatus.NO_CONTENT)
    synchronized void removeBlock(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody BlockInput input){
        authorize(id,academyId);progressStudents();var block=checkedBlock(academyId,input,lessons);var ids=block.stream().map(Lesson::id).collect(java.util.stream.Collectors.toSet());var next=lessons.stream().filter(lesson->!ids.contains(lesson.id())).toList();
        var saved=timetableStore.checkpoint(clock,students,next);lessons=new CopyOnWriteArrayList<>(saved);
    }
    @PostMapping("/academies/{academyId}/timetables/plans/{month}/lessons/block/color")
    synchronized List<Lesson> changePlanBlockColor(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String month,@Valid @RequestBody BlockInput input){
        authorize(id,academyId);progressStudents();futureMonth(month);var plan=timetableStore.plan(academyId,month);var block=checkedBlock(academyId,input,plan.lessons());var next=colorBlock(plan.lessons(),block,input.color());timetableStore.updatePlan(academyId,month,next);
        var ids=block.stream().map(Lesson::id).collect(java.util.stream.Collectors.toSet());return next.stream().filter(lesson->ids.contains(lesson.id())).toList();
    }
    @PostMapping("/academies/{academyId}/timetables/plans/{month}/lessons/block/remove") @ResponseStatus(HttpStatus.NO_CONTENT)
    synchronized void removePlanBlock(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String month,@Valid @RequestBody BlockInput input){
        authorize(id,academyId);progressStudents();futureMonth(month);var plan=timetableStore.plan(academyId,month);var block=checkedBlock(academyId,input,plan.lessons());var ids=block.stream().map(Lesson::id).collect(java.util.stream.Collectors.toSet());timetableStore.updatePlan(academyId,month,plan.lessons().stream().filter(lesson->!ids.contains(lesson.id())).toList());
    }
    @GetMapping("/academies/{academyId}/timetables/{month}")
    TimetableStore.Snapshot archivedTimetable(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String month){
        authorize(id,academyId);progressStudents();
        return timetableStore.snapshots(academyId).stream().filter(s->s.month().equals(month)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"보관된 시간표가 없습니다."));
    }
    @PutMapping("/academies/{academyId}/lessons/{lessonId}")
    synchronized Lesson editLesson(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String lessonId,@Valid @RequestBody ScheduleInput input){
        Lesson old=lessons(id,academyId).stream().filter(l->l.id().equals(lessonId)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(!old.studentId().equals(input.studentId())||!old.subject().equals(input.subject()))fail(HttpStatus.BAD_REQUEST,"기존 학생과 과목의 배정만 수정할 수 있습니다.");
        Lesson proposed=prepareLesson(academyId,input,lessons.stream().filter(l->!l.id().equals(lessonId)).toList());
        Lesson updated=new Lesson(old.id(),old.studentId(),old.subject(),proposed.day(),proposed.start(),proposed.end(),old.sector(),old.primaryTeacher(),old.facilitator(),old.color());
        lessons.replaceAll(l->l.id().equals(lessonId)?updated:l);checkpoint();return updated;
    }
    @PostMapping("/academies/{academyId}/lessons") @ResponseStatus(HttpStatus.CREATED)
    synchronized Lesson schedule(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody ScheduleInput input){
        authorize(id,academyId);progressStudents();
        Lesson lesson=prepareLesson(academyId,input,lessons);
        lessons.add(lesson);checkpoint();return lesson;
    }
    @PostMapping("/academies/{academyId}/lessons/batch") @ResponseStatus(HttpStatus.CREATED)
    synchronized List<Lesson> scheduleBatch(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody ScheduleBatch input){
        authorize(id,academyId);progressStudents();
        List<ScheduleInput> requests=input.lessons();
        if(requests.stream().map(ScheduleInput::studentId).distinct().count()!=1||requests.stream().map(ScheduleInput::subject).distinct().count()!=1)
            fail(HttpStatus.BAD_REQUEST,"한 학생의 한 과목씩 배정하세요.");
        if(requests.stream().map(ScheduleInput::day).distinct().count()!=requests.size())fail(HttpStatus.BAD_REQUEST,"같은 요일은 한 번만 선택하세요.");
        List<Lesson> prepared=new ArrayList<>();
        List<Lesson> occupied=new ArrayList<>(lessons);
        for(ScheduleInput request:requests){
            Lesson lesson=prepareLesson(academyId,request,occupied);prepared.add(lesson);occupied.add(lesson);
        }
        lessons.addAll(prepared);checkpoint();return List.copyOf(prepared);
    }
    private Lesson prepareLesson(String academyId,ScheduleInput input,List<Lesson> occupied){
        Student student=students.stream().filter(s->s.academyId().equals(academyId)&&s.id().equals(input.studentId())).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(!student.status().equals("ACTIVE"))fail(HttpStatus.BAD_REQUEST,"퇴원생은 수업에 배정할 수 없습니다.");
        if(student.courses().stream().noneMatch(c->c.subject().equals(input.subject())))fail(HttpStatus.BAD_REQUEST,"수강 중인 과목을 선택하세요.");
        LocalTime start=LocalTime.parse(input.start()),end=LocalTime.parse(input.end());
        if(!end.isAfter(start)||start.isBefore(LocalTime.of(9,0))||end.isAfter(LocalTime.of(22,30)))fail(HttpStatus.BAD_REQUEST,"09~22:30 사이 시작·종료 시간을 확인하세요.");
        if(occupied.stream().anyMatch(l->l.studentId().equals(input.studentId())&&l.day()==input.day()&&l.start().compareTo(input.end())<0&&l.end().compareTo(input.start())>0))fail(HttpStatus.CONFLICT,List.of("월","화","수","목","금","토","일").get(input.day()-1)+"요일: 학생의 다른 수업과 시간이 겹칩니다.");
        String sector=optional(input.sector());
        if(sector.isBlank())sector=TeachingAssignments.defaultSector(academyId,student.grade(),input.subject());
        if(!TeachingAssignments.options(academyId,input.subject()).contains(sector))fail(HttpStatus.BAD_REQUEST,"과목에 맞는 시간표 섹터를 선택하세요.");
        String facilitator=optional(input.facilitator());
        if(facilitator.isBlank())facilitator=TeachingAssignments.defaultFacilitator(academyId,student.grade(),input.subject(),sector);
        Lesson lesson=new Lesson(UUID.randomUUID().toString(),student.id(),input.subject(),input.day(),input.start(),input.end(),
            sector,TeachingAssignments.primary(academyId,student.grade(),input.subject()),facilitator,input.color()==null?null:input.color().toLowerCase(Locale.ROOT));return lesson;
    }
    @DeleteMapping("/academies/{academyId}/lessons/{lessonId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    synchronized void unschedule(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@PathVariable String lessonId){
        if(lessons(id,academyId).stream().noneMatch(l->l.id().equals(lessonId)))fail(HttpStatus.NOT_FOUND,"일정을 찾을 수 없습니다.");lessons.removeIf(l->l.id().equals(lessonId));checkpoint();
    }
}
