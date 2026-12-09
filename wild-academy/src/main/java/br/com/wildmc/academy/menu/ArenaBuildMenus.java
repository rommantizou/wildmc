package br.com.wildmc.academy.menu;

import static br.com.wildmc.academy.menu.ArenaBuildCatalog.*;
import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

final class ArenaBuildMenus implements Listener {
  private final WildAcademy plugin;
  private final PlayerDataService shared;

  ArenaBuildMenus(WildAcademy plugin) {
    this.plugin = plugin;
    shared =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  void open(Player player, int editor) {
    YamlConfiguration row = shared.get(player.getUniqueId(), "arena-build");
    String selected = row.getString("kit", "Nenhum");
    boolean ownFirst = row.getBoolean("own-first", true);
    Menu menu = new Menu(editor);
    List<Integer> order = new ArrayList<>();
    for (int i = 0; i < KIT_NAMES.length; i++) order.add(i);
    if (ownFirst) order.sort(Comparator.comparingInt(i -> KIT_NAMES[i].equals(selected) ? 0 : 1));
    for (int pos = 0; pos < order.size(); pos++) {
      int i = order.get(pos), slot = 10 + (pos / 7) * 9 + pos % 7;
      List<String> lore = new ArrayList<>();
      for (String line : KIT_DESCRIPTIONS[i]) lore.add(line.isEmpty() ? "" : "§7" + line);
      lore.add("");
      lore.add(KIT_NAMES[i].equals(selected) ? "§cJá selecionado." : "§eClique para selecionar.");
      menu.inventory.setItem(slot, item(KIT_ICONS[i], "§a" + KIT_NAMES[i], lore));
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
      plugin
          .kitMenus()
          .edit(player, menu.editor, false, () -> open(player, menu.editor), "Selecionar kit");
      return;
    }
    YamlConfiguration row = shared.get(player.getUniqueId(), "arena-build");
    if (slot == 49) row.set("own-first", !row.getBoolean("own-first", true));
    else if (menu.kits.containsKey(slot)) {
      row.set("kit", KIT_NAMES[menu.kits.get(slot)]);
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
