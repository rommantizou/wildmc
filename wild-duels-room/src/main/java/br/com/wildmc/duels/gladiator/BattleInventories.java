package br.com.wildmc.duels.gladiator;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;

/** Immutable, participant-only snapshots: viewing cannot remove combat items. */
public final class BattleInventories implements Listener {
  private final Map<UUID,Snapshot> snapshots=new HashMap<>();
  private final JavaPlugin plugin;
  public BattleInventories(JavaPlugin plugin) { this.plugin=plugin; }
  public void start() {
    Bukkit.getPluginManager().registerEvents(this,plugin);
    plugin.getCommand("battleinv").setExecutor((sender,command,label,args)->{
      if(!(sender instanceof Player))return true;
      Player player=(Player)sender;Snapshot snapshot=null;
      if(args.length==1)try{snapshot=snapshots.get(UUID.fromString(args[0]));}catch(IllegalArgumentException ignored){}
      if(snapshot==null||!snapshot.viewers.contains(player.getUniqueId())){
        player.sendMessage("§cEsse inventário não está disponível.");return true;
      }
      player.openInventory(snapshot.inventory);return true;
    });
  }
  public UUID capture(Player player,Collection<UUID> viewers) {
    UUID token=UUID.randomUUID();snapshots.put(token,new Snapshot(player,viewers));
    Bukkit.getScheduler().runTaskLater(plugin,()->snapshots.remove(token),20L*300);return token;
  }
  public void openSelection(Player player,Map<UUID,UUID> tokens,Map<UUID,String> names) {
    Selection menu=new Selection();int slot=11;
    for(Map.Entry<UUID,UUID> entry:tokens.entrySet()) {
      Snapshot snapshot=snapshots.get(entry.getValue());
      if(snapshot==null||!snapshot.viewers.contains(player.getUniqueId()))continue;
      ItemStack head=new ItemStack(Material.SKULL_ITEM,1,(short)3);
      org.bukkit.inventory.meta.SkullMeta meta=(org.bukkit.inventory.meta.SkullMeta)head.getItemMeta();
      meta.setDisplayName(names.get(entry.getKey()));meta.setLore(Collections.singletonList("§7Clique para consultar."));
      head.setItemMeta(meta);menu.inventory.setItem(slot,head);menu.tokens.put(slot,entry.getValue());slot+=4;
    }
    player.openInventory(menu.inventory);
  }
  @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent event) {
    if(event.getView().getTopInventory().getHolder() instanceof Snapshot)event.setCancelled(true);
    if(event.getView().getTopInventory().getHolder() instanceof Selection) {
      event.setCancelled(true);Selection menu=(Selection)event.getView().getTopInventory().getHolder();
      UUID token=menu.tokens.get(event.getRawSlot());if(token==null)return;
      Player player=(Player)event.getWhoClicked();
      Bukkit.getScheduler().runTask(plugin,()->{
        Snapshot snapshot=snapshots.get(token);
        if(player.isOnline()&&player.getOpenInventory().getTopInventory().getHolder()==menu
            &&snapshot!=null&&snapshot.viewers.contains(player.getUniqueId()))player.openInventory(snapshot.inventory);
      });
    }
  }
  @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent event) {
    if(event.getView().getTopInventory().getHolder() instanceof Snapshot
        ||event.getView().getTopInventory().getHolder() instanceof Selection)event.setCancelled(true);
  }
  private static final class Selection implements InventoryHolder {
    final Inventory inventory=Bukkit.createInventory(this,27,"Inventários de batalha");
    final Map<Integer,UUID> tokens=new HashMap<>();
    @Override public Inventory getInventory(){return inventory;}
  }
  private static final class Snapshot implements InventoryHolder {
    final Set<UUID> viewers;
    final Inventory inventory;
    Snapshot(Player player,Collection<UUID> viewers) {
      this.viewers=new HashSet<>(viewers);
      inventory=Bukkit.createInventory(this,54,"Inventário: "+player.getName());
      for(int slot=0;slot<36;slot++) {
        ItemStack item=player.getInventory().getItem(slot);
        if(item!=null)inventory.setItem(slot<9?36+slot:slot-9,item.clone());
      }
      ItemStack[] armor=player.getInventory().getArmorContents();
      for(int slot=0;slot<4;slot++)if(armor[3-slot]!=null)inventory.setItem(45+slot,armor[3-slot].clone());
    }
    @Override public Inventory getInventory(){return inventory;}
  }
}
