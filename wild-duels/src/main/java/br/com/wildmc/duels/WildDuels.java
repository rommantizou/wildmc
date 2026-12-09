package br.com.wildmc.duels;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import br.com.wildmc.duels.menu.DuelsPlayMenus;
import br.com.wildmc.duels.npc.DuelsNpcs;
import br.com.wildmc.duels.scoreboard.DuelsScoreboard;
import br.com.wildmc.duels.service.DuelsActivity;
import br.com.wildmc.shared.ui.flight.FlightCommand;
import br.com.wildmc.shared.ui.hotbar.LobbyHotbar;
import br.com.wildmc.shared.ui.navigation.*;
import br.com.wildmc.shared.ui.profile.ProfileMenus;
import br.com.wildmc.shared.ui.protection.Protections;
import br.com.wildmc.shared.ui.spawn.LobbySpawn;
import br.com.wildmc.shared.ui.visibility.PlayerVisibility;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class WildDuels extends JavaPlugin {
  private DuelsScoreboard scoreboard;
  private DuelsActivity activity;
  private DuelsNpcs npcs;

  public DuelsActivity activity() {
    return activity;
  }

  @Override
  public void onEnable() {
    saveDefaultConfig();
    Plugin core = Bukkit.getPluginManager().getPlugin("wild-core");
    if (!(core instanceof WildCorePlugin) || !core.isEnabled()) {
      Bukkit.getPluginManager().disablePlugin(this);
      return;
    }
    activity = new DuelsActivity(((WildCorePlugin) core).services().get(PlayerDataService.class));
    LobbySpawn spawn = new LobbySpawn(this, "wild.duels.setspawn", "Duels");
    spawn.start();
    Protections protections = new Protections(this, spawn::location, "wild.duels.build");
    Bukkit.getPluginManager().registerEvents(protections, this);
    getCommand("wbuild").setExecutor(protections);
    protections.start();
    new LobbyHotbar(this).start();
    new PlayerVisibility(this).start();
    new LobbySelector(this).start();
    new GameSelector(this).start();
    new ProfileMenus(this).start();
    new FlightCommand(this, "wild.duels.fly").start();
    scoreboard = new DuelsScoreboard(this);
    scoreboard.start();
    DuelsPlayMenus sopa = new DuelsPlayMenus(this);
    sopa.start();
    npcs = new DuelsNpcs(this, sopa);
    npcs.start();
  }

  @Override
  public void onDisable() {
    if (npcs != null) npcs.close();
    if (scoreboard != null) scoreboard.close();
  }
}
