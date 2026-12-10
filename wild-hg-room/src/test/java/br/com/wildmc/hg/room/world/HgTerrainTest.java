package br.com.wildmc.hg.room.world;

import static org.junit.Assert.*;

import java.util.*;
import org.bukkit.block.Biome;
import org.junit.Test;

public class HgTerrainTest {
  @Test
  public void terrainStaysBelowWaitingStructureAndContainsAllFourBiomes() {
    HgTerrain terrain = new HgTerrain(8472391L);
    Set<Biome> biomes = new HashSet<>();
    int lowest = 256, highest = 0, ravines = 0, caves = 0;
    for (int x = -512; x <= 512; x += 16)
      for (int z = -512; z <= 512; z += 16) {
        int y = terrain.surface(x, z);
        assertTrue(y >= 54 && y <= 100);
        assertTrue("Encostas devem variar no máximo dois blocos por passo",
            Math.abs(y - terrain.surface(x + 1, z)) <= 2
                && Math.abs(y - terrain.surface(x, z + 1)) <= 2);
        lowest = Math.min(lowest, y);
        highest = Math.max(highest, y);
        if (terrain.ravineFloor(x, z, y) < y - 10) ravines++;
        for (int h = 6; h < y - 4; h += 3)
          if (terrain.cave(x, h, z, y)) caves++;
        biomes.add(terrain.biome(x, z));
      }
    assertTrue(
        biomes.containsAll(Arrays.asList(Biome.DESERT, Biome.TAIGA, Biome.FOREST, Biome.JUNGLE)));
    assertTrue("Relevo deve manter colinas", highest > 78);
    assertTrue("Relevo deve variar sem montanhas gigantes", highest - lowest >= 16);
    assertTrue("Ravinas profundas devem existir", ravines > 10);
    assertTrue("Cavernas devem ser frequentes", caves > 1000);
  }

  @Test
  public void sameSeedReproducesTerrainAndDifferentSeedsChangeIt() {
    HgTerrain a = new HgTerrain(1234), b = new HgTerrain(1234), c = new HgTerrain(5678);
    boolean differs = false;
    for (int x = -256; x <= 256; x += 13) {
      assertEquals(a.surface(x, 37), b.surface(x, 37));
      assertEquals(a.biome(x, 37), b.biome(x, 37));
      assertEquals(a.ravineFloor(x, 37, a.surface(x, 37)), b.ravineFloor(x, 37, b.surface(x, 37)));
      assertEquals(a.cave(x, 30, 37, a.surface(x, 37)), b.cave(x, 30, 37, b.surface(x, 37)));
      differs |= a.surface(x, 37) != c.surface(x, 37);
    }
    assertTrue(differs);
  }

  @Test
  public void centralSpawnsAndWaitingStructureRemainClear() {
    HgTerrain terrain = new HgTerrain(8472391L, 160);
    for (int x = -32; x <= 32; x += 4)
      for (int z = -32; z <= 32; z += 4) {
        int y = terrain.surface(x, z);
        assertTrue(y >= 65 && y <= 75);
        assertTrue(terrain.ravineFloor(x, z, y) > y);
      }
    for (int x = -512; x <= 512; x += 17)
      for (int z = -512; z <= 512; z += 17)
        assertTrue(terrain.surface(x, z) <= 124);
    assertFalse(terrain.cave(90, 0, 90, 80));
    assertFalse(terrain.cave(90, 79, 90, 80));
  }

  @Test
  public void generatedChunksContainBedrockAndActualUndergroundAir() {
    org.bukkit.World world = (org.bukkit.World) java.lang.reflect.Proxy.newProxyInstance(
        getClass().getClassLoader(), new Class<?>[] {org.bukkit.World.class},
        (proxy, method, args) -> method.getName().equals("getMaxHeight") ? 256 : null);
    org.bukkit.generator.ChunkGenerator.BiomeGrid grid =
        new org.bukkit.generator.ChunkGenerator.BiomeGrid() {
          public Biome getBiome(int x, int z) { return Biome.FOREST; }
          public void setBiome(int x, int z, Biome biome) {}
        };
    HgTerrain terrain = new HgTerrain(8472391L);
    byte[][] sections = terrain.generateBlockSections(world, new Random(12), 8, 8, grid);
    int air = 0;
    for (int x = 0; x < 16; x++)
      for (int z = 0; z < 16; z++) {
        assertEquals(7, sections[0][(z << 4) | x]);
        for (int y = 6; y < 45; y++)
          if (sections[y >> 4][((y & 15) << 8) | (z << 4) | x] == 0) air++;
      }
    assertTrue("Chunks devem conter cavernas escavadas", air > 100);
  }
}
