package kr.miraenow.management;

import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 사용자 제공 표의 전사본. 적용일은 전달되지 않아 소급 계산에 사용하지 않는다. */
final class TuitionCatalog {
    record Rate(String id, String subject, String level, String course, int amount, String basis, String note,
                List<String> grades, Integer weeklyLessons) {
        Rate(String subject,String level,String course,int amount,String basis,String note) {
            this(seedId(subject,level,course),subject,level,course,amount,basis,note,seedGrades(level),
                seedWeeklyLessons(course));
        }
    }
    record RateInput(@NotNull @Pattern(regexp="국어|영어|수학|과학") String subject,
        @NotBlank @Size(max=100) String level, @NotBlank @Size(max=30) String course,
        @NotNull @Min(0) @Max(1000000) Integer amount,
        @NotNull @Pattern(regexp="월 원비|교습비") String basis,
        @NotNull @Size(max=200) String note,
        @NotEmpty @Size(max=12) List<@NotNull @Pattern(regexp="초[1-6]|중[1-3]|고[1-3]") String> grades,
        @Min(1) @Max(7) Integer weeklyLessons) {}
    private final Map<String,List<Rate>> byAcademy=new HashMap<>();
    record State(Map<String,List<Rate>> academies) {}
    private final StateDocument document;
    private final tools.jackson.databind.json.JsonMapper json=tools.jackson.databind.json.JsonMapper.builder().build();
    TuitionCatalog(){this(StateDocument.local(null));}
    TuitionCatalog(StateDocument document){
        this.document=document;byte[] value=document.read();
        if(value==null){byAcademy.put("a",new ArrayList<>(RATES));byAcademy.put("b",new ArrayList<>());}
        else try{byAcademy.putAll(json.readValue(value,State.class).academies());}catch(Exception ignored){throw new IllegalStateException("원비표를 읽지 못했습니다. 저장 자료를 보존하고 확인하세요.");}
    }
    synchronized List<Rate> forAcademy(String academyId){return List.copyOf(byAcademy.getOrDefault(academyId,List.of()));}
    synchronized Rate save(String academyId,String id,RateInput input){
        List<Rate> rates=byAcademy.get(academyId);
        if(rates==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(id!=null&&rates.stream().noneMatch(r->r.id().equals(id)))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        List<String> grades=input.grades().stream().distinct().sorted().toList();
        if(rates.stream().anyMatch(r->!r.id().equals(id)&&r.subject().equals(input.subject())&&r.course().equals(input.course().strip())
            &&Objects.equals(r.weeklyLessons(),input.weeklyLessons())&&r.grades().stream().anyMatch(grades::contains)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"같은 과목·학년·수업 구분·횟수의 원비가 이미 있습니다.");
        Rate rate=new Rate(id==null?UUID.randomUUID().toString():id,input.subject(),input.level().strip(),input.course().strip(),input.amount(),input.basis(),input.note().strip(),grades,input.weeklyLessons());
        var updated=new ArrayList<>(rates);
        if(id==null)updated.add(rate);else updated.set(java.util.stream.IntStream.range(0,rates.size()).filter(i->rates.get(i).id().equals(id)).findFirst().orElseThrow(),rate);
        var next=new HashMap<>(byAcademy);next.put(academyId,List.copyOf(updated));
        document.write(json.writeValueAsBytes(new State(next)));byAcademy.clear();byAcademy.putAll(next);
        return rate;
    }
    // Seed identity must survive JVM restarts; amount/note edits do not change identity.
    static String seedId(String subject,String level,String course){
        return UUID.nameUUIDFromBytes(("miraenow-tuition-v1:"+subject+":"+level+":"+course).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
    private static Integer seedWeeklyLessons(String course){return switch(course){case "주 1회" -> Integer.valueOf(1);case "주 2회" -> Integer.valueOf(2);case "주 3회" -> Integer.valueOf(3);default -> null;};}
    private static List<String> seedGrades(String level){
        String prefix=level.startsWith("초등")?"초":level.startsWith("중등")?"중":"고";
        int max=prefix.equals("초")?6:3;
        List<String> grades=new ArrayList<>();
        for(int i=1;i<=max;i++)if(!level.contains("학년")||level.contains(""+i))grades.add(prefix+i);
        return List.copyOf(grades);
    }
    private static final List<Rate> RATES = List.of(
        new Rate("수학", "초등 3~4학년", "주 2회", 150000, "월 원비", ""),
        new Rate("수학", "초등 3~4학년", "주 3회", 180000, "월 원비", ""),
        new Rate("수학", "초등 5~6학년", "정규", 220000, "월 원비", ""),
        new Rate("수학", "중등", "정규", 320000, "월 원비", ""),
        new Rate("수학", "고등 1~2학년", "정규", 370000, "월 원비", ""),
        new Rate("수학", "고등 3학년", "정규", 400000, "월 원비", ""),
        new Rate("수학", "고등", "특강", 220000, "교습비", ""),
        new Rate("국어", "초등", "주 1회", 100000, "월 원비", "교재비 포함"),
        new Rate("국어", "초등", "주 2회", 180000, "월 원비", "교재비 포함"),
        new Rate("국어", "중등", "정규", 220000, "월 원비", "사용자 정정 반영: 210,000원 → 220,000원"),
        new Rate("국어", "고등 1~2학년", "정규", 280000, "월 원비", ""),
        new Rate("국어", "고등 3학년", "정규", 350000, "월 원비", ""),
        new Rate("과학", "중등", "정규", 180000, "월 원비", ""),
        new Rate("과학", "고등 1~2학년", "정규", 220000, "월 원비", ""),
        new Rate("과학", "고등 3학년", "정규", 250000, "월 원비", ""),
        new Rate("영어", "초등 3~4학년", "정규", 190000, "월 원비", ""),
        new Rate("영어", "초등 5~6학년", "정규", 220000, "월 원비", ""),
        new Rate("영어", "중등", "정규", 270000, "월 원비", ""),
        new Rate("영어", "고등 1학년", "정규", 300000, "월 원비", ""),
        new Rate("영어", "고등 2학년", "정규", 330000, "월 원비", ""),
        new Rate("영어", "고등 3학년", "정규", 380000, "월 원비", "")
    );
}
