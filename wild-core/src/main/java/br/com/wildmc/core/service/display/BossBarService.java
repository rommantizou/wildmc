package br.com.wildmc.core.service.display;

import java.lang.reflect.*;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class BossBarService implements Listener {
  private final JavaPlugin plugin;
  private final Map<UUID, Object> entities = new HashMap<>();
  private final String nms;
  private final Class<?> entityClass, livingClass, packetClass;
  private final String[] colors = {"§a", "§e", "§6", "§d", "§c", "§f"};
  private int color;

  public BossBarService(JavaPlugin plugin) throws ReflectiveOperationException {
    this.plugin = plugin;
    String version = plugin.getServer().getClass().getPackage().getName().split("\\.")[3];
    nms = "net.minecraft.server." + version + ".";
    entityClass = Class.forName(nms + "Entity");
    livingClass = Class.forName(nms + "EntityLiving");
    packetClass = Class.forName(nms + "Packet");
  }

  public void start() {
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
    plugin
        .getServer()
        .getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Player player : plugin.getServer().getOnlinePlayers()) {
                try {
                  update(player);
                } catch (ReflectiveOperationException exception) {
                  plugin
                      .getLogger()
                      .log(java.util.logging.Level.WARNING, "Falha na bossbar", exception);
                }
              }
              color = (color + 1) % colors.length;
            },
            20L,
            10L);
  }

  private void send(Player player, Object packet) throws ReflectiveOperationException {
    Object handle = player.getClass().getMethod("getHandle").invoke(player);
    Object connection = handle.getClass().getField("playerConnection").get(handle);
    connection.getClass().getMethod("sendPacket", packetClass).invoke(connection, packet);
  }

  private void update(Player player) throws ReflectiveOperationException {
    Object entity = entities.get(player.getUniqueId());
    boolean fresh = entity == null;
    if (fresh) {
      Object world = player.getWorld().getClass().getMethod("getHandle").invoke(player.getWorld());
      entity =
          Class.forName(nms + "EntityWither")
              .getConstructor(Class.forName(nms + "World"))
              .newInstance(world);
      entityClass.getMethod("setInvisible", boolean.class).invoke(entity, true);
      livingClass.getMethod("setHealth", float.class).invoke(entity, 300F);
    }
    Location at = player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(32));
    entityClass
        .getMethod(
            "setLocation", double.class, double.class, double.class, float.class, float.class)
        .invoke(entity, at.getX(), at.getY(), at.getZ(), 0F, 0F);
    entityClass
        .getMethod("setCustomName", String.class)
        .invoke(entity, colors[color] + "Adquira ranks e mais! §7» §bwildmc.com.br/loja");
    if (fresh) {
      send(
          player,
          Class.forName(nms + "PacketPlayOutSpawnEntityLiving")
              .getConstructor(livingClass)
              .newInstance(entity));
      entities.put(player.getUniqueId(), entity);
    } else {
      send(
          player,
          Class.forName(nms + "PacketPlayOutEntityTeleport")
              .getConstructor(entityClass)
              .newInstance(entity));
      int id = (Integer) entityClass.getMethod("getId").invoke(entity);
      Object watcher = entityClass.getMethod("getDataWatcher").invoke(entity);
      send(
          player,
          Class.forName(nms + "PacketPlayOutEntityMetadata")
              .getConstructor(int.class, Class.forName(nms + "DataWatcher"), boolean.class)
              .newInstance(id, watcher, true));
    }
  }

  private void remove(Player player) {
    Object entity = entities.remove(player.getUniqueId());
    if (entity == null) return;
    try {
      int id = (Integer) entityClass.getMethod("getId").invoke(entity);
      send(
          player,
          Class.forName(nms + "PacketPlayOutEntityDestroy")
              .getConstructor(int[].class)
              .newInstance((Object) new int[] {id}));
    } catch (ReflectiveOperationException exception) {
      plugin
          .getLogger()
          .log(java.util.logging.Level.WARNING, "Falha ao remover bossbar", exception);
    }
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    entities.remove(e.getPlayer().getUniqueId());
  }

  @EventHandler
  public void world(PlayerChangedWorldEvent e) {
    remove(e.getPlayer());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    remove(e.getPlayer());
  }

  @EventHandler
  public void disable(PluginDisableEvent e) {
    if (e.getPlugin() == plugin)
      for (Player player : plugin.getServer().getOnlinePlayers()) remove(player);
  }
}
