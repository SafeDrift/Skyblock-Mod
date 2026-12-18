package net.safedrift.mod;
import java.util.UUID;
final class MarketAction {
    private MarketAction(){}
    static String command(String auction,String bazaar){
        // Only two fixed read-only market navigation operations. Never accept raw remote commands.
        if(auction!=null&&auction.matches("(?i)[0-9a-f]{32}")){
            auction=auction.substring(0,8)+"-"+auction.substring(8,12)+"-"+auction.substring(12,16)+"-"+auction.substring(16,20)+"-"+auction.substring(20);
        }
        if(auction!=null&&auction.matches("(?i)[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
            return "viewauction "+UUID.fromString(auction);
        if(bazaar!=null&&bazaar.matches("[A-Za-z0-9][A-Za-z0-9 _'\\-]{0,79}"))
            return "bz "+bazaar;
        return null;
    }
}
