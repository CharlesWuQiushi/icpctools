package org.icpc.tools.balloon;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.print.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.print.PrintService;

/** Configurable physical-size label renderer shared by preview and printing. */
public final class LabelLayout {
    private final Properties properties = new Properties();
    private final Path base;
    private final Path brandOverride;
    private final Font font;
    public final double width, height;
    private static final double PT = 72.0 / 25.4;

    public LabelLayout(Path file) throws Exception {
        base = file.toAbsolutePath().getParent();
        brandOverride = logoOverride(file);
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { properties.load(in); }
        Path local = base.resolve("local.properties");
        if (Files.exists(local)) {
            try (Reader in = Files.newBufferedReader(local, StandardCharsets.UTF_8)) { properties.load(in); }
        }
        width = number("width.mm", 40); height = number("height.mm", 60);
        if (width <= 0 || height <= 0 || width > 300 || height > 300)
            throw new IllegalArgumentException("Invalid label size");
        String fontFile = properties.getProperty("font.file", "");
        if (!fontFile.isBlank()) font = Font.createFont(Font.TRUETYPE_FONT, resolve(fontFile).toFile());
        else {
            String family = properties.getProperty("font.family", "Source Han Sans SC Medium");
            font = new Font(family, Font.PLAIN, 18);
            if (!font.getFamily(Locale.ROOT).equalsIgnoreCase(family)
                    && !font.getFontName(Locale.ROOT).equalsIgnoreCase(family))
                throw new IllegalArgumentException("Font not installed: " + family + "; set font.file");
        }

    }

    public static LabelLayout configured() throws Exception {
        Path path = configuredPath();
        return path == null ? null : new LabelLayout(path);
    }

    static Path configuredPath() {
        String path = System.getProperty("balloon.layout");
        return path == null || path.isBlank() ? null : Path.of(path).toAbsolutePath();
    }

    static Path logoOverride(Path layoutFile) {
        return layoutFile.toAbsolutePath().resolveSibling("assets").resolve("label-logo.png");
    }

    static void saveCustomLogo(Path source, Path target) throws IOException {
        BufferedImage image = readImage(source);
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "label-logo-", ".png");
        try {
            if (!ImageIO.write(image, "png", temporary.toFile()))
                throw new IOException("Could not save the label image as PNG");
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static BufferedImage readImage(Path file) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        if (image == null)
            throw new IOException("Unsupported image: " + file.getFileName());
        return image;
    }

    private Path resolve(String path) { return base.resolve(path).normalize(); }
    private double number(String key, double fallback) {
        double value = Double.parseDouble(properties.getProperty(key, "" + fallback));
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Invalid number: " + key);
        return value;
    }

    public Map<String, String> fields(String region, String seat, String name, String problem, String color) {
        if (region == null || region.isBlank() || region.equals("<unknown>"))
            throw new IllegalArgumentException("Missing room in label sample");
        if (seat == null || seat.isBlank()) throw new IllegalArgumentException("Missing seat in label sample");
        return locationFields(region + "-" + seat, region, seat, name, problem, color);
    }

    Map<String, String> locationFields(String location, String room, String seat, String name, String problem, String color) {
        if (location == null || location.isBlank()) throw new IllegalArgumentException("Missing team Location in Contest API");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Missing team display name in Contest API");
        return Map.of("location", location, "room", room, "region", room, "seat", seat, "name", name, "problem", problem,
                "color", properties.getProperty("color." + color.toLowerCase(Locale.ROOT), color));
    }

    public static Map<String, String> sample() {
        return Map.of("location", "508-34", "room", "508", "region", "508", "seat", "34",
                "name", "吴秋实", "problem", "A", "color", "红");
    }

