package br.com.wildmc.platform.entity;

import static org.junit.Assert.*;

import org.junit.Test;

public class TextHitboxTest {
  @Test
  public void everyRankingAndSelectorRowIsIndividuallyClickableAtItsRenderedHeight() {
    for (boolean marker : new boolean[] {true, false}) {
      int count = marker ? 12 : 5;
      double spacing = marker ? 0.25 : 0.3;
      for (int row = 0; row < count; row++) {
        double baseline = 68 - row * spacing + TextHitbox.labelHeight(marker, true);
        double eyeY = baseline - 4 * 0.02666667;
        for (int target = 0; target < count; target++) {
          double targetY = 68 - target * spacing + TextHitbox.labelHeight(marker, true);
          double hit = TextHitbox.intersect(0, eyeY, 0, 0, 0, 1, 0, targetY, 3, 120);
          assertEquals("row " + row + " target " + target, row == target, !Double.isNaN(hit));
        }
      }
    }
  }

  @Test
  public void wholeTextWidthWorksFromBothSidesButEmptySpaceAndDistantClicksDoNot() {
    assertFalse(Double.isNaN(TextHitbox.intersect(1, 1.9, 0, 0, 0, 1, 0, 2, 3, 120)));
    assertFalse(Double.isNaN(TextHitbox.intersect(0, 1.9, 6, 0, 0, -1, 0, 2, 3, 120)));
    assertTrue(Double.isNaN(TextHitbox.intersect(3, 1.9, 0, 0, 0, 1, 0, 2, 3, 120)));
    assertTrue(Double.isNaN(TextHitbox.intersect(0, 1.9, -2, 0, 0, 1, 0, 2, 3, 120)));
  }

  @Test
  public void smallArmorStandNamesUseTheClientChildHeightAdjustment() {
    assertEquals(0.99375, TextHitbox.labelHeight(false, true), 0.00001);
    assertEquals(0.5, TextHitbox.labelHeight(true, true), 0.00001);
  }
}
