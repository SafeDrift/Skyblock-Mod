package net.safedrift.mod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.net.URI;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

/** Only local display and privacy preferences are persisted. The data-service address
 * belongs to the publisher's build, never to a player's editable settings. */
final class Config {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static Path file(){return FabricLoader.getInstance().getConfigDir().resolve("safedrift.json");}
    private transient URI bundledEndpoint;
    boolean automaticSync=true;
    boolean hud=false;
    int hudX=8, hudY=8;
    int workspaceSize=100;
    boolean motion=true;
    double shoppingX=0.0, shoppingY=0.12;
    int shoppingScale=100;
    boolean shoppingMinimized=false;
    boolean notifications=true, notificationSound=false, autoPurchaseDetection=true;
    boolean includeFusing=true, prefillQuantity=true;
    java.util.Map<String,String> trackerSort=new java.util.HashMap<>();
    java.util.Map<String,java.util.Set<String>> trackerFilters=new java.util.HashMap<>();
    int notificationSeconds=4;
    String notificationCorner="TOP_RIGHT";
    int shoppingScale(){return Math.max(65,Math.min(140,shoppingScale));}
    int notificationSeconds(){return Math.max(2,Math.min(10,notificationSeconds));}
    double shoppingX(){return OverlayGeometry.fraction(shoppingX,0);}
    double shoppingY(){return OverlayGeometry.fraction(shoppingY,.12);}
    String notificationCorner(){return java.util.Set.of("TOP_RIGHT","TOP_LEFT","BOTTOM_RIGHT","BOTTOM_LEFT").contains(notificationCorner==null?"":notificationCorner)?notificationCorner:"TOP_RIGHT";}
    void resetShopping(){shoppingX=0;shoppingY=.12;shoppingScale=100;shoppingMinimized=false;}

    int workspaceSize(){return workspaceSize>=85&&workspaceSize<=115?workspaceSize:100;}

    static Config load(){
        String json=null;
        try {
            Path path=file();
            if(Files.isRegularFile(path)&&Files.size(path)<16384)json=Files.readString(path);
        }catch(Exception ignored){}
        String endpoint=null;
        try(var in=Config.class.getResourceAsStream("/safedrift-default-endpoint.txt")){
            if(in!=null){
                byte[] bytes=in.readNBytes(1025);
                if(bytes.length<=1024)endpoint=new String(bytes,StandardCharsets.UTF_8);
            }
        }catch(Exception ignored){}
        return fromSources(json,endpoint);
    }

    /** Migration deliberately ignores legacy "endpoint" and "enabled" fields. A
     * previous unconfigured install must not disable a newly provisioned build. */
    static Config fromSources(String json,String publishedEndpoint){
        Config c=null;
        try{if(json!=null)c=GSON.fromJson(json,Config.class);}catch(Exception ignored){}
        if(c==null)c=new Config();
        if(c.trackerSort==null)c.trackerSort=new java.util.HashMap<>();
        if(c.trackerFilters==null)c.trackerFilters=new java.util.HashMap<>();
        try{if(publishedEndpoint!=null&&!publishedEndpoint.isBlank())c.bundledEndpoint=validate(publishedEndpoint);}
        catch(Exception ignored){c.bundledEndpoint=null;}
        return c;
    }

    static URI validate(String value){
        URI u=URI.create(value.strip());
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||
                u.getFragment()!=null||u.getQuery()!=null||u.getPath()==null||!u.getPath().endsWith("/api/mod/v1/profile"))
            throw new IllegalArgumentException("The publisher endpoint must be HTTPS and end in /api/mod/v1/profile.");
        return u;
    }
    boolean serviceAvailable(){return bundledEndpoint!=null;}
    boolean syncAllowed(){return automaticSync&&serviceAvailable();}
    URI serviceEndpoint(){return bundledEndpoint;}
    String preferencesJson(){return GSON.toJson(this);}

    boolean save(){
        try{
            Path path=file();
            Files.createDirectories(path.getParent());
            Path temp=Files.createTempFile(path.getParent(),"safedrift-",".tmp");
            try{
                Files.writeString(temp,preferencesJson(),StandardCharsets.UTF_8);
                try{Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
                catch(AtomicMoveNotSupportedException e){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
            }finally{Files.deleteIfExists(temp);}
            return true;
        }catch(Exception ignored){return false;}
    }
}
