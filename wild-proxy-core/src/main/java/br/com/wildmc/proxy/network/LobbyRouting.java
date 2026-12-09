package br.com.wildmc.proxy.network;

import br.com.wildmc.proxy.WildProxyCore;
import java.util.*;
import java.util.concurrent.*;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.event.*;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;

public final class LobbyRouting implements Listener {
  private final WildProxyCore plugin;
  private final Set<String> online = ConcurrentHashMap.newKeySet();

  public LobbyRouting(WildProxyCore plugin) {
    this.plugin = plugin;
  }

  public void start() {
    plugin.getProxy().getPluginManager().registerListener(plugin, this);
    plugin
        .getProxy()
        .getScheduler()
        .schedule(
            plugin,
            () -> {
              for (ServerInfo server : plugin.getProxy().getServers().values()) {
                if (!server.getName().matches("hub|lobby(?:-[2-5])?")) continue;
                server.ping(
                    (response, error) -> {
                      if (error == null && response != null) online.add(server.getName());
                      else online.remove(server.getName());
                    });
              }
            },
            0,
            2,
            TimeUnit.SECONDS);
  }

  public ServerInfo choose(ServerInfo excluded) {
    List<ServerInfo> choices = new ArrayList<>();
    for (String name : online) {
      ServerInfo server = plugin.getProxy().getServerInfo(name);
      if (server != null && !server.equals(excluded)) choices.add(server);
    }
    return choices.isEmpty()
        ? null
        : choices.get(ThreadLocalRandom.current().nextInt(choices.size()));
  }

  @EventHandler
  public void connecting(ServerConnectEvent event) {
    if (event.getPlayer().getServer() != null) return;
    ServerInfo target = choose(null);
    if (target != null) event.setTarget(target);
  }

  @EventHandler
  public void kicked(ServerKickEvent event) {
    if (event.getState() != ServerKickEvent.State.CONNECTING) return;
    if (event.getKickedFrom() != null) online.remove(event.getKickedFrom().getName());
    ServerInfo target = choose(event.getKickedFrom());
    if (target == null) return;
    event.setCancelServer(target);
    event.setCancelled(true);
  }
}
