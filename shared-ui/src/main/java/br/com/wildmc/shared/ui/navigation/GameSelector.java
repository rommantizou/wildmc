package br.com.wildmc.shared.ui.navigation;

import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.platform.config.ServerDirectory;
import br.com.wildmc.platform.network.PlayerCountReply;
import java.io.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

public final class GameSelector implements Listener, PluginMessageListener {
  private final ServerDirectory servers;
  private final JavaPlugin plugin;
  private final Map<String, Integer> counts = new HashMap<>();
  private final String[] modes = {"academy", "hg", "duels", "walls", "party"};
  private final String[] names = {"Academy", "Hunger Games", "Duels", "Walls", "Party Games"};
  private final Material[] materials = {
    Material.ANVIL,
    Material.MUSHROOM_SOUP,
    Material.DIAMOND_SWORD,
    Material.DIAMOND_PICKAXE,
    Material.CAKE
  };
  private final String[][] descriptions = {
    {"Treine sua habilidade de combate", "e aprenda novas habilidades."},
    {
      "Sobreviva a esse modo hardcore",
      "utilizando seus kits, sopase e",
      "estratégias contra seus inimigos."
    },
    {"Dispute com os adversários em", "diversos modos variados."},
    {"Modo de jogo rapido do HG,", "para você que não perde tempo."},
    {"Dispute uma sequência de minigames", "e acumule pontos para vencer."}
  };

  public GameSelector(JavaPlugin plugin) {
    this.plugin = plugin;
    servers = new ServerDirectory(plugin::getConfig);
  }

  public void start() {
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:lobby");
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:connect");
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, "BungeeCord", this);
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              if (Bukkit.getOnlinePlayers().isEmpty()) return;
              Player carrier = Bukkit.getOnlinePlayers().iterator().next();
              for (String mode : modes) message(carrier, "PlayerCount", server(mode));
            },
            20L,
            100L);
  }

  private String server(String mode) {
    return servers.gameServer(mode);
  }

  private void message(Player player, String sub, String argument) {
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      DataOutputStream out = new DataOutputStream(bytes);
      if (sub.equals("Connect") && (argument.equals("hg") || argument.equals("duels"))) {
        out.writeUTF(argument);
        player.sendPluginMessage(plugin, "wild:connect", bytes.toByteArray());
        return;
      }
      out.writeUTF(sub);
      out.writeUTF(argument);
      player.sendPluginMessage(plugin, "BungeeCord", bytes.toByteArray());
    } catch (IOException ex) {
      plugin.getLogger().warning(ex.getMessage());
    }
  }

  private final class Menu implements InventoryHolder {
    final Inventory inventory = Bukkit.createInventory(this, 45, "Selecionar jogo");

    public Inventory getInventory() {
      return inventory;
    }
  }

  private void fill(Menu menu) {
    menu.inventory.setItem(
        4,
        item(
            Material.BOOKSHELF,
            "§aLobby Principal",
            Arrays.asList(
                "§7Volte ao Lobby Principal.",
                "",
                "§7Lá você pode escolher seu próximo",
                "§7destino.",
                "",
                "§eClique aqui para ir!")));
    for (int i = 0; i < modes.length; i++) {
      List<String> lore = new ArrayList<>();
      lore.add("");
      for (String line : descriptions[i]) lore.add("§7" + line);
      lore.add("");
      lore.add("§e▸ Clique aqui para entrar!");
      lore.add("§7" + counts.getOrDefault(modes[i], 0) + " jogando agora!");
      menu.inventory.setItem(20 + i, item(materials[i], "§a" + names[i], lore));
    }
    menu.inventory.setItem(
        40,
        item(
            Material.BREWING_STAND_ITEM,
            "§aSalas customizadas",
            Arrays.asList(
                "§7Jogue em salas criadas pelos",
                "§7jogadores",
                "§7ou crie a sua para jogar com",
                "§7seus amigos.",
                "",
                "§7Exclusivo ao rank §cSAVAGE",
                "",
                "§eBotão direito: §7ver salas abertas",
                "§eBotão esquerdo: §7criar sala")));
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void use(PlayerInteractEvent e) {
    if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)
      return;
    ItemStack item = e.getItem();
    if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) return;
    if (!"§aSelecionar jogo".equals(item.getItemMeta().getDisplayName())) return;
    e.setCancelled(true);
    Menu menu = new Menu();
    fill(menu);
    e.getPlayer().openInventory(menu.inventory);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent e) {
    if (!(e.getView().getTopInventory().getHolder() instanceof Menu)) return;
    e.setCancelled(true);
    Player player = (Player) e.getWhoClicked();
    int slot = e.getRawSlot();
    if (slot == 4) {
      player.closeInventory();
      if (plugin.getName().equals("wild-lobby") && plugin.getConfig().getInt("lobby-id", 1) == 1) {
        player.sendMessage("§cVocê já está neste servidor.");
      } else {
        try {
          ByteArrayOutputStream bytes = new ByteArrayOutputStream();
          DataOutputStream out = new DataOutputStream(bytes);
          out.writeUTF("lobby");
          player.sendPluginMessage(plugin, "wild:lobby", bytes.toByteArray());
        } catch (IOException ex) {
          plugin.getLogger().warning(ex.getMessage());
        }
      }
    } else if (slot >= 20 && slot <= 24) {
      if ((plugin.getName().equals("wild-academy") && modes[slot - 20].equals("academy"))
          || (plugin.getName().equals("wild-hg") && modes[slot - 20].equals("hg"))
          || (plugin.getName().equals("wild-duels") && modes[slot - 20].equals("duels"))) {
        player.sendMessage("§cVocê já está neste servidor.");
      } else {
        message(player, "Connect", server(modes[slot - 20]));
      }
      player.closeInventory();
    } else if (slot == 40) {
      player.sendMessage("§cO sistema de salas customizadas ainda não está disponível.");
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] data) {
    try {
      PlayerCountReply response = PlayerCountReply.read(data);
      if (response == null) return;
      String name = response.server;
      int count = response.players;
      for (String mode : modes) if (server(mode).equals(name)) counts.put(mode, count);
      for (Player viewer : Bukkit.getOnlinePlayers()) {
        InventoryHolder holder = viewer.getOpenInventory().getTopInventory().getHolder();
        if (holder instanceof Menu) fill((Menu) holder);
      }
    } catch (IOException ex) {
      plugin.getLogger().warning("Resposta invalida do proxy");
    }
  }
}
