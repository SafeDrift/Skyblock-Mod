package net.safedrift.mod;
final class Theme {
    static final int BG=0xff17191d,SIDE=0xff1c1e23,SURFACE=0xff21242a,BORDER=0xff34373e,TEXT=0xfff1f3f5,MUTED=0xff9ca3af,ACCENT=0xff00bfff,SELECTED=0xff153344,GREEN=0xff34d399,YELLOW=0xfffbbf24,PURPLE=0xffa78bfa;
    static int rarity(String r){return switch(r.toUpperCase(java.util.Locale.ROOT)){case "UNCOMMON"->0xff55ff55;case "RARE"->0xff5599ff;case "EPIC"->0xffbb55ff;case "LEGENDARY"->0xffffaa00;case "MYTHIC"->0xffff55ff;case "DIVINE"->0xff55ffff;case "SPECIAL","VERY_SPECIAL"->0xffff5555;default->TEXT;};}
}
