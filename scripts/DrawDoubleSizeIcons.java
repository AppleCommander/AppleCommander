/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2026 by Robert Greene and others
 * robgreene at users.sourceforge.net
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the
 * Free Software Foundation; either version 2 of the License, or (at your
 * option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Draws the double-size ("@2x") toolbar and menu icons from simple vector
 * shapes, so the desktop applications stay sharp at 200% display scaling.
 * <p>
 * Every icon is drawn on a 32 by 32 grid (twice the 16 by 16 original) and
 * written as {@code name@2x.png} beside the original {@code name.gif} or
 * {@code name.png}. The originals are never changed. The output depends only
 * on this file and the Java runtime, so running it again gives byte-identical
 * files; no fonts or outside artwork are used.
 * <p>
 * Run from the repository root:
 * <pre>
 * java scripts/DrawDoubleSizeIcons.java           (writes changed files)
 * java scripts/DrawDoubleSizeIcons.java --check   (fails if a file would change)
 * </pre>
 */
public class DrawDoubleSizeIcons {
    static final String SWT_DIR = "lib/ac-swt-common/src/main/resources/com/webcodepro/applecommander/ui/images";
    static final String FX_DIR = "app/gui-javafx/src/main/resources/images";

    // Shared colors, taken from the original icons.
    static final Color BLACK = new Color(0x000000);
    static final Color WHITE = new Color(0xFFFFFF);
    static final Color DARK_GRAY = new Color(0x5F5F5F);
    static final Color GRAY = new Color(0x808080);
    static final Color LIGHT_GRAY = new Color(0xBFBFBF);
    static final Color SLATE = new Color(0x3F3F5F);
    static final Color TEAL = new Color(0x5F9F9F);
    static final Color NAVY = new Color(0x000080);
    static final Color CREAM = new Color(0xFFFBF0);
    static final Color GREEN_TINT = new Color(0x10B981);

    public static void main(String[] args) throws IOException {
        boolean check = Arrays.asList(args).contains("--check");
        Path root = Path.of(".");
        for (String arg : args) {
            if (!arg.startsWith("--")) root = Path.of(arg);
        }
        Map<String, Consumer<Graphics2D>> swt = new LinkedHashMap<>();
        swt.put("about.gif", DrawDoubleSizeIcons::about);
        swt.put("appleicon.gif", g -> rainbowApple(g));
        swt.put("changeorder.gif", DrawDoubleSizeIcons::changeOrder);
        swt.put("comparedisks.gif", DrawDoubleSizeIcons::compareDisks);
        swt.put("copy.gif", DrawDoubleSizeIcons::copy);
        swt.put("database.gif", DrawDoubleSizeIcons::database);
        swt.put("deletedfiles.gif", DrawDoubleSizeIcons::deletedFiles);
        swt.put("deletefile.gif", DrawDoubleSizeIcons::deleteFile);
        swt.put("detailfileview.gif", DrawDoubleSizeIcons::detailFileView);
        swt.put("disassemble.gif", DrawDoubleSizeIcons::disassemble);
        swt.put("disk-optimize.png", DrawDoubleSizeIcons::diskOptimize);
        swt.put("diskicon.gif", g -> floppy(g, 4, 4, 24));
        swt.put("exportfile.gif", DrawDoubleSizeIcons::exportFile);
        swt.put("health-check.png", DrawDoubleSizeIcons::healthCheck);
        swt.put("hex.gif", DrawDoubleSizeIcons::hex);
        swt.put("image.gif", DrawDoubleSizeIcons::image);
        swt.put("importfile.gif", DrawDoubleSizeIcons::importFile);
        swt.put("minus.png", DrawDoubleSizeIcons::minus);
        swt.put("nativefileview.gif", g -> rainbowApple(g));
        swt.put("newdisk.gif", DrawDoubleSizeIcons::newDisk);
        swt.put("opendisk.gif", DrawDoubleSizeIcons::openDisk);
        swt.put("plus.png", DrawDoubleSizeIcons::plus);
        swt.put("print.gif", DrawDoubleSizeIcons::print);
        swt.put("raw.gif", DrawDoubleSizeIcons::raw);
        swt.put("saveas.gif", DrawDoubleSizeIcons::saveAs);
        swt.put("saveimage.gif", g -> diskette(g, 3, 3, 26));
        swt.put("settings.png", DrawDoubleSizeIcons::settings);
        swt.put("shape_table.gif", DrawDoubleSizeIcons::shapeTable);
        swt.put("spreadsheet.gif", DrawDoubleSizeIcons::spreadsheet);
        swt.put("standardfileview.gif", DrawDoubleSizeIcons::standardFileView);
        swt.put("text.gif", DrawDoubleSizeIcons::text);
        swt.put("viewfile.gif", DrawDoubleSizeIcons::viewFile);
        swt.put("wordprocessor.gif", DrawDoubleSizeIcons::wordProcessor);

        // The JavaFX toolbar art is already 64x64 and is shown at 24 or 16,
        // so it stays sharp at 200%. Only the 16x16 plus and minus need art.
        Map<String, Consumer<Graphics2D>> fx = new LinkedHashMap<>();
        fx.put("minus.png", DrawDoubleSizeIcons::minus);
        fx.put("plus.png", DrawDoubleSizeIcons::plus);

        int changed = 0;
        changed += drawAll(root.resolve(SWT_DIR), swt, check);
        changed += drawAll(root.resolve(FX_DIR), fx, check);
        if (check && changed > 0) {
            System.err.printf("%d double-size icon(s) are out of date; run without --check.%n", changed);
            System.exit(1);
        }
        System.out.printf("%d icon(s) %s.%n", changed, check ? "out of date" : "written");
    }

    static int drawAll(Path dir, Map<String, Consumer<Graphics2D>> icons, boolean check) throws IOException {
        int changed = 0;
        for (Map.Entry<String, Consumer<Graphics2D>> entry : icons.entrySet()) {
            Path original = dir.resolve(entry.getKey());
            BufferedImage normal = ImageIO.read(original.toFile());
            if (normal == null) throw new IOException("Cannot read " + original);
            byte[] png = draw(normal.getWidth() * 2, normal.getHeight() * 2, entry.getValue());
            Path target = dir.resolve(doubleSizeName(entry.getKey()));
            if (Files.exists(target) && Arrays.equals(Files.readAllBytes(target), png)) continue;
            changed++;
            if (check) {
                System.err.println("Out of date: " + target);
            } else {
                Files.write(target, png);
                System.out.println("Wrote " + target);
            }
        }
        return changed;
    }

    /** "copy.gif" becomes "copy@2x.png". */
    static String doubleSizeName(String name) {
        int dot = name.lastIndexOf('.');
        return name.substring(0, dot) + "@2x.png";
    }

    static byte[] draw(int width, int height, Consumer<Graphics2D> painter) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.scale(width / 32.0, height / 32.0);
        painter.accept(g);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- helpers

    static void fill(Graphics2D g, Shape shape, Paint paint) {
        g.setPaint(paint);
        g.fill(shape);
    }

    static void line(Graphics2D g, Shape shape, Paint paint, double width) {
        g.setPaint(paint);
        g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
    }

    static void fillLine(Graphics2D g, Shape shape, Paint fill, Paint outline, double width) {
        fill(g, shape, fill);
        line(g, shape, outline, width);
    }

    static Shape rect(double x, double y, double w, double h) {
        return new Rectangle2D.Double(x, y, w, h);
    }

    static Shape round(double x, double y, double w, double h, double arc) {
        return new RoundRectangle2D.Double(x, y, w, h, arc, arc);
    }

    static Shape oval(double x, double y, double w, double h) {
        return new Ellipse2D.Double(x, y, w, h);
    }

    static Shape circle(double cx, double cy, double r) {
        return new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2);
    }

    static Shape seg(double x1, double y1, double x2, double y2) {
        return new Line2D.Double(x1, y1, x2, y2);
    }

    static Path2D poly(double... xy) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
        p.closePath();
        return p;
    }

    /** A sheet of paper with its top-right corner folded over. */
    static Path2D page(double x, double y, double w, double h, double fold) {
        return poly(x, y, x + w - fold, y, x + w, y + fold, x + w, y + h, x, y + h);
    }

    static void drawPage(Graphics2D g, double x, double y, double w, double h, Color fill, Color outline) {
        double fold = 5;
        fillLine(g, page(x, y, w, h, fold), fill, outline, 1.4);
        line(g, poly(x + w - fold, y, x + w - fold, y + fold, x + w, y + fold), outline, 1.2);
    }

    /** An arrow from (x1,y1) to the tip at (x2,y2). */
    static Path2D arrow(double x1, double y1, double x2, double y2, double shaft, double head, double headLength) {
        double length = Math.hypot(x2 - x1, y2 - y1);
        Path2D p = poly(0, -shaft / 2, length - headLength, -shaft / 2, length - headLength, -head / 2,
                length, 0, length - headLength, head / 2, length - headLength, shaft / 2, 0, shaft / 2);
        AffineTransform t = new AffineTransform();
        t.translate(x1, y1);
        t.rotate(Math.atan2(y2 - y1, x2 - x1));
        return new Path2D.Double(p, t);
    }

    /** A gear wheel with square-ended teeth and a round hole. */
    static Area gear(double cx, double cy, double outer, double inner, int teeth, double hole) {
        Path2D.Double p = new Path2D.Double();
        int steps = teeth * 4;
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps - Math.PI / 2 - Math.PI / steps;
            double r = (i % 4 == 1 || i % 4 == 2) ? outer : inner;
            double x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.closePath();
        Area area = new Area(p);
        area.subtract(new Area(circle(cx, cy, hole)));
        return area;
    }

    /** A four-pointed sparkle. */
    static Path2D sparkle(double cx, double cy, double r) {
        double s = r * 0.28;
        return poly(cx, cy - r, cx + s, cy - s, cx + r, cy, cx + s, cy + s,
                cx, cy + r, cx - s, cy + s, cx - r, cy, cx - s, cy - s);
    }

    /** A black 5.25-inch floppy disk. */
    static void floppy(Graphics2D g, double x, double y, double size) {
        double k = size / 24.0;
        fill(g, round(x, y, size, size, 3 * k), BLACK);
        double cx = x + size / 2, cy = y + size / 2;
        fill(g, circle(cx, cy, 3.6 * k), WHITE);
        fill(g, circle(cx, cy, 1.6 * k), BLACK);
        fill(g, round(cx - 1.3 * k, y + size - 5.8 * k, 2.6 * k, 4.3 * k, 2.6 * k), new Color(0x4A4A4A));
        fill(g, circle(cx + 6 * k, cy - 2.5 * k, 0.9 * k), new Color(0x9A9A9A));
    }

    /** A 3.5-inch diskette in the colors of the original save icons. */
    static void diskette(Graphics2D g, double x, double y, double size) {
        double k = size / 26.0;
        Path2D body = poly(x, y, x + size - 3 * k, y, x + size, y + 3 * k, x + size, y + size, x, y + size);
        fillLine(g, body, new Color(0x3F5F3F), SLATE, 1.4);
        // Label, with a light sheen.
        Shape label = rect(x + 4 * k, y + 1.5 * k, size - 8 * k, 12 * k);
        fill(g, label, CREAM);
        Shape saved = g.getClip();
        g.clip(label);
        fill(g, poly(x + 12 * k, y, x + 22 * k, y, x + 12 * k, y + 14 * k, x + 2 * k, y + 14 * k), new Color(0xDFDFBF));
        g.setClip(saved);
        line(g, label, SLATE, 1.0);
        line(g, seg(x + 7 * k, y + 5.5 * k, x + size - 7 * k, y + 5.5 * k), new Color(0xDFDF9F), 1.2);
        line(g, seg(x + 7 * k, y + 9 * k, x + size - 7 * k, y + 9 * k), new Color(0xDFDF9F), 1.2);
        // Metal shutter with its window.
        Shape shutter = rect(x + 6.5 * k, y + 16.5 * k, size - 11 * k, size - 18 * k);
        fillLine(g, shutter, new Color(0xBF9F7F), SLATE, 1.0);
        fill(g, rect(x + size - 10.5 * k, y + 18.5 * k, 3 * k, size - 22.5 * k), SLATE);
    }

    static Area appleShape() {
        Area apple = new Area(oval(3, 8.5, 15, 21));
        apple.add(new Area(oval(14, 8.5, 15, 21)));
        apple.add(new Area(round(8, 10, 16, 16, 6)));
        apple.subtract(new Area(oval(24.5, 12.5, 9, 10)));
        return apple;
    }

    static void appleLeaf(Graphics2D g, Color leaf, Color stem) {
        Shape l = new Path2D.Double(oval(-4, -1.7, 8, 3.4), AffineTransform.getRotateInstance(-0.75));
        fill(g, AffineTransform.getTranslateInstance(19.5, 4.5).createTransformedShape(l), leaf);
        line(g, new QuadCurve2D.Double(15.6, 10, 15.6, 7.5, 17.2, 5.6), stem, 1.6);
    }

    static void rainbowApple(Graphics2D g) {
        Color[] bands = {new Color(0x04FA04), new Color(0xFAFA04), new Color(0xFA8404),
                new Color(0xFA0404), new Color(0xFA04FA), new Color(0x04FAFA)};
        Area apple = appleShape();
        Shape saved = g.getClip();
        g.clip(apple);
        double top = 8.5, height = 21.0 / bands.length;
        for (int i = 0; i < bands.length; i++) {
            fill(g, rect(0, top + i * height, 32, height + 0.5), bands[i]);
        }
        g.setClip(saved);
        appleLeaf(g, bands[0], new Color(0x02A002));
    }

    // --------------------------------------------------------- text strokes

    /** Glyphs drawn as strokes in a 4 by 6 box, so no font is needed. */
    static Shape glyph(char c) {
        Path2D.Double p = new Path2D.Double();
        switch (c) {
            case '0' -> { return round(0, 0, 4, 6, 3.6); }
            case '1' -> {
                p.moveTo(0.8, 1.3); p.lineTo(2.2, 0); p.lineTo(2.2, 6);
            }
            case '5' -> {
                p.moveTo(3.8, 0); p.lineTo(0.5, 0); p.lineTo(0.3, 2.7);
                p.quadTo(1.2, 2.2, 2.1, 2.2); p.quadTo(4, 2.2, 4, 4.1);
                p.quadTo(4, 6, 2, 6); p.quadTo(0.8, 6, 0.1, 5.2);
            }
            case 'A' -> {
                p.moveTo(0, 6); p.lineTo(2, 0); p.lineTo(4, 6);
                p.moveTo(0.7, 4); p.lineTo(3.3, 4);
            }
            case 'S', '$' -> {
                double t = c == '$' ? 0.6 : 0, b = c == '$' ? 5.4 : 6;
                double m = (t + b) / 2;
                p.moveTo(3.8, t + 0.9); p.quadTo(3.1, t, 2, t); p.quadTo(0.2, t, 0.2, (t + m) / 2);
                p.quadTo(0.2, m, 2, m); p.quadTo(3.8, m, 3.8, (m + b) / 2);
                p.quadTo(3.8, b, 2, b); p.quadTo(0.8, b, 0.1, b - 0.9);
                if (c == '$') { p.moveTo(2, -0.4); p.lineTo(2, 6.4); }
            }
            case '?' -> {
                p.moveTo(0.2, 1.7); p.quadTo(0.2, 0, 2, 0); p.quadTo(3.8, 0, 3.8, 1.7);
                p.quadTo(3.8, 2.7, 2.9, 3.2); p.quadTo(2, 3.6, 2, 4.4);
                p.moveTo(2, 5.75); p.lineTo(2, 5.95);
            }
            default -> throw new IllegalArgumentException("No glyph for " + c);
        }
        return p;
    }

    /** Draws text with its top-left at (x,y) and the given cap height. */
    static void text(Graphics2D g, String s, double x, double y, double height, double gap, Color color, double width) {
        double k = height / 6;
        for (char c : s.toCharArray()) {
            AffineTransform t = new AffineTransform();
            t.translate(x, y);
            t.scale(k, k);
            g.setPaint(color);
            g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(t.createTransformedShape(glyph(c)));
            x += 4 * k + gap;
        }
    }

    // ----------------------------------------------------------------- icons

    static void about(Graphics2D g) {
        Area balloon = new Area(oval(2.5, 2, 27, 22));
        balloon.add(new Area(poly(7, 18, 4.5, 30, 15, 22.5)));
        fill(g, balloon, new Color(0xFFFF9F));
        fill(g, new Area(oval(6, 4.5, 16, 9)), new Color(0xFFFFCF));
        line(g, balloon, new Color(0x7F7F3F), 1.6);
        text(g, "?", 12.6, 5.5, 13.5, 0, BLACK, 2.8);
    }

    static void changeOrder(Graphics2D g) {
        floppy(g, 12, 2, 18);
        floppy(g, 2, 12, 18);
        Path2D curve = new Path2D.Double();
        curve.moveTo(8, 10);
        curve.quadTo(9, 3, 19, 4.5);
        Path2D back = new Path2D.Double();
        back.moveTo(24, 22);
        back.quadTo(23, 29, 13, 27.5);
        for (Shape s : new Shape[]{curve, back}) line(g, s, new Color(0x336633), 4.2);
        fill(g, poly(17, 0.5, 23.5, 5.2, 17.3, 9), new Color(0x336633));
        fill(g, poly(15, 31.5, 8.5, 26.8, 14.7, 23), new Color(0x336633));
        for (Shape s : new Shape[]{curve, back}) line(g, s, new Color(0x33FF33), 2.2);
        fill(g, poly(18, 2.2, 21.6, 5.1, 18.2, 7.3), new Color(0x33FF33));
        fill(g, poly(14, 29.8, 10.4, 26.9, 13.8, 24.7), new Color(0x33FF33));
    }

    static void compareDisks(Graphics2D g) {
        for (double y : new double[]{5, 17.5}) {
            Shape bar = round(1.5, y, 18, 9, 2);
            fill(g, bar, new Color(0xCC9933));
            fill(g, round(3, y + 1.3, 15, 3.2, 1.5), new Color(0xFFCC66));
            line(g, bar, new Color(0x996633), 1.4);
        }
        text(g, "?", 22, 4.5, 21, 0, BLACK, 3.2);
    }

    static void copy(Graphics2D g) {
        Color line = new Color(0x3F7F7F);
        drawPage(g, 3, 2, 17, 21, WHITE, GRAY);
        drawPage(g, 12, 9, 17, 21, WHITE, DARK_GRAY);
        for (double y : new double[]{16, 19.5, 23, 26.5}) {
            line(g, seg(15.5, y, 25.5, y), TEAL, 1.6);
        }
        line(g, seg(6, 9, 14, 9), line, 1.4);
    }

    static void database(Graphics2D g) {
        Shape table = rect(2, 4, 28, 24);
        fill(g, table, WHITE);
        fill(g, rect(2, 4, 28, 5), DARK_GRAY);
        for (int i = 0; i < 4; i++) {
            if (i % 2 == 1) fill(g, rect(2, 9 + i * 4.75, 28, 4.75), LIGHT_GRAY);
            line(g, seg(2, 9 + i * 4.75, 30, 9 + i * 4.75), GRAY, 0.8);
        }
        line(g, seg(11, 9, 11, 28), GRAY, 0.8);
        line(g, seg(21, 9, 21, 28), GRAY, 0.8);
        line(g, table, DARK_GRAY, 1.4);
    }

    static void deletedFiles(Graphics2D g) {
        Path2D body = poly(7, 9, 25, 9, 23, 29.5, 9, 29.5);
        Color[] ribs = {new Color(0xCCCCCC), new Color(0xCC99CC), new Color(0xCCCC99), new Color(0x99CCCC)};
        Shape saved = g.getClip();
        g.clip(body);
        for (int i = 0; i < 6; i++) fill(g, rect(7 + i * 3, 9, 3, 21), ribs[i % ribs.length]);
        g.setClip(saved);
        for (double x : new double[]{12.5, 16, 19.5}) line(g, seg(x, 11.5, x - (x - 16) * 0.12, 27), BLACK, 1.1);
        line(g, body, BLACK, 1.6);
        fill(g, round(4.5, 5, 23, 3.4, 1.4), BLACK);
        line(g, round(12.5, 2, 7, 4, 1.5), BLACK, 1.4);
    }

    static void deleteFile(Graphics2D g) {
        Path2D x = new Path2D.Double();
        x.moveTo(8, 8); x.lineTo(24, 24);
        x.moveTo(24, 8); x.lineTo(8, 24);
        line(g, x, new Color(0x800000), 8);
        line(g, x, new Color(0xDF3F3F), 5.2);
        Path2D shine = new Path2D.Double();
        shine.moveTo(9, 8.5); shine.lineTo(14, 13.5);
        shine.moveTo(23, 8.5); shine.lineTo(19, 12.5);
        line(g, shine, new Color(0xFF7F7F), 1.4);
    }

    static void detailFileView(Graphics2D g) {
        rainbowApple(g);
        text(g, "10", 11, 9, 8.5, 2, new Color(0x040404), 2.2);
        text(g, "01", 9, 19.5, 8.5, 2, new Color(0x040404), 2.2);
    }

    static void disassemble(Graphics2D g) {
        Color gold = new Color(0xFFBF3F);
        for (double[] c : new double[][]{{21.5, 10.5}, {10.5, 21.5}}) {
            Area wheel = gear(c[0], c[1], 9.5, 7, 8, 2.6);
            fill(g, wheel, gold);
            Area shine = new Area(circle(c[0] - 1.5, c[1] - 1.5, 5));
            shine.intersect(wheel);
            fill(g, shine, new Color(0xFFDF5F));
            line(g, wheel, BLACK, 1.3);
        }
        fill(g, arrow(8.5, 8.5, 1.5, 1.5, 2.2, 6, 4), BLACK);
        fill(g, arrow(23.5, 23.5, 30.5, 30.5, 2.2, 6, 4), BLACK);
    }

    static void diskOptimize(Graphics2D g) {
        fill(g, circle(16, 16, 14.5), new Color(0x3A76F5));
        Color light = new Color(0xB4CBFB);
        line(g, poly(9.5, 8.5, 20.5, 8.5, 23, 11, 23, 23.5, 9.5, 23.5), light, 2);
        line(g, rect(12.5, 8.5, 7, 5), light, 1.8);
        line(g, rect(12.5, 17, 7.5, 6.5), light, 1.8);
    }

    static void exportFile(Graphics2D g) {
        floppy(g, 6, 6, 24);
        fill(g, arrow(17, 17, 1.5, 1.5, 6, 14, 9), new Color(0x7A0000));
        fill(g, arrow(16.2, 16.2, 2.6, 2.6, 4, 11, 7.5), new Color(0xFA0404));
    }

    static void healthCheck(Graphics2D g) {
        Path2D shield = new Path2D.Double();
        shield.moveTo(16, 2.5); shield.lineTo(27, 6.5); shield.lineTo(27, 15);
        shield.quadTo(27, 24.5, 16, 29.5); shield.quadTo(5, 24.5, 5, 15);
        shield.lineTo(5, 6.5); shield.closePath();
        fill(g, shield, new Color(0xEF4444));
        fill(g, round(14.2, 9.5, 3.6, 12, 1), WHITE);
        fill(g, round(10, 13.7, 12, 3.6, 1), WHITE);
    }

    static void hex(Graphics2D g) {
        Shape globe = circle(16, 7.5, 6.5);
        fill(g, globe, new RadialGradientPaint(13.5f, 5f, 9f, new float[]{0f, 1f},
                new Color[]{new Color(0x7FDFDF), new Color(0x3F5F7F)}));
        Shape saved = g.getClip();
        g.clip(globe);
        line(g, seg(9, 7.5, 23, 7.5), new Color(0x3F7F9F), 0.8);
        line(g, oval(13, 1, 6, 13), new Color(0x3F7F9F), 0.8);
        g.setClip(saved);
        text(g, "$A5", 2, 17.5, 12, 2.6, NAVY, 2.5);
    }

    static void image(Graphics2D g) {
        fillLine(g, circle(8.5, 8.5, 6.5), new Color(0x9CBD5A), new Color(0x4F6B2B), 1.4);
        fillLine(g, poly(23.5, 2, 30.5, 15, 16.5, 15), new Color(0x399CBD), new Color(0x395A7B), 1.4);
        Shape square = rect(2.5, 17.5, 12, 12);
        fill(g, square, new Color(0xDE5A39));
        for (int y = 0; y < 4; y++)
            for (int x = 0; x < 4; x++)
                if ((x + y) % 2 == 0) fill(g, rect(2.5 + x * 3, 17.5 + y * 3, 3, 3), new Color(0xFF7B39));
        line(g, square, new Color(0x9C3939), 1.4);
        fillLine(g, poly(23.5, 16.5, 30.5, 23.5, 23.5, 30.5, 16.5, 23.5), new Color(0xFFDE7B), new Color(0xBD7B39), 1.4);
    }

    static void importFile(Graphics2D g) {
        floppy(g, 6, 6, 24);
        fill(g, arrow(1.5, 1.5, 18, 18, 6, 14, 9), new Color(0x7A0000));
        fill(g, arrow(2.3, 2.3, 16.6, 16.6, 4, 11, 7.5), new Color(0xFA0404));
    }

    static void minus(Graphics2D g) {
        fill(g, round(3, 13.5, 26, 5, 1.5), GREEN_TINT);
    }

    static void plus(Graphics2D g) {
        fill(g, round(13.25, 5, 5.5, 22, 1.5), GREEN_TINT);
        fill(g, round(5, 13.25, 22, 5.5, 1.5), GREEN_TINT);
    }

    static void newDisk(Graphics2D g) {
        floppy(g, 2, 8, 22);
        line(g, seg(12, 21, 25, 8), BLACK, 4.2);
        line(g, seg(12.5, 20.5, 25, 8), new Color(0xBFBFBF), 2);
        line(g, seg(22.5, 10.5, 25, 8), WHITE, 2);
        Color gold = new Color(0xFFDF3F), edge = new Color(0x9F5F3F);
        for (double[] s : new double[][]{{27.5, 4.5, 4.5}, {19.5, 3.5, 3}, {29, 13, 3}}) {
            Shape star = sparkle(s[0], s[1], s[2]);
            fillLine(g, star, gold, edge, 0.7);
        }
    }

    static void openDisk(Graphics2D g) {
        // Back of the folder.
        Path2D back = poly(2, 7, 9, 7, 11, 9.5, 21, 9.5, 21, 28, 2, 28);
        fillLine(g, back, new Color(0xBF9F3F), new Color(0x5F5F3F), 1.3);
        floppy(g, 8, 4, 19);
        // Open front flap.
        Path2D front = poly(6.5, 16, 31, 16, 26, 28.5, 1.5, 28.5);
        fill(g, front, new Color(0xDFBF3F));
        fill(g, poly(8, 17.3, 28.8, 17.3, 28.2, 19, 7.4, 19), new Color(0xFFDF9F));
        line(g, front, new Color(0x5F5F3F), 1.3);
    }

    static void print(Graphics2D g) {
        Color edge = SLATE;
        drawPage(g, 9, 1.5, 14, 11, WHITE, edge);
        line(g, seg(11.5, 6, 19, 6), new Color(0x008080), 1.4);
        line(g, seg(11.5, 9, 20, 9), new Color(0x008080), 1.4);
        Shape body = round(2.5, 11, 27, 12, 3);
        fill(g, body, new GradientPaint(0, 11, new Color(0x7FBFBF), 0, 23, new Color(0x3F5F9F)));
        line(g, body, NAVY, 1.4);
        fill(g, rect(6, 14, 20, 1.6), new Color(0x3F3F5F));
        Shape tray = poly(5.5, 21, 26.5, 21, 28.5, 29.5, 3.5, 29.5);
        fill(g, tray, new GradientPaint(0, 21, WHITE, 0, 29.5f, new Color(0x7FBFBF)));
        line(g, tray, NAVY, 1.3);
        line(g, seg(8, 25, 24, 25), GRAY, 1);
    }

    static void raw(Graphics2D g) {
        fill(g, circle(16, 7.5, 6.5), new RadialGradientPaint(13.5f, 5f, 9f, new float[]{0f, 1f},
                new Color[]{new Color(0xDFDFDF), new Color(0x5F5F5F)}));
        text(g, "001", 2.5, 17.5, 12, 2.6, DARK_GRAY, 2.5);
    }

    static void saveAs(Graphics2D g) {
        diskette(g, 1.5, 1.5, 22);
        for (double x : new double[]{19, 23.5, 28}) fill(g, rect(x - 1.5, 27, 3, 3), SLATE);
    }

    static void settings(Graphics2D g) {
        fill(g, gear(16, 16, 14, 10.5, 8, 4.5), new Color(0x42A5F5));
    }

    static void shapeTable(Graphics2D g) {
        Shape sheet = rect(3.5, 4.5, 21, 25);
        fill(g, sheet, new GradientPaint(0, 4.5f, new Color(0xF0F5FB), 0, 29.5f, new Color(0xC6D6EC)));
        line(g, sheet, new Color(0x8698AB), 1.4);
        text(g, "S", 9.5, 11, 14, 0, new Color(0x29486B), 3);
        fillLine(g, sparkle(24.5, 7.5, 7), new Color(0xFFDF7F), new Color(0xA08A40), 0.9);
    }

    static void spreadsheet(Graphics2D g) {
        drawPage(g, 5, 2, 22, 28, WHITE, DARK_GRAY);
        fillLine(g, rect(8.5, 5.5, 13, 4), new Color(0xFFFF00), GRAY, 0.9);
        for (int i = 0; i < 4; i++) {
            double y = 13.5 + i * 4;
            fill(g, rect(8.5, y - 1, 4, 2), new Color(0x008080));
            line(g, seg(14.5, y, 23.5, y), GRAY, 1.2);
        }
    }

    static void standardFileView(Graphics2D g) {
        Color blue = new Color(0x040484);
        fill(g, appleShape(), blue);
        appleLeaf(g, blue, blue);
        text(g, "?", 12.5, 12, 13, 0, new Color(0xFAFA04), 2.6);
    }

    static void text(Graphics2D g) {
        drawPage(g, 6, 2.5, 20, 27, WHITE, DARK_GRAY);
        double[] ends = {21, 23, 18, 22};
        for (int i = 0; i < ends.length; i++) {
            double y = 12 + i * 4.2;
            line(g, seg(10, y, ends[i], y), DARK_GRAY, 1.6);
        }
    }

    static void viewFile(Graphics2D g) {
        Color lens = new Color(0xDFDFBF);
        for (double x : new double[]{3, 17}) {
            Shape glass = oval(x, 15, 11, 11);
            fill(g, glass, lens);
            fill(g, oval(x + 2, 17, 5, 4), CREAM);
            line(g, glass, BLACK, 2.2);
        }
        Path2D frame = new Path2D.Double();
        frame.moveTo(14, 19.5); frame.quadTo(15.5, 17.5, 17, 19.5);
        frame.moveTo(3.3, 18.5); frame.lineTo(1.5, 12.5); frame.quadTo(3, 9.5, 5.5, 11);
        frame.moveTo(27.8, 18.5); frame.lineTo(26, 12.5); frame.quadTo(27.5, 9, 30.5, 10.5);
        line(g, frame, BLACK, 2);
    }

    static void wordProcessor(Graphics2D g) {
        drawPage(g, 3, 2, 20, 26, WHITE, GRAY);
        for (int i = 0; i < 4; i++) {
            double y = 10 + i * 4;
            line(g, seg(6.5, y, i % 2 == 0 ? 17 : 14, y), TEAL, 1.6);
        }
        // Pencil, drawn along its length and then rotated into place.
        AffineTransform t = new AffineTransform();
        t.translate(13, 29.5);
        t.rotate(-Math.PI / 4.2);
        Path2D body = poly(5, -2.4, 22, -2.4, 22, 2.4, 5, 2.4);
        Path2D tip = poly(0, 0, 5, -2.4, 5, 2.4);
        Shape eraser = rect(22, -2.4, 3, 4.8);
        fill(g, t.createTransformedShape(body), new Color(0xDF9F3F));
        fill(g, t.createTransformedShape(rect(5, -2.4, 17, 1.4)), new Color(0xFFCF6F));
        fill(g, t.createTransformedShape(tip), new Color(0xF5DEB3));
        fill(g, t.createTransformedShape(poly(0, 0, 1.8, -0.9, 1.8, 0.9)), new Color(0x5F3F3F));
        fill(g, t.createTransformedShape(eraser), new Color(0x9F7F3F));
        line(g, t.createTransformedShape(poly(0, 0, 5, -2.4, 25, -2.4, 25, 2.4, 5, 2.4)), new Color(0x5F3F3F), 1.1);
    }
}
