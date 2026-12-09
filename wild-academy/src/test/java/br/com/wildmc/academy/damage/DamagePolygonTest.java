package br.com.wildmc.academy.damage;

import static org.junit.Assert.*;

import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class DamagePolygonTest {
  private DamageRegion polygon(double... coords) {
    List<DamageRegion.Point> points = new ArrayList<>();
    for (int i = 0; i < coords.length; i += 2)
      points.add(new DamageRegion.Point(coords[i], coords[i + 1]));
    return new DamageRegion("world", points, 0, 255);
  }

  @Test
  public void lShapeDoesNotFillItsRecessAndKeepsWholeBorderBlocks() {
    DamageRegion region = polygon(.5, .5, 6.5, .5, 6.5, 2.5, 2.5, 2.5, 2.5, 6.5, .5, 6.5);
    assertTrue(region.contains("world", 6.99, 65, 1));
    assertTrue(region.contains("world", 1, 180, 5));
    assertTrue(region.contains("world", 2.99, 66, 3));
    assertFalse(region.contains("world", 3, 65, 3));
    assertFalse(region.contains("world", 5, 65, 5));
    assertFalse(region.contains("other", 1, 65, 1));
  }

  @Test
  public void uShapePreservesTheGapAndWorksInBothDirections() {
    DamageRegion region =
        polygon(.5, .5, 6.5, .5, 6.5, 6.5, 4.5, 6.5, 4.5, 2.5, 2.5, 2.5, 2.5, 6.5, .5, 6.5);
    List<DamageRegion.Point> backwards = new ArrayList<>(region.points);
    Collections.reverse(backwards);
    DamageRegion reversed = new DamageRegion("world", backwards, 0, 255);
    for (DamageRegion candidate : Arrays.asList(region, reversed)) {
      assertTrue(candidate.contains("world", 1, 64, 5));
      assertTrue(candidate.contains("world", 5, 68, 5));
      assertTrue(candidate.contains("world", 3, 65, 1));
      assertFalse(candidate.contains("world", 3, 65, 5));
    }
  }

  @Test(expected = IllegalArgumentException.class)
  public void crossingEdgesAreRejected() {
    polygon(0, 0, 6, 6, 0, 6, 6, 0);
  }

  @Test(expected = IllegalArgumentException.class)
  public void lineWithNoAreaIsRejected() {
    polygon(0, 0, 1, 0, 2, 0);
  }

  @Test
  public void savedPolygonUsesWholeVerticalColumn() throws Exception {
    DamageRegion region = polygon(-5.5, -5.5, 2.5, -5.5, 2.5, 2.5, -5.5, 2.5);
    region = new DamageRegion("world", region.points, 60, 70);
    YamlConfiguration saved = new YamlConfiguration();
    region.save(saved.createSection("arena"));
    YamlConfiguration loaded = new YamlConfiguration();
    loaded.loadFromString(saved.saveToString());
    DamageRegion restored = DamageRegion.load(loaded.getConfigurationSection("arena"));
    assertTrue(restored.contains("world", -5.99, 70.99, -5.99));
    assertTrue(restored.contains("world", 0, 250, 0));
    assertTrue(restored.contains("world", 0, 1, 0));
    assertFalse(loaded.contains("arena.height"));
  }

  @Test
  public void oldRectangleNoLongerRestrictsPlayersToOneBlockOfHeight() {
    YamlConfiguration old = new YamlConfiguration();
    old.set("world", "world");
    old.set("min.x", 10);
    old.set("max.x", 14);
    old.set("min.z", 10);
    old.set("max.z", 14);
    old.set("min.y", 64);
    old.set("max.y", 64);
    DamageRegion migrated = DamageRegion.load(old);
    assertTrue(migrated.contains("world", 14.99, 67, 14.99));
    assertFalse(migrated.contains("world", 15, 65, 14));
  }
}
