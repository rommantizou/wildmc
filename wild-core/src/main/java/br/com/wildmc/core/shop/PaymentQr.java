package br.com.wildmc.core.shop;

import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

public final class PaymentQr {
  private PaymentQr() {}

  public static BufferedImage render(String code) throws WriterException {
    return renderCode(code, false);
  }

  public static BufferedImage render(String code, File iconFile) throws WriterException {
    if (iconFile == null || !iconFile.isFile()) return render(code);
    try {
      BufferedImage icon = ImageIO.read(iconFile);
      if (icon == null || icon.getWidth() != 64 || icon.getHeight() != 64) return render(code);
      for (int size : new int[] {16, 12, 8}) {
        BufferedImage image = renderCode(code, true);
        Graphics2D graphics = image.createGraphics();
        try {
          int start = (128 - size) / 2;
          graphics.setRenderingHint(
              RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
          graphics.drawImage(icon, start, start, size, size, null);
        } finally {
          graphics.dispose();
        }
        int[] pixels = image.getRGB(0, 0, 128, 128, null, 0, 128);
        BinaryBitmap bitmap =
            new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(128, 128, pixels)));
        try {
          if (code.equals(
              new MultiFormatReader()
                  .decode(
                      bitmap, Collections.singletonMap(DecodeHintType.PURE_BARCODE, Boolean.TRUE))
                  .getText())) return image;
        } catch (ReaderException ignored) {
        }
      }
    } catch (Exception ignored) {
    }
    return render(code);
  }

  private static BufferedImage renderCode(String code, boolean withLogo) throws WriterException {
    Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
    hints.put(EncodeHintType.MARGIN, 4);
    if (withLogo) hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
    BitMatrix matrix = new MultiFormatWriter().encode(code, BarcodeFormat.QR_CODE, 128, 128, hints);
    if (matrix.getWidth() != 128 || matrix.getHeight() != 128)
      throw new WriterException("QR Code grande demais para o mapa");
    BufferedImage image = new BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < 128; y++)
      for (int x = 0; x < 128; x++) image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xffffff);
    return image;
  }
}
