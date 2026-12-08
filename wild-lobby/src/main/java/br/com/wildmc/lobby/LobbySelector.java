package br.com.wildmc.lobby;

import br.com.wildmc.platform.network.PlayerCountReply;
import java.io.*;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class LobbySelector implements Listener, org.bukkit.plugin.messaging.PluginMessageListener {
  private final Map<Integer, Integer> counts = new HashMap<>();
  private final WildLobbyPlugin plugin;

  LobbySelector(WildLobbyPlugin plugin) {
    this.plugin = plugin;
  }

  void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:lobby");
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, "BungeeCord", this);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              if (Bukkit.getOnlinePlayers().isEmpty()) return;
              Player carrier = Bukkit.getOnlinePlayers().iterator().next();
              for (int id = 1; id <= 5; id++)
                try {
                  ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                  DataOutputStream out = new DataOutputStream(bytes);
                  out.writeUTF("PlayerCount");
                  out.writeUTF(id == 1 ? "lobby" : "lobby-" + id);
                  carrier.sendPluginMessage(plugin, "BungeeCord", bytes.toByteArray());
                } catch (IOException ex) {
                  plugin.getLogger().warning(ex.getMessage());
                }
            },
            1L,
            100L);
  }

  private final class Menu implements InventoryHolder {
    final Inventory inventory = Bukkit.createInventory(this, 36, "Selecionar lobby");

    public Inventory getInventory() {
      return inventory;
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void use(PlayerInteractEvent e) {
    if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)
      return;
    ItemStack held = e.getItem();
    if (held == null
        || held.getType() != Material.WATCH
        || !held.hasItemMeta()
        || !"§aSeletor de lobbies".equals(held.getItemMeta().getDisplayName())) return;
    e.setCancelled(true);
    Menu menu = new Menu();
    fill(menu);
    e.getPlayer().openInventory(menu.inventory);
  }

  private void fill(Menu menu) {
    int current = plugin.getConfig().getInt("lobby-id", 1);
    for (int id = 1; id <= 5; id++) {
      boolean selected = id == current;
      ItemStack pane = new ItemStack(Material.STAINED_GLASS_PANE, 1, (short) (selected ? 5 : 7));
      ItemMeta meta = pane.getItemMeta();
      meta.setDisplayName("§aWild Lobby #" + id);
      String online =
          id == current
              ? Integer.toString(Bukkit.getOnlinePlayers().size())
              : counts.containsKey(id) ? Integer.toString(counts.get(id)) : "?";
      meta.setLore(
          Arrays.asList(
              "§7Players: " + online + "/" + plugin.getConfig().getInt("lobby-capacity", 30),
              "",
              selected ? "§aVocê está neste lobby." : "§eClique para conectar!"));
      pane.setItemMeta(meta);
      menu.inventory.setItem(10 + id, pane);
    }
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] data) {
    try {
      PlayerCountReply response = PlayerCountReply.read(data);
      if (response == null) return;
      String server = response.server;
      int count = response.players;
      for (int id = 1; id <= 5; id++)
        if (server.equals(id == 1 ? "lobby" : "lobby-" + id)) counts.put(id, count);
      for (Player viewer : Bukkit.getOnlinePlayers()) {
        InventoryHolder holder = viewer.getOpenInventory().getTopInventory().getHolder();
        if (holder instanceof Menu) fill((Menu) holder);
      }
    } catch (IOException ex) {
      plugin.getLogger().warning("Resposta invalida do proxy");
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent e) {
    if (!(e.getView().getTopInventory().getHolder() instanceof Menu)) return;
    e.setCancelled(true);
    int slot = e.getRawSlot();
    if (slot < 11 || slot > 15) return;
    int id = slot - 10;
    Player player = (Player) e.getWhoClicked();
    if (id == plugin.getConfig().getInt("lobby-id", 1)) {
      player.sendMessage("§cVocê já está neste lobby.");
      return;
    }
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      DataOutputStream out = new DataOutputStream(bytes);
      out.writeUTF(id == 1 ? "lobby" : "lobby-" + id);
      player.sendPluginMessage(plugin, "wild:lobby", bytes.toByteArray());
      player.closeInventory();
    } catch (IOException exception) {
      player.sendMessage("§cNão foi possível conectar ao lobby.");
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
  }
}
