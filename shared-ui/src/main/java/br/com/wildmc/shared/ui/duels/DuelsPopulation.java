package br.com.wildmc.shared.ui.duels;

import br.com.wildmc.core.WildCorePlugin;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/** Backend heartbeat shared by every Duels lobby; lobby visitors are not counted as fighters. */
public final class DuelsPopulation implements AutoCloseable {
  public interface Connections { Connection open() throws SQLException; }
  private final JavaPlugin plugin;
  private final Repository repository;
  private final Supplier<Map<String,Integer>> publisher;
  private final String server;
  private final ExecutorService worker;
  private final AtomicBoolean busy=new AtomicBoolean();
  private volatile Map<String,Integer> counts=Collections.emptyMap();
  private volatile long updatedAt;
  private org.bukkit.scheduler.BukkitTask task;
  private long lastError;
  public DuelsPopulation(JavaPlugin plugin,Supplier<Map<String,Integer>> publisher) {
    this.plugin=plugin;this.publisher=publisher;
    WildCorePlugin core=(WildCorePlugin)Bukkit.getPluginManager().getPlugin("wild-core");
    repository=new Repository(()->core.database().openConnection());
    server=plugin.getConfig().getString("server-name","duels-room-"+plugin.getServer().getPort());
    worker=Executors.newSingleThreadExecutor(job->{Thread thread=new Thread(job,"wild-duels-population");thread.setDaemon(true);return thread;});
  }
  public void start() {
    task=Bukkit.getScheduler().runTaskTimer(plugin,()->{
      if(!busy.compareAndSet(false,true))return;
      Map<String,Integer> snapshot=publisher==null?null:new HashMap<>(publisher.get());
      worker.execute(()->{
        try {
          repository.initialize();
          if(snapshot!=null)repository.publish(server,snapshot);
          counts=Collections.unmodifiableMap(repository.read());updatedAt=System.currentTimeMillis();
        } catch(Exception error) {
          counts=Collections.emptyMap();updatedAt=0;
          if(System.currentTimeMillis()-lastError>30000) {
            lastError=System.currentTimeMillis();plugin.getLogger().warning("Não foi possível atualizar os jogadores do Duels: "+error.getMessage());
          }
        } finally {busy.set(false);}
      });
    },1,20);
  }
  public int players(String mode,int teamSize) {
    if(System.currentTimeMillis()-updatedAt>10000)return 0;
    return counts.getOrDefault(key(mode,teamSize),0);
  }
  public int players(String mode) {
    int count=0;for(int size:new int[]{1,2,4})count+=players(mode,size);return count;
  }
  public static String key(String mode,int size){return mode+":"+size;}
  @Override public void close() {
    if(task!=null)task.cancel();
    if(publisher!=null)worker.execute(()->{try{repository.remove(server);}catch(SQLException ignored){}});
    worker.shutdown();
    try{if(!worker.awaitTermination(3,TimeUnit.SECONDS))worker.shutdownNow();}
    catch(InterruptedException error){Thread.currentThread().interrupt();worker.shutdownNow();}
  }
  public static final class Repository {
    private final Connections connections;
    private boolean initialized;
    public Repository(Connections connections){this.connections=connections;}
    public void initialize() throws SQLException {
      if(initialized)return;
      try(Connection db=connections.open();Statement sql=db.createStatement()) {
        sql.executeUpdate("CREATE TABLE IF NOT EXISTS wild_duels_population (server_name VARCHAR(64) NOT NULL,mode VARCHAR(32) NOT NULL,team_size INT NOT NULL,players INT NOT NULL,updated_at TIMESTAMP NOT NULL,PRIMARY KEY(server_name,mode,team_size))");
      }
      initialized=true;
    }
    public void publish(String server,Map<String,Integer> values)throws SQLException {
      for(Map.Entry<String,Integer> value:values.entrySet()) {
        if(!value.getKey().matches("[a-z0-9_-]{1,32}:[124]")||value.getValue()==null||value.getValue()<0)
          throw new IllegalArgumentException("Contagem inválida.");
      }
      try(Connection db=connections.open()) {
        db.setAutoCommit(false);
        try {
          try(PreparedStatement delete=db.prepareStatement("DELETE FROM wild_duels_population WHERE server_name=?")) {
            delete.setString(1,server);delete.executeUpdate();
          }
          try(PreparedStatement insert=db.prepareStatement("INSERT INTO wild_duels_population(server_name,mode,team_size,players,updated_at) VALUES(?,?,?,?,CURRENT_TIMESTAMP)")) {
            for(Map.Entry<String,Integer> value:values.entrySet()) {
              String[] key=value.getKey().split(":");insert.setString(1,server);insert.setString(2,key[0]);
              insert.setInt(3,Integer.parseInt(key[1]));insert.setInt(4,value.getValue());insert.addBatch();
            }
            insert.executeBatch();
          }
          db.commit();
        } catch(SQLException|RuntimeException error){db.rollback();throw error;}
      }
    }
    public Map<String,Integer> read()throws SQLException {
      Map<String,Integer> result=new HashMap<>();
      try(Connection db=connections.open();PreparedStatement sql=db.prepareStatement("SELECT mode,team_size,SUM(players) FROM wild_duels_population WHERE updated_at>=? GROUP BY mode,team_size")) {
        sql.setTimestamp(1,new Timestamp(System.currentTimeMillis()-10000));
        try(ResultSet rows=sql.executeQuery()) {while(rows.next())result.put(key(rows.getString(1),rows.getInt(2)),rows.getInt(3));}
      }
      return result;
    }
    public void remove(String server)throws SQLException {
      try(Connection db=connections.open();PreparedStatement sql=db.prepareStatement("DELETE FROM wild_duels_population WHERE server_name=?")) {
        sql.setString(1,server);sql.executeUpdate();
      }
    }
  }
}
