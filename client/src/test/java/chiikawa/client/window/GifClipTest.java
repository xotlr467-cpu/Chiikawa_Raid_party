package chiikawa.client.window;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.IIOImage;
import javax.imageio.metadata.IIOMetadataNode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GifClipTest {
    static final int RED = 0xffff0000, GREEN = 0xff00ff00, BLUE = 0xff0000ff;

    @Test void composesOffsetsAndRestoresPreviousWithOriginalDelays() throws Exception {
        var clip = GifClip.read(new ByteArrayInputStream(fixture("restoreToPrevious", 5)));
        assertEquals(3, clip.width()); assertEquals(1, clip.height());
        assertEquals(3, clip.frames().size());
        assertArrayEquals(new int[]{RED, RED, RED}, clip.frames().get(0).argb());
        assertArrayEquals(new int[]{RED, GREEN, RED}, clip.frames().get(1).argb());
        assertArrayEquals(new int[]{RED, RED, BLUE}, clip.frames().get(2).argb());
        assertEquals(50, clip.frames().getFirst().delayMs());
    }

    @Test void restoresTransparentBackgroundAndDefaultsZeroDelay() throws Exception {
        var clip = GifClip.read(new ByteArrayInputStream(fixture("restoreToBackgroundColor", 0)));
        assertArrayEquals(new int[]{RED, 0, BLUE}, clip.frames().get(2).argb());
        assertEquals(100, clip.frames().getFirst().delayMs());
    }

    @Test void noneDisposalRetainsCanvas() throws Exception {
        var clip = GifClip.read(new ByteArrayInputStream(fixture("doNotDispose", 5)));
        assertArrayEquals(new int[]{RED, GREEN, BLUE}, clip.frames().get(2).argb());
    }

    @Test void malformedTruncatedAndOversizedFilesAreRejected() throws Exception {
        assertThrows(IOException.class, () -> GifClip.read(new ByteArrayInputStream(new byte[]{1, 2, 3})));
        byte[] valid = fixture("none", 5);
        assertThrows(IOException.class, () -> GifClip.read(new ByteArrayInputStream(java.util.Arrays.copyOf(valid, 12))));
        valid[6] = 1; valid[7] = 8; // logical screen width 2049, rejected before frame allocation
        assertThrows(IOException.class, () -> GifClip.read(new ByteArrayInputStream(valid)));
    }

    static byte[] fixture(String disposal, int delay) throws Exception {
        var output = new ByteArrayOutputStream();
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (var stream = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(stream); writer.prepareWriteSequence(null);
            frame(writer, 3, 1, 0, "doNotDispose", delay);
            frame(writer, 1, 2, 1, disposal, delay);
            frame(writer, 1, 3, 2, "none", delay);
            writer.endWriteSequence();
        } finally { writer.dispose(); }
        return output.toByteArray();
    }

    private static void frame(javax.imageio.ImageWriter writer, int width, int color, int x,
                              String disposal, int delay) throws Exception {
        byte[] red = {0, (byte)255, 0, 0}, green = {0, 0, (byte)255, 0}, blue = {0, 0, 0, (byte)255};
        var palette = new IndexColorModel(8, 4, red, green, blue, 0);
        var image = new BufferedImage(width, 1, BufferedImage.TYPE_BYTE_INDEXED, palette);
        for (int i = 0; i < width; i++) image.getRaster().setSample(i, 0, 0, color);
        var metadata = writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(image), null);
        var root = (IIOMetadataNode) metadata.getAsTree("javax_imageio_gif_image_1.0");
        var oldTable = root.getElementsByTagName("LocalColorTable").item(0);
        if (oldTable != null) root.removeChild(oldTable);
        var table = new IIOMetadataNode("LocalColorTable");
        table.setAttribute("sizeOfLocalColorTable", "4"); table.setAttribute("sortFlag", "FALSE");
        for (int i = 0; i < 4; i++) {
            var entry = new IIOMetadataNode("ColorTableEntry");
            entry.setAttribute("index", String.valueOf(i));
            entry.setAttribute("red", String.valueOf(Byte.toUnsignedInt(red[i])));
            entry.setAttribute("green", String.valueOf(Byte.toUnsignedInt(green[i])));
            entry.setAttribute("blue", String.valueOf(Byte.toUnsignedInt(blue[i])));
            table.appendChild(entry);
        }
        root.appendChild(table);
        var descriptor = (IIOMetadataNode) root.getElementsByTagName("ImageDescriptor").item(0);
        descriptor.setAttribute("imageLeftPosition", String.valueOf(x));
        var control = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
        control.setAttribute("disposalMethod", disposal); control.setAttribute("delayTime", String.valueOf(delay));
        control.setAttribute("transparentColorFlag", "TRUE"); control.setAttribute("transparentColorIndex", "0");
        metadata.setFromTree("javax_imageio_gif_image_1.0", root);
        writer.writeToSequence(new IIOImage(image, null, metadata), null);
    }
}
