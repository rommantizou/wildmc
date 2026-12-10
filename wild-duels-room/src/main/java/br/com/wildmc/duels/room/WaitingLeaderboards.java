package br.com.wildmc.duels.room;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.duels.model.DuelsMode;
import br.com.wildmc.platform.entity.SharedEntities;
import br.com.wildmc.platform.leaderboard.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Packet holograms exist independently in each waiting arena and close at combat start. */
public final class WaitingLeaderboards implements AutoCloseable,TabCompleter {
  private final JavaPlugin plugin;
  private final DuelsMode mode;
  private final SharedEntities entities;
  private final DuelsRankings repository;
  private final Map<World,View> views=new HashMap<>();
  private Map<String,List<String>> results=Collections.emptyMap();
  private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"wild-duels-rankings");t.setDaemon(true);return t;});
  private volatile boolean closed;
  private boolean busy;
  private org.bukkit.scheduler.BukkitTask task;
  public WaitingLeaderboards(JavaPlugin plugin,DuelsMode mode) {
    this.plugin=plugin;this.mode=mode;
    WildCorePlugin core=(WildCorePlugin)Bukkit.getPluginManager().getPlugin("wild-core");
    entities=core.services().get(SharedEntities.class);
    repository=new DuelsRankings(core.database()::openConnection);
  }
  public void start() {
    plugin.getCommand("duelslb").setTabCompleter(this);
    task=Bukkit.getScheduler().runTaskTimer(plugin,this::refresh,1,600);
  }
  static String title(DuelsMode mode,String team,String metric) {
    String name=RoomMode.title(mode);
    return name+" "+team.toUpperCase(Locale.ROOT)+" "+metric.toUpperCase(Locale.ROOT);
  }
  private static boolean metric(String value){return value.equals("rating")||value.equals("winstreak");}
  private static boolean team(String value){return value.equals("1v1")||value.equals("2v2");}
  private final class View implements AutoCloseable {
    final String map;final Location anchor;final boolean editor;
    final Map<String,LeaderboardDisplay> boards=new LinkedHashMap<>();
    View(String map,Location anchor,boolean editor){this.map=map;this.anchor=anchor.clone();this.editor=editor;}
    void render(){boards.forEach((key,board)->board.results(Collections.singletonMap(key,results.getOrDefault(key,Collections.emptyList()))));}
    public void close(){boards.values().forEach(LeaderboardDisplay::close);boards.clear();}
  }
  public void show(String map,Location waiting,boolean editor) {
    hide(waiting.getWorld());if(closed)return;
    View view=new View(map,waiting,editor);views.put(waiting.getWorld(),view);
    String active=plugin.getConfig().getInt("team-size",1)==2?"2v2":"1v1";
    for(String team:Arrays.asList("1v1","2v2"))for(String metric:Arrays.asList("rating","winstreak")) {
      if(!editor&&!team.equals(active))continue;
      String path="waiting-leaderboards."+map+"."+team+"."+metric;
      if(!plugin.getConfig().isConfigurationSection(path))continue;
      Location at=waiting.clone().add(plugin.getConfig().getDouble(path+".x"),plugin.getConfig().getDouble(path+".y"),plugin.getConfig().getDouble(path+".z"));
      String key=team+"."+metric;
      view.boards.put(key,new LeaderboardDisplay(entities,plugin,at,
          Collections.singletonList(new LeaderboardState.Category(key,title(mode,team,metric),metric)),key,10,10,ignored->{}));
    }
    view.render();
  }
  public void hide(World world){View view=views.remove(world);if(view!=null)view.close();}
  private void rebuild(String map) {
    for(View view:new ArrayList<>(views.values()))if(view.map.equals(map))show(map,view.anchor,view.editor);
  }
  public boolean command(CommandSender sender,String[] args,String map,Location waiting,boolean editor) {
    if(!sender.hasPermission("wild.duels.leaderboard")){sender.sendMessage("§cSem permissão.");return true;}
    if(map==null||waiting==null){sender.sendMessage("§cAbra /duelsmap editar <mapa> e defina /duelsmap setspawn primeiro.");return true;}
    if(args.length==1&&args[0].equalsIgnoreCase("list")) {
      for(String team:Arrays.asList("1v1","2v2"))for(String metric:Arrays.asList("rating","winstreak"))
        if(plugin.getConfig().contains("waiting-leaderboards."+map+"."+team+"."+metric))sender.sendMessage("§e"+title(mode,team,metric));
      return true;
    }
    if(args.length==3&&(args[0].equalsIgnoreCase("set")||args[0].equalsIgnoreCase("remove"))) {
      String metric=args[1].toLowerCase(Locale.ROOT),team=args[2].toLowerCase(Locale.ROOT);
      if(metric(metric)&&team(team)&&sender instanceof Player) {
        String path="waiting-leaderboards."+map+"."+team+"."+metric;
        if(args[0].equalsIgnoreCase("remove"))plugin.getConfig().set(path,null);
        else {
          Location at=((Player)sender).getLocation().clone().add(0,2.8,0);
          if(at.getWorld()!=waiting.getWorld()){sender.sendMessage("§cEntre no mapa antes de posicionar.");return true;}
          plugin.getConfig().set(path+".x",at.getX()-waiting.getX());
          plugin.getConfig().set(path+".y",at.getY()-waiting.getY());
          plugin.getConfig().set(path+".z",at.getZ()-waiting.getZ());
        }
        plugin.saveConfig();rebuild(map);
        show(map,waiting,editor);
        sender.sendMessage("§aLeaderboard "+(args[0].equalsIgnoreCase("set")?"posicionada: ":"removida: ")+title(mode,team,metric));
        return true;
      }
    }
    sender.sendMessage("§e/duelslb set <rating|winstreak> <1v1|2v2>");
    sender.sendMessage("§e/duelslb remove <rating|winstreak> <1v1|2v2> | /duelslb list");
    return true;
  }
  private void refresh() {
    if(closed||busy)return;busy=true;
    worker.execute(()->{
      try {
        Map<String,List<String>> loaded=repository.read(mode.id);
        if(!closed&&plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{
          busy=false;if(closed)return;results=loaded;views.values().forEach(View::render);
        });
      } catch(Exception error) {
        if(!closed&&plugin.isEnabled()) {
          plugin.getLogger().warning("Falha ao consultar leaderboards Duels: "+error.getClass().getSimpleName());
          Bukkit.getScheduler().runTask(plugin,()->busy=false);
        }
      }
    });
  }
  public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
    if(!sender.hasPermission("wild.duels.leaderboard")||args.length==0)return Collections.emptyList();
    List<String> values=new ArrayList<>();
    if(args.length==1)values.addAll(Arrays.asList("set","remove","list"));
    if(args.length==2)values.addAll(Arrays.asList("rating","winstreak"));
    if(args.length==3)values.addAll(Arrays.asList("1v1","2v2"));
    values.removeIf(v->!v.startsWith(args[args.length-1].toLowerCase(Locale.ROOT)));return values;
  }
  public void close(){closed=true;if(task!=null)task.cancel();worker.shutdownNow();for(View view:views.values())view.close();views.clear();}
}
