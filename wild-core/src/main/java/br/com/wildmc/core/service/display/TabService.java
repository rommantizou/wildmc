package br.com.wildmc.core.service.display;

import java.lang.reflect.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class TabService implements Listener {
  private final JavaPlugin plugin;
  private final Object packet;
  private final Method getHandle;
  private final Field connection;
  private final Method sendPacket;

  public TabService(JavaPlugin plugin) throws ReflectiveOperationException {
    this.plugin = plugin;
    String version = plugin.getServer().getClass().getPackage().getName().split("\\.")[3];
    String nms = "net.minecraft.server." + version + ".";
    Class<?> component = Class.forName(nms + "IChatBaseComponent");
    Class<?> text = Class.forName(nms + "ChatComponentText");
    Class<?> packetClass = Class.forName(nms + "PacketPlayOutPlayerListHeaderFooter");
    Object header = text.getConstructor(String.class).newInstance("\n§e§lWILD\n");
    Object footer =
        text.getConstructor(String.class)
            .newInstance("\n§fLoja: §awild.com.br/loja\n§fDiscord: §adiscord.gg/wildmc\n");
    packet = packetClass.getConstructor(component).newInstance(header);
    Field footerField = packetClass.getDeclaredField("b");
    footerField.setAccessible(true);
    footerField.set(packet, footer);
    getHandle =
        Class.forName("org.bukkit.craftbukkit." + version + ".entity.CraftPlayer")
            .getMethod("getHandle");
    connection = Class.forName(nms + "EntityPlayer").getField("playerConnection");
    sendPacket =
        Class.forName(nms + "PlayerConnection")
            .getMethod("sendPacket", Class.forName(nms + "Packet"));
  }

  public void start() {
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
    for (Player player : plugin.getServer().getOnlinePlayers()) send(player);
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    plugin
        .getServer()
        .getScheduler()
        .runTask(
            plugin,
            () -> {
              if (event.getPlayer().isOnline()) send(event.getPlayer());
            });
  }

  private void send(Player player) {
    try {
      sendPacket.invoke(connection.get(getHandle.invoke(player)), packet);
    } catch (ReflectiveOperationException exception) {
      plugin
          .getLogger()
          .log(
              java.util.logging.Level.WARNING,
              "Falha ao atualizar TAB de " + player.getName(),
              exception);
    }
  }
}
