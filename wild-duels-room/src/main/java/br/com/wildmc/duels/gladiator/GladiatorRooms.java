package br.com.wildmc.duels.gladiator;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import org.bukkit.plugin.java.JavaPlugin;
import br.com.wildmc.duels.service.DuelsActivity;
import br.com.wildmc.duels.model.DuelsMode;
import br.com.wildmc.shared.ui.kit.KitDefaults;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.*;

public final class GladiatorRooms implements Listener, CommandExecutor, AutoCloseable {
  private final JavaPlugin plugin;
  private final DuelsMode mode;
  private final PlayerDataService data;
  private final BattleInventories battleInventories;
  private final br.com.wildmc.duels.room.WaitingLeaderboards leaderboards;
  private final ProtectedBlockFeedback blockFeedback;
  private final Map<UUID, Room> players = new HashMap<>();
  private final Set<Room> rooms = new HashSet<>();
  private final Set<UUID> waitingChat = java.util.concurrent.ConcurrentHashMap.newKeySet();
  private final Map<UUID, Selection> selections = new HashMap<>();
  private final Map<String, ArenaMap> maps = new TreeMap<>();
  private final File folder;
  private boolean closed;
  private final java.util.function.Consumer<Player> returnToLobby;

  public GladiatorRooms(JavaPlugin plugin, java.util.function.Consumer<Player> returnToLobby) {
    this.plugin=plugin;
    mode=br.com.wildmc.duels.room.RoomMode.parse(plugin.getConfig().getString("mode","gladiator"));
    this.returnToLobby=returnToLobby;
    battleInventories=new BattleInventories(plugin);
    leaderboards=new br.com.wildmc.duels.room.WaitingLeaderboards(plugin,mode);
    blockFeedback=new ProtectedBlockFeedback(plugin,this::playing,(player,block)->{
      Room room=players.get(player.getUniqueId());
      return room!=null&&(!room.running||room.finished||(mode!=DuelsMode.SIMULATOR&&!room.placed.contains(block.getLocation())));
    });
    data=((WildCorePlugin)Bukkit.getPluginManager().getPlugin("wild-core")).services().get(PlayerDataService.class);
    folder=new File(plugin.getDataFolder(),mode.id+"-maps"); folder.mkdirs();
    File[] files=folder.listFiles((dir,name)->name.matches("[a-z0-9_-]{1,32}\\.arena"));
    if(files!=null)for(File file:files)try{ArenaMap map=ArenaMap.load(file);maps.put(map.id,map);}
    catch(Exception error){plugin.getLogger().warning("Arena inválida: "+file.getName()+": "+error.getMessage());}
  }

  public void start() {
    GladiatorKit.registerRecipes();
    battleInventories.start();
    leaderboards.start();
    plugin.getCommand("duelslb").setExecutor(this);
    blockFeedback.start();
    Bukkit.getPluginManager().registerEvents(this,plugin);
    Bukkit.getPluginManager().registerEvents(new br.com.wildmc.shared.ui.combat.SoupHealing(player -> {
      Room room = players.get(player.getUniqueId());
      return room != null && room.running && !room.finished;
    }), plugin);
    plugin.getCommand("duelsmap").setExecutor(this);
    plugin.getCommand(mode.id).setExecutor(this);
    Bukkit.getScheduler().runTaskTimer(plugin,()-> {
      replenish();
      for(Room room:new ArrayList<>(rooms))for(UUID id:new ArrayList<>(room.members)) {
        Player player=Bukkit.getPlayer(id);if(player!=null){player.setFoodLevel(20);player.setSaturation(20);player.setExhaustion(0);board(player,room);}
      }
    },1,20);
  }
  public boolean playing(Player player){return players.containsKey(player.getUniqueId());}
  public boolean hasMaps(){return !maps.isEmpty();}
  public Map<String,Integer> population(){return Collections.singletonMap(mode.id+":1",players.size());}
  public boolean arena(World world){for(Room r:rooms)if(r.world==world)return true;return false;}

  public void join(Player player) {
    if(playing(player))return;
    if(maps.isEmpty()){player.sendMessage("§cNenhum mapa de "+mode.title+" foi cadastrado.");return;}
    Room room=availableRoom();
    if(room==null) {
      player.sendMessage("§cNão há salas prontas disponíveis agora. Tente novamente em instantes.");
      return;
    }
    if(plugin instanceof br.com.wildmc.duels.room.WildDuelsRoom)((br.com.wildmc.duels.room.WildDuelsRoom)plugin).endEditing(player);
    player.closeInventory();player.setItemOnCursor(null);
    room.saved.put(player.getUniqueId(),new Saved(player));
    room.members.add(player.getUniqueId());players.put(player.getUniqueId(),room);
    waitingChat.add(player.getUniqueId());
    giveWaitingItems(player);
    player.setGameMode(GameMode.SURVIVAL);player.setAllowFlight(false);player.setHealth(player.getMaxHealth());
    player.setFoodLevel(20);player.setSaturation(20);player.setExhaustion(0);player.setFireTicks(0);
    updateTab(player,room);
    enter(player,room);
    if(!playing(player))return;
    announce(room,player,true);
    board(player,room);
    tryStart(room);
  }

  // Prefer a waiting opponent over an empty prebuilt arena.
  private Room availableRoom() {
    return selectReady(rooms);
  }
  static Room selectReady(Collection<Room> candidates) {
    return candidates.stream().filter(r->r.ready&&!r.finished&&!r.running&&r.members.size()<2)
        .max(Comparator.comparingInt(r->r.members.size())).orElse(null);
  }
  public Location readySpawn() {
    Room room=availableRoom();return room==null?null:room.map.waiting(room.world);
  }
  private void replenish() {
    if(closed||maps.isEmpty()||rooms.size()>=Math.max(1,plugin.getConfig().getInt(mode.id+".max-rooms",8))
        ||rooms.stream().anyMatch(r->!r.ready&&!r.finished))return;
    ArenaMap map=new ArrayList<>(maps.values()).get(new Random().nextInt(maps.size()));
    Room room=new Room(map);rooms.add(room);
    try {prepare(room);}
    catch(RuntimeException error) {
      dispose(room);plugin.getLogger().warning("Falha ao preparar sala antecipada de "+mode.title+": "+error.getMessage());
    }
  }
  @EventHandler public void keepArenaLoaded(org.bukkit.event.world.ChunkUnloadEvent event) {
    // Prebuilt worlds have no players yet and auto-save is disabled. Keep their blocks in memory.
    if(arena(event.getWorld()))event.setCancelled(true);
  }

