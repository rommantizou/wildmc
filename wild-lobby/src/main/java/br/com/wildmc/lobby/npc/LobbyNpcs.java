package br.com.wildmc.lobby.npc;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.lobby.WildLobbyPlugin;
import br.com.wildmc.lobby.menu.WallsMenu;
import br.com.wildmc.lobby.shop.ShopMenus;
import br.com.wildmc.platform.config.ServerDirectory;
import br.com.wildmc.platform.entity.*;
import br.com.wildmc.platform.network.PlayerCountReply;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.messaging.PluginMessageListener;

public final class LobbyNpcs implements CommandExecutor, PluginMessageListener {
  private final ServerDirectory servers;
  private final WildLobbyPlugin plugin;
  private final ShopMenus shop;
  private final WallsMenu walls;
  private final SharedEntities entities;
  private final NpcStore store;
  private final Map<Integer, Npc> npcs = new LinkedHashMap<>();
  private final Map<String, Integer> counts = new HashMap<>();
  private final Set<String> modes =
      new LinkedHashSet<>(Arrays.asList("duels", "academy", "walls", "hg", "loja"));

  public LobbyNpcs(WildLobbyPlugin plugin, ShopMenus shop, WallsMenu walls) {
    this.plugin = plugin;
    servers = new ServerDirectory(plugin::getConfig);
    this.shop = shop;
    this.walls = walls;
    entities =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(SharedEntities.class);
    store = new NpcStore(plugin);
  }

  public void start() {
    plugin.getCommand("wnpc").setExecutor(this);
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "wild:connect");
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, "BungeeCord", this);
    for (NpcStore.Entry entry : store.load(modes)) npcs.put(entry.id, new Npc(entry));
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              if (Bukkit.getOnlinePlayers().isEmpty()) return;
              Player carrier = Bukkit.getOnlinePlayers().iterator().next();
              for (String mode : modes) {
                if (mode.equals("loja")) continue;
                try {
                  ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                  DataOutputStream out = new DataOutputStream(buffer);
                  out.writeUTF("PlayerCount");
                  out.writeUTF(server(mode));
                  carrier.sendPluginMessage(plugin, "BungeeCord", buffer.toByteArray());
                } catch (IOException exception) {
                  plugin.getLogger().warning(exception.getMessage());
                }
              }
            },
            20L,
            100L);
  }

  private String server(String mode) {
    return servers.npcServer(mode);
  }

  private final class Npc {
    final NpcStore.Entry entry;
    final PlayerNpc visual;

    Npc(NpcStore.Entry entry) {
      this.entry = entry;
      String mode = entry.mode;
      boolean shopNpc = mode.equals("loja");
      Material item =
          shopNpc
              ? null
              : mode.equals("duels")
                  ? Material.STONE_SWORD
                  : mode.equals("academy")
                      ? Material.ANVIL
                      : mode.equals("walls") ? Material.DIAMOND_PICKAXE : Material.MUSHROOM_SOUP;
      visual =
          entities.npc(
              plugin,
              UUID.nameUUIDFromBytes(("wild-npc-" + entry.id).getBytes(StandardCharsets.UTF_8)),
              "wnpc" + entry.id,
              "wnpcHidden",
              entry.location(),
              plugin.getConfig().getString("npc-textures." + mode + ".value"),
              plugin.getConfig().getString("npc-textures." + mode + ".signature"),
              item == null ? null : new ItemStack(item),
              Arrays.asList(
                  new TextLine(
                      1.15, shopNpc ? "§2§lLOJA" : "§2§l" + mode.toUpperCase(Locale.ROOT), false),
                  new TextLine(
                      .9,
                      shopNpc
                          ? "§eClique para comprar!"
                          : "§e" + counts.getOrDefault(mode, 0) + " jogando",
                      false)),
              player -> {
                if (shopNpc) shop.open(player);
                else if (mode.equals("walls")) walls.open(player);
                else connect(player, mode);
              });
    }
  }

  private void connect(Player player, String mode) {
    String server = server(mode);
    try {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      DataOutputStream out = new DataOutputStream(buffer);
      out.writeUTF(server);
      player.sendPluginMessage(plugin, "wild:connect", buffer.toByteArray());
    } catch (IOException exception) {
      player.sendMessage("§cO servidor " + server + " está desligado.");
      plugin.getLogger().warning("Falha ao solicitar conexão pelo NPC.");
    }
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] data) {
    try {
      PlayerCountReply response = PlayerCountReply.read(data);
      if (response == null) return;
      String server = response.server;
      int online = response.players;
      for (String mode : modes)
        if (!mode.equals("loja") && server.equalsIgnoreCase(server(mode))) {
          counts.put(mode, online);
          for (Npc npc : npcs.values())
            if (npc.entry.mode.equals(mode)) npc.visual.text(1, "§e" + online + " jogando");
        }
    } catch (IOException exception) {
      plugin.getLogger().warning("Resposta invalida do proxy");
    }
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.lobby.npc")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      for (Npc npc : npcs.values())
        sender.sendMessage("§e#" + npc.entry.id + " §2" + npc.entry.mode);
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        Npc npc = npcs.get(id);
        if (npc == null) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        store.remove(id);
        npcs.remove(id);
        npc.visual.close();
        sender.sendMessage("§aNPC #" + id + " removido.");
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cInforme um ID numerico.");
      }
      return true;
    }
    if (args.length == 2
        && args[0].equalsIgnoreCase("set")
        && sender instanceof Player
        && modes.contains(args[1].toLowerCase(Locale.ROOT))) {
      String mode = args[1].toLowerCase(Locale.ROOT);
      NpcStore.Entry entry = store.create(mode, ((Player) sender).getLocation());
      npcs.put(entry.id, new Npc(entry));
      sender.sendMessage("§aNPC criado: #" + entry.id + " (" + mode + ")");
      return true;
    }
    sender.sendMessage(
        "§e/wnpc set <duels|academy|walls|hg|loja> | /wnpc remove <id> | /wnpc list");
    return true;
  }
}
