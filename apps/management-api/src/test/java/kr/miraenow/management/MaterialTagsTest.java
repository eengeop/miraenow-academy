package kr.miraenow.management;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class MaterialTagsTest {
    @Test void tagsAreNormalizedAndIsolated(){
        var api=new DemoController();
        assertEquals(List.of("가상학생1"),api.materialTags("owner","a"));
        assertEquals(List.of("가상학생2"),api.saveMaterialTags("manager-a","a",new DemoController.TagsInput(List.of("#가상학생 2","가상학생2"))));
        assertEquals(List.of("가상학생1"),api.materialTags("owner","b"));
        assertEquals(403,assertThrows(ResponseStatusException.class,()->api.saveMaterialTags("teacher-b","a",new DemoController.TagsInput(List.of("태그")))).getStatusCode().value());
    }
}
