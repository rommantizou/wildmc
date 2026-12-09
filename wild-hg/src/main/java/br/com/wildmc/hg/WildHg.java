package br.com.wildmc.hg;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.hg.leaderboard.HgLeaderboards;
import br.com.wildmc.hg.npc.HgNpcs;
import br.com.wildmc.hg.podium.HgPodium;
import br.com.wildmc.hg.scoreboard.HgScoreboard;
import br.com.wildmc.shared.ui.flight.FlightCommand;
import br.com.wildmc.shared.ui.hotbar.LobbyHotbar;
import br.com.wildmc.shared.ui.navigation.GameSelector;
import br.com.wildmc.shared.ui.navigation.LobbySelector;
import br.com.wildmc.shared.ui.profile.ProfileMenus;
import br.com.wildmc.shared.ui.protection.Protections;
import br.com.wildmc.shared.ui.spawn.LobbySpawn;
import br.com.wildmc.shared.ui.visibility.PlayerVisibility;
import org.bukkit.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class WildHg extends JavaPlugin {
  private HgScoreboard scoreboard;
  private HgLeaderboards leaderboards;
  private HgPodium podium;

  @Override
  public void onEnable() {
    saveDefaultConfig();
    org.bukkit.plugin.Plugin core = Bukkit.getPluginManager().getPlugin("wild-core");
    if (!(core instanceof WildCorePlugin) || !core.isEnabled()) {
      Bukkit.getPluginManager().disablePlugin(this);
      return;
    }
    LobbySpawn spawn = new LobbySpawn(this, "wild.hg.setspawn", "HG");
    spawn.start();
    Protections protections = new Protections(this, spawn::location, "wild.hg.build");
    Bukkit.getPluginManager().registerEvents(protections, this);
    getCommand("wbuild").setExecutor(protections);
    protections.start();
    new LobbyHotbar(this).start();
    new PlayerVisibility(this).start();
    new LobbySelector(this).start();
    new GameSelector(this).start();
    new ProfileMenus(this).start();
    new FlightCommand(this, "wild.hg.fly").start();
    podium = new HgPodium(this);
    new HgNpcs(this, podium).start();
    scoreboard = new HgScoreboard(this);
    scoreboard.start();
    leaderboards = new HgLeaderboards(this, podium);
    leaderboards.start();
  }

  @Override
  public void onDisable() {
    if (leaderboards != null) leaderboards.close();
    if (podium != null) podium.close();
    if (scoreboard != null) scoreboard.close();
  }
}
