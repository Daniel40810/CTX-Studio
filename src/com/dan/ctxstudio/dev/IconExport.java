package com.dan.ctxstudio.dev;

import com.dan.ctxstudio.icons.AppIcon;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Schreibt das Programmsymbol ({@link AppIcon}) als Windows-ICO für jpackage – und als PNG (256) zum Ansehen.
 * Aufruf: {@code java -Djava.awt.headless=true -cp CTX_Studio.jar com.dan.ctxstudio.dev.IconExport <Ordner> [<Name>]}
 * (tools\abbild.cmd ruft das vor jpackage auf). Die ICO enthält alle {@link AppIcon#SIZES}: bis 128 als
 * 32-Bit-Bitmap mit Alpha (versteht jedes Windows), 256 als PNG (Windows ab Vista).
 */
public final class IconExport {

    private IconExport() { }

    public static void main(String[] args) throws IOException {
        File dir = new File(args.length > 0 ? args[0] : ".");
        String name = args.length > 1 ? args[1] : "CTX_Studio";
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ordner nicht anlegbar: " + dir);
        File ico = new File(dir, name + ".ico");
        writeIco(ico, AppIcon.SIZES);
        ImageIO.write(AppIcon.INSTANCE.toImage(256), "png", new File(dir, name + ".png"));
        System.out.println("Symbol geschrieben: " + ico.getAbsolutePath() + " (" + ico.length() + " Bytes, "
                + AppIcon.SIZES.length + " Groessen)");
    }

    public static void writeIco(File file, int[] sizes) throws IOException {
        List<byte[]> data = new ArrayList<>();
        for (int s : sizes) data.add(s >= 256 ? png(AppIcon.INSTANCE.toImage(s)) : dib(AppIcon.INSTANCE.toImage(s)));
        int n = sizes.length;
        ByteBuffer head = ByteBuffer.allocate(6 + 16 * n).order(ByteOrder.LITTLE_ENDIAN);
        head.putShort((short) 0).putShort((short) 1).putShort((short) n);   // ICONDIR: reserviert, Typ 1 = Icon, Anzahl
        int offset = 6 + 16 * n;
        for (int i = 0; i < n; i++) {
            int s = sizes[i];
            head.put((byte) (s >= 256 ? 0 : s)).put((byte) (s >= 256 ? 0 : s));   // 0 steht für 256
            head.put((byte) 0).put((byte) 0);                                     // Farben, reserviert
            head.putShort((short) 1).putShort((short) 32);                        // Ebenen, Bit je Pixel
            head.putInt(data.get(i).length).putInt(offset);
            offset += data.get(i).length;
        }
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(head.array());
            for (byte[] b : data) out.write(b);
        }
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bo);
        return bo.toByteArray();
    }

    /** 32-Bit-DIB wie in ICO-Dateien: BITMAPINFOHEADER (doppelte Höhe), BGRA von unten nach oben, AND-Maske. */
    private static byte[] dib(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int maskRow = ((w + 31) / 32) * 4;
        ByteBuffer b = ByteBuffer.allocate(40 + w * h * 4 + maskRow * h).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(40).putInt(w).putInt(h * 2).putShort((short) 1).putShort((short) 32)
         .putInt(0).putInt(w * h * 4 + maskRow * h).putInt(0).putInt(0).putInt(0).putInt(0);
        for (int y = h - 1; y >= 0; y--) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                b.put((byte) argb).put((byte) (argb >> 8)).put((byte) (argb >> 16)).put((byte) (argb >>> 24));
            }
        }
        for (int y = h - 1; y >= 0; y--) {            // Maske: 1 = durchsichtig (für alte Darstellung ohne Alpha)
            byte[] row = new byte[maskRow];
            for (int x = 0; x < w; x++) {
                if ((img.getRGB(x, y) >>> 24) == 0) row[x >> 3] |= (byte) (0x80 >> (x & 7));
            }
            b.put(row);
        }
        return b.array();
    }
}
