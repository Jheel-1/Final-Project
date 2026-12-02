import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Local QA using an isolated headless Chrome debugging port, not the user's browser profile. */
public class BrowserCheck implements WebSocket.Listener {
    private final ObjectMapper json=new ObjectMapper();
    private final ConcurrentHashMap<Integer,CompletableFuture<JsonNode>> pending=new ConcurrentHashMap<>();
    private final AtomicInteger ids=new AtomicInteger();
    private final StringBuilder received=new StringBuilder();
    private final List<String> errors=new java.util.concurrent.CopyOnWriteArrayList<>();
    private WebSocket socket;
    private final String base;
    BrowserCheck(String base){this.base=base;}
    @Override public void onOpen(WebSocket webSocket){webSocket.request(1);}
    @Override public java.util.concurrent.CompletionStage<?> onText(WebSocket webSocket,CharSequence data,boolean last){
        received.append(data);
        if(last){
            try{
                JsonNode message=json.readTree(received.toString());received.setLength(0);
                if(message.has("id")){CompletableFuture<JsonNode> result=pending.remove(message.get("id").asInt());if(result!=null)result.complete(message);}
                else if(message.path("method").asText().equals("Runtime.exceptionThrown"))errors.add(message.path("params").toString());
            }catch(Exception e){throw new RuntimeException(e);}
        }
        webSocket.request(1);return CompletableFuture.completedFuture(null);
    }
    JsonNode call(String method,Map<String,?> params)throws Exception{
        int id=ids.incrementAndGet();CompletableFuture<JsonNode> result=new CompletableFuture<>();pending.put(id,result);
        socket.sendText(json.writeValueAsString(Map.of("id",id,"method",method,"params",params)),true).join();
        JsonNode message=result.get(25,TimeUnit.SECONDS);
        if(message.has("error"))throw new IllegalStateException(message.toString());
        return message.path("result");
    }
    JsonNode eval(String expression)throws Exception{
        JsonNode result=call("Runtime.evaluate",Map.of("expression",expression,"awaitPromise",true,"returnByValue",true));
        if(result.has("exceptionDetails"))throw new IllegalStateException(result.toString());
        return result.path("result").path("value");
    }
    void waitFor(String condition)throws Exception{
        eval("new Promise((resolve,reject)=>{const start=Date.now();const timer=setInterval(()=>{if("+condition+"){clearInterval(timer);resolve(true);}else if(Date.now()-start>12000){clearInterval(timer);reject(new Error('Timed out: '+"+json.writeValueAsString(condition)+"));}},80);})");
    }
    void navigate(String path,String condition)throws Exception{
        call("Page.navigate",Map.of("url",base+path));waitFor(condition);
    }
    void check(String expression,String message)throws Exception{
        if(!eval(expression).asBoolean())throw new AssertionError(message+": "+eval("document.body.innerText").asText());
        System.out.println("PASS: "+message);
    }
    void screenshot(String name)throws Exception{
        JsonNode screenshot=call("Page.captureScreenshot",Map.of("format","png","captureBeyondViewport",false));
        Files.createDirectories(Path.of(".local"));Files.write(Path.of(".local",name+".png"),Base64.getDecoder().decode(screenshot.path("data").asText()));
    }
    void run()throws Exception{
        HttpClient http=HttpClient.newHttpClient();
        JsonNode tabs=json.readTree(http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:9337/json/list")).GET().build(),HttpResponse.BodyHandlers.ofString()).body());
        String url="";for(JsonNode tab:tabs)if(tab.path("type").asText().equals("page")){url=tab.path("webSocketDebuggerUrl").asText();break;}
        socket=http.newWebSocketBuilder().buildAsync(URI.create(url),this).join();
        call("Page.enable",Map.of());call("Runtime.enable",Map.of());
        call("Network.clearBrowserCookies",Map.of());
        call("Emulation.setDeviceMetricsOverride",Map.of("width",1440,"height",1000,"deviceScaleFactor",1,"mobile",false));
        navigate("/login","document.querySelector('#auth-form') !== null");screenshot("login");
        eval("document.querySelector('[name=username]').value='alex';document.querySelector('[name=password]').value='Studyspace!2026';document.querySelector('#auth-form').requestSubmit();true");
        waitFor("document.querySelectorAll('.stat').length === 4");
        check("document.querySelectorAll('.task-row').length>0 && document.querySelector('#account-name').textContent==='Alex Chen'","Login displays the real student's dashboard");screenshot("dashboard");
        eval("document.querySelector('[data-action=focus-plan]').click();true");waitFor("document.querySelector('#assistant-answer').textContent.includes('earliest deadlines')");
        navigate("/assignments","document.querySelectorAll('tbody tr').length>0");
        check("document.querySelectorAll('tbody tr').length===12","Assignments are paginated");screenshot("assignments");
        eval("document.querySelector('[data-action=add-assignment]').click();true");waitFor("document.querySelector('#editor').open");
        eval("(()=>{const f=document.querySelector('#editor-form');f.elements.title.value='Browser check <safe>';f.elements.courseId.value='1';f.elements.notes.value='<img src=x onerror=alert(1)>';f.requestSubmit();})()");
        waitFor("!document.querySelector('#editor').open && document.querySelector('#search-form')!==null");
        eval("document.querySelector('#search-form [name=q]').value='Browser check';document.querySelector('#search-form').requestSubmit();true");
        waitFor("document.querySelectorAll('tbody tr').length===1 && document.querySelector('tbody').textContent.includes('Browser check')");
        check("document.querySelector('tbody').textContent.includes('<safe>') && document.querySelector('tbody img')===null","Saved assignment text is escaped, not executed");
        eval("document.querySelector('[data-action=edit-assignment]').click();true");waitFor("document.querySelector('#editor').open");
        eval("document.querySelector('#editor-form').elements.title.value='Browser check edited';document.querySelector('#editor-form').requestSubmit();true");
        waitFor("!document.querySelector('#editor').open && document.querySelector('tbody')?.textContent.includes('Browser check edited')");
        eval("document.querySelector('[data-action=complete]').click();true");waitFor("document.querySelector('tbody .badge.done')!==null");
        eval("window.confirm=()=>true;document.querySelector('[data-action=edit-assignment]').click();true");waitFor("document.querySelector('#editor').open");
        eval("document.querySelector('[data-action=delete-assignment]').click();true");waitFor("!document.querySelector('#editor').open && document.querySelector('.empty')!==null");
        System.out.println("PASS: Assignment create, edit, complete, and delete through the UI");
        navigate("/courses","document.querySelectorAll('.course-card').length===4");screenshot("courses");
        navigate("/courses?tab=catalog","document.querySelectorAll('.course-card').length===16");
        eval("window.__testCourse=document.querySelector('[data-action=enroll]').dataset.id;document.querySelector('[data-action=enroll]').click();true");waitFor("document.querySelector('.tabs').textContent.includes('My courses (5)')");
        eval("window.confirm=()=>true;[...document.querySelectorAll('[data-action=unenroll]')].find(b=>b.dataset.id===window.__testCourse).click();true");waitFor("document.querySelector('.tabs').textContent.includes('My courses (4)')");
        System.out.println("PASS: Course enrollment and removal through the UI");
        navigate("/schedule","document.querySelectorAll('.day-column').length===7");
        check("document.querySelectorAll('.calendar-event').length>0","Schedule shows saved sessions and deadlines");screenshot("schedule");
        eval("document.querySelector('[data-action=add-session]').click();true");waitFor("document.querySelector('#editor').open");
        eval("(()=>{const f=document.querySelector('#editor-form');f.elements.title.value='Browser study check';f.elements.courseId.value='1';f.elements.startsAt.value=f.elements.startsAt.value.slice(0,10)+'T07:00';f.requestSubmit();})()");
        waitFor("!document.querySelector('#editor').open && document.querySelector('.calendar').textContent.includes('Browser study check')");
        eval("[...document.querySelectorAll('[data-action=edit-session]')].find(b=>b.textContent.includes('Browser study check')).click();true");waitFor("document.querySelector('#editor').open");
        eval("document.querySelector('#editor-form').elements.completed.checked=true;document.querySelector('#editor-form').requestSubmit();true");
        waitFor("!document.querySelector('#editor').open && [...document.querySelectorAll('[data-action=edit-session]')].some(b=>b.textContent.includes('Browser study check')&&b.textContent.includes('Done'))");
        eval("[...document.querySelectorAll('[data-action=edit-session]')].find(b=>b.textContent.includes('Browser study check')).click();true");waitFor("document.querySelector('#editor').open");
        eval("window.confirm=()=>true;document.querySelector('[data-action=delete-session]').click();true");
        waitFor("!document.querySelector('#editor').open && !document.querySelector('.calendar').textContent.includes('Browser study check')");
        System.out.println("PASS: Study session create, complete, and delete through the UI");
        call("Emulation.setDeviceMetricsOverride",Map.of("width",390,"height",844,"deviceScaleFactor",1,"mobile",true));
        navigate("/dashboard","document.querySelectorAll('.stat').length===4");
        check("document.documentElement.scrollWidth<=window.innerWidth+1","Mobile dashboard has no page overflow");screenshot("mobile-dashboard");
        navigate("/schedule","document.querySelectorAll('.day-column').length===7");
        check("document.documentElement.scrollWidth<=window.innerWidth+1","Mobile schedule scrolls inside its calendar");screenshot("mobile-schedule");
        if(!errors.isEmpty())throw new AssertionError("Browser JavaScript exceptions: "+errors);
        System.out.println("PASS: No uncaught browser JavaScript exceptions");
        socket.sendClose(WebSocket.NORMAL_CLOSURE,"done").join();
    }
    public static void main(String[] args)throws Exception{new BrowserCheck(args.length==0?"http://localhost:8080":args[0]).run();}
}
