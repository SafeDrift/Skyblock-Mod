package net.safedrift.mod;

import java.net.*;
import java.net.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;

final class TrackerClient {
    static final long INTERVAL=300_000L;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
    final ExecutorService executor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"SafeDrift tracker");t.setDaemon(true);return t;});
    volatile TrackerData.Snapshot data;
    volatile String status="Waiting for Hypixel";
    volatile boolean loading=false;
    private long due=0; private int generation=0; private String identity="";
    synchronized void reset(String key){
        if(key.equals(identity))return;identity=key;generation++;data=null;due=0;loading=false;status="Waiting for Hypixel";
    }
    synchronized void clear(){identity="";generation++;data=null;due=0;loading=false;status="Waiting for Hypixel";}
    synchronized void tick(String player,Config config,boolean force){
        if(!config.syncAllowed()||!player.matches("[A-Za-z0-9_]{1,16}"))return;
        URI base=config.serviceEndpoint();
        String ownerToken=SafeDriftClient.development.tokenFor(player);
        boolean development=ownerToken!=null;
        reset(player.toLowerCase(java.util.Locale.ROOT)+"|"+base+(development?"|development":"|public"));
        long now=System.currentTimeMillis();
        if(loading||now<due)return;
        loading=true;due=now+(force?60_000:INTERVAL);status="Syncing selected profile";
        int serial=generation;
        executor.execute(()->{
            TrackerData.Snapshot snapshot=null;String result;long delay=INTERVAL;
            try {
                URI url=development?OwnerDevelopmentClient.route(base,"profile"):URI.create(base+"?player="+URLEncoder.encode(player,StandardCharsets.UTF_8));
                HttpRequest.Builder builder=HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(65)).header("Accept","application/json")
                    .header("User-Agent","SafeDrift-Mod/0.1.11");
                if(development)builder.header("Authorization","Bearer "+ownerToken);
                HttpRequest req=builder.GET().build();
                HttpResponse<InputStream> response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
                try(InputStream in=response.body()){
                    int code=response.statusCode();
                    if(development&&code!=200){
                        String ownerCode=OwnerDevelopmentClient.responseCode(in);
                        synchronized(this){if(serial==generation)SafeDriftClient.development.profileStatus(ownerCode);}
                        if(code==409)throw new IOException("Development key required — see Development");
                        if(code==401)throw new IOException("Owner authentication required");
                    }
                    if(code==429){delay=300_000;throw new IOException("Tracker busy — retry on next profile refresh");}
                    if(code==404)throw new IOException("Selected profile or mod API not found");
                    if(code==503)throw new IOException("Tracker service unavailable");
                    if(code!=200)throw new IOException("Tracker returned HTTP "+code);
                    if(!response.headers().firstValue("Content-Type").orElse("").toLowerCase().startsWith("application/json"))throw new IOException("SafeDrift service returned an incompatible response");
                    byte[] bytes=in.readNBytes(2_000_001);
                    if(bytes.length>2_000_000)throw new IOException("Tracker response too large");
                    snapshot=TrackerData.parse(new String(bytes,StandardCharsets.UTF_8),player);
                }
                result="Synced";
            }catch(IOException e){result=e.getMessage()==null?"Connection unavailable":e.getMessage();if(result.length()>120)result="Connection unavailable";}
            catch(Exception e){result="Tracker response unavailable or incompatible";}
            synchronized(this){
                if(serial!=generation)return;
                if(snapshot!=null){data=snapshot;if(development)SafeDriftClient.development.profileStatus("key_valid");}
                status=result;loading=false;due=System.currentTimeMillis()+delay;
            }
        });
    }
    synchronized boolean requestRefresh(String player,Config config){
        if(!config.syncAllowed()||!player.matches("[A-Za-z0-9_]{1,16}"))return false;
        long now=System.currentTimeMillis();
        if(!loading&&due-now<=INTERVAL-60_000L){due=0;tick(player,config,true);return true;}
        return false;
    }
}