  private void prepare(Room room) {
    room.world=br.com.wildmc.duels.room.VoidGenerator.create("wild-"+mode.id+"-"+UUID.randomUUID());
    room.world.setPVP(true);
    room.world.setGameRuleValue("doMobSpawning","false");room.world.setGameRuleValue("doFireTick","false");
    room.world.setGameRuleValue("randomTickSpeed","0");
    new BukkitRunnable(){int index;
      public void run(){
        if(room.finished){cancel();return;}
        try {
        ArenaMap m=room.map;
        for(int end=Math.min(index+4000,m.blocks.length);index<end;index++)
          room.world.getBlockAt(index%m.width,32+index/m.width/m.depth,(index/m.width)%m.depth)
              .setTypeIdAndData(m.blocks[index],m.data[index],false);
        if(index==m.blocks.length){cancel();
          for(int cx=0;cx<=(m.width-1)/16;cx++)for(int cz=0;cz<=(m.depth-1)/16;cz++)
            ((org.bukkit.craftbukkit.v1_8_R3.CraftChunk)room.world.getChunkAt(cx,cz)).getHandle().initLighting();
          room.world.setSpawnLocation(m.waiting(room.world).getBlockX(),m.waiting(room.world).getBlockY(),m.waiting(room.world).getBlockZ());
          room.ready=true;
          leaderboards.show(room.map.id,room.map.waiting(room.world),false);
          Bukkit.getScheduler().runTask(plugin,()->replenish());
          for(UUID id:new ArrayList<>(room.members)){Player p=Bukkit.getPlayer(id);if(p!=null)enter(p,room);}tryStart(room);}
        } catch(RuntimeException error) {
          cancel();dispose(room);plugin.getLogger().warning("Falha ao montar sala: "+error.getMessage());
        }
      }
    }.runTaskTimer(plugin,1,1);
  }

  private void enter(Player p,Room room) {
    int index=0;
    for(UUID id:room.members)if(!id.equals(p.getUniqueId())&&room.spawnSlots.getOrDefault(id,-1)==0)index=1;
    room.spawnSlots.put(p.getUniqueId(),index);
    if (!p.teleport(room.map.waiting(room.world))) { leave(p); return; }
    for(UUID id:room.members) {
      Player member=Bukkit.getPlayer(id);
      if(member!=null)member.playSound(member.getLocation(),Sound.ORB_PICKUP,1f,1f);
    }
    for(UUID id:room.members){Player other=Bukkit.getPlayer(id);if(other!=null){p.showPlayer(other);other.showPlayer(p);}}
  }

  private void giveKit(Player p) {
    List<?> saved=data.get(p.getUniqueId(),"duels-kit-layouts").getList(mode.id);
    p.getInventory().setContents(GladiatorKit.contents(saved,br.com.wildmc.duels.room.RoomMode.template(mode)));
    p.getInventory().setArmorContents(new ItemStack[]{new ItemStack(Material.IRON_BOOTS),new ItemStack(Material.IRON_LEGGINGS),new ItemStack(Material.IRON_CHESTPLATE),new ItemStack(Material.IRON_HELMET)});
    p.getInventory().setHeldItemSlot(0);p.updateInventory();
  }

  private void giveWaitingItems(Player player) {
    player.getInventory().clear();player.getInventory().setArmorContents(null);
    ItemStack bed=new ItemStack(Material.BED);
    org.bukkit.inventory.meta.ItemMeta meta=bed.getItemMeta();
    meta.setDisplayName("§aVoltar ao Lobby");
    meta.setLore(Collections.singletonList("§7Clique para voltar ao lobby."));
    bed.setItemMeta(meta);player.getInventory().setItem(8,bed);
    player.getInventory().setHeldItemSlot(0);player.updateInventory();
  }

  private void announce(Room room,Player player,boolean joined) {
    String message="§7§k"+player.getName()+"§r §e"+(joined?"entrou na sala":"saiu da sala")
        +" (§b"+room.members.size()+"§e/§b2§e).";
    for(UUID id:room.members){Player member=Bukkit.getPlayer(id);if(member!=null)member.sendMessage(message);}
  }

