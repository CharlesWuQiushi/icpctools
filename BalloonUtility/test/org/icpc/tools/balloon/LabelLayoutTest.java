package org.icpc.tools.balloon;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.print.PrinterJob;
import java.util.*;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.icpc.tools.contest.model.internal.Contest;
import org.icpc.tools.contest.model.internal.Team;
import org.icpc.tools.contest.model.feed.NDJSONFeedParser;

/** Offline acceptance checks; no print jobs are submitted. */
public class LabelLayoutTest {
    interface Action { void run() throws Exception; }
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    static void fails(Action action, String message) throws Exception {
        try { action.run(); } catch (IllegalArgumentException | java.awt.print.PrinterException expected) { return; }
        throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        Path original = Path.of(args[0]).toAbsolutePath();
        Path test = Files.createTempDirectory("balloon-layout-test-");
        String config = Files.readString(original);
        Files.writeString(test.resolve("layout.properties"), config);
        Files.copy(original.getParent().resolve("logo.png"), test.resolve("logo.png"));
        Path local = original.getParent().resolve("local.properties");
        if (Files.exists(local)) Files.copy(local, test.resolve("local.properties"));
        LabelLayout layout = new LabelLayout(test.resolve("layout.properties"));
        var fields = layout.fields("508", "34", "吴秋实", "A", "red");
        check(fields.get("name").equals("吴秋实") && fields.get("color").equals("红"), "Seat/color mapping");
        BufferedImage image = layout.render(fields, 203);
        check(image.getWidth() == 320 && image.getHeight() == 480, "Physical size at 203 DPI");
        check(image.getColorModel().getPixelSize() == 1, "Monochrome output");
        int black = 0;
        for (int y=0;y<480;y++) for (int x=0;x<320;x++) if ((image.getRGB(x,y)&0xffffff)==0) black++;
        check(black > 1000 && black < 30000, "Rendered text is present");
        for (int y=195;y<285;y++) for(int x=32;x<288;x++)
            check((image.getRGB(x,y)&0xffffff)!=0, "Stick wrap area must remain blank");
        check(Math.abs(layout.pageFormat().getWidth()*25.4/72-40)<.001, "PageFormat width");
        check(Math.abs(layout.pageFormat().getHeight()*25.4/72-60)<.001, "PageFormat height");
        fails(() -> layout.fields("", "34", "吴秋实", "A", "red"), "Missing region must fail");
        var missing = new HashMap<>(fields); missing.put("name", "\u0378");
        fails(() -> layout.render(missing,203), "Missing glyph must fail");
        var longName = new HashMap<>(fields); longName.put("name", "吴".repeat(40));
        fails(() -> layout.render(longName,203), "Unreadably small name must fail");
        fails(() -> LabelLayout.selectPrinter(PrinterJob.getPrinterJob(), "NONEXISTENT-TEST-PRINTER"),
                "Must not silently use default printer");
        // Parse a real upstream Contest API fixture through the same model used by DOMjudge connections.
        Contest contest = new Contest();
        try (var in = Files.newInputStream(Path.of("BalloonUtility/src/sample/event-feed.json"))) {
            new NDJSONFeedParser().parse(contest, in);
        }
        BalloonContest bc = new BalloonContest(); bc.setContest(contest);
        fails(() -> BalloonPrinter.labelFields(layout, bc, new Balloon("1")), "Group and label cannot replace a missing Location");
        var originalTeam = (Team) contest.getTeamById("57");
        var team = (Team) originalTeam.clone();
        team.setDisplayName("测试选手");
        team.add("location", "{\"description\":\"R506-02\",\"x\":1.5}");
        contest.add(team);
        var fromSeat = BalloonPrinter.labelFields(layout, bc, new Balloon("1"));
        check(fromSeat.get("location").equals("R506-02") && fromSeat.get("region").equals("506") && fromSeat.get("seat").equals("02")
                && Double.compare(team.getX(), 1.5) == 0, "Prefer the full DOMjudge seat code without dropping coordinates");
        check(team.getProperties().get("location").toString().contains("\"description\":\"R506-02\""),
                "Keep the location description when serializing the contest model");
        layout.render(fromSeat, 203);
        var noPrefix = (Team) team.clone();
        noPrefix.add("location", "{\"description\":\"506-02\"}");
        contest.add(noPrefix);
        var updatedSeat = BalloonPrinter.labelFields(layout, bc, new Balloon("1"));
        check(updatedSeat.get("location").equals("506-02") && updatedSeat.get("region").equals(fromSeat.get("region")),
                "Keep either spelling on the label and use the same room");
        layout.render(updatedSeat, 203);
        // Arbitrary image and rotation support without text/font assumptions.
        BufferedImage logo = new BufferedImage(8,16,BufferedImage.TYPE_INT_RGB);
        ImageIO.write(logo,"png",test.resolve("logo.png").toFile());
        Files.writeString(test.resolve("image.properties"), config + "\nelements=logo\nelement.logo.type=image\n"
                + "element.logo.file=logo.png\nelement.logo.x.mm=20\nelement.logo.y.mm=10\n"
                + "element.logo.width.mm=8\nelement.logo.height.mm=16\nelement.logo.rotation=90\n");
        BufferedImage rotated = new LabelLayout(test.resolve("image.properties")).render(fields,203);
        check((rotated.getRGB(110,80)&0xffffff)==0 && (rotated.getRGB(160,130)&0xffffff)!=0, "Image rotates 90 degrees");
        Path imageConfig = test.resolve("brand.properties");
        Files.writeString(imageConfig, config + "\nelements=brand\nelement.brand.file=white.png\n");
        BufferedImage white = new BufferedImage(8, 16, BufferedImage.TYPE_INT_RGB);
        var graphics = white.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 8, 16);
        graphics.dispose();
        ImageIO.write(white, "png", test.resolve("white.png").toFile());
        Path chosenImage = test.resolve("自定义图片.jpg");
        ImageIO.write(logo, "jpeg", chosenImage.toFile());
        Path override = LabelLayout.logoOverride(imageConfig);
        LabelLayout brand = new LabelLayout(imageConfig);
        check(brand.render(fields, 203).getRGB(160, 104) == Color.WHITE.getRGB(), "Use configured brand by default");
        LabelLayout.saveCustomLogo(chosenImage, override);
        Files.delete(chosenImage);
        check(brand.render(fields, 203).getRGB(160, 104) == Color.BLACK.getRGB(), "Print the locally saved image");
        try {
            LabelLayout.saveCustomLogo(imageConfig, override);
            throw new AssertionError("Reject invalid images");
        } catch (IOException expected) {
            check(brand.render(fields, 203).getRGB(160, 104) == Color.BLACK.getRGB(), "Keep the previous image on error");
        }
        LabelLayout.saveCustomLogo(test.resolve("white.png"), override);
        check(brand.render(fields, 203).getRGB(160, 104) == Color.WHITE.getRGB(), "Replace the saved image");
        LabelLayout.saveCustomLogo(test.resolve("logo.png"), override);
        Files.delete(override);
        check(brand.render(fields, 203).getRGB(160, 104) == Color.WHITE.getRGB(), "Reset to the configured brand");
        System.out.println("PASS: layout, Unicode, API fields, Contest API fixture, custom images, paper and printer guards");
    }
}
