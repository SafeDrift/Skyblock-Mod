package net.safedrift.mod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.net.URI;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

final class Config {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("safedrift.json");
    String endpoint="";
    boolean enabled=false;
    boolean hud=false;
    int hudX=8, hudY=8;
    static Config load(){
        try {
            if(Files.isRegularFile(FILE) && Files.size(FILE)<16384){
                Config c=GSON.fromJson(Files.readString(FILE),Config.class);
                if(c!=null){c.endpoint=c.endpoint==null?"":c.endpoint;return c;}
            }
        }catch(Exception ignored){}
        Config c=new Config();
        try(var in=Config.class.getResourceAsStream("/safedrift-default-endpoint.txt")){
            if(in!=null){String s=new String(in.readNBytes(1024),StandardCharsets.UTF_8).strip();validate(s);c.endpoint=s;c.enabled=true;}
        }catch(Exception ignored){}
        return c;
    }
    static URI validate(String value){
        URI u=URI.create(value.strip());
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||
                u.getFragment()!=null||u.getQuery()!=null||!u.getPath().endsWith("/api/mod/v1/profile"))
            throw new IllegalArgumentException("Use the HTTPS tracker URL ending in /api/mod/v1/profile.");
        return u;
    }
    boolean save(){
        try{
            Files.createDirectories(FILE.getParent());
            Path temp=Files.createTempFile(FILE.getParent(),"safedrift-",".tmp");
            try{
                Files.writeString(temp,GSON.toJson(this),StandardCharsets.UTF_8);
                try{Files.move(temp,FILE,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
                catch(AtomicMoveNotSupportedException e){Files.move(temp,FILE,StandardCopyOption.REPLACE_EXISTING);}
            }finally{Files.deleteIfExists(temp);}
            return true;
        }catch(Exception ignored){return false;}
    }
}