  @EventHandler(priority=EventPriority.HIGHEST) public void returnBed(PlayerInteractEvent event) {
    Room room=players.get(event.getPlayer().getUniqueId());
    if(room==null||(room.running&&!room.finished)||!event.getAction().name().startsWith("RIGHT_CLICK"))return;
    ItemStack item=event.getItem();
    if(room.finished&&item!=null&&item.getType()==Material.COMPASS&&item.hasItemMeta()
        &&"§aInventários de batalha".equals(item.getItemMeta().getDisplayName())) {
      event.setCancelled(true);Map<UUID,String> names=new LinkedHashMap<>();
      for(UUID id:room.battleSnapshots.keySet())names.put(id,colored(room,id));
      battleInventories.openSelection(event.getPlayer(),room.battleSnapshots,names);return;
    }
    if(item==null||item.getType()!=Material.BED||!item.hasItemMeta()
        ||!"§aVoltar ao Lobby".equals(item.getItemMeta().getDisplayName()))return;
    event.setCancelled(true);Player player=event.getPlayer();leave(player);returnToLobby.accept(player);
  }
  @EventHandler(priority=EventPriority.LOWEST)
  public void waitingChat(AsyncPlayerChatEvent event) {
    if(!waitingChat.contains(event.getPlayer().getUniqueId()))return;
    event.setCancelled(true);
    Player player=event.getPlayer();
    Bukkit.getScheduler().runTask(plugin,()->{
      if(player.isOnline())player.sendMessage("§cO bate-papo no início da partida é desativado.");
    });
  }
  private boolean waiting(Player player) {
    Room room=players.get(player.getUniqueId());return room!=null&&!room.running;
  }
  @EventHandler public void waitingClick(org.bukkit.event.inventory.InventoryClickEvent event) {
    if(event.getWhoClicked() instanceof Player&&finished((Player)event.getWhoClicked())){event.setCancelled(true);return;}
    if(event.getWhoClicked() instanceof Player&&waiting((Player)event.getWhoClicked()))event.setCancelled(true);
  }
  @EventHandler public void waitingDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
    if(event.getWhoClicked() instanceof Player&&finished((Player)event.getWhoClicked())){event.setCancelled(true);return;}
    if(event.getWhoClicked() instanceof Player&&waiting((Player)event.getWhoClicked()))event.setCancelled(true);
  }
  @EventHandler public void waitingDrop(PlayerDropItemEvent event) {
    if(waiting(event.getPlayer())||finished(event.getPlayer()))event.setCancelled(true);
  }
  @EventHandler public void waitingPickup(PlayerPickupItemEvent event) {
    if(waiting(event.getPlayer())||finished(event.getPlayer()))event.setCancelled(true);
  }

  private void tryStart(Room room) {
    if(!room.ready||room.members.size()!=2||room.running||room.finished||room.counting)return;
    room.counting=true;
    List<UUID> expected=new ArrayList<>(room.members);
    new BukkitRunnable(){int seconds=1;
      public void run(){
        if(room.finished||!room.members.equals(expected)){room.counting=false;cancel();for(UUID id:room.members){Player p=Bukkit.getPlayer(id);if(p!=null)p.resetTitle();}tryStart(room);return;}
        if(seconds==4){cancel();
          for(UUID id:new ArrayList<>(room.members)) {
            Player player=Bukkit.getPlayer(id);
            if(player!=null)blockFeedback.clear(player);
            if(player==null||!player.teleport(room.map.spawn(room.world,room.spawnSlots.get(id)))) {
              room.counting=false;finish(room,null);return;
            }
            giveKit(player);
            player.setHealth(player.getMaxHealth());player.setFireTicks(0);player.setFallDistance(0);
          }
          room.running=true;leaderboards.hide(room.world);waitingChat.removeAll(room.members);room.counting=false;room.startedAt=System.nanoTime();
          room.fighters.addAll(room.members);
          room.fighters.sort(Comparator.comparingInt(id->room.spawnSlots.get(id)));
          for(UUID id:room.fighters){Player fighter=Bukkit.getPlayer(id);room.fighterNames.put(id,fighter.getName());updateTab(fighter,room);board(fighter,room);}
          for(UUID id:room.members){new DuelsActivity(data).started(id,mode);Player p=Bukkit.getPlayer(id);if(p!=null){p.resetTitle();p.playSound(p.getLocation(),Sound.NOTE_PLING,1f,1f);}}
          return;}
        for(UUID id:room.members){Player p=Bukkit.getPlayer(id);if(p!=null){showTitle(p,"§c"+seconds,"");p.playSound(p.getLocation(),Sound.CLICK,1f,2f);p.sendMessage("§eA partida inicia em "+seconds+(seconds==1?" segundo.":" segundos."));}}seconds++;
      }
    }.runTaskTimer(plugin,20,20);
  }

  public void leave(Player player) {
    Room room=players.get(player.getUniqueId());if(room==null)return;
    if(room.running&&!room.finished){UUID winner=room.members.stream().filter(id->!id.equals(player.getUniqueId())).findFirst().orElse(null);finish(room,winner);}
    restore(player,room);
    announce(room,player,false);
    if(room.members.isEmpty())dispose(room);
  }
  private void finish(Room room,UUID winner) {
    if(room.finished)return;room.finished=true;leaderboards.hide(room.world);waitingChat.removeAll(room.members);room.finishedAt=System.nanoTime();
    UUID loser=winner==null?null:room.fighters.stream().filter(id->!id.equals(winner)).findFirst().orElse(null);
    Map<UUID,UUID> snapshots=new LinkedHashMap<>();
    for(UUID id:new ArrayList<>(room.members)) {
      Player player=Bukkit.getPlayer(id);
      if(player!=null)snapshots.put(id,battleInventories.capture(player,room.fighters));
    }
    room.battleSnapshots.putAll(snapshots);
    for(UUID id:new ArrayList<>(room.members)) {
      boolean won=id.equals(winner);
      if(room.running&&winner!=null)data.update(id,"profile",profile->GladiatorResult.apply(profile,mode.id,won,
          Math.max(1,plugin.getConfig().getLong(mode.id+".elo-per-win",10))))
          .exceptionally(error->{plugin.getLogger().warning("Falha ao salvar resultado de "+mode.title+": "+error.getMessage());return null;});
      Player player=Bukkit.getPlayer(id);
      if(player==null)continue;
      player.closeInventory();player.setItemOnCursor(null);player.setFireTicks(0);player.setFallDistance(0);
      player.getInventory().clear();player.getInventory().setArmorContents(null);
      if(!player.isDead())observe(player);
      if(winner==null)player.sendMessage("§ePartida encerrada sem vencedor.");
      else {
        player.sendMessage(colored(room,loser)+" §emorreu para "+colored(room,winner));
        player.sendMessage(colored(room,winner)+" venceu!");
        net.md_5.bungee.api.chat.TextComponent message=new net.md_5.bungee.api.chat.TextComponent(
            net.md_5.bungee.api.chat.TextComponent.fromLegacyText("§aInventários de batalha (clique para ver) "));
        boolean first=true;
        for(Map.Entry<UUID,UUID> snapshot:snapshots.entrySet()) {
          if(!first)message.addExtra(new net.md_5.bungee.api.chat.TextComponent(net.md_5.bungee.api.chat.TextComponent.fromLegacyText(" §7/ ")));
          net.md_5.bungee.api.chat.TextComponent link=new net.md_5.bungee.api.chat.TextComponent(
              net.md_5.bungee.api.chat.TextComponent.fromLegacyText(colored(room,snapshot.getKey())));
          link.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND,
              "/battleinv "+snapshot.getValue()));
          message.addExtra(link);first=false;
        }
        player.spigot().sendMessage(message);
        if(won)victoryTitle(player,room,winner);
      }
    }
    if(winner!=null&&room.running)victoryFireworks(room,winner);
    Bukkit.getScheduler().runTaskLater(plugin,()->{
      for(UUID id:new ArrayList<>(room.members)){Player player=Bukkit.getPlayer(id);if(player!=null){restore(player,room);returnToLobby.accept(player);}}
      dispose(room);
    },winner!=null&&room.running?VictoryPresentation.durationTicks()
        :20L*Math.max(3,plugin.getConfig().getInt(mode.id+".post-match-seconds",15)));
  }
  private void observe(Player player) {
    player.setGameMode(GameMode.SURVIVAL);
    player.setAllowFlight(true);player.setFlying(true);
    player.setHealth(player.getMaxHealth());player.setFoodLevel(20);player.setSaturation(20);player.setExhaustion(0);
    for(org.bukkit.potion.PotionEffect effect:player.getActivePotionEffects())player.removePotionEffect(effect.getType());
    giveWaitingItems(player);
    ItemStack compass=new ItemStack(Material.COMPASS);
    org.bukkit.inventory.meta.ItemMeta meta=compass.getItemMeta();
    meta.setDisplayName("§aInventários de batalha");
    meta.setLore(Collections.singletonList("§7Clique para consultar os inventários."));
    compass.setItemMeta(meta);player.getInventory().setItem(0,compass);player.updateInventory();
  }
  private void victoryTitle(Player player,Room room,UUID winner) {
    new BukkitRunnable(){int tick;String previous;
      public void run() {
        if(!player.isOnline()||!rooms.contains(room)||players.get(player.getUniqueId())!=room){cancel();return;}
        String title=VictoryPresentation.title(tick++);
        if(!title.equals(previous)) {
          showTitle(player,title,colored(room,winner)+" §evenceu!",2000);
          previous=title;
        }
      }
    }.runTaskTimer(plugin,0,1);
  }
  private void victoryFireworks(Room room,UUID winner) {
    for(int burst=0;burst<VictoryPresentation.BURSTS;burst++) {
      Bukkit.getScheduler().runTaskLater(plugin,()->{
        Player player=Bukkit.getPlayer(winner);
        if(!room.finished||!rooms.contains(room)||player==null||players.get(winner)!=room||player.getWorld()!=room.world)return;
        org.bukkit.entity.Firework firework=room.world.spawn(player.getLocation().add(0,1,0),org.bukkit.entity.Firework.class);
        org.bukkit.inventory.meta.FireworkMeta meta=firework.getFireworkMeta();
        meta.clearEffects();
        meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL)
            .withColor(Color.GREEN).trail(true).flicker(false).build());
        meta.setPower(0);firework.setFireworkMeta(meta);
        room.fireworks.add(firework);
        Bukkit.getScheduler().runTaskLater(plugin,()->{
          if(firework.isValid()) {
            if(rooms.contains(room)&&players.get(winner)==room)firework.detonate();
            else firework.remove();
          }
          room.fireworks.remove(firework);
        },VictoryPresentation.DETONATION_DELAY);
      },burst*(long)VictoryPresentation.INTERVAL);
    }
  }
  private String colored(Room room,UUID id) {
    return (room.fighters.indexOf(id)==1?"§9":"§c")+room.fighterNames.getOrDefault(id,"Jogador");
  }
  private void showTitle(Player player,String title,String subtitle) {
    showTitle(player,title,subtitle,30);
  }
  private void showTitle(Player player,String title,String subtitle,int stay) {
    net.minecraft.server.v1_8_R3.PlayerConnection connection=((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer)player).getHandle().playerConnection;
    connection.sendPacket(new net.minecraft.server.v1_8_R3.PacketPlayOutTitle(0,stay,0));
    connection.sendPacket(new net.minecraft.server.v1_8_R3.PacketPlayOutTitle(net.minecraft.server.v1_8_R3.PacketPlayOutTitle.EnumTitleAction.SUBTITLE,
        new net.minecraft.server.v1_8_R3.ChatComponentText(subtitle)));
    connection.sendPacket(new net.minecraft.server.v1_8_R3.PacketPlayOutTitle(net.minecraft.server.v1_8_R3.PacketPlayOutTitle.EnumTitleAction.TITLE,
        new net.minecraft.server.v1_8_R3.ChatComponentText(title)));
  }
  private boolean finished(Player player) {
    Room room=players.get(player.getUniqueId());return room!=null&&room.finished;
  }
  @EventHandler(priority=EventPriority.HIGHEST) public void hunger(FoodLevelChangeEvent event) {
    if(!(event.getEntity() instanceof Player)||!playing((Player)event.getEntity()))return;
    event.setCancelled(true);Player player=(Player)event.getEntity();
    player.setFoodLevel(20);player.setSaturation(20);player.setExhaustion(0);
  }
  private void restore(Player player,Room room) {
    blockFeedback.clear(player);
    player.resetTitle();
    waitingChat.remove(player.getUniqueId());
    players.remove(player.getUniqueId());room.members.remove(player.getUniqueId());room.spawnSlots.remove(player.getUniqueId());
    tags().clearNametag(player.getUniqueId());
    Saved saved=room.saved.remove(player.getUniqueId());
    if(saved!=null)saved.restore(player,plugin instanceof br.com.wildmc.duels.room.WildDuelsRoom
        ?((br.com.wildmc.duels.room.WildDuelsRoom)plugin).holdingSpawn():saved.location);
  }
  private void dispose(Room room) {
    room.finished=true;leaderboards.hide(room.world);waitingChat.removeAll(room.members);rooms.remove(room);
    for(org.bukkit.entity.Firework firework:room.fireworks)if(firework.isValid())firework.remove();
    room.fireworks.clear();
    if(room.world==null||!room.world.getPlayers().isEmpty()||!Bukkit.unloadWorld(room.world,false))return;
    File directory=room.world.getWorldFolder();
    // Only delete a disposable world created by this room, never a configured/template world.
    if(!directory.getName().matches("wild-"+mode.id+"-[0-9a-f-]{36}"))return;
    try{Path root=Bukkit.getWorldContainer().getCanonicalFile().toPath();Path target=directory.getCanonicalFile().toPath();
      if(!target.getParent().equals(root))return;
      try(java.util.stream.Stream<Path> paths=Files.walk(target)){paths.sorted(Comparator.reverseOrder()).forEach(path->{try{Files.delete(path);}catch(IOException e){plugin.getLogger().warning("Não foi possível limpar "+path.getFileName());}});}
    }catch(IOException e){plugin.getLogger().warning("Não foi possível limpar arena temporária.");}
  }

  public static List<String> lines(String map,int count,boolean running,boolean finished,long streak) {
    return Arrays.asList("","§fMapa: §a"+map,"§fJogadores: §a"+count+"/2","",
        finished?"§fEncerrado":running?"§fEm partida":"§fAguardando...","","§fWinstreak: §7"+streak,"","§ewildmc.com.br");
  }
  public static String tabName(String name,boolean started) {
    return tabName("§7",name,started);
  }
  public static String tabName(String prefix,String name,boolean started) {
    return prefix+(started?"":"§k")+name+"§r";
  }
  private void updateTab(Player player,Room room) {
    String color=room.running?(room.spawnSlots.getOrDefault(player.getUniqueId(),0)==0?"§c":"§9"):"§7";
    String name=tabName(color,player.getName(),room.running);
    if(!name.equals(player.getPlayerListName()))player.setPlayerListName(name);
    tags().setNametag(player.getUniqueId(),color+(room.running?"":"§k"),"§r");
  }
  private br.com.wildmc.core.service.tag.TagService tags() {
    return ((WildCorePlugin)Bukkit.getPluginManager().getPlugin("wild-core")).services()
        .get(br.com.wildmc.core.service.tag.TagService.class);
  }
  public static List<String> fightingLines(long seconds,String red,int redPing,String blue,int bluePing,long streak) {
    seconds=Math.max(0,seconds);
    String time=String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    return Arrays.asList("","§fModo: §a1v1","§fTempo: §a"+time,"",
        "§c"+red+": §7"+Math.max(0,redPing)+"ms",
        "§9"+blue+": §7"+Math.max(0,bluePing)+"ms","","§fWinstreak: §7"+streak,"","§ewildmc.com.br");
  }
  private int ping(UUID id) {
    Player player=Bukkit.getPlayer(id);
    return player==null?0:Math.max(0,((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer)player).getHandle().ping);
  }
  private void board(Player player,Room room) {
    updateTab(player,room);
    long streak=data.get(player.getUniqueId(),"profile").getLong("stats.duels."+mode.id+".winstreak");
    List<String> lines;
    if(mode==DuelsMode.SIMULATOR&&!room.running) {
      lines=lines(room.map.title,room.members.size(),room.running,room.finished,streak);
      lines.set(2,"§fJogadores: §a"+room.members.size()+"/2");
    } else if(room.running) {
      UUID red=room.fighters.get(0),blue=room.fighters.get(1);
      long end=room.finished?room.finishedAt:System.nanoTime();
      lines=fightingLines((end-room.startedAt)/1000000000L,room.fighterNames.get(red),ping(red),
          room.fighterNames.get(blue),ping(blue),streak);
    } else lines=lines(room.map.title,room.members.size(),false,room.finished,streak);
    Scoreboard board=room.boards.get(player.getUniqueId());
    if(board==null||board.getTeam("line"+(lines.size()-1))==null||board.getTeam("line"+lines.size())!=null) {
      board=Bukkit.getScoreboardManager().getNewScoreboard();
      Objective objective=board.registerNewObjective("gladiator","dummy");
      objective.setDisplayName("§2§l"+br.com.wildmc.duels.room.RoomMode.title(mode));objective.setDisplaySlot(DisplaySlot.SIDEBAR);
      Objective elo=board.registerNewObjective("gladelo","dummy");
      elo.setDisplayName("§eELO");elo.setDisplaySlot(DisplaySlot.BELOW_NAME);
      for(int i=0;i<lines.size();i++) {
        String entry=ChatColor.values()[i]+"§r";Team team=board.registerNewTeam("line"+i);
        team.addEntry(entry);objective.getScore(entry).setScore(lines.size()-i);
      }
      room.boards.put(player.getUniqueId(),board);
      player.setScoreboard(board);
      tags().refreshNametags();
    }
    Objective elo=board.getObjective("gladelo");
    for(UUID id:room.members) {
      Player member=Bukkit.getPlayer(id);if(member==null)continue;
      long amount=data.get(id,"profile").getLong("stats.duels."+mode.id+".elo",0);
      elo.getScore(member.getName()).setScore((int)Math.max(Integer.MIN_VALUE,Math.min(Integer.MAX_VALUE,amount)));
    }
    for(int i=0;i<lines.size();i++){String line=lines.get(i);int cut=Math.min(16,line.length());if(cut>0&&line.charAt(cut-1)=='§')cut--;
      String prefix=line.substring(0,cut),suffix=ChatColor.getLastColors(prefix)+line.substring(cut);
      if(suffix.length()>16)suffix=suffix.substring(0,16);if(suffix.endsWith("§"))suffix=suffix.substring(0,suffix.length()-1);
      board.getTeam("line"+i).setPrefix(prefix);board.getTeam("line"+i).setSuffix(suffix);}
    player.setScoreboard(board);
  }

  @EventHandler(priority=EventPriority.HIGHEST) public void damage(EntityDamageEvent e) {
    if(e instanceof EntityDamageByEntityEvent) {
      org.bukkit.entity.Entity attacker=((EntityDamageByEntityEvent)e).getDamager();
      if(attacker instanceof org.bukkit.entity.Projectile) {
        Object shooter=((org.bukkit.entity.Projectile)attacker).getShooter();
        if(shooter instanceof Player&&finished((Player)shooter)){e.setCancelled(true);return;}
      }
      if(attacker instanceof Player&&finished((Player)attacker)){e.setCancelled(true);return;}
    }
    if(!(e.getEntity() instanceof Player))return;Player p=(Player)e.getEntity();Room r=players.get(p.getUniqueId());if(r==null)return;
    if(!r.running||r.finished){e.setCancelled(true);return;}
    if(e instanceof EntityDamageByEntityEvent){org.bukkit.entity.Entity attacker=((EntityDamageByEntityEvent)e).getDamager();
      if(attacker instanceof org.bukkit.entity.Projectile){Object shooter=((org.bukkit.entity.Projectile)attacker).getShooter();if(shooter instanceof org.bukkit.entity.Entity)attacker=(org.bukkit.entity.Entity)shooter;}
      if(!(attacker instanceof Player)||players.get(attacker.getUniqueId())!=r){e.setCancelled(true);return;}}
    if(!e.isCancelled()&&e.getFinalDamage()>=p.getHealth()){e.setCancelled(true);finish(r,r.members.stream().filter(id->!id.equals(p.getUniqueId())).findFirst().orElse(null));}
  }
  @EventHandler(priority=EventPriority.HIGHEST) public void breaking(BlockBreakEvent e){Room r=players.get(e.getPlayer().getUniqueId());if(r!=null){
    if(!r.running||r.finished||(mode!=DuelsMode.SIMULATOR&&!r.placed.remove(e.getBlock().getLocation())))e.setCancelled(true);}}
  @EventHandler(priority=EventPriority.HIGHEST) public void place(BlockPlaceEvent e){Room r=players.get(e.getPlayer().getUniqueId());if(r!=null){
    if(!r.running||r.finished||!r.map.contains(e.getBlock().getLocation()))e.setCancelled(true);
    else if(!e.isCancelled())r.placed.add(e.getBlock().getLocation());}}
  @EventHandler public void bucket(PlayerBucketEmptyEvent e){Room r=players.get(e.getPlayer().getUniqueId());if(r!=null&&(!r.running||r.finished||!r.map.contains(e.getBlockClicked().getRelative(e.getBlockFace()).getLocation())))e.setCancelled(true);}
  @EventHandler public void fill(PlayerBucketFillEvent e){Room r=players.get(e.getPlayer().getUniqueId());if(r!=null&&(!r.running||r.finished))e.setCancelled(true);}
  @EventHandler public void interact(PlayerInteractEvent e){Room r=players.get(e.getPlayer().getUniqueId());
    if(r!=null&&(!r.ready||!r.running||r.finished))e.setCancelled(true);}
  @EventHandler public void entityInteract(PlayerInteractEntityEvent event) {
    if(finished(event.getPlayer()))event.setCancelled(true);
  }
  @EventHandler public void flow(BlockFromToEvent e){if(arena(e.getBlock().getWorld())&&e.getToBlock().getType()!=Material.AIR
      &&e.getToBlock().getType()!=Material.WATER&&e.getToBlock().getType()!=Material.STATIONARY_WATER
      &&e.getToBlock().getType()!=Material.LAVA&&e.getToBlock().getType()!=Material.STATIONARY_LAVA)e.setCancelled(true);}
  @EventHandler public void piston(BlockPistonExtendEvent e){if(arena(e.getBlock().getWorld()))e.setCancelled(true);}
  @EventHandler public void piston(BlockPistonRetractEvent e){if(arena(e.getBlock().getWorld()))e.setCancelled(true);}
  @EventHandler public void explode(EntityExplodeEvent e){if(arena(e.getLocation().getWorld())){e.blockList().clear();e.setCancelled(true);}}
  @EventHandler public void explode(BlockExplodeEvent e){if(arena(e.getBlock().getWorld())){e.blockList().clear();e.setCancelled(true);}}
  @EventHandler public void burn(BlockBurnEvent e){if(arena(e.getBlock().getWorld()))e.setCancelled(true);}
  @EventHandler public void ignite(BlockIgniteEvent e){if(arena(e.getBlock().getWorld()))e.setCancelled(true);}
  @EventHandler public void change(EntityChangeBlockEvent e){if(arena(e.getBlock().getWorld()))e.setCancelled(true);}
  @EventHandler public void move(PlayerMoveEvent e){Room r=players.get(e.getPlayer().getUniqueId());if(r==null||!r.ready||r.finished)return;
    if(e.getTo().getWorld()!=r.world){e.setCancelled(true);return;}
    if(!r.map.contains(e.getTo())){if(r.running)finish(r,r.members.stream().filter(id->!id.equals(e.getPlayer().getUniqueId())).findFirst().orElse(null));else e.setTo(e.getFrom());}}
  @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void teleport(PlayerTeleportEvent e){
    Room room=players.get(e.getPlayer().getUniqueId());
    if(room!=null&&room.ready&&e.getTo().getWorld()!=room.world)e.setCancelled(true);
  }
  @EventHandler public void quit(PlayerQuitEvent e){leave(e.getPlayer());selections.remove(e.getPlayer().getUniqueId());}
  @EventHandler public void death(PlayerDeathEvent event) {
    Room room=players.get(event.getEntity().getUniqueId());if(room==null)return;
    event.getDrops().clear();event.setDroppedExp(0);event.setDeathMessage(null);
    UUID winner=room.running?room.members.stream().filter(id->!id.equals(event.getEntity().getUniqueId())).findFirst().orElse(null):null;
    finish(room,winner);
  }
  @EventHandler public void command(PlayerCommandPreprocessEvent e){if(!playing(e.getPlayer()))return;String command=e.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
    if(command.equals("/battleinv")&&players.get(e.getPlayer().getUniqueId()).finished)return;
    if((command.equals("/duelslb")||command.equals("/wdlb"))&&e.getPlayer().hasPermission("wild.duels.leaderboard"))return;
    if((command.equals("/duelsmap")||command.equals("/dulesmap"))&&e.getPlayer().hasPermission("wild.duels.map"))return;
    if(!(mode==DuelsMode.FAST_TRAP&&command.equals("/fasttrap"))&&!Arrays.asList("/l","/lobby","/hub","/"+mode.id).contains(command)){e.setCancelled(true);e.getPlayer().sendMessage("§cUse /lobby para sair da partida.");}}

  @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
    if(!(sender instanceof Player)){sender.sendMessage("Use dentro do jogo.");return true;}Player p=(Player)sender;
    if(command.getName().equals("duelslb")) {
      Room room=players.get(p.getUniqueId());
      if(room!=null) {
        if(room.running||room.finished){p.sendMessage("§cConfigure as leaderboards na espera ou no editor.");return true;}
        return leaderboards.command(p,args,room.map.id,room.map.waiting(room.world),false);
      }
      Selection selected=selections.get(p.getUniqueId());
      if(selected!=null&&selected.waiting!=null&&sameWorld(selected,p.getWorld()))
        return leaderboards.command(p,args,selected.id,selected.waiting,true);
      org.bukkit.configuration.ConfigurationSection setup=plugin.getConfig().getConfigurationSection("map-setup");
      if(setup!=null)for(String id:setup.getKeys(false)) {
        Location waiting=readLocation("map-setup."+id+".waiting",p.getWorld());
        if(waiting!=null)return leaderboards.command(p,args,id,waiting,true);
      }
      return leaderboards.command(p,args,null,null,true);
    }
    if(command.getName().equals(mode.id)){if(args.length==1&&args[0].equalsIgnoreCase("sair")){leave(p);returnToLobby.accept(p);}else join(p);return true;}
    if(!p.hasPermission("wild.duels.map")){p.sendMessage("§cSem permissão.");return true;}
    try {
      if(args.length>0&&(args[0].equalsIgnoreCase("editar")||args[0].equalsIgnoreCase("mundo"))) {
        boolean named=args.length==2;
        if((!named&&!args[0].equalsIgnoreCase("editar"))||args.length>2)
          throw new IllegalArgumentException("Use /duelsmap editar <pasta do mapa>.");
        // Validate and load before leaving a match or replacing an editor session.
        br.com.wildmc.duels.room.WildDuelsRoom backend=(br.com.wildmc.duels.room.WildDuelsRoom)plugin;
        Location target=named?backend.editorSpawn(br.com.wildmc.duels.room.EditorWorlds.load(args[1])):backend.editorSpawn();
        leave(p);
        if(!p.teleport(target))throw new IllegalArgumentException("Não foi possível teleportar para o mapa.");
        selections.remove(p.getUniqueId());
        backend.beginEditing(p,target.getWorld());
        previewLeaderboards(p);
        p.sendMessage("§aEditando "+target.getWorld().getName()+". Marque setspawn, setstart 1 e 2, pos1 e pos2. Depois use /duelsmap salvar.");
        return true;
      }
      if(playing(p)){p.sendMessage("§cUse /duelsmap editar <mapa> para sair da sala e configurar.");return true;}
      if(args.length==3&&args[0].equalsIgnoreCase("criar")&&args[1].equalsIgnoreCase(mode.id)){
        if(!args[2].matches("[a-z0-9_-]{1,32}"))throw new IllegalArgumentException("Use um nome com letras minúsculas, números, _ ou -.");
        selections.put(p.getUniqueId(),new Selection(args[2]));p.sendMessage("§aSelecione pos1, pos2, spawn1 e spawn2. Depois use /duelsmap salvar.");return true;}
      if(args.length==0)throw new IllegalArgumentException("Use /duelsmap setspawn, setstart <1|2>, pos1, pos2 ou salvar.");
      Selection s=selections.get(p.getUniqueId());
      if(s==null||!sameWorld(s,p.getWorld())) {
        String id=p.getWorld().getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]","_");
        if(id.length()>32)id=id.substring(0,32);
        s=new Selection(id);String base="map-setup."+id+".";
        s.a=readLocation(base+"pos1",p.getWorld());s.b=readLocation(base+"pos2",p.getWorld());
        s.one=readLocation(base+"start1",p.getWorld());s.two=readLocation(base+"start2",p.getWorld());
        s.waiting=readLocation(base+"waiting",p.getWorld());
        selections.put(p.getUniqueId(),s);
      }
      if(args[0].equalsIgnoreCase("setstart")) {
        if(args.length!=2||(!args[1].equals("1")&&!args[1].equals("2")))
          throw new IllegalArgumentException("Use /duelsmap setstart <1|2>.");
        if(args[1].equals("1"))s.one=p.getLocation();else s.two=p.getLocation();
        saveSelection(s);p.sendMessage("§aPosição de combate "+args[1]+" definida. Use /duelsmap salvar ao terminar.");return true;
      }
      if(args.length!=1)throw new IllegalArgumentException("Use /duelsmap setspawn, setstart <1|2>, pos1, pos2 ou salvar.");
      switch(args[0].toLowerCase(Locale.ROOT)){
        case "pos1":s.a=p.getLocation();break;case "pos2":s.b=p.getLocation();break;
        case "spawn1":s.one=p.getLocation();break;case "spawn2":s.two=p.getLocation();break;
        case "setspawn":s.waiting=p.getLocation();break;
        case "salvar":
          if(s.a==null||s.b==null||s.one==null||s.two==null)throw new IllegalArgumentException("Defina pos1, pos2 e setstart 1 e 2. Use setspawn para marcar a espera.");
          ArenaMap map=mode==DuelsMode.SIMULATOR?ArenaMap.captureComplete(s.id,s.a,s.b,s.one,s.two,s.waiting==null?s.one:s.waiting):ArenaMap.capture(s.id,s.a,s.b,s.one,s.two,s.waiting==null?s.one:s.waiting);if(mode==DuelsMode.SIMULATOR)map=new ArenaMap(map.id, map.id.replace('_',' '),map.width,map.height,map.depth,map.blocks,map.data,map.spawns,map.waiting);map.save(folder);maps.put(map.id,map);
          for(Room cached:new ArrayList<>(rooms))if(cached.members.isEmpty()&&cached.map.id.equals(map.id))dispose(cached);
          replenish();saveSelection(s);selections.remove(p.getUniqueId());
          p.sendMessage("§aMapa salvo! Entre com /"+mode.id+" ou pelo NPC.");return true;
        default:throw new IllegalArgumentException("Use setspawn, setstart <1|2>, pos1, pos2 ou salvar.");
      }saveSelection(s);p.sendMessage("§aPosição definida. Use /duelsmap salvar ao terminar.");
    }catch(IllegalArgumentException|IOException error){p.sendMessage("§c"+error.getMessage());}
    return true;
  }
  public void previewLeaderboards(Player player) {
    org.bukkit.configuration.ConfigurationSection setup=plugin.getConfig().getConfigurationSection("map-setup");
    if(setup!=null)for(String id:setup.getKeys(false)) {
      Location waiting=readLocation("map-setup."+id+".waiting",player.getWorld());
      if(waiting!=null){leaderboards.show(id,waiting,true);return;}
    }
  }
  @Override public void close(){closed=true;leaderboards.close();waitingChat.clear();blockFeedback.close();for(Room r:new ArrayList<>(rooms)){for(UUID id:new ArrayList<>(r.members)){Player p=Bukkit.getPlayer(id);if(p!=null)restore(p,r);}dispose(r);}}
  private boolean sameWorld(Selection s,World world) {
    for(Location at:new Location[]{s.a,s.b,s.one,s.two,s.waiting})if(at!=null&&at.getWorld()!=world)return false;
    return true;
  }
  private Location readLocation(String key,World world) {
    if(!world.getName().equals(plugin.getConfig().getString(key+".world")))return null;
    return new Location(world,plugin.getConfig().getDouble(key+".x"),plugin.getConfig().getDouble(key+".y"),
        plugin.getConfig().getDouble(key+".z"),(float)plugin.getConfig().getDouble(key+".yaw"),(float)plugin.getConfig().getDouble(key+".pitch"));
  }
  private void saveSelection(Selection selection) {
    String[] names={"pos1","pos2","start1","start2","waiting"};
    Location[] locations={selection.a,selection.b,selection.one,selection.two,selection.waiting};
    for(int i=0;i<names.length;i++) {
      Location at=locations[i];if(at==null)continue;String key="map-setup."+selection.id+"."+names[i];
      plugin.getConfig().set(key+".world",at.getWorld().getName());plugin.getConfig().set(key+".x",at.getX());
      plugin.getConfig().set(key+".y",at.getY());plugin.getConfig().set(key+".z",at.getZ());
      plugin.getConfig().set(key+".yaw",at.getYaw());plugin.getConfig().set(key+".pitch",at.getPitch());
    }
    plugin.saveConfig();
  }
  private static final class Selection{final String id;Location a,b,one,two,waiting;Selection(String id){this.id=id;}}
  static final class Room{
    final ArenaMap map;World world;boolean ready,running,counting,finished;
    long startedAt,finishedAt;
    final Set<org.bukkit.entity.Firework> fireworks=new HashSet<>();
    final Map<UUID,UUID> battleSnapshots=new LinkedHashMap<>();
    final List<UUID> fighters=new ArrayList<>();final Map<UUID,String> fighterNames=new HashMap<>();
    final List<UUID> members=new ArrayList<>();final Map<UUID,Saved> saved=new HashMap<>();
    final Map<UUID,Integer> spawnSlots=new HashMap<>();
    final Map<UUID,Scoreboard> boards=new HashMap<>();final Set<Location> placed=new HashSet<>();Room(ArenaMap map){this.map=map;}
  }
  private static final class Saved{
    final Location location;final ItemStack[] items,armor;final GameMode mode;final boolean flight,flying;
    final Scoreboard board;final String tabName;final double health;final int food;final float saturation;final Collection<org.bukkit.potion.PotionEffect> effects;
    Saved(Player p){location=p.getLocation();items=p.getInventory().getContents();armor=p.getInventory().getArmorContents();mode=p.getGameMode();flight=p.getAllowFlight();flying=p.isFlying();board=p.getScoreboard();tabName=p.getPlayerListName();health=p.getHealth();food=p.getFoodLevel();saturation=p.getSaturation();effects=new ArrayList<>(p.getActivePotionEffects());
      for(org.bukkit.potion.PotionEffect effect:effects)p.removePotionEffect(effect.getType());}
    void restore(Player p,Location destination){p.closeInventory();p.setItemOnCursor(null);if(!p.isDead())p.teleport(destination);p.getInventory().setContents(items);p.getInventory().setArmorContents(armor);p.setGameMode(mode);p.setAllowFlight(flight);p.setFlying(flying);p.setFireTicks(0);p.setFallDistance(0);if(!p.isDead())p.setHealth(Math.min(p.getMaxHealth(),health));p.setFoodLevel(food);p.setSaturation(saturation);
      for(org.bukkit.potion.PotionEffect effect:p.getActivePotionEffects())p.removePotionEffect(effect.getType());p.addPotionEffects(effects);p.setScoreboard(board);p.setPlayerListName(tabName);p.updateInventory();}
  }
}
