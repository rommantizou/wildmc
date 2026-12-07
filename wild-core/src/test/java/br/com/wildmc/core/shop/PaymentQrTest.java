package br.com.wildmc.core.shop;

import static org.junit.Assert.*;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class PaymentQrTest {
  @Test
  public void missingOrInvalidIconKeepsPlainQr() throws Exception {
    String code = "wildmc-payment-test";
    BufferedImage plain = PaymentQr.render(code);
    java.io.File file = java.io.File.createTempFile("wild-icon", ".png");
    try {
      assertArrayEquals(
          plain.getRGB(0, 0, 128, 128, null, 0, 128),
          PaymentQr.render(code, file).getRGB(0, 0, 128, 128, null, 0, 128));
      assertArrayEquals(
          plain.getRGB(0, 0, 128, 128, null, 0, 128),
          PaymentQr.render(
                  code,
                  new java.io.File(
                      file.getParentFile(), "absent-" + java.util.UUID.randomUUID() + ".png"))
              .getRGB(0, 0, 128, 128, null, 0, 128));
    } finally {
      file.delete();
    }
  }

  @Test
  public void centerLogoPreservesReadableQr() throws Exception {
    String code =
        "00020101021226860014br.gov.bcb.pix2564pix.example.com/qr/v2/1234567890123456789012345678901234567890520400005303986540514.995802BR5910WILDMC6009SAO"
            + " PAULO62070503***6304ABCD";
    BufferedImage icon = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
    java.awt.Graphics2D graphics = icon.createGraphics();
    graphics.setColor(java.awt.Color.RED);
    graphics.fillRect(0, 0, 64, 64);
    graphics.dispose();
    java.io.File file = java.io.File.createTempFile("wild-icon", ".png");
    try {
      javax.imageio.ImageIO.write(icon, "png", file);
      BufferedImage qr = PaymentQr.render(code, file);
      assertEquals(0xff0000, qr.getRGB(64, 64) & 0xffffff);
      int[] pixels = qr.getRGB(0, 0, 128, 128, null, 0, 128);
      assertEquals(
          code,
          new MultiFormatReader()
              .decode(
                  new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(128, 128, pixels))),
                  java.util.Collections.singletonMap(DecodeHintType.PURE_BARCODE, Boolean.TRUE))
              .getText());
    } finally {
      file.delete();
    }
  }

  @Test
  public void mapQrDecodesWithoutLosingPaymentData() throws Exception {
    String code =
        "00020101021226860014br.gov.bcb.pix2564pix.example.com/qr/v2/1234567890123456789012345678901234567890520400005303986540514.995802BR5910WILDMC6009SAO"
            + " PAULO62070503***6304ABCD";
    BufferedImage image = PaymentQr.render(code);
    assertEquals(128, image.getWidth());
    assertEquals(128, image.getHeight());
    int[] pixels = image.getRGB(0, 0, 128, 128, null, 0, 128);
    BinaryBitmap bitmap =
        new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(128, 128, pixels)));
    assertEquals(code, new MultiFormatReader().decode(bitmap).getText());
  }
}
