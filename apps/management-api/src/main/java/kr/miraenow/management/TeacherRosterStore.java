package kr.miraenow.management;
import java.nio.file.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Private journal and per-teacher overrides. Automatic membership is derived from current enrollment. */
final class TeacherRosterStore {
 record Override(String academyId,String teacherId,String studentId,String mode) {}
 record Note(String id,String academyId,String teacherId,String studentId,String category,String content,String createdAt,boolean followUp,boolean done,String resolvedAt) {}
 record State(List<Override> overrides,List<Note> notes) {}
 private final Path file;
 private final JsonMapper json=JsonMapper.builder().build();
 private State state=new State(List.of(),List.of());
 TeacherRosterStore(Path file){this.file=file;if(file!=null&&Files.exists(file))try{state=json.readValue(Files.readAllBytes(file),State.class);state=new State(List.copyOf(state.overrides()),List.copyOf(state.notes()));}catch(Exception error){throw new IllegalStateException("선생님 학생 관리 기록을 읽지 못했습니다. 저장 파일을 보존하고 확인하세요.",error);}}
 private boolean matches(Override value,String academy,String teacher,String student){return value.academyId().equals(academy)&&value.teacherId().equals(teacher)&&value.studentId().equals(student);}
 synchronized String mode(String academy,String teacher,String student){return state.overrides().stream().filter(value->matches(value,academy,teacher,student)).map(Override::mode).findFirst().orElse("AUTO");}
 synchronized void choose(String academy,String teacher,String student,String mode){
  if(!Set.of("AUTO","INCLUDE","EXCLUDE").contains(mode))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"명단 반영 방식을 확인하세요.");
  var next=new ArrayList<>(state.overrides().stream().filter(value->!matches(value,academy,teacher,student)).toList());if(!mode.equals("AUTO"))next.add(new Override(academy,teacher,student,mode));save(new State(List.copyOf(next),state.notes()));
 }
 synchronized List<Note> notes(String academy,String teacher,String student){return state.notes().reversed().stream().filter(note->note.academyId().equals(academy)&&note.teacherId().equals(teacher)&&note.studentId().equals(student)).toList();}
 synchronized Note add(String academy,String teacher,String student,String category,String content,boolean followUp,String now){
  var note=new Note(UUID.randomUUID().toString(),academy,teacher,student,category,content.strip(),now,followUp,false,null);var notes=new ArrayList<>(state.notes());notes.add(note);save(new State(state.overrides(),List.copyOf(notes)));return note;
 }
 synchronized Note followUp(String academy,String teacher,String student,String noteId,boolean done,String now){
  var old=notes(academy,teacher,student).stream().filter(note->note.id().equals(noteId)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"내 기록을 찾을 수 없습니다."));
  if(!old.followUp())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"확인 필요로 등록한 기록만 처리할 수 있습니다.");
  var updated=new Note(old.id(),old.academyId(),old.teacherId(),old.studentId(),old.category(),old.content(),old.createdAt(),true,done,done?now:null);
  save(new State(state.overrides(),state.notes().stream().map(note->note.id().equals(noteId)?updated:note).toList()));return updated;
 }
 private void save(State next){
  if(file!=null){Path temporary=null;try{Files.createDirectories(file.toAbsolutePath().getParent());temporary=Files.createTempFile(file.toAbsolutePath().getParent(),"teacher-roster-",".tmp");Files.write(temporary,json.writeValueAsBytes(next));try{Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException error){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}}catch(Exception error){throw new IllegalStateException("내 학생 관리 기록을 저장하지 못했습니다.",error);}finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(Exception ignored){}}}
  state=next;
 }
}
