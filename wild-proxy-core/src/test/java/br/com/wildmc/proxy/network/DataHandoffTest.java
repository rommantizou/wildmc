package br.com.wildmc.proxy.network;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.io.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.*;
import net.md_5.bungee.api.event.*;
import net.md_5.bungee.api.plugin.*;
import net.md_5.bungee.api.scheduler.TaskScheduler;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class DataHandoffTest {
  private DataHandoff handoff;
  private ProxiedPlayer player;
  private Server source;
  private ServerInfo target;
  private Plugin plugin;
  private TaskScheduler scheduler;

  @Before
  public void setup() {
    plugin = mock(Plugin.class);
    ProxyServer proxy = mock(ProxyServer.class);
    when(plugin.getProxy()).thenReturn(proxy);
    scheduler = mock(TaskScheduler.class);
    when(proxy.getScheduler()).thenReturn(scheduler);
    player = mock(ProxiedPlayer.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.isConnected()).thenReturn(true);
    source = mock(Server.class);
    when(source.getInfo()).thenReturn(mock(ServerInfo.class));
    when(player.getServer()).thenReturn(source);
    target = mock(ServerInfo.class);
    handoff = new DataHandoff(plugin);
  }

  private String request() throws Exception {
    ServerConnectEvent event = new ServerConnectEvent(player, target);
    handoff.connect(event);
    assertTrue(event.isCancelled());
    ArgumentCaptor<byte[]> bytes = ArgumentCaptor.forClass(byte[].class);
    verify(source).sendData(eq("wild:data"), bytes.capture());
    DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes.getValue()));
    assertEquals("flush", input.readUTF());
    return input.readUTF();
  }

  private void reply(Object sender, String token, boolean saved) throws Exception {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    DataOutputStream output = new DataOutputStream(buffer);
    output.writeUTF("ready");
    output.writeUTF(token);
    output.writeBoolean(saved);
    handoff.message(
        new PluginMessageEvent(
            (net.md_5.bungee.api.connection.Connection) sender,
            player,
            "wild:data",
            buffer.toByteArray()));
  }

  @Test
  public void transferRequiresMatchingAcknowledgmentAndPermitCanOnlyBeUsedOnce() throws Exception {
    String token = request();
    assertTrue(handoff.pending(player));
    verify(player, never())
        .connect(
            any(ServerInfo.class),
            org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
    reply(source, UUID.randomUUID().toString(), true);
    verify(player, never())
        .connect(
            any(ServerInfo.class),
            org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
    reply(source, token, true);
    verify(player)
        .connect(
            eq(target), org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
    assertFalse(handoff.pending(player));
    ServerConnectEvent allowed = new ServerConnectEvent(player, target);
    handoff.connect(allowed);
    assertFalse(allowed.isCancelled());
    ServerConnectEvent again = new ServerConnectEvent(player, target);
    handoff.connect(again);
    assertTrue(again.isCancelled());
  }

  @Test
  public void clientAndOtherServerCannotAcknowledgeTransfer() throws Exception {
    String token = request();
    reply(player, token, true);
    reply(mock(Server.class), token, true);
    assertTrue(handoff.pending(player));
    verify(player, never())
        .connect(
            any(ServerInfo.class),
            org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
  }

  @Test
  public void failedSaveAndTimeoutKeepPlayerOnSource() throws Exception {
    String token = request();
    reply(source, token, false);
    assertFalse(handoff.pending(player));
    verify(player, never())
        .connect(
            any(ServerInfo.class),
            org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
    ServerConnectEvent second = new ServerConnectEvent(player, target);
    handoff.connect(second);
    ArgumentCaptor<Runnable> deadlines = ArgumentCaptor.forClass(Runnable.class);
    verify(scheduler, times(2))
        .schedule(eq(plugin), deadlines.capture(), eq(10L), eq(TimeUnit.SECONDS));
    deadlines.getAllValues().get(1).run();
    assertFalse(handoff.pending(player));
    verify(player, never())
        .connect(
            any(ServerInfo.class),
            org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
  }

  @Test
  public void firstConnectionDoesNotWaitForNonexistentBackend() {
    when(player.getServer()).thenReturn(null);
    ServerConnectEvent event = new ServerConnectEvent(player, target);
    handoff.connect(event);
    assertFalse(event.isCancelled());
    verifyNoInteractions(source);
  }

  @Test
  public void lateAcknowledgementCannotStartTransferAfterTimeout() throws Exception {
    String token = request();
    ArgumentCaptor<Runnable> deadline = ArgumentCaptor.forClass(Runnable.class);
    verify(scheduler).schedule(eq(plugin), deadline.capture(), eq(10L), eq(TimeUnit.SECONDS));
    deadline.getValue().run();
    reply(source, token, true);
    assertFalse(handoff.pending(player));
    verify(player, never())
        .connect(
            any(ServerInfo.class),
            org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
  }

  @Test
  public void disconnectInvalidatesPendingAcknowledgement() throws Exception {
    String token = request();
    handoff.disconnect(new PlayerDisconnectEvent(player));
    reply(source, token, true);
    assertFalse(handoff.pending(player));
    verify(player, never())
        .connect(
            any(ServerInfo.class),
            org.mockito.ArgumentMatchers.<net.md_5.bungee.api.Callback<Boolean>>any());
  }
}
