package br.com.wildmc.proxy.network;

import br.com.wildmc.proxy.WildProxyCore;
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
  private final net.md_5.bungee.api.plugin.Plugin plugin;
  private final java.util.function.Predicate<ProxiedPlayer> transferring;
  private final Set<UUID> pending = ConcurrentHashMap.newKeySet();

  public ServerTransfers(WildProxyCore plugin) {
    this(plugin, plugin::transferring);
    plugin.getProxy().registerChannel("wild:connect");
    plugin.getProxy().getPluginManager().registerListener(plugin, this);
  }

  public ServerTransfers(
      net.md_5.bungee.api.plugin.Plugin plugin,
      java.util.function.Predicate<ProxiedPlayer> transferring) {
    this.plugin = plugin;
    this.transferring = transferring;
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
      if (name.equals("hg") || name.equals("duels")) {
        String group = java.util.regex.Pattern.quote(name) + "(?:-[2-5])?";
        if (player.getServer().getInfo().getName().matches(group)) {
          player.sendMessage(TextComponent.fromLegacyText("§cVocê já está neste servidor."));
          return;
        }
        if (!pending.add(player.getUniqueId())) return;
        List<ServerInfo> choices = new ArrayList<>();
        for (ServerInfo server : plugin.getProxy().getServers().values())
          if (server.getName().matches(group) && server.canAccess(player)) choices.add(server);
        Collections.shuffle(choices);
        connectGroup(player, choices.iterator(), name);
        return;
      }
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
                  if (transferring.test(player)) return;
                  if (player.isConnected() && (failure != null || !Boolean.TRUE.equals(connected)))
                    offline(player, name);
                });
          });
    } catch (IOException ex) {
      plugin.getLogger().warning("Pedido de transferência inválido.");
    }
  }

  private void connectGroup(ProxiedPlayer player, Iterator<ServerInfo> choices, String group) {
    if (!player.isConnected()) {
      pending.remove(player.getUniqueId());
      return;
    }
    if (!choices.hasNext()) {
      pending.remove(player.getUniqueId());
      offline(player, group);
      return;
    }
    ServerInfo target = choices.next();
    target.ping(
        (response, error) -> {
          if (error != null || response == null) {
            connectGroup(player, choices, group);
            return;
          }
          if (!player.isConnected()) {
            pending.remove(player.getUniqueId());
            return;
          }
          player.connect(
              target,
              (connected, failure) -> {
                pending.remove(player.getUniqueId());
                if (transferring.test(player)) return;
                if (player.isConnected() && (failure != null || !Boolean.TRUE.equals(connected)))
                  offline(player, group);
              });
        });
  }

  private void offline(ProxiedPlayer player, String name) {
    player.sendMessage(TextComponent.fromLegacyText("§cO servidor " + name + " está desligado."));
  }
}
