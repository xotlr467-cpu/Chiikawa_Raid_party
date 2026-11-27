package chiikawa.client.window;

import java.awt.AlphaComposite;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.metadata.IIOMetadata;
import org.w3c.dom.Node;

/** Static, fully composed frames. No mutable animation is shared between portraits. */
record GifClip(int width, int height, List<Frame> frames) {
    record Frame(int[] argb, int delayMs) {}

    GifClip { frames = List.copyOf(frames); }

    static GifClip read(InputStream input) throws IOException {
        try (var stream = ImageIO.createImageInputStream(input)) {
            if (stream == null) throw new IOException("No GIF stream");
            var readers = ImageIO.getImageReadersByFormatName("gif");
            if (!readers.hasNext()) throw new IOException("No GIF reader");
            var reader = readers.next();
            try {
                reader.setInput(stream);
                Node logical = child(reader.getStreamMetadata().getAsTree("javax_imageio_gif_stream_1.0"), "LogicalScreenDescriptor");
                int width = number(logical, "logicalScreenWidth"), height = number(logical, "logicalScreenHeight");
                int count = reader.getNumImages(true);
                if (width < 1 || height < 1 || width > 1024 || height > 1024 || count < 1 || count > 500
                        || (long) width * height * count > 32_000_000) throw new IOException("GIF too large");
                var canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                var frames = new ArrayList<Frame>();
                int totalMs = 0;
                int background = background(reader.getStreamMetadata());
                for (int i = 0; i < count; i++) {
                    Node metadata = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                    Node descriptor = child(metadata, "ImageDescriptor");
                    Node control = child(metadata, "GraphicControlExtension");
                    int x = number(descriptor, "imageLeftPosition"), y = number(descriptor, "imageTopPosition");
                    int w = number(descriptor, "imageWidth"), h = number(descriptor, "imageHeight");
                    if (w < 1 || h < 1 || x + w > width || y + h > height) throw new IOException("Invalid GIF frame bounds");
                    int delay = control == null ? 100 : number(control, "delayTime") * 10;
                    if (delay == 0) delay = 100;
                    totalMs += delay;
                    if (totalMs > 60_000) throw new IOException("GIF too long");
                    String disposal = attribute(control, "disposalMethod", "none");
                    boolean transparent = "TRUE".equals(attribute(control, "transparentColorFlag", "FALSE"));
                    if (i == 0 && !transparent) fill(canvas, 0, 0, width, height, background);
                    int[] before = disposal.equals("restoreToPrevious")
                            ? canvas.getRGB(0, 0, width, height, null, 0, width) : null;
                    var graphics = canvas.createGraphics();
                    try { graphics.drawImage(reader.read(i), x, y, null); }
                    finally { graphics.dispose(); }
                    frames.add(new Frame(canvas.getRGB(0, 0, width, height, null, 0, width), delay));
                    if (disposal.equals("restoreToBackgroundColor")) {
                        fill(canvas, x, y, w, h, transparent ? 0 : background);
                    } else if (before != null) {
                        canvas.setRGB(0, 0, width, height, before, 0, width);
                    }
                }
                return new GifClip(width, height, frames);
            } finally { reader.dispose(); }
        }
    }

    private static void fill(BufferedImage canvas, int x, int y, int w, int h, int argb) {
        var graphics = canvas.createGraphics();
        try {
            graphics.setComposite(AlphaComposite.Src);
            graphics.setColor(new java.awt.Color(argb, true));
            graphics.fillRect(x, y, w, h);
        } finally { graphics.dispose(); }
    }

    private static int background(IIOMetadata metadata) {
        Node table = child(metadata.getAsTree("javax_imageio_gif_stream_1.0"), "GlobalColorTable");
        if (table == null) return 0;
        int index = number(table, "backgroundColorIndex");
        for (Node entry = table.getFirstChild(); entry != null; entry = entry.getNextSibling()) {
            if (number(entry, "index") == index) {
                return 0xff000000 | number(entry, "red") << 16 | number(entry, "green") << 8 | number(entry, "blue");
            }
        }
        return 0;
    }

    private static Node child(Node parent, String name) {
        if (parent == null) return null;
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeName().equals(name)) return node;
        }
        return null;
    }
    private static int number(Node node, String name) {
        return Integer.parseInt(attribute(node, name, "0"));
    }
    private static String attribute(Node node, String name, String fallback) {
        if (node == null || node.getAttributes().getNamedItem(name) == null) return fallback;
        return node.getAttributes().getNamedItem(name).getNodeValue();
    }
}
