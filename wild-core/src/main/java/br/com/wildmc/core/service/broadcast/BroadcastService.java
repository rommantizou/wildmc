package br.com.wildmc.core.service.broadcast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class BroadcastService {
  private final JavaPlugin plugin;
  private final List<String> remaining = new ArrayList<>();
  private String last;

  public BroadcastService(JavaPlugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    if (!plugin.getConfig().getBoolean("broadcast.enabled", true)) return;
    List<String> configured = plugin.getConfig().getStringList("broadcast.messages");
    final List<String> messages =
        configured.isEmpty()
            ? Arrays.asList(
                "&aWILD &7» &fCrie um novo clan usando &b/clan criar <nome> <tag>",
                "&aWILD &7» &fAcompanhe nossas ofertas em &ewild.com.br/loja",
                "&aWILD &7» &fFique por dentro do nosso cronograma de eventos! Saiba mais em"
                    + " &bdiscord.gg/wildmc",
                "&aWILD &7» &fAdquira já o nosso &2rank &lSAVAGE&f: &bwild.com.br/loja",
                "&aWILD &7» &fCansado da mesma &cvelha skin&f? Confira nossas opções em &b/skin",
                "&aWILD &7» &fMude sua experiência de jogo usando o &6/prefs&f. Ajuste tudo do seu"
                    + " jeito!")
            : configured;
    long interval = Math.max(1, plugin.getConfig().getInt("broadcast.interval-seconds", 40)) * 20L;
    plugin
        .getServer()
        .getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              if (plugin.getServer().getOnlinePlayers().isEmpty()) return;
              String message =
                  ChatColor.translateAlternateColorCodes(
                      '&',
                      next(messages).replace("&aWILD", "&a&lWILD").replace("§aWILD", "§a§lWILD"));
              for (Player player : plugin.getServer().getOnlinePlayers()) {
                player.sendMessage("");
                player.sendMessage(message);
                player.sendMessage("");
              }
            },
            interval,
            interval);
  }

  private String next(List<String> messages) {
    if (remaining.isEmpty()) {
      remaining.addAll(new LinkedHashSet<>(messages));
      Collections.shuffle(remaining);
      if (remaining.size() > 1 && remaining.get(0).equals(last)) {
        Collections.swap(remaining, 0, 1);
      }
    }
    last = remaining.remove(0);
    return last;
  }
}
