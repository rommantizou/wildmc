package br.com.wildmc.shared.ui.kit;

import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class KitEditor implements Listener {
  private final JavaPlugin plugin;
  private final PlayerDataService data;

  public KitEditor(JavaPlugin plugin) {
    this.plugin = plugin;
    data =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  public void open(Player player, String mode, String title, ItemStack[] defaults, Runnable back) {
    open(player, mode, title, defaults, back, false);
  }

  private void open(
      Player player,
      String mode,
      String title,
      ItemStack[] defaults,
      Runnable back,
      boolean reset) {
    Menu menu = new Menu(mode, title, defaults, back);
    YamlConfiguration row = data.get(player.getUniqueId(), "duels-kit-layouts");
    List<?> saved = reset ? null : row.getList(mode);
    for (int i = 0; i < 45; i++) {
      if (!editable(i)) continue;
      Object value = saved == null ? defaults[i] : i < saved.size() ? saved.get(i) : null;
      if (value instanceof ItemStack) menu.inventory.setItem(i, ((ItemStack) value).clone());
    }
    for (int i = 27; i < 36; i++)
      menu.inventory.setItem(i, item(Material.STAINED_GLASS_PANE, 1, 0, " "));
    menu.inventory.setItem(
        48,
        item(
            Material.STAINED_CLAY,
            1,
            14,
            "§cRedefinir inventário",
            "§7Redefina o formato padrão do",
            "§7inventário"));
    menu.inventory.setItem(
        49, item(Material.ARROW, 1, 0, "§aVoltar", "§7Para Jogar: " + title + "."));
    menu.inventory.setItem(
        50,
        item(
            Material.STAINED_CLAY,
            1,
            5,
            "§aSalvar formato",
            "§7Salve todas as alterações feitas",
            "§7em seu inventário."));
    player.openInventory(menu.inventory);
  }

  private static boolean editable(int slot) {
    return slot >= 0 && slot < 45 && (slot < 27 || slot >= 36);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    if (event.isShiftClick() || (!event.isLeftClick() && !event.isRightClick())) return;
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    Player player = (Player) event.getWhoClicked();
    int slot = event.getRawSlot();
    if (menu.saving) return;
    if (slot == 49) menu.back.run();
    else if (slot == 48) open(player, menu.mode, menu.title, menu.defaults, menu.back, true);
    else if (slot == 50) {
      List<ItemStack> items = new ArrayList<>();
      for (int i = 0; i < 45; i++) {
        ItemStack value = editable(i) ? menu.inventory.getItem(i) : null;
        items.add(value == null ? null : value.clone());
      }
      menu.saving = true;
      try {
        data.set(player.getUniqueId(), "duels-kit-layouts", menu.mode, items)
            .whenComplete(
                (unused, error) -> {
                  if (!plugin.isEnabled()) return;
                  Bukkit.getScheduler()
                      .runTask(
                          plugin,
                          () -> {
                            menu.saving = false;
                            if (!player.isOnline()) return;
                            player.sendMessage(
                                error == null
                                    ? "§aFormato do inventário salvo!"
                                    : "§cNão foi possível salvar o formato.");
                            if (error == null
                                && player.getOpenInventory().getTopInventory().equals(menu.inventory))
                              menu.back.run();
                          });
                });
      } catch (IllegalStateException error) {
        menu.saving = false;
        player.sendMessage("§cNão foi possível salvar o formato.");
      }
    } else if (editable(slot)) {
      int previous = menu.selected;
      menu.selected = previous < 0 ? slot : -1;
      if (previous < 0) player.playSound(player.getLocation(), Sound.CLICK, .4f, 1.2f);
      else if (previous != slot) {
        ItemStack a = menu.inventory.getItem(previous);
        menu.inventory.setItem(previous, menu.inventory.getItem(slot));
        menu.inventory.setItem(slot, a);
      }
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  private static final class Menu implements InventoryHolder {
    final String mode, title;
    final ItemStack[] defaults;
    final Runnable back;
    final Inventory inventory;
    int selected = -1;
    boolean saving;

    Menu(String mode, String title, ItemStack[] defaults, Runnable back) {
      this.mode = mode;
      this.title = title;
      this.defaults = defaults;
      this.back = back;
      inventory = Bukkit.createInventory(this, 54, "Editor de kit: " + title);
    }

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }
}
