package br.com.wildmc.proxy.network;

import static org.mockito.Mockito.*;

import java.io.*;
import java.util.*;
import net.md_5.bungee.api.*;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.*;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.plugin.*;
import org.junit.Before;
import org.junit.Test;

public class ServerTransfersTest {
  private Plugin plugin;
  private ProxyServer proxy;
  private ProxiedPlayer player;
  private Server source;
  private ServerTransfers transfers;
  private Map<String, ServerInfo> servers;

  @Before
  public void setup() {
    plugin = mock(Plugin.class);
    proxy = mock(ProxyServer.class);
    when(plugin.getProxy()).thenReturn(proxy);
    player = mock(ProxiedPlayer.class);
    source = mock(Server.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.isConnected()).thenReturn(true);
    when(player.getServer()).thenReturn(source);
    ServerInfo origin = mock(ServerInfo.class);
    when(origin.getName()).thenReturn("lobby");
    when(source.getInfo()).thenReturn(origin);
    servers = new LinkedHashMap<>();
    when(proxy.getServers()).thenReturn(servers);
    transfers = new ServerTransfers(plugin, ignored -> false);
  }

  private ServerInfo server(String name, boolean online, boolean allowed) {
    ServerInfo server = mock(ServerInfo.class);
    when(server.getName()).thenReturn(name);
    when(server.canAccess(player)).thenReturn(allowed);
    servers.put(name, server);
    doAnswer(
            call -> {
              Callback<ServerPing> callback = call.getArgument(0);
              callback.done(
                  online ? mock(ServerPing.class) : null,
                  online ? null : new IOException("offline"));
              return null;
            })
        .when(server)
        .ping(any());
    return server;
  }

  private void request(Object sender, String target) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    new DataOutputStream(bytes).writeUTF(target);
    transfers.request(
        new PluginMessageEvent((Connection) sender, player, "wild:connect", bytes.toByteArray()));
  }

  @Test
  public void hgEntryUsesAnotherAvailableLobbyWhenPrimaryIsMissing() throws Exception {
    ServerInfo fifth = server("hg-5", true, true);
    server("lobby-2", true, true);
    request(source, "hg");
    verify(player).connect(eq(fifth), org.mockito.ArgumentMatchers.<Callback<Boolean>>any());
  }

  @Test
  public void hgEntryDoesNotConnectToOfflineOrRestrictedBackends() throws Exception {
    ServerInfo offline = server("hg", false, true), restricted = server("hg-2", true, false);
    request(source, "hg");
    verify(player, never())
        .connect(any(ServerInfo.class), org.mockito.ArgumentMatchers.<Callback<Boolean>>any());
    verify(offline).ping(any());
    verify(restricted, never()).ping(any());
  }

  @Test
  public void duelsGroupFindsAvailableLobbyWithoutRequiringFirstServer() throws Exception {
    ServerInfo duels = server("duels-4", true, true);
    server("hg", true, true);
    server("duels-6", true, true);
    request(source, "duels");
    verify(player).connect(eq(duels), org.mockito.ArgumentMatchers.<Callback<Boolean>>any());
  }

  @Test
  public void playerAlreadyInDuelsDoesNotReenterRandomLobby() throws Exception {
    when(source.getInfo().getName()).thenReturn("duels-3");
    ServerInfo duels = server("duels", true, true);
    request(source, "duels");
    verify(duels, never()).ping(any());
  }

  @Test
  public void duelsGroupIgnoresOfflineAndRestrictedDestinations() throws Exception {
    ServerInfo offline = server("duels", false, true), restricted = server("duels-2", true, false);
    request(source, "duels");
    verify(player, never())
        .connect(any(ServerInfo.class), org.mockito.ArgumentMatchers.<Callback<Boolean>>any());
    verify(offline).ping(any());
    verify(restricted, never()).ping(any());
  }

  @Test
  public void forgedClientRequestCannotMovePlayer() throws Exception {
    ServerInfo hg = server("hg", true, true);
    request(player, "hg");
    verify(hg, never()).ping(any());
    verify(player, never())
        .connect(any(ServerInfo.class), org.mockito.ArgumentMatchers.<Callback<Boolean>>any());
  }

  @Test
  public void playerAlreadyInHgDoesNotReenterRandomLobby() throws Exception {
    when(source.getInfo().getName()).thenReturn("hg-3");
    ServerInfo hg = server("hg", true, true);
    request(source, "hg");
    verify(hg, never()).ping(any());
  }
}
