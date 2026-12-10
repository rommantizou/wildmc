package br.com.wildmc.hg.room.world;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.material.CocoaPlant;
import org.bukkit.util.noise.SimplexOctaveGenerator;

public final class HgTerrain extends ChunkGenerator {
  private final long seed;
  private final SimplexOctaveGenerator elevation;
  private final SimplexOctaveGenerator regions;
  private final SimplexOctaveGenerator mountains, caves, tunnels, ravines;
  private final int ceiling;

  public HgTerrain(long seed) {
    this(seed, 180);
  }

  public HgTerrain(long seed, int waitingBaseY) {
    this.seed = seed;
    ceiling = Math.min(100, waitingBaseY - 36);
    if (ceiling < 84) throw new IllegalArgumentException("Espera muito baixa para o terreno HG");
    elevation = new SimplexOctaveGenerator(seed, 3);
    elevation.setScale(1.0 / 140);
    regions = new SimplexOctaveGenerator(seed ^ 0x5f3759dfL, 3);
    regions.setScale(1.0 / 240);
    mountains = noise(seed ^ 0x61738aL, 2, 260);
    caves = noise(seed ^ 0x1cafeL, 2, 38);
    tunnels = noise(seed ^ 0x35ab92L, 2, 30);
    ravines = noise(seed ^ 0x78de19L, 2, 140);
  }

  private static SimplexOctaveGenerator noise(long seed, int octaves, double scale) {
    SimplexOctaveGenerator noise = new SimplexOctaveGenerator(seed, octaves);
    noise.setScale(1.0 / scale);
    return noise;
  }

  public int surface(int x, int z) {
    double hills = (mountains.noise(x, z, .5, .5, true) + 1) / 2;
    double height = 64 + elevation.noise(x, z, .5, .5, true) * 8 + hills * hills * 28;
    // Leave a gentle central area for the initial circle of players.
    double blend = Math.min(1, Math.max(0, (Math.hypot(x, z) - 36) / 80));
    blend = blend * blend * (3 - 2 * blend);
    return Math.max(54, Math.min(ceiling, (int) Math.round(68 + (height - 68) * blend)));
  }

  boolean cave(int x, int y, int z, int surface) {
    if (y <= 5 || y >= surface - 4) return false;
    double first = caves.noise(x, y * 1.25, z, .5, .5, true);
    double second = tunnels.noise(x, y, z, .5, .5, true);
    return Math.abs(first) < .13 && Math.abs(second) < .19
        || y < surface - 10 && first > .55;
  }

  int ravineFloor(int x, int z, int surface) {
    if (Math.hypot(x, z) < 52 || surface <= 64) return surface + 1;
    double line = Math.abs(ravines.noise(x, z, .5, .5, true));
    double segment = regions.noise(x + 2900, z - 3100, .5, .5, true);
    if (line >= .026 || segment < .10) return surface + 1;
    double depth = (1 - line / .026) * (26 + Math.max(0, segment) * 30);
    return Math.max(12, surface - (int) depth);
  }

  public Biome biome(int x, int z) {
    double climate = regions.noise(x, z, .5, .5, true);
    if (climate < -.15) return Biome.DESERT;
    if (climate > .18) return Biome.TAIGA;
    double wet = regions.noise(x + 700, z - 900, .5, .5, true);
    return wet > .12 ? Biome.JUNGLE : Biome.FOREST;
  }

  @Override
  public byte[][] generateBlockSections(
      World world, Random random, int cx, int cz, BiomeGrid biomes) {
    byte[][] sections = new byte[world.getMaxHeight() / 16][];
    for (int x = 0; x < 16; x++)
      for (int z = 0; z < 16; z++) {
        int wx = cx * 16 + x, wz = cz * 16 + z, y = surface(wx, wz);
        Biome biome = biome(wx, wz);
        biomes.setBiome(x, z, biome);
        int ravineFloor = ravineFloor(wx, wz, y);
        for (int h = 0; h <= y; h++) {
          int block = h == 0 ? 7 : h < y - 3 ? 1
              : biome == Biome.DESERT ? (h < y - 1 ? 24 : 12) : h == y ? 2 : 3;
          if (h >= ravineFloor || cave(wx, h, wz, y)) continue;
          if (h > 4 && h < y - 5 && block == 1) {
            int ore = random.nextInt(180);
            if (ore == 0) block = 15;
            else if (ore < 3) block = 16;
          }
          put(sections, x, h, z, block);
        }
        for (int h = y + 1; h <= 61; h++) put(sections, x, h, z, 9);
      }
    return sections;
  }

  private static void put(byte[][] sections, int x, int y, int z, int id) {
    int section = y >> 4;
    if (sections[section] == null) sections[section] = new byte[4096];
    sections[section][((y & 15) << 8) | (z << 4) | x] = (byte) id;
  }

  @Override
  public List<BlockPopulator> getDefaultPopulators(World world) {
    return Collections.singletonList(new Resources());
  }

  @Override
  public Location getFixedSpawnLocation(World world, Random random) {
    return new Location(world, .5, surface(0, 0) + 1, .5);
  }

