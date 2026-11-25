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
        new Account("manager-a","A학원 가상 실장","MANAGER","a"),new Account("teacher-b","B학원 가상 선생님","TEACHER","b"));
    private final List<Academy> academies=List.of(new Academy("a","가상 A학원"),new Academy("b","가상 B학원"));
    private final TuitionCatalog tuitionCatalog=new TuitionCatalog();
    private final List<Student> students=new CopyOnWriteArrayList<>();
    private final List<Lesson> lessons=new CopyOnWriteArrayList<>();
    private final WorkspaceLibrary library;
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
    private void checkpoint(){timetableStore.checkpoint(clock,students,lessons);}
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
        return org.springframework.http.ResponseEntity.status(error.getStatusCode()).body(Map.of("message",message));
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
    Map<String,Object> create(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,@Valid @RequestBody Enrollment input){
        Account a=authorize(id,academyId);
        if(!finance(a)) fail(HttpStatus.FORBIDDEN,"학생 등록은 원장·실장만 가능합니다.");
        if(input.courses().stream().map(Course::subject).distinct().count()!=input.courses().size())fail(HttpStatus.BAD_REQUEST,"같은 과목은 한 번만 선택하세요.");
        List<Course> courses=input.courses().stream().map(c->{
            if(c.rateId()==null)return new Course(c.subject(),c.monthlyFee());
            TuitionCatalog.Rate rate=tuitionCatalog.forAcademy(academyId).stream().filter(r->r.id().equals(c.rateId())&&r.subject().equals(c.subject())&&r.grades().contains(input.grade())).findFirst()
                .orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"학년·과목에 맞는 원비표를 다시 선택하세요."));
            return new Course(c.subject(),c.monthlyFee(),rate.id(),rate.course(),rate.weeklyLessons());
        }).toList();
        Student s=new Student(UUID.randomUUID().toString(),academyId,input.name().strip(),input.school().strip(),input.grade(),courses,optional(input.studentPhone()),optional(input.parentPhone()),optional(input.notes()),AcademicProgression.academicYear(LocalDate.now(clock)),"ACTIVE",optional(input.fatherPhone()),optional(input.motherPhone()));students.add(s);
        progressStudents();
        return view(students.stream().filter(x->x.id().equals(s.id())).findFirst().orElseThrow(),a);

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
        return Map.of("month",month,"name",TimetableStore.name(month),"archives",timetableStore.snapshots(academyId).stream().map(s->Map.of("month",s.month(),"name",s.name(),"capturedAt",s.capturedAt(),"source",s.source())).toList());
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
        if(!student.status().equals("ACTIVE"))fail(HttpStatus.BAD_REQUEST,"졸업생은 수업에 배정할 수 없습니다.");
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
