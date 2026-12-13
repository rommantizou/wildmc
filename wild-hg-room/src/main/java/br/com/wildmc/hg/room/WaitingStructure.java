package br.com.wildmc.hg.room;

import java.io.*;
import java.util.function.BiConsumer;
import br.com.wildmc.hg.room.match.ColiseumDeparture;
import net.minecraft.server.v1_8_R3.NBTCompressedStreamTools;
import net.minecraft.server.v1_8_R3.NBTTagCompound;
import org.bukkit.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

final class WaitingStructure {
  static void prepare(JavaPlugin plugin, String worldName, BiConsumer<Location,ColiseumDeparture.Layout> complete)
      throws IOException {
    if (!worldName.matches("[a-zA-Z0-9_-]{1,32}")) throw new IOException("Nome do mundo inválido");
    File file =
        new File(
            plugin.getDataFolder(),
            plugin.getConfig().getString("waiting-schematic", "espera-hg.schematic"));
    if (!file.getCanonicalPath()
        .startsWith(plugin.getDataFolder().getCanonicalPath() + File.separator))
      throw new IOException("Estrutura fora da pasta do plugin");
    NBTTagCompound nbt;
    try (InputStream input = new FileInputStream(file)) {
      nbt = NBTCompressedStreamTools.a(input);
    }
    int width = nbt.getShort("Width"),
        height = nbt.getShort("Height"),
        length = nbt.getShort("Length");
    long volume = (long) width * height * length;
    byte[] blocks = nbt.getByteArray("Blocks"), metadata = nbt.getByteArray("Data");
    if (width < 1
        || height < 1
        || length < 1
        || height > 150
        || volume > 1000000
        || blocks.length != volume
        || metadata.length != volume
        || !nbt.getString("Materials").equals("Alpha"))
      throw new IOException("Schematic inválido ou grande demais");
    if (nbt.getByteArray("AddBlocks").length != 0 || nbt.getList("TileEntities", 10).size() != 0)
      throw new IOException("Esta base suporta somente blocos vanilla sem tile entities");
    org.bukkit.World world = Bukkit.createWorld(new WorldCreator(worldName));
    if (world == null) throw new IOException("Não foi possível carregar o mundo de espera");
    world.setKeepSpawnInMemory(false);
    world.setTime(6000);
    world.setStorm(false);
    world.setThundering(false);
    world.setGameRuleValue("doDaylightCycle", "false");
    world.setGameRuleValue("doMobSpawning", "true");
    world.setDifficulty(Difficulty.NORMAL);
    world.getWorldBorder().setCenter(0, 0);
    world
        .getWorldBorder()
        .setSize(Math.max(256, plugin.getConfig().getInt("terrain.radius", 512) * 2));
    int minX = -width / 2, minZ = -length / 2;
    int baseY = plugin.getConfig().getInt("waiting-base-y", 180);
    if (baseY < 120 || baseY + height >= world.getMaxHeight())
      throw new IOException("Altura da espera inválida");
    new BukkitRunnable() {
      int index;

      @Override
      public void run() {
        int end = Math.min(blocks.length, index + 5000);
        for (; index < end; index++) {
          int x = index % width, z = (index / width) % length, y = index / (width * length);
          world
              .getBlockAt(minX + x, baseY + y, minZ + z)
              .setTypeIdAndData(blocks[index] & 255, metadata[index], false);
        }
        if (index < blocks.length) return;
        cancel();
        Location spawn = null;
        for (int radius = 0; radius <= 12 && spawn == null; radius++)
          for (int x = -radius; x <= radius && spawn == null; x++)
            for (int z = -radius; z <= radius && spawn == null; z++)
              for (int y = baseY + 1; y < baseY + height - 1; y++) {
                org.bukkit.block.Block floor = world.getBlockAt(x, y - 1, z);
                if (floor.getType().isSolid()
                    && world.getBlockAt(x, y, z).getType() == Material.AIR
                    && world.getBlockAt(x, y + 1, z).getType() == Material.AIR) {
                  spawn = new Location(world, x + .5, y, z + .5);
                  break;
                }
              }
        if (spawn == null) {
          plugin.getLogger().severe("Sala fechada: nenhum spawn seguro na estrutura");
          return;
        }
        complete.accept(spawn,ColiseumDeparture.Layout.fromSchematic(width,height,length,baseY,blocks,metadata));
      }
    }.runTaskTimer(plugin, 1L, 1L);
  }
}
