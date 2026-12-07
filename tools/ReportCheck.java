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
public class ReportCheck implements WebSocket.Listener {
    private final ObjectMapper json=new ObjectMapper();
    private final ConcurrentHashMap<Integer,CompletableFuture<JsonNode>> pending=new ConcurrentHashMap<>();
    private final AtomicInteger ids=new AtomicInteger();
    private final StringBuilder received=new StringBuilder();
    private final List<String> errors=new java.util.concurrent.CopyOnWriteArrayList<>();
    private WebSocket socket;
    private final String base;
    ReportCheck(String base){this.base=base;}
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
        JsonNode tabs=json.readTree(http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:9338/json/list")).GET().build(),HttpResponse.BodyHandlers.ofString()).body());
        String url="";for(JsonNode tab:tabs)if(tab.path("type").asText().equals("page")){url=tab.path("webSocketDebuggerUrl").asText();break;}
        socket=http.newWebSocketBuilder().buildAsync(URI.create(url),this).join();
        call("Page.enable",Map.of());call("Runtime.enable",Map.of());
        call("Emulation.setDeviceMetricsOverride",Map.of("width",860,"height",1100,"deviceScaleFactor",1,"mobile",false));
        call("Emulation.setEmulatedMedia",Map.of("media","print"));
        for(String name:List.of("prelim","db_design")){
            navigate(name+".html","document.querySelectorAll('.page').length>0 && [...document.images].every(i=>i.complete&&i.naturalWidth>0)");
            JsonNode pages=eval("[...document.querySelectorAll('.page')].map((page,i)=>{const r=page.getBoundingClientRect(),footer=page.querySelector('footer').getBoundingClientRect();const children=[...page.children].filter(e=>e.tagName!=='FOOTER');const bottom=Math.max(...children.map(e=>e.getBoundingClientRect().bottom));return {page:i+1,x:r.left+scrollX,y:r.top+scrollY,width:r.width,height:r.height,gap:footer.top-bottom};})");
            System.out.println(name + " layout: " + pages);
            for(JsonNode page:pages){
                if(page.path("gap").asDouble()<4)throw new AssertionError(name+" page "+page.path("page")+" overlaps its footer: "+page);
                JsonNode shot=call("Page.captureScreenshot",Map.of("format","png","captureBeyondViewport",true,"clip",Map.of("x",page.path("x").asDouble(),"y",page.path("y").asDouble(),"width",page.path("width").asDouble(),"height",page.path("height").asDouble(),"scale",1)));
                Files.write(Path.of(".local",name+"-page"+page.path("page").asInt()+".png"),Base64.getDecoder().decode(shot.path("data").asText()));
            }
            System.out.println(name+": "+pages.size()+" pages; all figures loaded and content stays above the footers. Layout: "+pages);
            JsonNode pdf=call("Page.printToPDF",Map.of("printBackground",true,"preferCSSPageSize",true,"displayHeaderFooter",false));
            byte[] pdfBytes=Base64.getDecoder().decode(pdf.path("data").asText());
            String pdfText=new String(pdfBytes,java.nio.charset.StandardCharsets.ISO_8859_1);
            long pdfPages=java.util.regex.Pattern.compile("/Type\\s*/Page\\b").matcher(pdfText).results().count();
            if(pdfPages!=pages.size())throw new AssertionError(name+" PDF page count: "+pdfPages+", expected "+pages.size());
            Files.write(Path.of(name+".pdf"),pdfBytes);
            System.out.println("Exported "+name+".pdf ("+pdfPages+" pages)");
        }
        call("Emulation.setDeviceMetricsOverride",Map.of("width",1500,"height",1250,"deviceScaleFactor",1,"mobile",false));
        navigate("er-diagram.svg","document.documentElement.tagName.toLowerCase()==='svg'");
        eval("document.fonts.ready.then(()=>true)");
        JsonNode diagram=call("Page.captureScreenshot",Map.of("format","png","captureBeyondViewport",false));
        Files.write(Path.of("docs","er-diagram.png"),Base64.getDecoder().decode(diagram.path("data").asText()));
        System.out.println("Exported docs/er-diagram.png");
        if(!errors.isEmpty())throw new AssertionError(errors);
        socket.sendClose(WebSocket.NORMAL_CLOSURE,"done").join();
    }
    public static void main(String[] args)throws Exception{new ReportCheck(Path.of("docs").toAbsolutePath().toUri().toString()).run();}
}
