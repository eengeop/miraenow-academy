package kr.miraenow.management;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class LibraryAndParentsTest {
    @TempDir Path directory;
    private final Clock clock=Clock.fixed(Instant.parse("2026-11-25T00:00:00Z"),ZoneId.of("Asia/Seoul"));
    @Test void fatherAndMotherAreIndependentAndSurviveRestart(){
        Path storage=directory.resolve("timetable.json");var api=new DemoController(clock,storage);
        var saved=api.updateContact("owner","a","a-1",new DemoController.ContactInput("","000-0000-0009","","가상고","000-0000-0001","000-0000-0002"));
        assertEquals("000-0000-0001",saved.get("fatherPhone"));assertEquals("000-0000-0002",saved.get("motherPhone"));
        assertEquals("000-0000-0009",saved.get("parentPhone"));
        api.updateContact("owner","a","a-1",new DemoController.ContactInput("","000-0000-0009","기존 요청","가상고"));
        var restarted=new DemoController(clock,storage);var student=restarted.students("owner","a").getFirst();
        assertEquals("000-0000-0001",student.get("fatherPhone"));assertEquals("000-0000-0002",student.get("motherPhone"));
        assertEquals("000-0000-0009",student.get("parentPhone"));
        try(var factory=Validation.buildDefaultValidatorFactory()){
            assertFalse(factory.getValidator().validate(new DemoController.ContactInput("","","",null,"invalid","" )).isEmpty());
        }
    }
    @Test void folderTreeRejectsDuplicatesCyclesAndNonEmptyDeletion(){
        var api=new DemoController(clock);
        var parent=api.createFolder("owner","a","materials",new DemoController.FolderInput("출판사",null));
        var child=api.createFolder("owner","a","materials",new DemoController.FolderInput("비상(강)",parent.id()));
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.createFolder("owner","a","materials",new DemoController.FolderInput("비상(강)",parent.id()))).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.editFolder("owner","a","materials",parent.id(),new DemoController.FolderInput("출판사",child.id()))).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.removeFolder("owner","a","materials",parent.id())).getStatusCode().value());
        api.removeFolder("owner","a","materials",child.id());api.removeFolder("owner","a","materials",parent.id());
        assertFalse(api.library("owner","a","materials").folders().stream().anyMatch(folder->folder.id().equals(parent.id())));
    }
    @Test void movedMaterialAndPublisherTagSurviveRestart(){
        Path storage=directory.resolve("timetable.json");var api=new DemoController(clock,storage);
        var folder=api.createFolder("manager-a","a","materials",new DemoController.FolderInput("시험 대비",null));
        api.moveFile("owner","a","materials","sample",new DemoController.FileLocation(folder.id()));
        api.saveMaterialTags("owner","a",new DemoController.TagsInput(List.of("비상(강)","가상학생1")));
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.removeFolder("owner","a","materials",folder.id())).getStatusCode().value());
        var restarted=new DemoController(clock,storage);var file=restarted.library("owner","a","materials").files().getFirst();
        assertEquals(folder.id(),file.folderId());assertTrue(file.tags().contains("비상(강)"));
    }
    @Test void foldersRemainSeparatedByAcademyAndStaffRole(){
        var api=new DemoController(clock);var folder=api.createFolder("owner","a","materials",new DemoController.FolderInput("가상 A전용",null));
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.library("teacher-b","a","materials")).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.createFolder("teacher-b","b","documents",new DemoController.FolderInput("금지",null))).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->api.moveFile("teacher-b","b","materials","sample",new DemoController.FileLocation(folder.id()))).getStatusCode().value());
        assertFalse(api.library("teacher-b","b","materials").folders().stream().anyMatch(item->item.id().equals(folder.id())));
        assertNotNull(api.createFolder("manager-a","a","documents",new DemoController.FolderInput("가상 서류",null)));
    }
}
