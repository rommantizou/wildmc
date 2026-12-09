package br.com.wildmc.academy.damage;

import static org.junit.Assert.*;

import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class DamageBlockSelectionTest {
  @Test
  public void exactColumnsKeepHolesAndIncludeWholeBlocksAtNegativeCoordinates() {
    Set<Long> blocks = new LinkedHashSet<>();
    blocks.add(DamageRegion.blockKey(-2, -3));
    blocks.add(DamageRegion.blockKey(-1, -3));
    blocks.add(DamageRegion.blockKey(-2, -2));
    DamageRegion region = new DamageRegion("world", blocks, 60, 80);
    blocks.clear();
    assertTrue(region.contains("world", -1.999, 60, -2.999));
    assertTrue(region.contains("world", -1.001, 80.99, -2.001));
    assertFalse(region.contains("world", -.5, 65, -1.5));
    assertFalse(region.contains("world", -2.5, 65, -2.5));
    assertFalse(region.contains("world", -1.5, 81, -2.5));
    assertFalse(region.contains("other", -1.5, 65, -2.5));
  }

  @Test
  public void savedBlocksRoundTripWithoutFillingGaps() throws Exception {
    Set<Long> blocks =
        new LinkedHashSet<>(
            Arrays.asList(
                DamageRegion.blockKey(0, 0),
                DamageRegion.blockKey(1, 0),
                DamageRegion.blockKey(0, 1)));
    DamageRegion region = new DamageRegion("world", blocks, 0, 255);
    YamlConfiguration saved = new YamlConfiguration();
    saved.set("points", Arrays.asList("obsolete"));
    region.save(saved);
    YamlConfiguration loaded = new YamlConfiguration();
    loaded.loadFromString(saved.saveToString());
    DamageRegion restored = DamageRegion.load(loaded);
    assertNull(loaded.get("points"));
    assertEquals(blocks, restored.blocks);
    assertTrue(restored.contains("world", 1.99, 70, .99));
    assertFalse(restored.contains("world", 1.5, 70, 1.5));
    assertEquals(8, restored.outline(192).size());
    assertEquals(3, restored.outline(3).size());
  }

  @Test(expected = IllegalArgumentException.class)
  public void emptySelectionCannotReplaceArena() {
    new DamageRegion("world", Collections.<Long>emptySet(), 0, 255);
  }

  @Test
  public void savedSelectionIgnoresLegacyHeightAndRemovesItOnSave() {
    DamageRegion region =
        new DamageRegion("world", Collections.singleton(DamageRegion.blockKey(2, 3)), 60, 65);
    YamlConfiguration config = new YamlConfiguration();
    region.save(config);
    config.set("height.min", 60);
    config.set("height.max", 65);
    DamageRegion loaded = DamageRegion.load(config);
    assertTrue(loaded.contains("world", 2.5, 1, 3.5));
    assertTrue(loaded.contains("world", 2.5, 250, 3.5));
    assertFalse(loaded.contains("world", 3.5, 65, 3.5));
    loaded.save(config);
    assertFalse(config.contains("height"));
  }
}
