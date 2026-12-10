package br.com.wildmc.hg.room.match;

import br.com.wildmc.core.service.data.PlayerDataService;
import java.io.*;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class RoundReturn implements AutoCloseable {
  private final JavaPlugin plugin;
  private final PlayerDataService data;
  private final Runnable reset;
  private final Set<UUID> pending = new HashSet<>();
  private BukkitTask task;
  private boolean ending, closed;

  public RoundReturn(JavaPlugin plugin, PlayerDataService data, Runnable reset) {
    this.plugin = plugin;
    this.data = data;
    this.reset = reset;
  }

  public void finish() {
    if (ending || closed) return;
    ending = true;
    task = Bukkit.getScheduler().runTaskTimer(plugin, this::send, 300L, 100L);
  }

  private void send() {
    if (closed) return;
    if (Bukkit.getOnlinePlayers().isEmpty()) {
      task.cancel();
      task = null;
      data.flush()
          .whenComplete(
              (ignored, error) ->
                  onMain(
                      () -> {
                        if (error != null) {
                          plugin
                              .getLogger()
                              .severe("Sala fechada: falha ao salvar dados antes da restauração.");
                          return;
                        }
                        reset.run();
                      }));
      return;
    }
    for (Player player : Bukkit.getOnlinePlayers()) {
      if (!pending.add(player.getUniqueId())) continue;
      data.prepareTransfer(player)
          .whenComplete(
              (ignored, error) ->
                  onMain(
                      () -> {
                        pending.remove(player.getUniqueId());
                        if (!player.isOnline()) return;
                        if (error != null) {
                          player.sendMessage(
                              "§cNão foi possível salvar seus dados para retornar ao lobby.");
                          return;
                        }
                        try {
                          ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                          new DataOutputStream(bytes)
                              .writeUTF(plugin.getConfig().getString("return-server", "hg"));
                          player.sendPluginMessage(plugin, "wild:connect", bytes.toByteArray());
                        } catch (IOException failure) {
                          plugin.getLogger().warning("Falha ao solicitar retorno ao lobby HG.");
                        }
                      }));
    }
  }

  private void onMain(Runnable action) {
    if (!closed && plugin.isEnabled())
      Bukkit.getScheduler()
          .runTask(
              plugin,
              () -> {
                if (!closed) action.run();
              });
  }

  public void ready() {
    ending = false;
    pending.clear();
  }

  @Override
  public void close() {
    closed = true;
    if (task != null) task.cancel();
    pending.clear();
  }
}