    public BufferedImage render(Map<String, String> fields, int dpi) throws Exception {
        if (dpi < 72 || dpi > 1200) throw new IllegalArgumentException("DPI must be 72..1200");
        BufferedImage image = new BufferedImage((int)Math.round(width * dpi / 25.4),
                (int)Math.round(height * dpi / 25.4), BufferedImage.TYPE_BYTE_BINARY);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(Color.WHITE); g.fillRect(0, 0, image.getWidth(), image.getHeight());
            g.scale(image.getWidth() / width, image.getHeight() / height);
            g.setColor(Color.BLACK);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            for (String id : properties.getProperty("elements", "").split(",")) {
                id = id.trim(); if (id.isEmpty()) continue;
                String prefix = "element." + id + ".";
                Graphics2D e = (Graphics2D)g.create();
                try {
                    e.translate(number(prefix + "x.mm", 0), number(prefix + "y.mm", 0));
                    e.rotate(Math.toRadians(number(prefix + "rotation", 0)));
                    double w = number(prefix + "width.mm", 20), h = number(prefix + "height.mm", 8);
                    if (w <= 0 || h <= 0) throw new IllegalArgumentException("Invalid element dimensions: " + id);
                    var placement = new java.awt.geom.AffineTransform();
                    placement.translate(number(prefix + "x.mm",0),number(prefix + "y.mm",0));
                    placement.rotate(Math.toRadians(number(prefix + "rotation",0)));
                    var bounds = placement.createTransformedShape(new java.awt.geom.Rectangle2D.Double(-w/2,-h/2,w,h)).getBounds2D();
                    if (bounds.getMinX() < -.001 || bounds.getMinY() < -.001 || bounds.getMaxX() > width+.001 || bounds.getMaxY() > height+.001)
                        throw new IllegalArgumentException("Element outside label: " + id);
                    String type = properties.getProperty(prefix + "type", "text");
                    if (type.equals("image")) {
                        Path imageFile = id.equals("brand") && Files.exists(brandOverride)
                                ? brandOverride : resolve(properties.getProperty(prefix + "file"));
                        BufferedImage icon = readImage(imageFile);
                        double scale = Math.min(w / icon.getWidth(), h / icon.getHeight());
                        e.translate(-icon.getWidth()*scale/2, -icon.getHeight()*scale/2);
                        e.scale(scale, scale); e.drawImage(icon, 0, 0, null);
                    } else if (type.equals("line")) {
                        e.setStroke(new BasicStroke((float)number(prefix + "stroke.mm", .25)));
                        e.draw(new java.awt.geom.Line2D.Double(-w/2, 0, w/2, 0));
                    } else if (type.equals("text")) {
                        String text = properties.getProperty(prefix + "text", "");
                        for (var entry : fields.entrySet()) text = text.replace("{" + entry.getKey() + "}", entry.getValue());
                        if (text.matches(".*\\{[^}]+\\}.*")) throw new IllegalArgumentException("Unresolved field: " + text);
                        int missing = font.canDisplayUpTo(text);
                        if (missing >= 0) throw new IllegalArgumentException("Font missing U+" + Integer.toHexString(text.codePointAt(missing)));
                        float size = (float)(number(prefix + "font.pt", 18) / PT);
                        e.setFont(font.deriveFont(size));
                        var context = e.getFontRenderContext();
                        var metrics = e.getFont().getLineMetrics(text, context);
                        double factor = Math.min(1, Math.min(w/Math.max(.01, e.getFont().getStringBounds(text, context).getWidth()),
                                h/Math.max(.01, metrics.getHeight())));
                        float fitted = (float)(size * factor);
                        if (fitted * PT < number("font.min.pt", 8))
                            throw new IllegalArgumentException("Text too long for element " + id + ": " + text);
                        e.setFont(font.deriveFont(fitted)); metrics = e.getFont().getLineMetrics(text, context);
                        e.drawString(text, (float)(-e.getFont().getStringBounds(text,context).getWidth()/2),
                                (metrics.getAscent()-metrics.getDescent())/2f);
                    } else throw new IllegalArgumentException("Unknown element type: " + type);
                } finally { e.dispose(); }
            }
        } finally { g.dispose(); }
        return image;
    }

    public PageFormat pageFormat() {
        Paper paper = new Paper(); paper.setSize(width * PT, height * PT);
        paper.setImageableArea(0, 0, width * PT, height * PT);
        PageFormat format = new PageFormat(); format.setPaper(paper); return format;
    }

    public static void selectPrinter(PrinterJob job, String name) throws PrinterException {
        if (name == null || name.isBlank()) throw new PrinterException("Select a printer first");
        for (PrintService service : PrinterJob.lookupPrintServices()) {
            if (service.getName().equals(name)) { job.setPrintService(service); return; }
        }
        throw new PrinterException("Printer unavailable: " + name);
    }

    public void print(Map<String, String> fields, String printer, String jobName) throws Exception {
        BufferedImage image = render(fields, (int)number("dpi", 203));
        PrinterJob job = PrinterJob.getPrinterJob(); selectPrinter(job, printer); job.setJobName(jobName);
        PageFormat requested = pageFormat(), actual = job.validatePage(requested);
        if (Math.abs(actual.getWidth()-requested.getWidth()) > PT || Math.abs(actual.getHeight()-requested.getHeight()) > PT)
            throw new PrinterException("Driver rejected 40x60/custom paper size. Configure label stock in printer preferences.");
        job.setPrintable((graphics, page, index) -> {
            if (index != 0) return Printable.NO_SUCH_PAGE;
            Graphics2D g = (Graphics2D)graphics.create();
            try {
                g.translate(number("offset.x.mm",0)*PT, number("offset.y.mm",0)*PT);
                g.scale(requested.getWidth()/image.getWidth(), requested.getHeight()/image.getHeight());
                g.drawImage(image,0,0,null);
            } finally { g.dispose(); }
            return Printable.PAGE_EXISTS;
        }, actual);
        job.print();
    }

    /** Offline PNG proof; never submits a print job. */
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: LabelLayout config.properties preview.png");
        LabelLayout layout = new LabelLayout(Path.of(args[0]));
        ImageIO.write(layout.render(sample(), 203), "png", new File(args[1]));
        System.out.println("Preview written: " + args[1]);
        for (PrintService service : PrinterJob.lookupPrintServices()) System.out.println("Printer: " + service.getName());
    }
}
