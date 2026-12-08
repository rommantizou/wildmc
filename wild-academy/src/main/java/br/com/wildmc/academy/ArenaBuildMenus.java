package br.com.wildmc.academy;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.PlayerDataService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class ArenaBuildMenus implements Listener {
  private final WildAcademy plugin;
  private final PlayerDataService shared;
  private final String[] names = {
    "Nenhum",
    "Anchor",
    "AutoBowl",
    "Boxer",
    "Fireman",
    "Fisherman",
    "Magic",
    "Monk",
    "Neo",
    "Ninja",
    "Poseidon",
    "Scout",
    "Snail",
    "Spider",
    "Viper"
  };
  private final Material[] icons = {
    Material.BARRIER,
    Material.ANVIL,
    Material.BOWL,
    Material.STONE_SWORD,
    Material.LAVA_BUCKET,
    Material.FISHING_ROD,
    Material.DIAMOND_HOE,
    Material.BLAZE_ROD,
    Material.ARROW,
    Material.EMERALD,
    Material.WATER_BUCKET,
    Material.POTION,
    Material.SOUL_SAND,
    Material.WEB,
    Material.SPIDER_EYE
  };
  private final String[][] descriptions = {
    {"Kit sem habilidade."},
    {"Não dê nem receba knockback."},
    {"Junte seus potes automaticamente", "ao tomar sopas."},
    {"Receba menos dano."},
    {"Não receba nenhum dano de fogo."},
    {"Pesque seus oponentes."},
    {
      "Seja um verdadeiro mestre das",
      "poções!",
      "",
      "Tenha o poder de lançar poções",
      "incríveis que podem ajudar",
      "te ajudar e prejudicar seus",
      "inimigos.",
      "",
      "Com o clique do botão esquerdo,",
      "você pode lançar poções §cruins",
      "para causar estragos em seus",
      "inimigos, e com o botão direito,",
      "poções §aboas §7para te fortalecer",
      "para a batalha."
    },
    {"Desarme seus oponentes."},
    {"Seja imune à projéteis, e aos", "kits Anchor, Gladiator e Ninja."},
    {"Teleporte-se até os seus oponentes."},
    {"Fique mais forte ao entrar", "na água."},
    {"Ganhe efeito de velocidade", "ao tomar sua poção energética."},
    {"Deixe seus oponentes lentos."},
    {
      "Conheça o poder aracnídeo!",
      "",
      "Você poderá prender seus inimigos",
      "em teias pegajosas, tornando-os",
      "vulneráveis ao seu ataque.",
      "",
      "Além disso, as teias podem",
      "ser usadas para criar estratégias",
      "de fuga.",
      "",
      "E se você tiver a oportunidade",
      "de \"trapar\" seus inimigos na",
      "Obsidian, as teias podem ser",
      "especialmente úteis para prender",
      "seus adversários e torná-los",
      "presas fáceis!"
    },
    {"Envenene oponentes até a morte."}
  };

  ArenaBuildMenus(WildAcademy plugin) {
    this.plugin = plugin;
    shared =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  private ItemStack item(Material type, String name, List<String> lore) {
    ItemStack item = new ItemStack(type);
    ItemMeta meta = item.getItemMeta();
    meta.setDisplayName(name);
    meta.setLore(lore);
    item.setItemMeta(meta);
    return item;
  }

  void open(Player player, int editor) {
    YamlConfiguration row = shared.get(player.getUniqueId(), "arena-build");
    String selected = row.getString("kit", "Nenhum");
    boolean ownFirst = row.getBoolean("own-first", true);
    Menu menu = new Menu(editor);
    List<Integer> order = new ArrayList<>();
    for (int i = 0; i < names.length; i++) order.add(i);
    if (ownFirst) order.sort(Comparator.comparingInt(i -> names[i].equals(selected) ? 0 : 1));
    for (int pos = 0; pos < order.size(); pos++) {
      int i = order.get(pos), slot = 10 + (pos / 7) * 9 + pos % 7;
      List<String> lore = new ArrayList<>();
      for (String line : descriptions[i]) lore.add(line.isEmpty() ? "" : "§7" + line);
      lore.add("");
      lore.add(names[i].equals(selected) ? "§cJá selecionado." : "§eClique para selecionar.");
      menu.inventory.setItem(slot, item(icons[i], "§a" + names[i], lore));
      menu.kits.put(slot, i);
    }
    menu.inventory.setItem(
        49,
        item(
            Material.SLIME_BALL,
            "§aOrdenar por",
            Arrays.asList("§f" + (ownFirst ? "Meus-Todos" : "Todos-Meus"))));
    menu.inventory.setItem(
        53,
        item(
            Material.ANVIL,
            "§aEditar kit",
            Arrays.asList(
                "§7Edite o formato do inventário",
                "§7para o modo §aArena Build",
                "",
                "§eClique para editar!")));
    player.openInventory(menu.inventory);
  }

  @EventHandler
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    Player player = (Player) event.getWhoClicked();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    int slot = event.getRawSlot();
    if (slot == 53) {
      plugin.kitMenus.edit(
          player, menu.editor, false, () -> open(player, menu.editor), "Selecionar kit");
      return;
    }
    YamlConfiguration row = shared.get(player.getUniqueId(), "arena-build");
    if (slot == 49) row.set("own-first", !row.getBoolean("own-first", true));
    else if (menu.kits.containsKey(slot)) {
      row.set("kit", names[menu.kits.get(slot)]);
      row.set("map", menu.editor == 0 ? "flat" : "cave");
    } else return;
    shared.put(player.getUniqueId(), "arena-build", row);
    open(player, menu.editor);
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  private static final class Menu implements InventoryHolder {
    final int editor;
    final Map<Integer, Integer> kits = new HashMap<>();
    final Inventory inventory;

    Menu(int editor) {
      this.editor = editor;
      inventory = Bukkit.createInventory(this, 54, "Selecionar kit");
    }

    public Inventory getInventory() {
      return inventory;
    }
  }
}
