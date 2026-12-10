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
  private br.com.wildmc.duels.service.SimulatorGateway simulator;
  public br.com.wildmc.duels.service.SimulatorGateway simulator(){return simulator;}
  private br.com.wildmc.duels.service.DuelsRoomGateway digger,fastTrap;
  public br.com.wildmc.duels.service.DuelsRoomGateway digger(){return digger;}
  public br.com.wildmc.duels.service.DuelsRoomGateway fastTrap(){return fastTrap;}
  private DuelsScoreboard scoreboard;
  private DuelsActivity activity;
  private DuelsNpcs npcs;
  private br.com.wildmc.shared.ui.duels.DuelsPopulation population;
  public br.com.wildmc.shared.ui.duels.DuelsPopulation population(){return population;}
  private br.com.wildmc.duels.service.GladiatorGateway gladiator;

  public br.com.wildmc.duels.service.GladiatorGateway gladiator() { return gladiator; }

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
    population=new br.com.wildmc.shared.ui.duels.DuelsPopulation(this,null);
    population.start();
    activity = new DuelsActivity(((WildCorePlugin) core).services().get(PlayerDataService.class));
    gladiator = new br.com.wildmc.duels.service.GladiatorGateway(this);
    gladiator.start();
    simulator=new br.com.wildmc.duels.service.SimulatorGateway(this);
    simulator.start();
    digger=new br.com.wildmc.duels.service.DuelsRoomGateway(this,br.com.wildmc.duels.model.DuelsMode.DIGGER);
    fastTrap=new br.com.wildmc.duels.service.DuelsRoomGateway(this,br.com.wildmc.duels.model.DuelsMode.FAST_TRAP);
    digger.start();fastTrap.start();
    LobbySpawn spawn = new LobbySpawn(this, "wild.duels.setspawn", "Duels");
    spawn.start();
    Protections protections = new Protections(this, spawn::location, "wild.duels.build");
    Bukkit.getPluginManager().registerEvents(protections, this);
    getCommand("wbuild").setExecutor(protections);
    protections.start();
    new LobbyHotbar(this).start();
    PlayerVisibility visibility = new PlayerVisibility(this);
    visibility.start();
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
    if (population != null) population.close();
    if (npcs != null) npcs.close();
    if (scoreboard != null) scoreboard.close();
  }
}
