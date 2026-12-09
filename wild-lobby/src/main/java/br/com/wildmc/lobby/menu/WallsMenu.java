package br.com.wildmc.lobby.menu;

import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.platform.network.PlayerCountReply;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

public final class WallsMenu implements Listener, PluginMessageListener {
  private static final String[] MODES = {"solo", "duplas", "trios", "quartetos"};
  private static final String[] NAMES = {"Solo", "Duplas", "Trios", "Quartetos"};
  private static final int[] SLOTS = {10, 12, 14, 16};
  private final JavaPlugin plugin;
  private final Map<String, Integer> counts = new HashMap<>();

  public WallsMenu(JavaPlugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:connect");
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, "BungeeCord", this);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              if (!Bukkit.getOnlinePlayers().isEmpty())
                requestCounts(Bukkit.getOnlinePlayers().iterator().next());
            },
            20L,
            100L);
  }

  private String server(int mode) {
    String value = plugin.getConfig().getString("walls-servers." + MODES[mode], "").trim();
    return value.isEmpty() ? "walls-" + MODES[mode] : value;
  }

  private void requestCounts(Player carrier) {
    for (int i = 0; i < MODES.length; i++) {
      String server = server(i);
      try {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeUTF("PlayerCount");
        out.writeUTF(server);
        carrier.sendPluginMessage(plugin, "BungeeCord", bytes.toByteArray());
      } catch (IOException exception) {
        plugin.getLogger().warning("Falha ao consultar jogadores do Walls.");
      }
    }
  }

  public void open(Player player) {
    Menu menu = new Menu();
    fill(menu);
    player.openInventory(menu.inventory);
    requestCounts(player);
  }

  private void fill(Menu menu) {
    for (int i = 0; i < MODES.length; i++)
      menu.inventory.setItem(
          SLOTS[i],
          item(
              Material.DIAMOND_PICKAXE,
              i + 1,
              0,
              "§a" + NAMES[i],
              "",
              "§e▸ Clique aqui para jogar!",
              "§7" + counts.getOrDefault(server(i), 0) + " jogando agora!"));
  }

  private final class Menu implements InventoryHolder {
    final Inventory inventory = Bukkit.createInventory(this, 27, "Walls");

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    int mode = -1;
    for (int i = 0; i < SLOTS.length; i++) if (event.getRawSlot() == SLOTS[i]) mode = i;
    if (mode < 0) return;
    Player player = (Player) event.getWhoClicked();
    String target = server(mode);
    player.closeInventory();
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      new DataOutputStream(bytes).writeUTF(target);
      player.sendPluginMessage(plugin, "wild:connect", bytes.toByteArray());
    } catch (IOException exception) {
      player.sendMessage("§cO servidor " + target + " está desligado.");
      plugin.getLogger().warning("Falha ao solicitar conexão pelo menu Walls.");
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] data) {
    if (!channel.equals("BungeeCord")) return;
    try {
      PlayerCountReply reply = PlayerCountReply.read(data);
      if (reply == null) return;
      boolean matches = false;
      for (int i = 0; i < MODES.length; i++)
        if (server(i).equalsIgnoreCase(reply.server)) {
          counts.put(server(i), reply.players);
          matches = true;
        }
      if (!matches) return;
      for (Player viewer : Bukkit.getOnlinePlayers()) {
        InventoryHolder holder = viewer.getOpenInventory().getTopInventory().getHolder();
        if (holder instanceof Menu) fill((Menu) holder);
      }
    } catch (IOException exception) {
      plugin.getLogger().warning("Resposta inválida de jogadores do Walls.");
    }
  }
}
