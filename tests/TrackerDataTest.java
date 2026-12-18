package net.safedrift.mod;
public final class TrackerDataTest {
    public static void main(String[] args){
        long t=System.currentTimeMillis()/1000;
        String fixture="{\"schema\":1,\"player\":\"Friend123\",\"profile\":\"Apple\",\"mode\":\"normal\",\"refreshed_at\":"+t+",\"sections\":{\"overview\":{\"metrics\":[{\"label\":\"Magical Power\",\"value\":\"600\"}]},\"accessories\":{\"rows\":[{\"name\":\"Example Gem\",\"cost\":1500000,\"efficiency\":100000,\"complete\":false}]}}}";
        var d=TrackerData.parse(fixture,"friend123");
        assert d.profile().equals("Apple");assert d.sections().size()==4;
        assert d.sections().get("accessories").rows().get(0).cost()==1500000;
        String withCompletion=fixture.replace("\"accessories\":{","\"accessories\":{\"completion\":{\"completed\":2,\"total\":5,\"basis\":\"Known families owned\"},");
        var progress=TrackerData.parse(withCompletion,"Friend123").sections().get("accessories").completion();
        assert progress.completed()==2&&progress.total()==5;
        assert TrackerData.parse(withCompletion.replace("\"total\":5","\"total\":1"),"Friend123").sections().get("accessories").completion()==null;
        assert TrackerData.parse(fixture,"Friend123").sections().get("accessories").completion()==null;
        var icon=new com.google.gson.JsonObject();var dataIcon=new com.google.gson.JsonObject();
        dataIcon.addProperty("material","SKULL_ITEM");dataIcon.addProperty("model","minecraft:player_head");dataIcon.addProperty("texture","a".repeat(64));icon.add("icon",dataIcon);
        assert TrackerData.icon(icon).texture().equals("a".repeat(64));
        assert new String(java.util.Base64.getDecoder().decode(ObservedItems.skinProperty("a".repeat(64))),java.nio.charset.StandardCharsets.UTF_8).contains("https://textures.minecraft.net/texture/");
        dataIcon.addProperty("texture","https://evil.invalid/a");dataIcon.addProperty("model","evil:thing");
        assert TrackerData.icon(icon).texture().isEmpty()&&TrackerData.icon(icon).model().isEmpty();
        assert ObservedItems.skinProperty("https://evil.invalid/")==null;
        var source=ObservedItems.attributeSource("Source: Bogged Shard (C14)");
        assert source!=null&&source[0].equals("C14")&&source[1].equals("Bogged Shard");
        assert ObservedItems.attributeSource("Source: Bogged Shard (X14)")==null;
        assert ObservedItems.attributeMenu("(1/12) Attribute Menu");
        assert !ObservedItems.attributeMenu("Other Menu");
        icon.addProperty("attribute_code","C14");
        assert TrackerData.attributeCode(icon).equals("C14");
        icon.addProperty("attribute_code","X14");
        assert TrackerData.attributeCode(icon).isEmpty();
        assert TrackerData.coins(1500000.0).equals("1.5m");
        assert TrackerData.coins(null).equals("—");assert TrackerData.coins(0.0).equals("0");
        boolean rejected=false;try{TrackerData.parse(fixture,"OtherPlayer");}catch(IllegalArgumentException e){rejected=true;}assert rejected;
        rejected=false;try{TrackerData.parse(fixture.replace("\"schema\":1","\"schema\":2"),"Friend123");}catch(IllegalArgumentException e){rejected=true;}assert rejected;
        rejected=false;try{TrackerData.parse(fixture.replace("\"profile\":\"Apple\"","\"profile\":\"\""),"Friend123");}catch(IllegalArgumentException e){rejected=true;}assert rejected;
        assert MarketAction.command("123456781234123412341234567890ab",null).equals("viewauction 12345678-1234-1234-1234-1234567890ab");
        assert MarketAction.command("", "Recombobulator 3000").equals("bz Recombobulator 3000");
        assert MarketAction.command("", "foo; /pay x 1000")==null;
        assert MarketAction.command("viewauction 123",null)==null;
        System.out.println("Client parser and market-navigation assertions passed");
    }
}
