package br.com.wildmc.hg.room.world;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public class MapRotationTest {
  @Test
  public void preparedMapsRotateByConfiguredNameAndPreserveOldWorldReferences() {
    MapRotation maps = MapRotation.prepared("hg-arena", Arrays.asList("arena", "floresta"), 0);
    assertTrue(maps.prepared());
    assertEquals("arena", maps.mapName());
    assertEquals("hg-arena-ready-arena", maps.worldName());
    assertTrue(maps.ownsWorld("hg-arena-v3-1"));
    maps.next();
    assertEquals("floresta", maps.mapName());
    maps.next();
    assertEquals("arena", maps.mapName());
  }

  @Test(expected = IllegalArgumentException.class)
  public void preparedMapNamesCannotEscapeLibrary() {
    MapRotation.prepared("hg-arena", Arrays.asList("../world"), 0);
  }

  @Test
  public void mapsHaveUniqueWorldsAndSeedsAndReturnToFirstAfterFullCycle() {
    MapRotation maps = new MapRotation("hg-arena", 93421, 5, 0);
    String first = maps.worldName();
    long seed = maps.seed();
    Set<String> worlds = new HashSet<>();
    Set<Long> seeds = new HashSet<>();
    for (int i = 0; i < 5; i++) {
      assertTrue(worlds.add(maps.worldName()));
      assertTrue(seeds.add(maps.seed()));
      maps.next();
    }
    assertEquals(first, maps.worldName());
    assertEquals(seed, maps.seed());
    assertEquals("hg-arena-v3-1", first);
    assertTrue(maps.ownsWorld("hg-arena-v3-5"));
    assertTrue(maps.ownsWorld("hg-arena"));
    assertTrue(maps.ownsWorld("hg-arena-v2-5"));
    assertFalse(maps.ownsWorld("world"));
    assertFalse(maps.ownsWorld("hg-arena-other"));
    assertFalse(maps.ownsWorld(null));
  }

  @Test
  public void savedIndexReproducesMapAndChangingSeedChangesTerrain() {
    MapRotation a = new MapRotation("arena", 1234, 5, 3);
    MapRotation b = new MapRotation("arena", 1234, 5, 3);
    assertEquals(a.seed(), b.seed());
    assertEquals(a.worldName(), b.worldName());
    assertNotEquals(a.seed(), new MapRotation("arena", 1235, 5, 3).seed());
    assertEquals(1, new MapRotation("arena", 1234, 2, 3).index());
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsPathsOutsideWorldDirectory() {
    new MapRotation("../world", 1, 5, 0);
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsUnboundedMapCount() {
    new MapRotation("arena", 1, 1000, 0);
  }
}
