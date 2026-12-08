package br.com.wildmc.proxy;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.*;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;

public final class ServerTransfers implements Listener {
  private final WildProxyCore plugin;
  private final Set<UUID> pending = ConcurrentHashMap.newKeySet();

  ServerTransfers(WildProxyCore plugin) {
    this.plugin = plugin;
    plugin.getProxy().registerChannel("wild:connect");
    plugin.getProxy().getPluginManager().registerListener(plugin, this);
  }

  @EventHandler
  public void request(PluginMessageEvent event) {
    if (!event.getTag().equals("wild:connect")) return;
    event.setCancelled(true);
    if (!(event.getSender() instanceof Server) || !(event.getReceiver() instanceof ProxiedPlayer))
      return;
    ProxiedPlayer player = (ProxiedPlayer) event.getReceiver();
    if (player.getServer() != event.getSender()) return;
    try {
      String name = new DataInputStream(new ByteArrayInputStream(event.getData())).readUTF();
      if (!name.matches("[A-Za-z0-9_-]{1,64}")) return;
      ServerInfo target = plugin.getProxy().getServerInfo(name);
      if (target == null) {
        offline(player, name);
        return;
      }
      if (target.equals(player.getServer().getInfo())) {
        player.sendMessage(TextComponent.fromLegacyText("§cVocê já está neste servidor."));
        return;
      }
      if (!target.canAccess(player)) {
        player.sendMessage(TextComponent.fromLegacyText("§cEsse comando não existe."));
        return;
      }
      if (!pending.add(player.getUniqueId())) return;
      target.ping(
          (response, error) -> {
            if (!player.isConnected()) {
              pending.remove(player.getUniqueId());
              return;
            }
            if (error != null || response == null) {
              pending.remove(player.getUniqueId());
              offline(player, name);
              return;
            }
            player.connect(
                target,
                (connected, failure) -> {
                  pending.remove(player.getUniqueId());
                  if (plugin.transferring(player)) return;
                  if (player.isConnected() && (failure != null || !Boolean.TRUE.equals(connected)))
                    offline(player, name);
                });
          });
    } catch (IOException ex) {
      plugin.getLogger().warning("Pedido de transferência inválido.");
    }
  }

  private void offline(ProxiedPlayer player, String name) {
    player.sendMessage(TextComponent.fromLegacyText("§cO servidor " + name + " está desligado."));
  }
}
