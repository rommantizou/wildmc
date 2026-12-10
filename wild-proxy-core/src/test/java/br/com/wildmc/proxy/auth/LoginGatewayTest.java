package br.com.wildmc.proxy.auth;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import net.md_5.bungee.api.connection.*;
import net.md_5.bungee.api.event.*;
import org.junit.Test;

public class LoginGatewayTest {
  @Test
  public void offlineConnectionDoesNotBypassLogin() {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    PendingConnection connection = mock(PendingConnection.class);
    when(player.getPendingConnection()).thenReturn(connection);
    when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    assertFalse(gateway.allowed(player));
    when(connection.isOnlineMode()).thenReturn(true);
    assertTrue(gateway.allowed(player));
  }

  @Test
  public void unauthenticatedPlayerCannotUseProxyCommands() {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    when(player.getPendingConnection()).thenReturn(mock(PendingConnection.class));
    when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    ChatEvent command = new ChatEvent(player, null, "/server lobby");
    gateway.chat(command);
    assertTrue(command.isCancelled());
    ChatEvent login = new ChatEvent(player, null, "/login senha123");
    gateway.chat(login);
    assertFalse(login.isCancelled());
  }

  @Test
  public void clientCannotForgeAuthenticationMessage() {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    when(player.getPendingConnection()).thenReturn(mock(PendingConnection.class));
    when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    PluginMessageEvent event = new PluginMessageEvent(player, null, "wild:auth", new byte[0]);
    gateway.message(event);
    assertTrue(event.isCancelled());
    assertFalse(gateway.allowed(player));
  }

  private byte[] authentication(java.util.UUID id) throws Exception {
    java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
    java.io.DataOutputStream output = new java.io.DataOutputStream(buffer);
    output.writeUTF(id.toString());
    output.writeBoolean(true);
    return buffer.toByteArray();
  }

  @Test
  public void onlyCurrentLoginBackendCanAuthenticatePlayerAndDisconnectClearsSession()
      throws Exception {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    java.util.UUID id = java.util.UUID.randomUUID();
    when(player.getUniqueId()).thenReturn(id);
    when(player.getPendingConnection()).thenReturn(mock(PendingConnection.class));
    Server login = mock(Server.class);
    net.md_5.bungee.api.config.ServerInfo info = mock(net.md_5.bungee.api.config.ServerInfo.class);
    when(login.getInfo()).thenReturn(info);
    when(info.getName()).thenReturn("login");
    when(player.getServer()).thenReturn(login);
    when(info.getName()).thenReturn("hg");
    gateway.message(new PluginMessageEvent(login, player, "wild:auth", authentication(id)));
    assertFalse(gateway.allowed(player));
    when(info.getName()).thenReturn("login");
    gateway.message(new PluginMessageEvent(login, player, "wild:auth", authentication(id)));
    assertTrue(gateway.allowed(player));
    gateway.disconnect(new PlayerDisconnectEvent(player));
    assertFalse(gateway.allowed(player));
  }

  @Test
  public void previousLoginConnectionAndWrongIdentityCannotAuthenticate() throws Exception {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    java.util.UUID id = java.util.UUID.randomUUID();
    when(player.getUniqueId()).thenReturn(id);
    when(player.getPendingConnection()).thenReturn(mock(PendingConnection.class));
    Server login = mock(Server.class);
    net.md_5.bungee.api.config.ServerInfo info = mock(net.md_5.bungee.api.config.ServerInfo.class);
    when(login.getInfo()).thenReturn(info);
    when(info.getName()).thenReturn("login");
    when(player.getServer()).thenReturn(mock(Server.class));
    gateway.message(new PluginMessageEvent(login, player, "wild:auth", authentication(id)));
    assertFalse(gateway.allowed(player));
    when(player.getServer()).thenReturn(login);
    gateway.message(
        new PluginMessageEvent(
            login, player, "wild:auth", authentication(java.util.UUID.randomUUID())));
    assertFalse(gateway.allowed(player));
  }
}
