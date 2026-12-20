package net.safedrift.mod;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.*;

/** Owner development control plane. The key is sent once to the publisher's
 * authenticated HTTPS service. Only the pairing credential is stored locally. */
final class OwnerDevelopmentClient {
    private static final Set<String> KEY_STATES=Set.of("key_required","key_rejected","key_saved","key_valid");
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"SafeDrift owner");t.setDaemon(true);return t;});
    private volatile String account="",token="";
    private volatile String state="not_paired";
    volatile String message="";
    volatile boolean busy=false;
    volatile int revision=0;
    private int generation=0;

    static boolean owner(String name){return "SafeDrift".equalsIgnoreCase(name);}
    static boolean validToken(String value){return value!=null&&value.matches("[A-Za-z0-9_-]{32,128}");}
    static boolean validKey(String value){return value!=null&&value.matches("[A-Za-z0-9_-]{16,128}");}
    static URI route(URI base,String operation){
        if(base==null||!Set.of("status","key","profile").contains(operation))throw new IllegalArgumentException("Invalid development route");
        Config.validate(base.toString());
        return URI.create(base.toString().substring(0,base.toString().length()-"/profile".length())+"/development/"+operation);
    }
    private static Path tokenFile(){return FabricLoader.getInstance().getConfigDir().resolve("safedrift-owner-token");}
    private static String readToken(){
        try{
            Path p=tokenFile();
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>256)return "";
            try{if(!PosixFilePermissions.toString(Files.getPosixFilePermissions(p)).equals("rw-------"))return "";}
            catch(UnsupportedOperationException ignored){}
            String value=Files.readString(p).strip();return validToken(value)?value:"";
        }catch(Exception ignored){return "";}
    }
    private static boolean saveToken(String value){
        try{
            Path p=tokenFile();Files.createDirectories(p.getParent());
            Path tmp;
            try{tmp=Files.createTempFile(p.getParent(),".owner-",".tmp",PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));}
            catch(UnsupportedOperationException e){tmp=Files.createTempFile(p.getParent(),".owner-",".tmp");}
            try{Files.writeString(tmp,value,StandardCharsets.UTF_8);Files.move(tmp,p,StandardCopyOption.REPLACE_EXISTING);}
            finally{Files.deleteIfExists(tmp);}
            return true;
        }catch(Exception ignored){return false;}
    }
    synchronized void account(String name){
        if(name.equals(account))return;
        account=name;generation++;busy=false;message="";state="not_paired";
        token=owner(name)?readToken():"";
        if(!token.isEmpty())state="checking";
    }
    String tokenFor(String player){return owner(player)&&owner(account)&&validToken(token)?token:null;}
    boolean paired(){return tokenFor(account)!=null;}
    boolean needsKey(){return paired()&&("key_required".equals(state)||"key_rejected".equals(state));}
    String status(){return switch(state){
        case "key_required"->"Development key required";
        case "key_rejected"->"Development key expired or rejected";
        case "key_saved"->"Key saved; awaiting validation";
        case "key_valid"->"Development key valid";
        case "checking"->"Checking owner service…";
        case "owner_auth_required"->"Owner pairing expired; pair again";
        default->"Owner service not paired";
    };}
    synchronized void profileStatus(String code){
        if(!paired())return;
        if(KEY_STATES.contains(code))state=code;
        else if("owner_auth_required".equals(code)){state=code;token="";revision++;message="Pair your owner service again.";}
    }
    static String responseCode(InputStream in) throws IOException {
        byte[] bytes=in.readNBytes(4097);
        if(bytes.length>4096)return "";
        try{
            var json=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            String code=json.has("code")?json.get("code").getAsString():"";
            return code.matches("[a-z_]{1,40}")?code:"";
        }catch(Exception e){return "";}
    }
    synchronized void check(String player,Config config){
        String t=tokenFor(player);if(t!=null&&config.serviceAvailable()&&!busy)request(config,"status",t,null,false);
    }
    synchronized void pair(String player,Config config,String candidate){
        if(!owner(player)||!owner(account)||busy)return;
        if(!config.serviceAvailable()){message="Service not deployed in this build.";return;}
        if(!validToken(candidate)){message="Enter the owner pairing token.";return;}
        request(config,"status",candidate,null,true);
    }
    synchronized void submit(String player,Config config,String key){
        String t=tokenFor(player);
        if(t==null||!config.serviceAvailable()||busy)return;
        if(!validKey(key)){message="Enter a valid development key.";return;}
        request(config,"key",t,key,false);
    }
    synchronized void unpair(String player){
        if(!owner(player)||!owner(account))return;
        generation++;token="";state="not_paired";busy=false;revision++;
        try{Files.deleteIfExists(tokenFile());message="Owner service unpaired.";}catch(Exception ignored){message="Unpaired for this session; could not delete local pairing file.";}
    }
    private void request(Config config,String operation,String auth,String key,boolean pairing){
        busy=true;message=key!=null?"Validating development key…":"Contacting owner service…";
        int run=generation;URI url=route(config.serviceEndpoint(),operation);
        worker.execute(()->{
            int result=0;String code="";
            try {
                HttpRequest.Builder request=HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(65)).header("Authorization","Bearer "+auth).header("Accept","application/json").header("User-Agent","SafeDrift-Mod/0.1.11");
                if(key!=null){JsonObject body=new JsonObject();body.addProperty("key",key);request.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));}
                else request.GET();
                HttpResponse<InputStream> reply=http.send(request.build(),HttpResponse.BodyHandlers.ofInputStream());
                result=reply.statusCode();
                try(InputStream in=reply.body()){code=responseCode(in);}
            }catch(Exception ignored){}
            synchronized(this){
                if(run!=generation)return;
                busy=false;
                if(result==200&&KEY_STATES.contains(code)){
                    state=code;
                    if(pairing){token=auth;revision++;message=saveToken(auth)?"Owner service paired.":"Paired this session; local save failed.";}
                    else if(key!=null){revision++;message="Development key validated and saved securely on service.";}
                    else message="";
                }else if(result==401){message="Owner authentication rejected.";if(!pairing){token="";state="owner_auth_required";revision++;}}
                else if(key!=null&&"key_rejected".equals(code)){message="New key rejected; any previous key was kept.";}
                else if(result==429){message="Rate limited. Please try again shortly.";}
                else message="Owner service unavailable. No key changes made.";
            }
        });
    }
}
