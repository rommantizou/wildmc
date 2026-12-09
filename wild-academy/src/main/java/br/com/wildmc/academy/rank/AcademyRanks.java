package br.com.wildmc.academy.rank;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.core.WildCorePlugin;
import java.sql.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class AcademyRanks implements CommandExecutor {
  private final WildAcademy plugin;
  private final WildCorePlugin core;
  private final String[] names = {
    "Bronze", "Silver", "Gold", "Platinum", "Emerald", "Diamond", "Master", "Champion"
  };
  private final String[] colors = {"§7", "§8", "§6", "§3", "§a", "§b", "§c", "§4"};
  private final String[] symbols = {"☆", "✶", "✷", "❖", "✦", "✹", "❀", "❂"};
  private final String[] divisions = {"I", "II", "III", "IV", "V"};
  private boolean refreshing;

  public AcademyRanks(WildAcademy plugin) {
    this.plugin = plugin;
    core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    long[][] limits = {
      {0, 30, 70, 87, 103},
      {120, 190, 280, 320, 360},
      {400, 550, 750, 834, 917},
      {1000, 1350, 1800, 2017, 2234},
      {2450, 3200, 4300, 4900, 5500},
      {6100, 7500, 9900, 10934, 11967},
      {13000, 17000, 22500, 25000, 27500},
      {30000, 50000, 100000}
    };
    for (int i = 0; i < names.length; i++)
      if (!plugin.getConfig().isList("ranks.thresholds." + names[i].toLowerCase(Locale.ROOT))) {
        List<Long> values = new ArrayList<>();
        for (long value : limits[i]) values.add(value);
        plugin.getConfig().set("ranks.thresholds." + names[i].toLowerCase(Locale.ROOT), values);
      }
    if (!plugin.getConfig().contains("ranks.xp-per-kill"))
      plugin.getConfig().set("ranks.xp-per-kill", 10);
    plugin.saveConfig();
    for (String command : Arrays.asList("rank", "ranklist", "ranking"))
      plugin.getCommand(command).setExecutor(this);
    Bukkit.getScheduler().runTaskTimer(plugin, this::refreshSuffixes, 1L, 100L);
  }

  private void refreshSuffixes() {
    if (refreshing || Bukkit.getOnlinePlayers().isEmpty()) return;
    List<UUID> players = new ArrayList<>();
    br.com.wildmc.core.service.data.PlayerDataService data =
        core.services().get(br.com.wildmc.core.service.data.PlayerDataService.class);
    br.com.wildmc.core.service.tag.PlayerSuffixService display =
        core.services().get(br.com.wildmc.core.service.tag.PlayerSuffixService.class);
    for (Player player : Bukkit.getOnlinePlayers()) {
      UUID id = player.getUniqueId();
      if (data.get(id, "academy-rank").getBoolean("unlocked", false)) players.add(id);
      else display.clear(id);
    }
    if (players.isEmpty()) return;
    refreshing = true;
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              Map<UUID, Long> values = new HashMap<>();
              String parameters = String.join(",", Collections.nCopies(players.size(), "?"));
              try (Connection db = core.database().openConnection();
                  PreparedStatement query =
                      db.prepareStatement(
                          "SELECT player_uuid,ranking FROM wild_academy_leaderboard WHERE"
                              + " player_uuid IN ("
                              + parameters
                              + ")")) {
                for (int i = 0; i < players.size(); i++)
                  query.setString(i + 1, players.get(i).toString());
                try (ResultSet rows = query.executeQuery()) {
                  while (rows.next())
                    values.put(UUID.fromString(rows.getString(1)), rows.getLong(2));
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          br.com.wildmc.core.service.tag.PlayerSuffixService suffixes =
                              core.services()
                                  .get(br.com.wildmc.core.service.tag.PlayerSuffixService.class);
                          for (UUID id : players) {
                            Player player = Bukkit.getPlayer(id);
                            if (player != null && player.isOnline())
                              suffixes.set(id, badge(values.getOrDefault(id, 0L)));
                          }
                          refreshing = false;
                        });
              } catch (SQLException ex) {
                Bukkit.getScheduler().runTask(plugin, () -> refreshing = false);
                plugin.getLogger().warning("Não foi possível atualizar os ranks no chat e na tab.");
              }
            });
  }

  private String badge(long xp) {
    int tier = 0, division = 0;
    for (int i = 0; i < names.length; i++) {
      List<Long> thresholds = limits(i);
      for (int d = 0; d < thresholds.size(); d++)
        if (xp >= thresholds.get(d)) {
          tier = i;
          division = d;
        }
    }
    return " " + colors[tier] + divisions[Math.min(division, 4)] + symbols[tier];
  }

  private List<Long> limits(int tier) {
    return plugin
        .getConfig()
        .getLongList("ranks.thresholds." + names[tier].toLowerCase(Locale.ROOT));
  }

  private String rank(long xp) {
    int tier = 0, division = 0;
    for (int i = 0; i < names.length; i++) {
      List<Long> limits = limits(i);
      for (int d = 0; d < limits.size(); d++)
        if (xp >= limits.get(d)) {
          tier = i;
          division = d;
        }
    }
    return colors[tier] + names[tier] + " " + divisions[Math.min(division, 4)] + symbols[tier];
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (args.length != 0) {
      sender.sendMessage("§cUse /" + label + ".");
      return true;
    }
    if (command.getName().equalsIgnoreCase("ranklist")) {
      sender.sendMessage("");
      sender.sendMessage("§aLista de ranks:");
      for (int tier = names.length - 1; tier >= 0; tier--) {
        StringBuilder line =
            new StringBuilder(colors[tier] + symbols[tier] + " " + names[tier] + ": ");
        for (int d = 0; d < limits(tier).size(); d++) {
          if (d > 0) line.append("§7, ").append(colors[tier]);
          line.append(divisions[d]).append(symbols[tier]);
        }
        sender.sendMessage(line.toString());
      }
      sender.sendMessage("");
      return true;
    }
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use este comando dentro do jogo.");
      return true;
    }
    Player player = (Player) sender;
    UUID id = player.getUniqueId();
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              long xp = 0;
              int position = 0;
              try (Connection db = core.database().openConnection();
                  PreparedStatement query =
                      db.prepareStatement(
                          "SELECT ranking,(SELECT COUNT(*)+1 FROM wild_academy_leaderboard b WHERE"
                              + " b.ranking>a.ranking) FROM wild_academy_leaderboard a WHERE"
                              + " a.player_uuid=?")) {
                query.setString(1, id.toString());
                try (ResultSet row = query.executeQuery()) {
                  if (row.next()) {
                    xp = row.getLong(1);
                    position = row.getInt(2);
                  }
                }
                final long total = xp;
                final int place = position;
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          if (!player.isOnline()) return;
                          if (total == 0) {
                            player.sendMessage(
                                "§cAinda não sabemos seu rank. Está quase lá... Continue jogando.");
                            return;
                          }
                          player.sendMessage("");
                          player.sendMessage("§aSeu rank: " + rank(total));
                          player.sendMessage("§fXP: §e" + String.format(Locale.US, "%,d", total));
                          player.sendMessage("§fPosição no ranking: §e#" + place);
                          player.sendMessage("");
                        });
              } catch (SQLException ex) {
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          if (player.isOnline())
                            player.sendMessage(
                                "§cNão foi possível consultar seu rank. Tente novamente.");
                        });
              }
            });
    return true;
  }
}
