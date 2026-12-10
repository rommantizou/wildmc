package br.com.wildmc.duels.room;

import br.com.wildmc.duels.gladiator.GladiatorRooms;
import br.com.wildmc.shared.ui.spawn.LobbyCommand;
import java.io.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class WildDuelsRoom extends JavaPlugin implements Listener {
  private GladiatorRooms rooms;
  private World staging;
  private br.com.wildmc.shared.ui.duels.DuelsPopulation population;
  public GladiatorRooms rooms() { return rooms; }

  @Override public void onEnable() {
    saveDefaultConfig();
    getServer().getMessenger().registerOutgoingPluginChannel(this,"wild:connect");
    rooms = new GladiatorRooms(this,this::returnToLobby);
    rooms.start();
    population=new br.com.wildmc.shared.ui.duels.DuelsPopulation(this,rooms::population);
    population.start();
    getCommand("lobby").setExecutor(new LobbyCommand(player -> {
      rooms.leave(player);
      returnToLobby(player);
    }));
    Bukkit.getPluginManager().registerEvents(this,this);
  }

  public void returnToLobby(Player player) {
    if(!player.isOnline())return;
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      new DataOutputStream(bytes).writeUTF(getConfig().getString("lobby-server","duels"));
      player.sendPluginMessage(this,"wild:connect",bytes.toByteArray());
    } catch(IOException error) { player.sendMessage("§cNão foi possível voltar ao lobby Duels."); }
  }

  @EventHandler public void join(PlayerJoinEvent event) {
    event.setJoinMessage(null);
    Player player=event.getPlayer();
    // Operators can import and configure arenas before entering a match explicitly.
    if(player.hasPermission("wild.duels.map")&&(!rooms.hasMaps()||editing(player))) {
      rooms.previewLeaderboards(player);
      player.sendMessage("§eServidor de partidas Duels. Use /duelsmap editar <mapa> para cadastrar a arena ou /"+getConfig().getString("mode","gladiator")+" para jogar.");
      return;
    }
    Bukkit.getScheduler().runTaskLater(this,()->{
      if(!player.isOnline()||rooms.playing(player)||editing(player)||(player.getWorld()!=staging&&!rooms.arena(player.getWorld())))return;
      rooms.join(player);
      if(!rooms.playing(player))returnToLobby(player);
    },1);
  }
  @EventHandler(priority=EventPriority.HIGHEST) public void spawn(org.spigotmc.event.player.PlayerSpawnLocationEvent event) {
    event.setSpawnLocation(playerEntry(event.getPlayer()));
  }
  @EventHandler(priority=EventPriority.HIGHEST) public void respawn(PlayerRespawnEvent event) {
    event.setRespawnLocation(editing(event.getPlayer())?playerEntry(event.getPlayer()):holdingSpawn());
  }
  public Location holdingSpawn(){
    if(staging==null) {
      staging=VoidGenerator.create("wild-duels-staging");
      for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)staging.getBlockAt(x,64,z).setType(Material.BEDROCK);
      staging.setSpawnLocation(0,65,0);
    }
    return staging.getSpawnLocation();
  }
  public boolean editing(Player player) {
    return player.hasPermission("wild.duels.map")&&getConfig().isString("editors."+player.getUniqueId());
  }
  public void beginEditing(Player player,World world) {
    getConfig().set("editors."+player.getUniqueId(),world.getName());saveConfig();
  }
  public void endEditing(Player player) {
    if(getConfig().contains("editors."+player.getUniqueId())) {
      getConfig().set("editors."+player.getUniqueId(),null);saveConfig();
    }
  }
  @EventHandler public void holdingDamage(org.bukkit.event.entity.EntityDamageEvent event) {
    if(event.getEntity().getWorld()==staging)event.setCancelled(true);
  }
  @EventHandler public void holdingBreak(org.bukkit.event.block.BlockBreakEvent event) {
    if(event.getBlock().getWorld()==staging)event.setCancelled(true);
  }
  @EventHandler public void holdingPlace(org.bukkit.event.block.BlockPlaceEvent event) {
    if(event.getBlock().getWorld()==staging)event.setCancelled(true);
  }
  private Location playerEntry(Player player) {
    if(editing(player))try {
      return editorSpawn(EditorWorlds.load(getConfig().getString("editors."+player.getUniqueId())));
    } catch(IOException|IllegalArgumentException error) {
      getLogger().warning("Não foi possível reabrir editor: "+error.getMessage());
      return editorSpawn();
    }
    if(!player.hasPermission("wild.duels.map")||rooms.hasMaps()) {
      Location ready=rooms.readySpawn();
      return ready==null?holdingSpawn():ready;
    }
    return editorSpawn();
  }
  public Location editorSpawn() {
    return editorSpawn(Bukkit.getWorlds().get(0));
  }
  public Location editorSpawn(World primary) {
    org.bukkit.configuration.ConfigurationSection setup=getConfig().getConfigurationSection("map-setup");
    if(setup!=null)for(String key:setup.getKeys(false)) {
      String path="map-setup."+key+".waiting";
      if(primary.getName().equals(getConfig().getString(path+".world")))
        return new Location(primary,getConfig().getDouble(path+".x"),getConfig().getDouble(path+".y"),getConfig().getDouble(path+".z"),
            (float)getConfig().getDouble(path+".yaw"),(float)getConfig().getDouble(path+".pitch"));
    }
    return primary.getSpawnLocation();
  }
  @EventHandler public void quit(PlayerQuitEvent event) { event.setQuitMessage(null); }
  @Override public void onDisable() { if(population!=null)population.close();if(rooms!=null)rooms.close(); }
}
