package br.com.wildmc.academy.damage;

import static org.junit.Assert.*;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;

public class DamageTrainingTest {
  @Test
  public void regionIncludesBothSelectedBlocksAndRejectsOtherWorlds() {
    DamageRegion region = new DamageRegion("world", 5, 9, 7, -3, 2, -4);
    assertTrue(region.contains("world", -3, 2, -4));
    assertTrue(region.contains("world", 5.99, 9.99, 7.99));
    assertFalse(region.contains("world", 6, 9, 7));
    assertFalse(region.contains("other", 0, 5, 0));
  }

  @Test
  public void settingsUseTicksAndHealthPointsInsteadOfHearts() {
    YamlConfiguration row = new YamlConfiguration();
    row.set("frequency", 0.1);
    row.set("level", 5);
    DamageSettings settings = new DamageSettings(row);
    assertEquals(2, settings.interval);
    assertEquals(9, settings.damage(), 0.0001);
    row.set("frequency", Double.NaN);
    row.set("level", 90);
    settings = new DamageSettings(row);
    assertEquals(10, settings.interval);
    assertEquals(5, settings.level);
  }

  @Test
  public void mushroomKitHasEightSoupsAndTheThreeRecraftIngredients() {
    ItemStack[] items = DamageKit.contents(new DamageSettings(new YamlConfiguration()));
    assertNull(items[0]);
    for (int i = 1; i < 9; i++) assertEquals(Material.MUSHROOM_SOUP, items[i].getType());
    assertEquals(Material.BOWL, items[13].getType());
    assertEquals(Material.RED_MUSHROOM, items[14].getType());
    assertEquals(Material.BROWN_MUSHROOM, items[15].getType());
    assertNull(items[9]);
  }

  @Test
  public void fullCocoaKitUsesCocoaDataThreeAndDoesNotOverwriteSoups() {
    YamlConfiguration row = new YamlConfiguration();
    row.set("cocoa", true);
    row.set("full", true);
    ItemStack[] items = DamageKit.contents(new DamageSettings(row));
    for (int i = 9; i < 36; i++) {
      assertNotNull(items[i]);
      if (items[i].getType() != Material.BOWL) {
        assertEquals(Material.INK_SACK, items[i].getType());
        assertEquals(3, items[i].getDurability());
      }
    }
    assertEquals(Material.MUSHROOM_SOUP, items[8].getType());
  }

  @Test
  public void armorOptionControlsAllFourPieces() {
    for (ItemStack item : DamageKit.armor(false)) assertNull(item);
    for (ItemStack item : DamageKit.armor(true)) assertNotNull(item);
  }
}
