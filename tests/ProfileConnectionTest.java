package net.safedrift.mod;

public final class ProfileConnectionTest {
    public static void main(String[] args){
        String published="https://service.example.invalid/api/mod/v1/profile";
        String stale="{\"enabled\":false,\"endpoint\":\"https://other.example.invalid/api/mod/v1/profile\",\"hud\":true,\"hudX\":42}";
        Config legacy=Config.fromSources(stale,published);
        if(!legacy.syncAllowed()||!legacy.automaticSync||!legacy.serviceEndpoint().toString().equals(published)||!legacy.hud||legacy.hudX!=42)
            throw new AssertionError("Legacy settings incorrectly override the publisher's endpoint or local HUD preference");
        Config blank=Config.fromSources(null,published);
        if(!blank.syncAllowed())throw new AssertionError("Fresh configured installations must sync automatically");
        Config review=Config.fromSources(stale,null);
        if(!review.automaticSync||review.serviceAvailable()||review.syncAllowed())
            throw new AssertionError("An unconfigured review build must stay offline without enabling the obsolete endpoint");
        Config paused=Config.fromSources("{\"automaticSync\":false}",published);
        if(paused.syncAllowed()||!paused.serviceAvailable())throw new AssertionError("Explicit privacy preference must be retained");
        Config invalid=Config.fromSources(null,"http://service.example.invalid/api/mod/v1/profile");
        if(invalid.serviceAvailable())throw new AssertionError("Non-HTTPS endpoint must be rejected");
        if(legacy.preferencesJson().contains("endpoint")||legacy.preferencesJson().contains("example.invalid"))
            throw new AssertionError("Service credentials/address must not be persisted in preferences");
        if(blank.workspaceSize()!=100||!blank.motion)throw new AssertionError("Default appearance incorrect");
        Config size=Config.fromSources("{\"workspaceSize\":115,\"motion\":false}",published);
        if(size.workspaceSize()!=115||size.motion)throw new AssertionError("Appearance preferences not retained");
        if(Config.fromSources("{\"workspaceSize\":900}",published).workspaceSize()!=100)throw new AssertionError("Invalid scale should safely reset");
        System.out.println("Automatic connection, legacy migration, privacy and publisher URL assertions passed");
    }
}
