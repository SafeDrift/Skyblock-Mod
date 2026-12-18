package net.safedrift.mod;
import java.net.URI;
public final class OwnerDevelopmentTest {
    public static void main(String[] args){
        if(!OwnerDevelopmentClient.owner("SafeDrift")||!OwnerDevelopmentClient.owner("safedrift")||OwnerDevelopmentClient.owner("Friend123")||OwnerDevelopmentClient.owner("SafeDrift2"))throw new AssertionError("Owner-only UI guard");
        URI base=URI.create("https://service.example.invalid/api/mod/v1/profile");
        if(!OwnerDevelopmentClient.route(base,"key").toString().equals("https://service.example.invalid/api/mod/v1/development/key"))throw new AssertionError("Owner service must use the bundled host");
        if(OwnerDevelopmentClient.validToken("SafeDrift")||!OwnerDevelopmentClient.validToken("abc_".repeat(11)))throw new AssertionError("Pairing credential format");
        if(OwnerDevelopmentClient.validKey("bad")||!OwnerDevelopmentClient.validKey("a".repeat(36)))throw new AssertionError("Development key format");
        var owner=new OwnerDevelopmentClient();
        if(owner.tokenFor("SafeDrift")!=null||owner.tokenFor("Friend123")!=null)throw new AssertionError("No bundled owner credential");
        System.out.println("Owner visibility, HTTPS route and credential guards passed");
    }
}
