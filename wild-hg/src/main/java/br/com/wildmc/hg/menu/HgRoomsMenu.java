package br.com.wildmc.hg.menu;

import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.platform.network.HgRoomDirectory;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class HgRoomsMenu implements Listener {
  private final JavaPlugin plugin;
  private final HgRoomDirectory directory;
  private final AtomicBoolean loading = new AtomicBoolean();
  private List<HgRoomDirectory.Room> rooms = Collections.emptyList();
  private boolean healthy;
  private long refreshedAt;

  public HgRoomsMenu(JavaPlugin plugin) {
    this.plugin = plugin;
    WildCorePlugin core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    directory = new HgRoomDirectory(() -> core.database().openConnection());
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:connect");
    Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 40L);
  }

  private void refresh() {
    if (!loading.compareAndSet(false, true)) return;
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            () -> {
              List<HgRoomDirectory.Room> result;
              boolean success;
              try {
                directory.initialize();
                result = directory.rooms();
                success = true;
              } catch (Exception error) {
                result = Collections.emptyList();
                success = false;
              }
              final List<HgRoomDirectory.Room> snapshot = result;
              final boolean available = success;
              if (!plugin.isEnabled()) {
                loading.set(false);
                return;
              }
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        rooms = snapshot;
                        healthy = available;
                        refreshedAt = System.currentTimeMillis();
                        loading.set(false);
                        for (Player player : Bukkit.getOnlinePlayers()) {
                          InventoryHolder holder =
                              player.getOpenInventory().getTopInventory().getHolder();
                          if (holder instanceof Menu) fill((Menu) holder);
                        }
                      });
            });
  }

  public int players() {
    if(!healthy||System.currentTimeMillis()-refreshedAt>10000)return 0;
    return rooms.stream().mapToInt(room->Math.max(0,room.players)).sum();
  }

  public void open(Player player) {
    Menu menu = new Menu();
    fill(menu);
    player.openInventory(menu.inventory);
    refresh();
  }

  private void fill(Menu menu) {
    menu.inventory.clear();
    menu.destinations.clear();
    Set<Integer> ids = new TreeSet<>();
    ids.add(1);
    for (HgRoomDirectory.Room room : rooms) ids.add(room.id);
    int index = 0;
    for (int id : ids) {
      if (index >= 7) break;
      int slot = 11 + index++;
      HgRoomDirectory.Room room = rooms.stream().filter(r -> r.id == id).findFirst().orElse(null);
      boolean available = healthy && room != null && room.available();
      String state =
          room == null
              ? "§cSala desligada."
              : room.state.equals("WAITING")
                  ? (available ? "§aAguardando por jogadores..." : "§cSala lotada.")
                  : room.state.equals("PREPARING")
                      ? "§ePreparando sala..."
                      : "§cSala indisponível.";
      menu.inventory.setItem(
          slot,
          item(
              Material.STAINED_GLASS_PANE,
              1,
              available ? 5 : 14,
              (available ? "§a" : "§c") + "HG #" + id,
              state,
              "§e" + (room == null ? 0 : room.players) + " aguardando."));
      if (available) menu.destinations.put(slot, room);
    }
    menu.inventory.setItem(
        31,
        item(
            Material.SLIME_BALL,
            1,
            0,
            "§bPartida rápida",
            "§7Clique para entrar em uma partida",
            "§7disponível."));
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    if (event.isShiftClick() || (!event.isLeftClick() && !event.isRightClick())) return;
    Player player = (Player) event.getWhoClicked();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    int slot = event.getRawSlot();
    HgRoomDirectory.Room room =
        slot == 31 ? HgRoomDirectory.quick(rooms) : menu.destinations.get(slot);
    if (room == null || !healthy || System.currentTimeMillis() - refreshedAt > 10000) {
      if (slot == 31 || slot >= 11 && slot <= 17)
        player.sendMessage("§cNenhuma sala de HG está disponível no momento.");
      return;
    }
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      new DataOutputStream(bytes).writeUTF(room.server);
      player.sendPluginMessage(plugin, "wild:connect", bytes.toByteArray());
      player.closeInventory();
    } catch (IOException error) {
      player.sendMessage("§cNão foi possível conectar à sala.");
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  private static final class Menu implements InventoryHolder {
    final Inventory inventory = Bukkit.createInventory(this, 36, "Salas de HG");
    final Map<Integer, HgRoomDirectory.Room> destinations = new HashMap<>();

    public Inventory getInventory() {
      return inventory;
    }
  }
}
