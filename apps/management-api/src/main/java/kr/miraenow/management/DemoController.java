package kr.miraenow.management;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalTime;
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
    record Student(String id, String academyId, String name, String grade, String subject,
                   int day, String start, String end, int monthlyFee) {}
    record Enrollment(@NotBlank @Size(max=30) String name, @NotBlank @Size(max=30) String grade,
                      @NotNull @Pattern(regexp="국어|수학|영어") String subject,
                      @Min(1) @Max(5) int day,
                      @NotNull @Pattern(regexp="(?:[01][0-9]|2[0-3]):[0-5][0-9]") String start,
                      @NotNull @Pattern(regexp="(?:[01][0-9]|2[0-3]):[0-5][0-9]") String end,
                      @Min(0) @Max(1000000) int monthlyFee) {}
    private final List<Account> accounts = List.of(
        new Account("owner", "가상 원장", "OWNER", null),
        new Account("manager-a", "A학원 가상 실장", "MANAGER", "a"),
        new Account("teacher-b", "B학원 가상 선생님", "TEACHER", "b"));
    private final List<Academy> academies = List.of(new Academy("a", "가상 A학원"), new Academy("b", "가상 B학원"));
    private final List<Student> students = new CopyOnWriteArrayList<>();

    public DemoController() {
        for (int i=1;i<=6;i++) students.add(new Student("a-"+i,"a","가상학생 "+i,"고1","국어",2,
            i==6?"15:00":"14:30",i==6?"18:30":"18:00",360000));
        students.add(new Student("b-1","b","가상학생 7","초5","수학",3,"16:00","17:30",200000));
        students.add(new Student("b-2","b","가상학생 8","중2","영어",4,"17:00","19:00",280000));
    }
    private Account account(String id) {
        return accounts.stream().filter(a->a.id().equals(id)).findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
    private Account authorize(String id, String academyId) {
        Account a=account(id);
        if (!a.role().equals("OWNER") && !academyId.equals(a.academyId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (academies.stream().noneMatch(x->x.id().equals(academyId)))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return a;
    }
    @GetMapping("/demo-accounts") List<Account> accounts() { return accounts; }
    @GetMapping("/academies") List<Academy> academies(@RequestHeader("X-Demo-Account") String id) {
        Account a=account(id);
        return academies.stream().filter(x->a.role().equals("OWNER")||x.id().equals(a.academyId())).toList();
    }
    @GetMapping("/academies/{academyId}/students") List<Student> students(
            @RequestHeader("X-Demo-Account") String id,@PathVariable String academyId) {
        authorize(id,academyId);
        return students.stream().filter(s->s.academyId().equals(academyId)).toList();
    }
    @PostMapping("/academies/{academyId}/students") @ResponseStatus(HttpStatus.CREATED)
    Student create(@RequestHeader("X-Demo-Account") String id,@PathVariable String academyId,
                   @Valid @RequestBody Enrollment input) {
        Account a=authorize(id,academyId);
        // 세부 권한 확정 전에는 선생님 계정을 조회 전용으로 둔다.
        if (a.role().equals("TEACHER")) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        LocalTime start=LocalTime.parse(input.start()),end=LocalTime.parse(input.end());
        if (!end.isAfter(start)||start.isBefore(LocalTime.of(14,0))||end.isAfter(LocalTime.of(21,0))
            ||start.getMinute()%30!=0||end.getMinute()%30!=0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"14~21시 사이 30분 단위 시간을 선택하세요.");
        Student s=new Student(UUID.randomUUID().toString(),academyId,input.name().strip(),input.grade().strip(),
            input.subject(),input.day(),input.start(),input.end(),input.monthlyFee());
        students.add(s); return s;
    }
}
