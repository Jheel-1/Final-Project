package edu.studentplanner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.studentplanner.data.Database;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.*;

/** Requires the populated Docker MySQL database: mvn -Dplanner.integration=true test. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="planner.gemini-api-key=")
@EnabledIfSystemProperty(named="planner.integration", matches="true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PlannerIntegrationTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired Database db;
    private Client alice, bob;
    private final List<Long> users=new ArrayList<>();
    private final LocalDate monday=LocalDate.now(ZoneId.of("America/New_York")).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

    record Reply(int status,JsonNode body,String text) {}
    class Client {
        final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
        final HttpClient http=HttpClient.newBuilder().cookieHandler(cookies).build();
        String token="";
        Reply call(String method,String path,Object data) throws Exception { return call(method,path,data,true); }
        Reply call(String method,String path,Object data,boolean csrf) throws Exception {
            HttpRequest.Builder request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).header("Content-Type","application/json");
            if(csrf)request.header("X-CSRF-Token",token);
            request.method(method,data==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(data)));
            HttpResponse<String> response=http.send(request.build(),HttpResponse.BodyHandlers.ofString());
            JsonNode body=response.headers().firstValue("content-type").orElse("").contains("application/json")?json.readTree(response.body()):json.createObjectNode();
            if(body.has("csrfToken"))token=body.get("csrfToken").asText();
            return new Reply(response.statusCode(),body,response.body());
        }
    }
    @BeforeAll void createTestUsers() throws Exception {
        alice=register();bob=register();
        assertEquals(200,alice.call("POST","/api/courses/1/enrollment",null).status());
        assertEquals(200,bob.call("POST","/api/courses/1/enrollment",null).status());
    }
    private Client register() throws Exception {
        Client client=new Client();client.call("GET","/api/auth/session",null);
        String name="test_"+UUID.randomUUID().toString().replace("-","").substring(0,20);
        Reply result=client.call("POST","/api/auth/signup",Map.of("username",name,"displayName","Integration Student","email",name+"@example.test","password","Integration!2026"));
        assertEquals(201,result.status(),result.text());users.add(result.body().path("user").path("id").asLong());
        return client;
    }
    @AfterEach void clearTestPlanner() {
        for(long id:users){db.update("DELETE FROM study_session WHERE user_id=?",id);db.update("DELETE FROM assignment WHERE user_id=?",id);db.update("DELETE FROM study_goal WHERE user_id=?",id);}
    }
    @AfterAll void removeTestUsers() {
        clearTestPlanner();
        for(long id:users){db.update("DELETE FROM enrollment WHERE user_id=?",id);db.update("DELETE FROM app_user WHERE id=?",id);}
    }
    private Map<String,Object> task(String title) {
        return Map.of("courseId",1,"title",title,"notes","Review 100% of the _examples_!","dueAt",monday.plusDays(2)+"T23:59","priority","HIGH","status","TODO","estimatedMinutes",90);
    }
    private Map<String,Object> session(String title,String time) {
        return Map.of("courseId",1,"title",title,"notes","Practice problems","startsAt",monday+"T"+time,"durationMinutes",60,"completed",false);
    }
    private long addTask(Client client,String title) throws Exception {
        Reply result=client.call("POST","/api/assignments",task(title));assertEquals(201,result.status(),result.text());return result.body().path("id").asLong();
    }

    @Test void publicPagesLoadAndApiEnforcesAuthenticationAndCsrf() throws Exception {
        Client guest=new Client();
        for(String path:List.of("/","/login","/signup","/dashboard","/assignments","/courses","/schedule")) {
            Reply result=guest.call("GET",path,null);assertEquals(200,result.status(),path);assertTrue(result.text().contains("Studyspace"));
        }
        assertEquals(401,guest.call("GET","/api/assignments",null).status());
        assertEquals(403,alice.call("POST","/api/assignments",task("Blocked"),false).status());
        assertEquals(403,guest.call("POST","/api/auth/login",Map.of("username","alex","password","Studyspace!2026"),false).status());
    }
    @Test void demoLoginRejectsSqlInjectionAndRotatesSession() throws Exception {
        Client client=new Client();client.call("GET","/api/auth/session",null);String token=client.token;
        assertEquals(401,client.call("POST","/api/auth/login",Map.of("username","' OR 1=1 --","password","anything")).status());
        Reply login=client.call("POST","/api/auth/login",Map.of("username","alex","password","Studyspace!2026"));
        assertEquals(200,login.status(),login.text());assertNotEquals(token,client.token);
        assertFalse(login.text().contains("password_hash"));assertEquals("alex",login.body().path("user").path("username").asText());
        assertEquals(24,client.call("GET","/api/assignments",null).body().path("total").asInt());
        client.call("POST","/api/auth/logout",null);
        assertEquals(401,client.call("GET","/api/dashboard",null).status());
    }
    @Test void assignmentCrudFiltersAndAggregatesRemainPrivate() throws Exception {
        long id=addTask(alice,"Database review 100%");
        assertEquals(0,bob.call("GET","/api/assignments",null).body().path("total").asInt());
        assertEquals(404,bob.call("PUT","/api/assignments/"+id,task("Stolen")).status());
        assertEquals(404,bob.call("DELETE","/api/assignments/"+id,null).status());
        assertEquals(1,alice.call("GET","/api/assignments?q=%25",null).body().path("total").asInt());
        assertEquals(0,alice.call("GET","/api/assignments?q=missing%25",null).body().path("total").asInt());
        Reply dashboard=alice.call("GET","/api/dashboard",null);
        assertEquals(1,dashboard.body().path("stats").path("open").asInt());
        assertEquals(90,dashboard.body().path("courses").path(0).path("remainingMinutes").asInt());
        assertEquals(200,alice.call("PUT","/api/assignments/"+id,task("Edited database review")).status());
        assertEquals(200,alice.call("PATCH","/api/assignments/"+id+"/status",Map.of("status","DONE")).status());
        assertEquals(1,alice.call("GET","/api/assignments?status=DONE",null).body().path("total").asInt());
        assertEquals(1,alice.call("GET","/api/dashboard",null).body().path("stats").path("done").asInt());
        assertEquals(200,alice.call("DELETE","/api/assignments/"+id,null).status());
        assertEquals(0,alice.call("GET","/api/assignments",null).body().path("total").asInt());
    }
    @Test void enrollmentConstraintsAndValidationRejectInvalidData() throws Exception {
        assertEquals(409,alice.call("POST","/api/courses/1/enrollment",null).status());
        var invalid=new java.util.HashMap<>(task("Bad course"));invalid.put("courseId",2);
        assertEquals(409,alice.call("POST","/api/assignments",invalid).status());
        invalid=new java.util.HashMap<>(task("Bad duration"));invalid.put("estimatedMinutes",-1);
        assertEquals(400,alice.call("POST","/api/assignments",invalid).status());
        assertEquals(400,alice.call("POST","/api/assignments",task(" ")).status());
        assertEquals(400,alice.call("GET","/api/assignments?status=INVALID",null).status());
        assertEquals(400,alice.call("GET","/api/assignments?page=0",null).status());
        long id=addTask(alice,"Protect my course");
        assertEquals(409,alice.call("DELETE","/api/courses/1/enrollment",null).status());
        alice.call("DELETE","/api/assignments/"+id,null);
        assertEquals(200,alice.call("POST","/api/courses/2/enrollment",null).status());
        assertEquals(200,alice.call("DELETE","/api/courses/2/enrollment",null).status());
    }
    @Test void sessionSchedulingRejectsOverlapsButAllowsAdjacentSessions() throws Exception {
        Reply created=alice.call("POST","/api/sessions",session("First session","09:00"));
        assertEquals(201,created.status(),created.text());long id=created.body().path("id").asLong();
        assertEquals(409,alice.call("POST","/api/sessions",session("Overlap","09:30")).status());
        assertEquals(201,alice.call("POST","/api/sessions",session("Adjacent","10:00")).status());
        assertEquals(404,bob.call("PUT","/api/sessions/"+id,session("Stolen","09:00")).status());
        var edited=new java.util.HashMap<>(session("Finished review","09:00"));edited.put("completed",true);
        assertEquals(200,alice.call("PUT","/api/sessions/"+id,edited).status());
        JsonNode schedule=alice.call("GET","/api/schedule?start="+monday,null).body();
        assertEquals(2,schedule.path("sessions").size());assertEquals(60,schedule.path("study").path("completedMinutes").asInt());
        assertEquals(200,alice.call("DELETE","/api/sessions/"+id,null).status());
    }
    @Test void concurrentOverlappingBookingsCannotBothSucceed() throws Exception {
        var first=CompletableFuture.supplyAsync(()->uncheckedSession("Concurrent A"));
        var second=CompletableFuture.supplyAsync(()->uncheckedSession("Concurrent B"));
        List<Integer> statuses=new ArrayList<>(List.of(first.get(),second.get()));statuses.sort(Integer::compareTo);
        assertEquals(List.of(201,409),statuses);
    }
    private int uncheckedSession(String title) {
        try{return alice.call("POST","/api/sessions",session(title,"13:00")).status();}catch(Exception e){throw new RuntimeException(e);}
    }
    @Test void weeklyGoalUpsertsWithoutDuplicatesAndDeadlinesAppearOnSchedule() throws Exception {
        addTask(alice,"Show this deadline");
        assertEquals(200,alice.call("PUT","/api/goal",Map.of("weekStart",monday.plusDays(3).toString(),"targetMinutes",360)).status());
        alice.call("PUT","/api/goal",Map.of("weekStart",monday.toString(),"targetMinutes",480));
        JsonNode schedule=alice.call("GET","/api/schedule?start="+monday,null).body();
        assertEquals(480,schedule.path("goal").path("targetMinutes").asInt());assertEquals(1,schedule.path("deadlines").size());
        assertEquals(0,bob.call("GET","/api/schedule?start="+monday,null).body().path("goal").path("targetMinutes").asInt());
    }
    @Test void focusSuggestionsUseOnlyTheCurrentStudentsTasksAndAiIsOptional() throws Exception {
        addTask(alice,"Private planning example");
        assertTrue(alice.call("GET","/api/assistant/focus",null).body().path("answer").asText().contains("Private planning example"));
        assertFalse(bob.call("GET","/api/assistant/focus",null).body().path("answer").asText().contains("Private planning example"));
        assertFalse(alice.call("GET","/api/assistant/status",null).body().path("enabled").asBoolean());
        assertEquals(503,alice.call("POST","/api/assistant/ask",Map.of("question","Plan my week")).status());
    }
}
