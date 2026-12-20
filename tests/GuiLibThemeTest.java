package net.safedrift.mod;

import net.sbo.guilib.core.css.CssParser;
import net.sbo.guilib.core.css.Origin;
import java.nio.charset.StandardCharsets;

public final class GuiLibThemeTest {
    public static void main(String[] args) throws Exception {
        try (var stream = GuiLibThemeTest.class.getResourceAsStream("/assets/safedrift/ui/workspace.css")) {
            if (stream == null) throw new AssertionError("SafeDrift stylesheet is missing");
            var css = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            var sheet = CssParser.INSTANCE.parseStylesheet(css, "safedrift:ui/workspace.css", Origin.AUTHOR);
            if (!sheet.getProblems().isEmpty()) throw new AssertionError("CSS parser warnings: " + sheet.getProblems());
            if (sheet.getRules().size() < 40) throw new AssertionError("Incomplete stylesheet");
            System.out.println("GuiLib parsed SafeDrift stylesheet: " + sheet.getRules().size() + " rules; no warnings.");
        }
        try (var stream = GuiLibThemeTest.class.getResourceAsStream("/assets/safedrift/ui/purchase.css")) {
            if (stream == null) throw new AssertionError("Purchase stylesheet missing");
            var sheet=CssParser.INSTANCE.parseStylesheet(new String(stream.readAllBytes(),StandardCharsets.UTF_8),"safedrift:ui/purchase.css",Origin.AUTHOR);
            if(!sheet.getProblems().isEmpty())throw new AssertionError("Purchase CSS warnings: "+sheet.getProblems());
            System.out.println("Purchase overlay stylesheet: "+sheet.getRules().size()+" rules; no warnings.");
        }
        try(var stream=GuiLibThemeTest.class.getResourceAsStream("/assets/safedrift/ui/notifications.css")){
            if(stream==null)throw new AssertionError("Missing notifications stylesheet");
            var sheet=CssParser.INSTANCE.parseStylesheet(new String(stream.readAllBytes(),StandardCharsets.UTF_8),"safedrift:ui/notifications.css",Origin.AUTHOR);
            if(!sheet.getProblems().isEmpty())throw new AssertionError(sheet.getProblems().toString());
            System.out.println("Notification stylesheet: "+sheet.getRules().size()+" rules; no warnings.");
        }
    }
}
