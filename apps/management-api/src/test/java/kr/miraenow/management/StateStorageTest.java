package kr.miraenow.management;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class StateStorageTest {
    @TempDir Path directory;
    @Test void tuitionEditsSurviveRestartWithoutChangingSeedIdentity(){
        Path file=directory.resolve("tuition.json");var catalog=new TuitionCatalog(StateDocument.local(file));
        var original=catalog.forAcademy("a").getFirst();
        var edited=catalog.save("a",original.id(),new TuitionCatalog.RateInput(original.subject(),original.level(),original.course(),123456,original.basis(),"가상 수정",original.grades(),original.weeklyLessons()));
        var restarted=new TuitionCatalog(StateDocument.local(file));assertEquals(edited,restarted.forAcademy("a").getFirst());assertTrue(restarted.forAcademy("b").isEmpty());
    }
    @Test void invalidDatabaseSettingsFailBeforeNetworkWithoutExposingSecrets(){
        for(String address:List.of("https://db.test","jdbc:postgresql://db.test/postgres","jdbc:postgresql://db.test/postgres?sslmode=require",
                "jdbc:postgresql://db.test/postgres?sslmode=verify-full&sslmode=disable","jdbc:postgresql://db.test/postgres?SSLMode=verify-full","jdbc:postgresql://db.test/postgres?%73slmode=verify-full","jdbc:postgresql://db.test/postgres?sslmode=verify-full&sslfactory=org.postgresql.ssl.NonValidatingFactory",
                "jdbc:postgresql://user:secret@db.test/postgres?sslmode=verify-full","jdbc:postgresql://db.test/postgres?sslmode=verify-full&password=private-value")){
            var error=assertThrows(IllegalArgumentException.class,()->PostgresDocuments.validate(address,"user","private-value","demo"));assertFalse(error.getMessage().contains("private-value"));assertNull(error.getCause());
        }
        assertDoesNotThrow(()->PostgresDocuments.validate("jdbc:postgresql://db.test/postgres?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory","user","private-value","demo"));
    }
    @Test void invalidModesAndDocumentNamesCannotSilentlyFallBack(){
        assertThrows(IllegalArgumentException.class,()->new StateStorage(directory.toString(),"typo","","","","demo"));
        var storage=new StateStorage(directory.toString(),"file","unused","unused","unused","demo");
        assertThrows(IllegalArgumentException.class,()->storage.document("../private"));
    }
    @Test void corruptExistingLocalDataIsPreserved()throws Exception{
        var file=directory.resolve("tuition.json");Files.writeString(file,"not-json");
        assertThrows(IllegalStateException.class,()->new TuitionCatalog(StateDocument.local(file)));assertEquals("not-json",Files.readString(file));
    }
    @Test void missingAndInvalidCertificateFailBeforeNetworkWithoutExposingConnection()throws Exception{
        var invalid=directory.resolve("invalid.crt");Files.writeString(invalid,"not a certificate");
        for(String certificate:List.of(directory.resolve("missing.crt").toString(),invalid.toString())){
            var error=assertThrows(IllegalArgumentException.class,()->new PostgresDocuments("jdbc:postgresql://private-host.test/postgres?sslmode=verify-full","private-user","private-password","demo",certificate));
            assertFalse(error.toString().contains("private-password"));assertFalse(error.toString().contains("private-host"));assertNull(error.getCause());
        }
    }
}
