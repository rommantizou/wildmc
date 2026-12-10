package br.com.wildmc.hg.room.match;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import javax.imageio.ImageIO;
import org.bukkit.*;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.plugin.java.JavaPlugin;

public final class VictoryCelebration implements AutoCloseable {
  private final JavaPlugin plugin;
  private final List<BlockState> previous = new ArrayList<>();
  private MapView victoryMap;

  public VictoryCelebration(JavaPlugin plugin) {
    this.plugin = plugin;
  }

  public void start(Player winner) {
    for (Player player : Bukkit.getOnlinePlayers()) {
      player.closeInventory();
      player.getInventory().clear();
      player.getInventory().setArmorContents(null);
      player.setItemOnCursor(null);
      player.updateInventory();
    }
    Location at = winner.getLocation();
    World world = at.getWorld();
    int x = at.getBlockX() - 3, z = at.getBlockZ() - 3;
    int y =
        Math.min(
            plugin.getConfig().getInt("waiting-base-y", 180) - 8,
            Math.max(100, at.getBlockY() + 8));
    for (int dx = 0; dx < 6; dx++)
      for (int dz = 0; dz < 6; dz++) {
        change(world, x + dx, y - 1, z + dz, Material.GLASS);
        change(world, x + dx, y, z + dz, Material.CAKE_BLOCK);
        change(world, x + dx, y + 1, z + dz, Material.AIR);
        change(world, x + dx, y + 2, z + dz, Material.AIR);
      }
    winner.setFireTicks(0);
    winner.setFallDistance(0);
    winner.setHealth(winner.getMaxHealth());
    winner.setFoodLevel(20);
    winner.teleport(new Location(world, x + 3.5, y + .5, z + 3.5, at.getYaw(), at.getPitch()));
    winner.getInventory().setItem(0, logoMap(world));
    winner.getInventory().setItem(8, new ItemStack(Material.WATER_BUCKET));
    winner.getInventory().setHeldItemSlot(0);
    winner.updateInventory();
    winner.sendMap(victoryMap);
  }

  private ItemStack logoMap(World world) {
    if (victoryMap == null) {
      final BufferedImage image;
      try (InputStream input = plugin.getResource("images/logo.png")) {
        if (input == null) throw new IOException("Logo da vitória não encontrada");
        BufferedImage logo = ImageIO.read(input);
        if (logo == null) throw new IOException("Imagem da logo inválida");
        image = new BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
          graphics.setColor(new Color(24, 24, 24));
          graphics.fillRect(0, 0, 128, 128);
          graphics.setRenderingHint(
              RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
          double scale = Math.min(120.0 / logo.getWidth(), 120.0 / logo.getHeight());
          int width = Math.max(1, (int) (logo.getWidth() * scale));
          int height = Math.max(1, (int) (logo.getHeight() * scale));
          graphics.drawImage(logo, (128 - width) / 2, (128 - height) / 2, width, height, null);
        } finally {
          graphics.dispose();
        }
      } catch (IOException error) {
        throw new IllegalStateException("Não foi possível carregar a logo da vitória", error);
      }
      victoryMap = Bukkit.createMap(world);
      for (MapRenderer renderer : new ArrayList<>(victoryMap.getRenderers()))
        victoryMap.removeRenderer(renderer);
      victoryMap.addRenderer(
          new MapRenderer() {
            @Override
            public void render(MapView view, MapCanvas canvas, Player player) {
              canvas.drawImage(0, 0, image);
            }
          });
    }
    return new ItemStack(Material.MAP, 1, victoryMap.getId());
  }

  private void change(World world, int x, int y, int z, Material type) {
    org.bukkit.block.Block block = world.getBlockAt(x, y, z);
    previous.add(block.getState());
    block.setTypeIdAndData(type.getId(), (byte) 0, false);
  }

  @Override
  public void close() {
    for (int i = previous.size() - 1; i >= 0; i--) previous.get(i).update(true, false);
    previous.clear();
    if (victoryMap != null) {
      for (MapRenderer renderer : new ArrayList<>(victoryMap.getRenderers()))
        victoryMap.removeRenderer(renderer);
      victoryMap = null;
    }
  }
}
