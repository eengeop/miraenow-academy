package kr.miraenow.management;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.security.*;
import java.security.interfaces.*;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named="MIRAENOW_TEST_DB_URL",matches=".+")
@SpringBootTest(properties={"spring.config.import=","miraenow.slack.commands-enabled=false","miraenow.persistence=postgres","miraenow.auth.mode=supabase","miraenow.auth.project-url=https://fictional-project.supabase.co","miraenow.auth.publishable-key=sb_publishable_fake","server.address=127.0.0.1"})
@Import(StaffSecurityIntegrationTest.Keys.class)
class StaffSecurityIntegrationTest {
    static final String NAMESPACE="auth-"+UUID.randomUUID();
    static final UUID OWNER=UUID.randomUUID(),TEACHER=UUID.randomUUID(),MANAGER=UUID.randomUUID(),B=UUID.randomUUID(),DISABLED=UUID.randomUUID();
    static final KeyPair PAIR=keyPair();
    @Autowired WebApplicationContext context;
    @Autowired StateStorage storage;
    @Autowired StaffDirectory staff;
    MockMvc mvc;
    @BeforeAll static void requireTestDatabaseRoles()throws Exception{PostgresPersistenceTest.requireIsolatedLocalDatabase();}
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry){
        String url=System.getenv("MIRAENOW_TEST_DB_URL");
        if(url==null||!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/miraenow_test"))throw new IllegalStateException("Only isolated local test DB is allowed");
        registry.add("miraenow.postgres.url",()->url);registry.add("miraenow.postgres.username",()->"codex_test");registry.add("miraenow.postgres.password",()->"local-test-only");
        registry.add("miraenow.postgres.namespace",()->NAMESPACE);registry.add("miraenow.auth.initial-owner-user-id",OWNER::toString);
    }
    @TestConfiguration(proxyBeanMethods=false) static class Keys {
        @Bean @Primary JwtDecoder testDecoder(AuthSettings settings){var decoder=NimbusJwtDecoder.withPublicKey((RSAPublicKey)PAIR.getPublic()).build();decoder.setJwtValidator(StaffSecurity.claims(settings));return decoder;}
    }
    static KeyPair keyPair(){try{var generator=KeyPairGenerator.getInstance("RSA");generator.initialize(2048);return generator.generateKeyPair();}catch(Exception e){throw new IllegalStateException(e);}}
    @BeforeEach void prepare()throws Exception{
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        insert(TEACHER,"teacher-a","TEACHER","a",true);insert(MANAGER,"manager-a","MANAGER","a",true);insert(B,"teacher-b","TEACHER","b",true);insert(DISABLED,"disabled","TEACHER","a",false);
    }
    void insert(UUID uid,String id,String role,String academy,boolean enabled)throws Exception{
        try(var c=storage.connection();var s=c.prepareStatement("INSERT INTO miraenow_private.staff_accounts(namespace,auth_user_id,account_id,display_name,role,academy_id,enabled,teaching_assignment) VALUES(?,?,?,'가상 직원',?,?,?,'원장님') ON CONFLICT(namespace,auth_user_id) DO UPDATE SET enabled=excluded.enabled")){
            s.setString(1,NAMESPACE);s.setObject(2,uid);s.setString(3,id);s.setString(4,role);s.setString(5,academy);s.setBoolean(6,enabled);s.executeUpdate();
        }
    }
    String token(UUID uid)throws Exception{return token(uid,Map.of(),PAIR);}
    String token(UUID uid,Map<String,Object> overrides,KeyPair pair)throws Exception{
        var claims=new JWTClaimsSet.Builder().subject(uid.toString()).issuer("https://fictional-project.supabase.co/auth/v1").audience("authenticated")
            .issueTime(java.util.Date.from(Instant.now().minusSeconds(1))).expirationTime(java.util.Date.from(Instant.now().plusSeconds(600))).claim("role","authenticated");
        overrides.forEach(claims::claim);var jwt=new SignedJWT(new JWSHeader(JWSAlgorithm.RS256),claims.build());jwt.sign(new RSASSASigner((RSAPrivateKey)pair.getPrivate()));return "Bearer "+jwt.serialize();
    }
    @Test void requiresVerifiedJwtAndRejectsAccountHeaderSpoofing()throws Exception{
        mvc.perform(get("/api/academies").header("X-Demo-Account","owner")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/academies").header("Authorization",token(OWNER,Map.of(),keyPair()))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/academies").header("Authorization",token(OWNER,Map.of("exp",java.util.Date.from(Instant.now().minusSeconds(120))),PAIR))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/academies/a/tuition-rates").header("Authorization",token(TEACHER)).header("X-Demo-Account","owner")).andExpect(status().isForbidden());
        mvc.perform(get("/api/academies/b/weekly-news").header("Authorization",token(TEACHER)).header("X-Demo-Account","owner")).andExpect(status().isForbidden());
        mvc.perform(get("/api/academies/a/weekly-news").header("Authorization",token(TEACHER))).andExpect(status().isOk());
        mvc.perform(delete("/api/academies/a/weekly-news/fake-id")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/academies/a/weekly-news/fake-id").header("Authorization",token(TEACHER)).header("X-Demo-Account","owner")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/academies/b/weekly-news/fake-id").header("Authorization",token(MANAGER))).andExpect(status().isForbidden());
        mvc.perform(post("/api/slack/account/connect").header("X-Demo-Account","owner")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/slack/account")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/slack/account").header("Authorization",token(TEACHER))).andExpect(status().isOk()).andExpect(jsonPath("$.connected").value(false));
        mvc.perform(get("/api/slack/oauth/callback").param("state","fake").param("code","private-code")).andExpect(status().isSeeOther()).andExpect(header().string("Location","/?slack=failed"));
        mvc.perform(post("/api/slack/oauth/callback")).andExpect(status().isUnauthorized());
    }
    @Test void ownerSeesBothAcademiesWhileStaffSeeOnlyTheirOwnAndFinanceIsRestricted()throws Exception{
        mvc.perform(get("/api/academies").header("Authorization",token(OWNER))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/academies").header("Authorization",token(TEACHER))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value("a"));
        mvc.perform(get("/api/academies/b/students").header("Authorization",token(TEACHER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/academies/a/students").header("Authorization",token(B))).andExpect(status().isForbidden());
        mvc.perform(get("/api/academies/a/tuition-rates").header("Authorization",token(MANAGER))).andExpect(status().isOk());
        mvc.perform(get("/api/academies/a/students").header("Authorization",token(TEACHER))).andExpect(status().isOk()).andExpect(jsonPath("$[0].courses[0].monthlyFee").doesNotExist());
        mvc.perform(get("/api/academies/a/library/documents").header("Authorization",token(TEACHER))).andExpect(status().isForbidden());
    }
    @Test void unregisteredDisabledAndAnonymousUsersCannotUseApplication()throws Exception{
        for(UUID user:List.of(UUID.randomUUID(),DISABLED))mvc.perform(get("/api/auth/me").header("Authorization",token(user))).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").header("Authorization",token(OWNER,Map.of("is_anonymous",true),PAIR))).andExpect(status().isUnauthorized());
    }
    @Test void userMetadataCannotPromoteRolesAndAccountListCannotSwitchIdentity()throws Exception{
        String credential=token(TEACHER,Map.of("user_metadata",Map.of("role","OWNER","academy_id","b")),PAIR);
        mvc.perform(get("/api/auth/me").header("Authorization",credential)).andExpect(jsonPath("$.role").value("TEACHER")).andExpect(jsonPath("$.academyId").value("a"));
        mvc.perform(get("/api/demo-accounts").header("Authorization",credential)).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value("teacher-a"));
    }
    @Test void staffDisableTakesEffectOnNextRequestEvenWithUnexpiredJwt()throws Exception{
        String credential=token(TEACHER);mvc.perform(get("/api/auth/me").header("Authorization",credential)).andExpect(status().isOk());
        insert(TEACHER,"teacher-a","TEACHER","a",false);
        mvc.perform(get("/api/auth/me").header("Authorization",credential)).andExpect(status().isForbidden());
    }
    @Test void teacherNotesRemainPrivateAcrossAuthenticatedAccounts()throws Exception{
        var created=mvc.perform(post("/api/academies/a/my-students/a-1/notes").header("Authorization",token(TEACHER)).contentType("application/json").content("{\"category\":\"진도\",\"content\":\"가상 교사 메모\",\"followUp\":true}")).andExpect(status().isCreated()).andReturn();
        String noteId=tools.jackson.databind.json.JsonMapper.builder().build().readTree(created.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get("/api/academies/a/my-students/a-1/notes").header("Authorization",token(TEACHER))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/academies/a/my-students/a-1/notes").header("Authorization",token(OWNER))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/academies/a/my-students/a-1/notes/"+noteId).header("Authorization",token(OWNER))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/academies/b/my-students/b-1/notes/"+noteId).header("Authorization",token(TEACHER))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/academies/a/my-students/a-1/notes/"+noteId).header("Authorization",token(TEACHER)).header("X-Demo-Account","owner")).andExpect(status().isNoContent());
        mvc.perform(get("/api/academies/a/my-students/a-1/notes").header("Authorization",token(TEACHER))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }
    @Test void initialOwnerIsNotRecreatedOrPromotedWhenDirectoryAlreadyExists()throws Exception{
        var otherSettings=new AuthSettings("supabase","https://fictional-project.supabase.co","sb_publishable_fake",UUID.randomUUID().toString(),NAMESPACE,"127.0.0.1","postgres");
        var second=new StaffDirectory(storage,otherSettings);assertEquals("OWNER",second.byUser(OWNER.toString()).role());
        try(var c=storage.connection();var s=c.prepareStatement("SELECT count(*) FROM miraenow_private.staff_accounts WHERE namespace=? AND role='OWNER'")){
            s.setString(1,NAMESPACE);var result=s.executeQuery();result.next();assertEquals(1,result.getInt(1));
        }
    }
    @Test void browserDatabaseRolesCannotReadStaffRegistry()throws Exception{
        for(String role:List.of("anon","authenticated"))try(var c=storage.connection();var s=c.createStatement()){
            s.execute("SET ROLE "+role);assertThrows(SQLException.class,()->s.executeQuery("SELECT * FROM miraenow_private.staff_accounts"));
        }
    }
}
