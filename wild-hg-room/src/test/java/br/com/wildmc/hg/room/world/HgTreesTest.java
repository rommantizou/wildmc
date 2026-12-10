package br.com.wildmc.hg.room.world;

import static org.junit.Assert.*;
import java.lang.reflect.Proxy;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.generator.BlockPopulator;
import org.junit.Test;

public class HgTreesTest {
  @Test
  public void treesUseMinecraftNativeGeneration() {
    HgTerrain terrain = new HgTerrain(8472391L);
    Map<String, Material> placed = new HashMap<>();
    int[] generated = new int[1];
    int[] bounds = new int[2];
    World world = (World) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {World.class},
        (proxy, method, args) -> {
          if (method.getName().equals("getMaxHeight")) return 256;
          if (method.getName().equals("generateTree")) {
            TreeType type = (TreeType) args[1];
            assertTrue(type == TreeType.TREE || type == TreeType.REDWOOD || type == TreeType.SMALL_JUNGLE);
            generated[0]++;
            return true;
          }
          if (method.getName().equals("getBlockAt")) {
            int x = (Integer) args[0], y = (Integer) args[1], z = (Integer) args[2];
            String key = x + "," + y + "," + z;
            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Block.class},
                (block, operation, values) -> {
                  if (operation.getName().equals("getType")) {
                    Material natural = y > terrain.surface(x, z) ? Material.AIR : Material.GRASS;
                    return placed.getOrDefault(key, natural);
                  }
                  if (operation.getName().equals("setType") || operation.getName().equals("setTypeIdAndData")) {
                    assertEquals("Decoração não deve gerar chunks vizinhos", bounds[0], Math.floorDiv(x, 16));
                    assertEquals("Decoração não deve gerar chunks vizinhos", bounds[1], Math.floorDiv(z, 16));
                    Material type = values[0] instanceof Material ? (Material) values[0]
                        : Material.getMaterial((Integer) values[0]);
                    placed.put(key, type);
                    return operation.getReturnType() == boolean.class ? true : null;
                  }
                  return null;
                });
          }
          return null;
        });
    BlockPopulator resources = terrain.getDefaultPopulators(world).get(0);
    for (int cx = -2; cx <= 1; cx++)
      for (int cz = -2; cz <= 1; cz++) {
        final int chunkX = cx, chunkZ = cz;
        bounds[0] = cx;
        bounds[1] = cz;
        Chunk chunk = (Chunk) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Chunk.class},
            (proxy, method, args) -> method.getName().equals("getX") ? chunkX : chunkZ);
        resources.populate(world, new Random(1), chunk);
      }
    assertTrue("Árvores devem ser geradas pelo Minecraft", generated[0] > 0);
  }
}
