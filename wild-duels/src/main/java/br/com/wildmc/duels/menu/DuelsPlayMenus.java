package br.com.wildmc.duels.menu;

import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.duels.model.DuelsMode;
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

public final class DuelsPlayMenus implements Listener {
  private final JavaPlugin plugin;
  private final br.com.wildmc.shared.ui.kit.KitEditor editor;

  public DuelsPlayMenus(JavaPlugin plugin) {
    this.plugin = plugin;
    editor = new br.com.wildmc.shared.ui.kit.KitEditor(plugin);
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    editor.start();
    Bukkit.getScheduler().runTaskTimer(plugin,()->{
      for(Player player:Bukkit.getOnlinePlayers()) {
        Inventory top=player.getOpenInventory().getTopInventory();
        if(top.getHolder() instanceof Menu)refreshCounts((Menu)top.getHolder());
      }
    },20,20);
  }

  public void open(Player player, DuelsMode mode) {
    Menu menu = new Menu(mode);
    String[] labels = {"Solo", "Duplas", "Quartetos"};
    for (int i = 0; i < teams(mode); i++) {
      menu.inventory.setItem(
          10 + i,
          item(
              icon(mode),
              i == 2 ? 4 : i + 1,
              0,
              "§a" + title(mode) + " (" + labels[i] + ")",
              "§7"+count(mode,i)+" jogando agora!",
              "",
              "§eClique para jogar!"));
    }
    if (editable(mode))
      menu.inventory.setItem(
          15,
          item(
              Material.ANVIL,
              1,
              0,
              "§aEditar inventário",
              "§7Edite o formato do seu inventário.",
              "",
              "§eClique para editar!"));
    menu.inventory.setItem(
        16,
        item(
            Material.PAPER,
            1,
            0,
            "§aSelecionar mapa",
            "§7Escolha o mapa em que você",
            "§7quer jogar.",
            "",
            "§7Exclusivo para §aRank Native",
            "",
            "§eClique para navegar!"));
    player.openInventory(menu.inventory);
  }

  private static final class Menu implements InventoryHolder {
    private final Inventory inventory;
    private final DuelsMode mode;

    private Menu(DuelsMode mode) {
      this.mode = mode;
      inventory = Bukkit.createInventory(this, 27, "Jogar: " + title(mode));
    }

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    if (!event.isLeftClick() && !event.isRightClick()) return;
    Player player = (Player) event.getWhoClicked();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    int slot = event.getRawSlot();
    if (slot >= 10 && slot < 10 + teams(menu.mode)) {
      if (menu.mode == DuelsMode.GLADIATOR && slot == 10) {
        ((br.com.wildmc.duels.WildDuels) plugin).gladiator().join(player);
        return;
      }
      if(menu.mode==DuelsMode.SIMULATOR&&slot==10){
        ((br.com.wildmc.duels.WildDuels)plugin).simulator().join(player);
        return;
      }
      if(menu.mode==DuelsMode.DIGGER&&slot==10){
        ((br.com.wildmc.duels.WildDuels)plugin).digger().join(player);return;
      }
      if(menu.mode==DuelsMode.FAST_TRAP&&slot==10){
        ((br.com.wildmc.duels.WildDuels)plugin).fastTrap().join(player);return;
      }
      player.sendMessage("§cAs partidas de " + title(menu.mode) + " ainda não estão disponíveis.");
    } else if (slot == 16) {
      // Intentionally decorative for this project.
    } else if (slot == 15 && editable(menu.mode)) {
      editor.open(
          player,
          menu.mode.id,
          title(menu.mode),
          defaults(menu.mode),
          () -> open(player, menu.mode));
    }
  }

  private int count(DuelsMode mode,int option) {
    return ((br.com.wildmc.duels.WildDuels)plugin).population().players(mode.id,option==2?4:option+1);
  }
  private void refreshCounts(Menu menu) {
    for(int option=0;option<teams(menu.mode);option++) {
      org.bukkit.inventory.ItemStack item=menu.inventory.getItem(10+option);
      if(item==null||!item.hasItemMeta())continue;
      org.bukkit.inventory.meta.ItemMeta meta=item.getItemMeta();
      java.util.List<String> lore=meta.getLore();if(lore==null||lore.isEmpty())continue;
      lore.set(0,"§7"+count(menu.mode,option)+" jogando agora!");meta.setLore(lore);item.setItemMeta(meta);menu.inventory.setItem(10+option,item);
    }
  }

  private static String title(DuelsMode mode) {
    return mode == DuelsMode.SUMO ? "Sumo" : mode.title;
  }

  private static int teams(DuelsMode mode) {
    switch (mode) {
      case UHC:
        return 3;
      case SOPA:
      case GLADIATOR:
      case SIMULATOR:
        return 2;
      default:
        return 1;
    }
  }

  private static boolean editable(DuelsMode mode) {
    return mode != DuelsMode.SOPA && mode != DuelsMode.SUMO && mode != DuelsMode.BOXING;
  }

  private static Material icon(DuelsMode mode) {
    switch (mode) {
      case SOPA:
        return Material.MUSHROOM_SOUP;
      case SUMO:
        return Material.LEASH;
      case GLADIATOR:
        return Material.IRON_FENCE;
      case SIMULATOR:
        return Material.WEB;
      case DIGGER:
        return Material.DRAGON_EGG;
      case FAST_TRAP:
        return Material.COBBLE_WALL;
      case UHC:
        return Material.GOLDEN_APPLE;
      case SCRIM:
        return Material.ANVIL;
      default:
        return Material.DIAMOND_SWORD;
    }
  }

  private static org.bukkit.inventory.ItemStack[] defaults(DuelsMode mode) {
    int template;
    switch (mode) {
      case GLADIATOR:
        template = 5;
        break;
      case SIMULATOR:
        template = 6;
        break;
      case DIGGER:
        template = 4;
        break;
      case SCRIM:
        template = 2;
        break;
      default:
        template = 0;
    }
    org.bukkit.inventory.ItemStack[] items =
        br.com.wildmc.shared.ui.kit.KitDefaults.defaults(template);
    if (mode == DuelsMode.UHC) {
      items = new org.bukkit.inventory.ItemStack[45];
      items[36] = new org.bukkit.inventory.ItemStack(Material.DIAMOND_SWORD);
      items[37] = new org.bukkit.inventory.ItemStack(Material.FISHING_ROD);
      items[38] = new org.bukkit.inventory.ItemStack(Material.BOW);
      items[39] = new org.bukkit.inventory.ItemStack(Material.GOLDEN_APPLE, 6);
      items[40] = new org.bukkit.inventory.ItemStack(Material.WATER_BUCKET);
      items[41] = new org.bukkit.inventory.ItemStack(Material.LAVA_BUCKET);
      items[42] = new org.bukkit.inventory.ItemStack(Material.COBBLESTONE, 64);
      items[0] = new org.bukkit.inventory.ItemStack(Material.ARROW, 16);
    }
    return items;
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }
}
