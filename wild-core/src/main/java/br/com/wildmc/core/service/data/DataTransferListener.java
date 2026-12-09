package br.com.wildmc.core.service.data;

import br.com.wildmc.core.WildCorePlugin;
import java.io.*;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.messaging.PluginMessageListener;

public final class DataTransferListener implements Listener, PluginMessageListener {
  private final WildCorePlugin plugin;
  private final PlayerDataService data;
  private final Map<UUID, String> pending = new HashMap<>();

  public DataTransferListener(WildCorePlugin plugin, PlayerDataService data) {
    this.plugin = plugin;
    this.data = data;
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, "wild:data", this);
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:data");
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
    if (!channel.equals("wild:data")) return;
    try {
      DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes));
      String action = input.readUTF(), token = input.readUTF();
      UUID.fromString(token);
      if (action.equals("release")) {
        pending.remove(player.getUniqueId(), token);
        return;
      }
      if (!action.equals("flush")) return;
      pending.put(player.getUniqueId(), token);
      player.closeInventory();
      Bukkit.getScheduler()
          .runTaskLater(plugin, () -> pending.remove(player.getUniqueId(), token), 300L);
      data.prepareTransfer(player)
          .whenComplete(
              (ignored, failure) -> {
                if (!plugin.isEnabled()) return;
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          if (!player.isOnline()
                              || !token.equals(pending.get(player.getUniqueId()))) return;
                          try {
                            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                            DataOutputStream output = new DataOutputStream(buffer);
                            output.writeUTF("ready");
                            output.writeUTF(token);
                            output.writeBoolean(failure == null);
                            player.sendPluginMessage(plugin, "wild:data", buffer.toByteArray());
                          } catch (IOException exception) {
                            plugin
                                .getLogger()
                                .warning("Falha ao confirmar gravação antes da transferência.");
                          }
                        });
              });
    } catch (IOException | IllegalArgumentException exception) {
      plugin.getLogger().warning("Pedido de transferência de dados inválido.");
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void command(PlayerCommandPreprocessEvent event) {
    if (pending.containsKey(event.getPlayer().getUniqueId())) {
      event.setCancelled(true);
      event.getPlayer().sendMessage("§eAguarde a transferência para o servidor.");
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void interact(PlayerInteractEvent event) {
    if (pending.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent event) {
    if (pending.containsKey(event.getWhoClicked().getUniqueId())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void drag(InventoryDragEvent event) {
    if (pending.containsKey(event.getWhoClicked().getUniqueId())) event.setCancelled(true);
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    pending.remove(event.getPlayer().getUniqueId());
  }
}
