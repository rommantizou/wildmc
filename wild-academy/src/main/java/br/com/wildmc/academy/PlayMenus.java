package br.com.wildmc.academy;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.PlayerDataService;
import java.util.Arrays;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class PlayMenus implements Listener {
  private final WildAcademy plugin;
  private final PlayerDataService shared;
  private ArenaBuildMenus arenaBuild;

  PlayMenus(WildAcademy plugin) {
    this.plugin = plugin;
    shared =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Player player : Bukkit.getOnlinePlayers()) {
                Inventory inv = player.getOpenInventory().getTopInventory();
                if (!(inv.getHolder() instanceof Menu)) continue;
                Menu menu = (Menu) inv.getHolder();
                for (java.util.Map.Entry<Integer, String> target : menu.targets.entrySet()) {
                  ItemStack entry = inv.getItem(target.getKey());
                  if (entry == null) continue;
                  int value = count(target.getValue());
                  ItemMeta meta = entry.getItemMeta();
                  java.util.List<String> lore = meta.getLore();
                  if (lore != null)
                    for (int i = 0; i < lore.size(); i++)
                      if (lore.get(i).matches("§[7e]\\d+ jogando.*"))
                        lore.set(i, lore.get(i).replaceFirst("\\d+", Integer.toString(value)));
                  meta.setLore(lore);
                  entry.setItemMeta(meta);
                  ItemStack updated = counter(entry, value);
                  if (!updated.equals(entry)) inv.setItem(target.getKey(), updated);
                }
              }
            },
            20L,
            20L);
  }

  private ItemStack counter(ItemStack item, int count) {
    net.minecraft.server.v1_8_R3.ItemStack handle =
        org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack.asNMSCopy(item);
    handle.count = Math.max(0, Math.min(127, count));
    return org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack.asCraftMirror(handle);
  }

  private ItemStack item(Material type, int data, String name, String... lore) {
    ItemStack result = new ItemStack(type, 1, (short) data);
    ItemMeta meta = result.getItemMeta();
    meta.setDisplayName(name);
    meta.setLore(Arrays.asList(lore));
    result.setItemMeta(meta);
    return result;
  }

  void openDigger(Player player) {
    Menu menu = new Menu();
    boolean cocoa = shared.get(player.getUniqueId(), "academy-recraft").getBoolean("digger");
    World world = Bukkit.getWorld(plugin.getConfig().getString("mode-worlds.digger", "digger"));
    int count = world == null ? 0 : world.getPlayers().size();
    ItemStack play =
        counter(item(Material.DRAGON_EGG, 0, "§aJogar", "§e" + count + " jogando"), count);
    menu.targets.put(11, "digger");
    menu.inventory.setItem(11, play);
    menu.inventory.setItem(
        13,
        item(
            cocoa ? Material.INK_SACK : Material.RED_MUSHROOM,
            cocoa ? 3 : 0,
            "§aRecraft: §f" + (cocoa ? "Cocoa" : "Cogumelo"),
            "§7Escolha o recraft que você",
            "§7recebe no §aDigger§7.",
            "",
            "§eClique para trocar para " + (cocoa ? "Cogumelo" : "Cocoa") + "!"));
    menu.inventory.setItem(
        15,
        item(
            Material.ANVIL,
            0,
            "§aEditar kit",
            "§7Edite o formato do inventário",
            "§7para o modo §aDigger",
            "",
            "§eClique para editar!"));
    player.openInventory(menu.inventory);
  }

  private int count(String mode) {
    World world = Bukkit.getWorld(plugin.getConfig().getString("mode-worlds." + mode, mode));
    return world == null ? 0 : world.getPlayers().size();
  }

  private void option(Menu menu, int slot, Material icon, String label, String mode, boolean duel) {
    int count = count(mode);
    ItemStack entry =
        item(
            icon,
            0,
            "§a" + label,
            (duel ? "§7" : "§e") + count + (duel ? " jogando agora!" : " jogando"));
    if (menu.mode.equals("irregular"))
      entry =
          item(icon, 0, "§a" + label, "§7" + count + " jogando agora!", "", "§eClique para jogar!");
    menu.inventory.setItem(slot, counter(entry, count));
    menu.targets.put(slot, mode);
  }

  void open(Player player, String mode) {
    if (mode.equals("digger")) {
      openDigger(player);
      return;
    }
    Menu menu =
        new Menu(mode, mode.equals("arena-build") ? "Jogar: Arena Build" : "Selecione um modo");
    if (mode.equals("irregular")) {
      option(menu, 12, Material.PAPER, "Irregular", "irregular", true);
      option(menu, 14, Material.PAPER, "Irregular Scrim", "irregular-scrim", true);
      menu.inventory.setItem(26, item(Material.ARROW, 0, "§aVoltar"));
    } else if (mode.equals("arena-build")) {
      option(menu, 12, Material.MAP, "Flat", "arena-build-flat", false);
      int count = count("arena-build-flat");
      ItemStack flat =
          counter(
              item(Material.MAP, 0, "§d§lNOVO MAPA!", "§aFlat", "§e" + count + " jogando"), count);
      menu.inventory.setItem(12, flat);
      option(menu, 14, Material.MAP, "Caverna", "arena-build-cave", false);
      menu.inventory.setItem(
          26,
          item(
              Material.ANVIL,
              0,
              "§aEditar kit",
              "§7Edite o formato do inventário",
              "§7para o modo §aArena Build",
              "",
              "§eClique para editar!"));
    } else if (mode.equals("arenas")) {
      option(menu, 10, Material.IRON_CHESTPLATE, "Arena PvP", "arena-pvp", false);
      option(menu, 12, Material.ANVIL, "Arena Anchor", "arena-anchor", false);
      option(menu, 14, Material.GLASS, "Arena Fps", "arena-fps", false);
      option(menu, 16, Material.DIAMOND_SWORD, "Arena Scrim", "arena-scrim", false);
    } else if (mode.equals("duels")) {
      String[] names = {"Gladiator", "Digger", "Simulator", "Sopa", "Sumo", "Scrim", "Lava"};
      Material[] icons = {
        Material.IRON_FENCE,
        Material.DRAGON_EGG,
        Material.WEB,
        Material.MUSHROOM_SOUP,
        Material.LEASH,
        Material.ANVIL,
        Material.LAVA_BUCKET
      };
      for (int i = 0; i < names.length; i++)
        option(
            menu,
            10 + i,
            icons[i],
            names[i],
            "duels-" + names[i].toLowerCase(java.util.Locale.ROOT),
            true);
      menu.inventory.setItem(26, item(Material.ARROW, 0, "§aVoltar"));
    }
    player.openInventory(menu.inventory);
  }

  @EventHandler
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    Player player = (Player) event.getWhoClicked();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    if (!menu.mode.equals("digger")) {
      int slot = event.getRawSlot();
      if (menu.mode.equals("arena-build") && (slot == 12 || slot == 14)) {
        if (arenaBuild == null) arenaBuild = new ArenaBuildMenus(plugin);
        arenaBuild.open(player, slot == 12 ? 0 : 1);
        return;
      }
      if (slot == 26) {
        if (menu.mode.equals("arena-build")) plugin.kitMenus.edit(player, 0, false);
        else player.closeInventory();
      } else if (menu.targets.containsKey(slot))
        player.sendMessage("§cEsta modalidade ainda não está disponível.");
      return;
    }
    if (event.getRawSlot() == 13) {
      YamlConfiguration row = shared.get(player.getUniqueId(), "academy-recraft");
      row.set("digger", !row.getBoolean("digger"));
      shared.put(player.getUniqueId(), "academy-recraft", row);
      openDigger(player);
    } else if (event.getRawSlot() == 15) plugin.kitMenus.edit(player, 4, false);
    else if (event.getRawSlot() == 11)
      player.sendMessage("§cA arena de Digger ainda não está disponível.");
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  private static final class Menu implements InventoryHolder {
    final Inventory inventory;
    final String mode;
    final java.util.Map<Integer, String> targets = new java.util.HashMap<>();

    Menu() {
      this("digger", "Jogar: Digger");
    }

    Menu(String mode, String title) {
      this.mode = mode;
      inventory = Bukkit.createInventory(this, 27, title);
    }

    public Inventory getInventory() {
      return inventory;
    }
  }
}
