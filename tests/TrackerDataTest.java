package net.safedrift.mod;
public final class TrackerDataTest {
    public static void main(String[] args){
        long t=System.currentTimeMillis()/1000;
        String fixture="{\"schema\":1,\"player\":\"Friend123\",\"profile\":\"Apple\",\"mode\":\"normal\",\"refreshed_at\":"+t+",\"sections\":{\"overview\":{\"metrics\":[{\"label\":\"Magical Power\",\"value\":\"600\"}]},\"accessories\":{\"rows\":[{\"name\":\"Example Gem\",\"cost\":1500000,\"efficiency\":100000,\"complete\":false}]}}}";
        var d=TrackerData.parse(fixture,"friend123");
        assert d.profile().equals("Apple");assert d.sections().size()==4;
        assert d.sections().get("accessories").rows().get(0).cost()==1500000;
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