  private final class Resources extends BlockPopulator {
    @Override
    public void populate(World world, Random ignored, Chunk chunk) {
      Random random =
          new Random(seed ^ chunk.getX() * 341873128712L ^ chunk.getZ() * 132897987541L);
      int ox = chunk.getX() * 16, oz = chunk.getZ() * 16;
      boolean lavaPool =
          new Random(seed ^ chunk.getX() * 813361L ^ chunk.getZ() * 984793L).nextInt(55) == 0;
      for (int i = 0; i < 3; i++) {
        int x = ox + 5 + random.nextInt(6), z = oz + 5 + random.nextInt(6), y = surface(x, z) + 1;
        Biome biome = biome(x, z);
        if (y <= 62 || !world.getBlockAt(x, y - 1, z).getType().isSolid()
            || reserved(lavaPool, x, z, ox, oz)
            || world.getBlockAt(x, y, z).getType() != Material.AIR) continue;
        if (biome == Biome.DESERT) {
          if (clearSides(world, x, y, z))
            for (int h = 0; h < 2 + random.nextInt(2); h++)
              world.getBlockAt(x, y + h, z).setType(Material.CACTUS, false);
        } else {
          world.generateTree(new Location(world, x, y, z),
              biome == Biome.TAIGA ? TreeType.REDWOOD
                  : biome == Biome.JUNGLE ? TreeType.SMALL_JUNGLE : TreeType.TREE);
        }
      }
      for (int i = 0; i < 12; i++) {
        int x = ox + 2 + random.nextInt(12), z = oz + 2 + random.nextInt(12), y = surface(x, z) + 1;
        Biome biome = biome(x, z);
        if (y <= 62 || !world.getBlockAt(x, y - 1, z).getType().isSolid()
            || reserved(lavaPool, x, z, ox, oz)
            || biome == Biome.DESERT
            || world.getBlockAt(x, y, z).getType() != Material.AIR) continue;
        world.getBlockAt(x, y - 1, z).setTypeIdAndData(Material.DIRT.getId(), (byte) 2, false);
        world
            .getBlockAt(x, y, z)
            .setType(i % 2 == 0 ? Material.RED_MUSHROOM : Material.BROWN_MUSHROOM, false);
      }
      for (int i = 0; i < 2; i++) {
        int x = ox + 3 + random.nextInt(9), z = oz + 3 + random.nextInt(10), y = surface(x, z) + 1;
        Biome biome = biome(x, z);
        if (y <= 62 || !world.getBlockAt(x, y - 1, z).getType().isSolid()
            || reserved(lavaPool, x, z, ox, oz)
            || world.getBlockAt(x, y + 1, z).getType() != Material.AIR
            || world.getBlockAt(x, y + 2, z).getType() != Material.AIR
            || world.getBlockAt(x, y + 3, z).getType() != Material.AIR
            || biome == Biome.DESERT
            || world.getBlockAt(x, y, z).getType() != Material.AIR
            || world.getBlockAt(x + 1, y + 1, z).getType() != Material.AIR) continue;
        for (int h = 0; h < 3; h++)
          world.getBlockAt(x, y + h, z).setTypeIdAndData(Material.LOG.getId(), (byte) 3, false);
        world.getBlockAt(x, y + 3, z).setTypeIdAndData(Material.LEAVES.getId(), (byte) 7, false);
        CocoaPlant cocoa = new CocoaPlant(CocoaPlant.CocoaPlantSize.LARGE, BlockFace.EAST);
        if (cocoa.getAttachedFace() != BlockFace.WEST) cocoa.setFacingDirection(BlockFace.WEST);
        world
            .getBlockAt(x + 1, y + 1, z)
            .setTypeIdAndData(Material.COCOA.getId(), cocoa.getData(), false);
      }
      int x = ox + 8, z = oz + 8, y = surface(x, z);
      if (lavaPool && y > 63) {
        for (int dx = -3; dx <= 3; dx++)
          for (int dz = -3; dz <= 3; dz++)
            if (dx * dx + dz * dz <= 10) {
              world.getBlockAt(x + dx, y - 1, z + dz).setType(Material.STONE, false);
              world
                  .getBlockAt(x + dx, y, z + dz)
                  .setType(
                      dx * dx + dz * dz <= 5 ? Material.STATIONARY_LAVA : Material.STONE, false);
              for (int dy = 1; dy <= 4; dy++)
                world.getBlockAt(x + dx, y + dy, z + dz).setType(Material.AIR, false);
            }
      } else if (random.nextInt(4) == 0
          && y > 62
          && biome(x, z) != Biome.DESERT
          && world.getBlockAt(x, y + 1, z).getType() == Material.AIR) {
        EntityType[] animals = {
          EntityType.COW, EntityType.PIG, EntityType.SHEEP, EntityType.CHICKEN
        };
        EntityType type = animals[random.nextInt(animals.length)];
        for (int i = 0; i < 2; i++)
          world.spawnEntity(new Location(world, x + .5 + i, y + 1, z + .5), type);
      }
    }

    private boolean reserved(boolean lava, int x, int z, int ox, int oz) {
      return lava && Math.abs(x - ox - 8) <= 4 && Math.abs(z - oz - 8) <= 4;
    }

    private boolean clearSides(World world, int x, int y, int z) {
      return world.getBlockAt(x - 1, y, z).getType() == Material.AIR
          && world.getBlockAt(x + 1, y, z).getType() == Material.AIR
          && world.getBlockAt(x, y, z - 1).getType() == Material.AIR
          && world.getBlockAt(x, y, z + 1).getType() == Material.AIR;
    }
  }
}
