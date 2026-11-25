package kr.miraenow.management;

import java.nio.file.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class WorkspaceLibrary {
    record Folder(String id,String parentId,String name) {}
    record FileEntry(String id,String name,String folderId,List<String> tags) {}
    record Library(List<Folder> folders,List<FileEntry> files) {}
    record State(Map<String,Library> libraries) {}
    private final Path path;
    private final JsonMapper json=JsonMapper.builder().build();
    private Map<String,Library> libraries=new HashMap<>();
    WorkspaceLibrary(Path path){this.path=path;if(path!=null&&Files.exists(path))try{libraries=new HashMap<>(json.readValue(Files.readAllBytes(path),State.class).libraries());}catch(Exception error){throw new IllegalStateException("폴더 저장 파일을 읽지 못했습니다. 기존 파일을 보존하고 확인하세요.",error);}}
    private ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    private String key(String academy,String scope){if(!List.of("materials","documents").contains(scope))throw bad("자료실 구분을 확인하세요.");return academy+":"+scope;}
    synchronized Library get(String academy,String scope){
        String key=key(academy,scope);if(libraries.containsKey(key))return libraries.get(key);
        var names=scope.equals("materials")?List.of("국어","영어","수학","과학"):List.of("사업자 등록증","날인·인감","계약서","이수증","기타 서류");
        var folders=names.stream().map(name->new Folder("default-"+name,null,name)).toList();
        var files=scope.equals("materials")?List.of(new FileEntry("sample","샘플 학습지.pdf","default-국어",List.of("가상학생1"))):List.<FileEntry>of();
        Library library=new Library(folders,files);save(key,library);return library;
    }
    synchronized Folder folder(String academy,String scope,String id,String name,String parentId){
        var library=get(academy,scope);name=name.strip();
        if(name.isBlank())throw bad("폴더 이름을 입력하세요.");
        if(id!=null&&library.folders().stream().noneMatch(folder->folder.id().equals(id)))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String parent=parentId==null||parentId.isBlank()?null:parentId;
        checkParent(library,parent);
        for(String cursor=parent;cursor!=null;){if(cursor.equals(id))throw bad("자기 자신이나 하위 폴더로 이동할 수 없습니다.");String current=cursor;cursor=library.folders().stream().filter(folder->folder.id().equals(current)).findFirst().orElseThrow().parentId();}
        String label=name;
        if(library.folders().stream().anyMatch(folder->!folder.id().equals(id)&&Objects.equals(folder.parentId(),parent)&&folder.name().equalsIgnoreCase(label)))throw bad("같은 위치에 같은 이름의 폴더가 있습니다.");
        Folder result=new Folder(id==null?UUID.randomUUID().toString():id,parent,name);
        var folders=new ArrayList<>(library.folders());if(id!=null)folders.removeIf(folder->folder.id().equals(id));folders.add(result);
        save(key(academy,scope),new Library(List.copyOf(folders),library.files()));return result;
    }
    synchronized void removeFolder(String academy,String scope,String id){
        var library=get(academy,scope);
        if(library.folders().stream().noneMatch(folder->folder.id().equals(id)))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(library.folders().stream().anyMatch(folder->id.equals(folder.parentId()))||library.files().stream().anyMatch(file->id.equals(file.folderId())))throw bad("하위 폴더와 자료를 먼저 이동하세요. 빈 폴더만 삭제할 수 있습니다.");
        save(key(academy,scope),new Library(library.folders().stream().filter(folder->!folder.id().equals(id)).toList(),library.files()));
    }
    private void checkParent(Library library,String id){if(id!=null&&library.folders().stream().noneMatch(folder->folder.id().equals(id)))throw bad("이 자료실의 폴더를 선택하세요.");}
    synchronized Library moveFile(String academy,String scope,String fileId,String folderId){
        var library=get(academy,scope);String target=folderId==null||folderId.isBlank()?null:folderId;checkParent(library,target);
        if(library.files().stream().noneMatch(file->file.id().equals(fileId)))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Library next=new Library(library.folders(),library.files().stream().map(file->file.id().equals(fileId)?new FileEntry(file.id(),file.name(),target,file.tags()):file).toList());save(key(academy,scope),next);return next;
    }
    synchronized List<String> tags(String academy){return get(academy,"materials").files().getFirst().tags();}
    synchronized List<String> tags(String academy,List<String> tags){
        var library=get(academy,"materials");save(key(academy,"materials"),new Library(library.folders(),library.files().stream().map(file->new FileEntry(file.id(),file.name(),file.folderId(),List.copyOf(tags))).toList()));return tags;
    }
    private void save(String key,Library library){
        var next=new HashMap<>(libraries);next.put(key,library);
        if(path!=null){Path temporary=null;try{
            Files.createDirectories(path.toAbsolutePath().getParent());temporary=Files.createTempFile(path.toAbsolutePath().getParent(),"library-",".tmp");Files.write(temporary,json.writeValueAsBytes(new State(next)));
            try{Files.move(temporary,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException error){Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception error){throw new IllegalStateException("폴더를 저장하지 못했습니다.",error);}finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(Exception ignored){}}}
        libraries=next;
    }
}
