package br.com.wildmc.shared.ui;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.TagService;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class ProfileMenus implements Listener, CommandExecutor {
  private final JavaPlugin plugin;
  private final File file;
  private final YamlConfiguration data = new YamlConfiguration();
  private final Map<UUID, Boolean> chat = new ConcurrentHashMap<>();
  private final SkinLibrary skins;
  private final br.com.wildmc.core.service.PlayerDataService shared;
  private final String[] keys = {
    "chat", "private-messages", "statistics", "extra-info", "clan-tag", "join-announcement"
  };
  private final String[] prefNames = {
    "Bate-papo",
    "Mensagens privadas",
    "Visibilidade de estatísticas",
    "Informações extras",
    "Exibir Tag do Clan",
    "Anunciar ao entrar no lobby"
  };
  private final Material[] prefIcons = {
    Material.BOOK_AND_QUILL,
    Material.SIGN,
    Material.HOPPER,
    Material.PAPER,
    Material.NAME_TAG,
    Material.NOTE_BLOCK
  };
  private final String[][] prefLore = {
    {"Visualize o bate-papo geral."},
    {"Permita o recebimento de mensagens", "privadas."},
    {"Permita outros jogadores olharem", "as suas estatísticas."},
    {
      "Visualizar informações extras",
      "como a vida recuperada ao tomar",
      "uma sopa e o tempo de recarga",
      "dos kits e itens especiais."
    },
    {"Exibe ou oculta sua tag do", "clan."},
    {"Anuncia sua entrada no lobby."}
  };
  private final String[] skinNames = {
    "AlyssonB",
    "Biel",
    "BlackoutZ",
    "Crowley",
    "Daaarkey",
    "DoutorBiscoito",
    "Fabio",
    "JacksterPvP",
    "LKPVP",
    "Maath",
    "Navegando",
    "Neoxgamer_",
    "Ninxzz",
    "Plasmah",
    "PomboPomboPombo",
    "ReFleTz",
    "SpectroPlayer",
    "Spop",
    "Spopa",
    "TheCaioX",
    "Xuump",
    "Yukirito",
    "gayzmcgee",
    "Maathzao",
    "marlindo",
    "neextyz",
    "pepeyzx",
    "v1tor"
  };
  private final String[] colorNames = {
    "Vermelho Claro",
    "Verde Claro",
    "Amarelo",
    "Dourado",
    "Verde Escuro",
    "Rosa",
    "Roxo",
    "Azul Claro",
    "Ciano",
    "Branco",
    "Azul",
    "Azul Escuro",
    "Vermelho Escuro",
    "Preto",
    "Cinza Claro",
    "Cinza Escuro"
  };
  private final String[] colors = {
    "c", "a", "e", "6", "2", "d", "5", "b", "3", "f", "9", "1", "4", "0", "7", "8"
  };
  private final int[] dye = {1, 10, 11, 14, 2, 9, 5, 12, 6, 15, 4, 4, 1, 0, 7, 8};
  private final int[] colorSlots = {12, 13, 14, 15, 16, 21, 22, 23, 24, 25, 30, 31, 32, 33, 34, 39};

  public ProfileMenus(JavaPlugin plugin) {
    this.plugin = plugin;
    file = new File(plugin.getDataFolder(), "profiles.yml");
    skins = new SkinLibrary(plugin);
    shared =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(br.com.wildmc.core.service.PlayerDataService.class);
    shared.migrate(file, "profile");
  }

  public void start() {
    if (file.exists())
      try (Reader reader =
          new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
        data.load(reader);
      } catch (Exception ex) {
        throw new IllegalStateException("Falha ao ler profiles.yml", ex);
      }
    Bukkit.getPluginManager().registerEvents(this, plugin);
    plugin.getCommand("perfil").setExecutor(this);
    plugin.getCommand("prefs").setExecutor(this);
    plugin.getCommand("skin").setExecutor(this);
    plugin.getCommand("statistics").setExecutor(this);
    skins.start();
    skins.preload(
        skinNames,
        () -> {
          for (Player viewer : Bukkit.getOnlinePlayers()) {
            InventoryHolder holder = viewer.getOpenInventory().getTopInventory().getHolder();
            if (holder instanceof Menu && ((Menu) holder).type.equals("skins")) {
              Menu menu = (Menu) holder;
              fillSkins(menu);
            }
          }
        });
    for (Player player : Bukkit.getOnlinePlayers()) record(player);
  }

  private String path(Player p) {
    return p.getUniqueId().toString();
  }

  private boolean pref(Player p, String key) {
    return data.getBoolean(path(p) + ".prefs." + key, true);
  }

  private void save(Player player) {
    YamlConfiguration row = new YamlConfiguration();
    org.bukkit.configuration.ConfigurationSection section =
        data.getConfigurationSection(path(player));
    if (section != null)
      for (Map.Entry<String, Object> entry : section.getValues(true).entrySet()) {
        if (!(entry.getValue() instanceof org.bukkit.configuration.ConfigurationSection))
          row.set(entry.getKey(), entry.getValue());
      }
    shared.put(player.getUniqueId(), "profile", row);
    try (Writer writer =
        new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
      writer.write(data.saveToString());
    } catch (IOException ex) {
      plugin.getLogger().log(java.util.logging.Level.SEVERE, "Falha ao salvar perfil", ex);
    }
  }

  private void record(Player p) {
    String base = path(p);
    data.set(base, null);
    YamlConfiguration row = shared.get(p.getUniqueId(), "profile");
    for (Map.Entry<String, Object> entry : row.getValues(true).entrySet()) {
      if (!(entry.getValue() instanceof org.bukkit.configuration.ConfigurationSection))
        data.set(base + "." + entry.getKey(), entry.getValue());
    }
    if (!data.contains(base + ".first-login"))
      data.set(
          base + ".first-login",
          p.hasPlayedBefore() ? p.getFirstPlayed() : System.currentTimeMillis());
    data.set(base + ".last-login", System.currentTimeMillis());
    chat.put(p.getUniqueId(), pref(p, "chat"));
    save(p);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void join(PlayerJoinEvent e) {
    e.setJoinMessage(null);
    record(e.getPlayer());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void quit(PlayerQuitEvent e) {
    e.setQuitMessage(null);
    chat.remove(e.getPlayer().getUniqueId());
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void chat(AsyncPlayerChatEvent e) {
    if (!chat.getOrDefault(e.getPlayer().getUniqueId(), true)) {
      e.setCancelled(true);
      e.getPlayer().sendMessage("§cSeu bate-papo está desativado.");
      return;
    }
    e.getRecipients().removeIf(p -> !chat.getOrDefault(p.getUniqueId(), true));
  }

  private final class Menu implements InventoryHolder {
    boolean returnProfile = true;
    final String type;
    final int page;
    final Inventory inventory;

    Menu(String type, int size, String title, int page) {
      this.type = type;
      this.page = page;
      inventory = Bukkit.createInventory(this, size, title);
    }

    public Inventory getInventory() {
      return inventory;
    }
  }

  private ItemStack item(Material type, String name, String... lore) {
    ItemStack item = new ItemStack(type);
    ItemMeta meta = item.getItemMeta();
    meta.setDisplayName(name);
    meta.setLore(Arrays.asList(lore));
    item.setItemMeta(meta);
    return item;
  }

  private ItemStack head(String owner, String name, String... lore) {
    ItemStack item = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
    SkullMeta meta = (SkullMeta) item.getItemMeta();
    meta.setOwner(owner);
    meta.setDisplayName(name);
    meta.setLore(Arrays.asList(lore));
    item.setItemMeta(meta);
    return item;
  }

  private void back(Menu menu, int slot, String destination) {
    menu.inventory.setItem(slot, item(Material.ARROW, "§aVoltar", "§7Para " + destination));
  }

  private String rank(Player p) {
    WildCorePlugin core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    String tag = core.services().get(TagService.class).display(p);
    if (tag.isEmpty()) return "§7Membro";
    String name = ChatColor.stripColor(tag).toLowerCase(Locale.ROOT);
    return tag.substring(0, 2) + Character.toUpperCase(name.charAt(0)) + name.substring(1);
  }

  private String date(long timestamp) {
    SimpleDateFormat format = new SimpleDateFormat("dd/MM/yyyy HH:mm");
    format.setTimeZone(TimeZone.getTimeZone("America/Sao_Paulo"));
    return format.format(new Date(timestamp));
  }

  private void open(Player p, String type, int page) {
    open(p, type, page, true);
  }

  private void open(Player p, String type, int page, boolean returnProfile) {
    Menu m;
    switch (type) {
      case "profile":
        m = new Menu(type, 54, "Perfil", 0);
        m.inventory.setItem(3, head(p.getName(), "§7" + p.getName(), "§fClan: §7Nenhum"));
        m.inventory.setItem(
            5, item(Material.TNT, "§cClan", "§7Visualize as informações de", "§7seu Clan"));
        for (int i = 9; i < 18; i++) {
          ItemStack pane = item(Material.STAINED_GLASS_PANE, " ");
          pane.setDurability((short) 7);
          m.inventory.setItem(i, pane);
        }
        m.inventory.setItem(
            22,
            head(
                p.getName(),
                "§aInformações da conta",
                "§7Rank: " + rank(p),
                "",
                "§7Primeiro login: "
                    + date(data.getLong(path(p) + ".first-login", System.currentTimeMillis())),
                "§7Último login: "
                    + date(data.getLong(path(p) + ".last-login", System.currentTimeMillis()))));
        m.inventory.setItem(
            30, item(Material.PAPER, "§aSuas estatísticas", "§7Veja suas estatísticas."));
        m.inventory.setItem(
            31, item(Material.ITEM_FRAME, "§aBiblioteca de skins", "§7Altere sua skin atual."));
        m.inventory.setItem(
            32,
            item(
                Material.REDSTONE_COMPARATOR,
                "§aSuas preferências",
                "§7Altere suas preferências."));
        ItemStack savage =
            item(
                Material.INK_SACK,
                "§aMenu do §2Savage",
                "§7Configure as customizações",
                "§7exclusivas do Savage.");
        savage.setDurability((short) 2);
        m.inventory.setItem(40, savage);
        break;
      case "stats":
        m = new Menu(type, 27, "Suas estatísticas", 0);
        m.inventory.setItem(
            10,
            item(
                Material.MUSHROOM_SOUP,
                "§aHardcore Games",
                stats(
                    p,
                    "hg",
                    "HG Wins",
                    "HG Kills",
                    "HG Deaths",
                    "",
                    "Scrim Wins",
                    "Scrim Kills",
                    "Scrim Deaths",
                    "",
                    "Coins")));
        m.inventory.setItem(11, item(Material.DIAMOND_SWORD, "§aDuels", "§eClique para ver mais!"));
        m.inventory.setItem(
            12,
            item(
                Material.ANVIL,
                "§aAcademy",
                stats(
                    p,
                    "academy",
                    "Kills",
                    "Deaths",
                    "Maior Killstreak",
                    "",
                    "Exp",
                    "Coins",
                    "Points")));
        back(m, 22, "Perfil");
        break;
      case "duels":
        m = new Menu(type, 27, "Suas estatísticas (Duels)", 0);
        String[] modes = {"Gladiator", "UHC", "Simulator", "Scrim"};
        Material[] icons = {
          Material.IRON_FENCE, Material.GOLDEN_APPLE, Material.GLASS, Material.ANVIL
        };
        for (int i = 0; i < 4; i++)
          m.inventory.setItem(
              10 + i,
              item(
                  icons[i],
                  "§a" + modes[i],
                  stats(
                      p,
                      "duels." + modes[i].toLowerCase(Locale.ROOT),
                      "Solo Wins",
                      "Solo Losses",
                      "Solo Winstreak",
                      "Solo Maior Winstreak",
                      "",
                      "Duplas Wins",
                      "Duplas Losses",
                      "Duplas Winstreak",
                      "Duplas Maior Winstreak")));
        back(m, 22, "Suas estatísticas");
        break;
      case "prefs":
        m = new Menu(type, 36, "Suas preferências", 0);
        for (int i = 0; i < keys.length; i++) {
          List<String> lore = new ArrayList<>();
          for (String line : prefLore[i]) lore.add("§7" + line);
          m.inventory.setItem(
              10 + i, item(prefIcons[i], "§a" + prefNames[i], lore.toArray(new String[0])));
          boolean on = pref(p, keys[i]);
          ItemStack toggle =
              item(
                  Material.INK_SACK,
                  "§a" + prefNames[i],
                  "§7Clique para " + (on ? "desativar." : "ativar."));
          toggle.setDurability((short) (on ? 10 : 8));
          m.inventory.setItem(19 + i, toggle);
        }
        back(m, 27, "Perfil");
        break;
      case "skins":
        m = new Menu(type, 45, "Biblioteca de skins", page);
        fillSkins(m);
        back(m, 36, page == 0 ? "Perfil" : "Página anterior");
        ItemStack reset =
            item(Material.STAINED_GLASS, "§aRestaurar skin", "§7Clique para restaurar sua skin.");
        reset.setDurability((short) 14);
        if (skins.hasCustomSkin(p)) m.inventory.setItem(40, reset);
        if (page == 0) m.inventory.setItem(44, item(Material.ARROW, "§aPróxima página"));
        break;
      case "savage":
        m = new Menu(type, 54, "Menu do Savage", 0);
        for (int slot : new int[] {10, 28}) {
          ItemStack pane = item(Material.STAINED_GLASS_PANE, " ");
          pane.setDurability((short) 5);
          m.inventory.setItem(slot, pane);
        }
        ItemStack current =
            item(Material.INK_SACK, "§aCor atual", "§7Personalize a cor da sua tag Savage.");
        current.setDurability((short) 2);
        m.inventory.setItem(19, current);
        for (int i = 0; i < colors.length; i++) {
          String requirement =
              ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
                      .services()
                      .get(TagService.class)
                      .hasAccess(p, "savage")
                  ? "§eClique para selecionar."
                  : "§cRequer o rank §2Savage§c.";
          ItemStack color =
              item(
                  Material.INK_SACK,
                  "§" + colors[i] + colorNames[i],
                  "§7" + (i + 1) + "º mês de assinatura",
                  "",
                  requirement);
          color.setDurability((short) dye[i]);
          m.inventory.setItem(colorSlots[i], color);
        }
        back(m, 37, "Perfil");
        break;
      default:
        return;
    }
    m.returnProfile = returnProfile;
    if (!returnProfile && type.equals("prefs")) m.inventory.setItem(27, null);
    if (!returnProfile && type.equals("stats")) m.inventory.setItem(22, null);
    p.openInventory(m.inventory);
  }

  private String[] stats(Player p, String category, String... fields) {
    List<String> lines = new ArrayList<>();
    Map<String, Long> academy =
        category.equals("academy") ? shared.academyStats(p.getUniqueId()) : Collections.emptyMap();
    for (String field : fields) {
      if (field.isEmpty()) {
        lines.add("");
        continue;
      }
      String key = field.toLowerCase(Locale.ROOT).replace(' ', '-');
      long value = data.getLong(path(p) + ".stats." + category + "." + key, 0);
      if (category.equals("academy") && academy.containsKey(key)) value = academy.get(key);
      lines.add("§7" + field + ": " + (field.equals("Coins") ? "§6" : "§a") + value);
    }
    return lines.toArray(new String[0]);
  }

  private void fillSkins(Menu menu) {
    for (int i = 0; i < 21 && menu.page * 21 + i < skinNames.length; i++) {
      String name = skinNames[menu.page * 21 + i];
      ItemStack item = skins.head(name);
      ItemMeta meta = item.getItemMeta();
      meta.setDisplayName("§a" + name);
      meta.setLore(Collections.singletonList("§eClique para selecionar."));
      item.setItemMeta(meta);
      menu.inventory.setItem(10 + (i / 7) * 9 + i % 7, item);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void use(PlayerInteractEvent e) {
    if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)
      return;
    ItemStack held = e.getItem();
    if (held == null || held.getType() != Material.SKULL_ITEM || !held.hasItemMeta()) return;
    if (!"§aPerfil".equals(held.getItemMeta().getDisplayName())) return;
    e.setCancelled(true);
    open(e.getPlayer(), "profile", 0);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent e) {
    if (!(e.getView().getTopInventory().getHolder() instanceof Menu)) return;
    e.setCancelled(true);
    Menu m = (Menu) e.getView().getTopInventory().getHolder();
    int slot = e.getRawSlot();
    if (slot < 0 || slot >= m.inventory.getSize()) return;
    Player p = (Player) e.getWhoClicked();
    switch (m.type) {
      case "profile":
        if (slot == 5) p.sendMessage("§cVocê não faz parte de um clan.");
        else if (slot == 30) open(p, "stats", 0);
        else if (slot == 31) open(p, "skins", 0);
        else if (slot == 32) open(p, "prefs", 0);
        else if (slot == 40) open(p, "savage", 0);
        break;
      case "stats":
        if (slot == 11) open(p, "duels", 0, m.returnProfile);
        else if (slot == 22 && m.returnProfile) open(p, "profile", 0);
        break;
      case "duels":
        if (slot == 22) open(p, "stats", 0, m.returnProfile);
        break;
      case "prefs":
        if (slot == 27 && m.returnProfile) open(p, "profile", 0);
        else if (slot >= 19 && slot <= 24) {
          String key = keys[slot - 19];
          boolean enabled = !pref(p, key);
          data.set(path(p) + ".prefs." + key, enabled);
          chat.put(p.getUniqueId(), pref(p, "chat"));
          save(p);
          open(p, "prefs", 0, m.returnProfile);
        }
        break;
      case "skins":
        if (slot == 36) open(p, m.page == 0 ? "profile" : "skins", 0);
        else if (slot == 44 && m.page == 0) open(p, "skins", 1);
        else if (slot == 40 && skins.hasCustomSkin(p)) {
          skins.restore(p);
          p.closeInventory();
        } else {
          int row = slot / 9, col = slot % 9;
          if (row >= 1 && row <= 3 && col >= 1 && col <= 7) {
            int index = m.page * 21 + (row - 1) * 7 + col - 1;
            if (index < skinNames.length) {
              skins.select(p, skinNames[index]);
              p.closeInventory();
            }
          }
        }
        break;
      case "savage":
        if (slot == 37) open(p, "profile", 0);
        else
          for (int i = 0; i < colorSlots.length; i++)
            if (slot == colorSlots[i]) {
              if (!((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
                  .services()
                  .get(TagService.class)
                  .hasAccess(p, "savage")) {
                p.sendMessage("§cRequer o rank §2Savage§c.");
                break;
              }
              if (!p.hasPermission("wild.savage.month." + (i + 1))) {
                p.sendMessage("§cEssa cor requer " + (i + 1) + " mês(es) de assinatura.");
                break;
              }
              WildCorePlugin core =
                  (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
              core.services().get(TagService.class).setSavageColor(p, colors[i]);
              p.sendMessage("§aCor atualizada.");
              break;
            }
        break;
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use dentro do jogo.");
      return true;
    }
    String name = command.getName();
    String type =
        name.equals("prefs")
            ? "prefs"
            : name.equals("statistics") ? "stats" : name.equals("skin") ? "skins" : "profile";
    open((Player) sender, type, 0, !(type.equals("prefs") || type.equals("stats")));
    return true;
  }
}
