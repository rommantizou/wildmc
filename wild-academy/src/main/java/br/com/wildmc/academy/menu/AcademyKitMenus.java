package br.com.wildmc.academy.menu;

import static br.com.wildmc.platform.menu.MenuItems.item;

import br.com.wildmc.academy.WildAcademy;
import java.io.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;

public final class AcademyKitMenus implements Listener {
  private final WildAcademy plugin;
  private final File file;
  private final YamlConfiguration layouts;
  private final br.com.wildmc.core.service.data.PlayerDataService shared;
  private final String[] modes = {
    "Arena Build Flat",
    "Arena Build Cave",
    "Arena Scrim",
    "Arena Anchor",
    "Digger",
    "Gladiator",
    "Simulator"
  };
  private final Material[] icons = {
    Material.GRASS, Material.STONE, Material.DIAMOND_SWORD, Material.ANVIL, Material.DRAGON_EGG
  };
  private final Map<UUID, Integer> selectedSlot = new HashMap<>();
  private final List<Kit> kits =
      Arrays.asList(
          new Kit("Anchor", Material.ANVIL, 10000, "Não dê nem receba knockback."),
          new Kit("Boxer", Material.STONE_SWORD, 10000, "Receba menos dano."),
          new Kit("Fireman", Material.LAVA_BUCKET, 10000, "Não receba nenhum dano de fogo."),
          new Kit("Fisherman", Material.FISHING_ROD, 10000, "Pesque seus oponentes."),
          new Kit(
              "Gladiator",
              Material.IRON_FENCE,
              75000,
              "Desafie outros oponentes em",
              "uma arena nos céus."),
          new Kit("Grandpa", Material.STICK, 10000, "Empurre oponentes usando o", "seu graveto."),
          new Kit(
              "Grappler",
              Material.LEASH,
              10000,
              "Esse kit incrível permite que",
              "você se locomova rapidamente",
              "pelo mapa.",
              "",
              "É como se você fosse um vaqueiro",
              "voando pelos ares, lançando",
              "sua corda como um laço e agarrando",
              "qualquer coisa que esteja no",
              "seu caminho!"),
          new Kit("Hulk", Material.SADDLE, 10000, "Carregue um oponente em cima", "de você."),
          new Kit(
              "Kangaroo",
              Material.FIREWORK,
              10000,
              "Locomova-se rapidamente pelo",
              "mapa usando seu foguete."),
          new Kit(
              "Magic",
              Material.DIAMOND_HOE,
              10000,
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
              "para a batalha."),
          new Kit("Ninja", Material.EMERALD, 10000, "Teleporte-se até os seus oponentes."),
          new Kit(
              "Specialist",
              Material.BOOK,
              10000,
              "Utilize seu encantador portátil",
              "e encante seus itens matando",
              "oponentes."),
          new Kit(
              "Spider",
              Material.WEB,
              10000,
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
              "presas fáceis!"),
          new Kit("Stomper", Material.IRON_BOOTS, 75000, "Esmague os seus oponentes."),
          new Kit("Viper", Material.SPIDER_EYE, 10000, "Envenene oponentes até a morte."));

  public AcademyKitMenus(WildAcademy plugin) {
    this.plugin = plugin;
    file = new File(plugin.getDataFolder(), "kit-layouts.yml");
    layouts = YamlConfiguration.loadConfiguration(file);
    shared =
        ((br.com.wildmc.core.WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(br.com.wildmc.core.service.data.PlayerDataService.class);
    shared.migrate(file, "kit-layouts");
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  private void modeMenu(Player player, boolean challenge) {
    Menu menu =
        new Menu(
            challenge ? "challenge" : "modes",
            27,
            challenge ? "Desafiar jogador" : "Editor de kit",
            -1);
    for (int i = 0; i < icons.length; i++)
      menu.inventory.setItem(
          10 + i,
          item(
              icons[i],
              1,
              0,
              "§a" + modes[i],
              challenge
                  ? "§7Convide seu oponente para jogar."
                  : "§7Edite seu formato de inventário",
              "§7para §a" + modes[i],
              "",
              challenge ? "§eClique para desafiar!" : "§eClique para editar!"));
    player.openInventory(menu.inventory);
  }

  private void shop(Player player) {
    Menu menu = new Menu("shop", 54, "Loja de Kits", -1);
    long balance = plugin.coins(player);
    for (int i = 0; i < kits.size(); i++) {
      Kit kit = kits.get(i);
      List<String> lore = new ArrayList<>();
      for (String line : kit.lore) lore.add(line.isEmpty() ? "" : "§7" + line);
      lore.add("");
      lore.add("§7Preço: §6" + String.format(Locale.US, "%,d", kit.price) + " coins");
      lore.add("");
      lore.add(
          balance < kit.price ? "§cVocê não possui coins o suficiente." : "§eClique para comprar!");
      int slot = 10 + (i / 7) * 9 + i % 7;
      menu.inventory.setItem(
          slot,
          item(
              kit.icon,
              1,
              0,
              (balance < kit.price ? "§c" : "§a") + kit.name,
              lore.toArray(new String[0])));
    }
    menu.inventory.setItem(49, item(Material.EMERALD, 1, 0, "§7Suas coins: §6" + balance));
    player.openInventory(menu.inventory);
  }

  private String path(Player player, int mode) {
    return player.getUniqueId() + "." + mode;
  }

  private ItemStack stack(Material material, int amount) {
    return new ItemStack(material, amount);
  }

  private ItemStack[] defaults(int mode) {
    ItemStack[] items = new ItemStack[45];
    if (mode == 5 || mode == 6) {
      for (int base : new int[] {0, 9}) {
        items[base] = stack(Material.IRON_HELMET, 1);
        items[base + 1] = stack(Material.IRON_CHESTPLATE, 1);
        items[base + 2] = stack(Material.IRON_LEGGINGS, 1);
        items[base + 3] = stack(Material.IRON_BOOTS, 1);
        items[base + 4] = stack(Material.BOWL, 64);
        for (int col = 5; col <= 7; col++)
          items[base + col] = new ItemStack(Material.INK_SACK, 64, (short) 3);
      }
      if (mode == 5) {
        items[8] = stack(Material.STONE_AXE, 1);
        items[17] = stack(Material.STONE_PICKAXE, 1);
        items[18] = stack(Material.LAVA_BUCKET, 1);
        items[19] = stack(Material.LAVA_BUCKET, 1);
        items[37] = stack(Material.WOOD, 64);
        items[38] = stack(Material.LAVA_BUCKET, 1);
        items[39] = stack(Material.WATER_BUCKET, 1);
        items[44] = stack(Material.COBBLE_WALL, 64);
      } else {
        items[7] = stack(Material.STONE_AXE, 1);
        items[8] = stack(Material.LAVA_BUCKET, 1);
        items[14] = stack(Material.RED_MUSHROOM, 64);
        items[15] = stack(Material.BROWN_MUSHROOM, 64);
        items[16] = stack(Material.STONE_PICKAXE, 1);
        items[17] = stack(Material.LAVA_BUCKET, 1);
        items[25] = stack(Material.WEB, 3);
        items[26] = stack(Material.WOOD, 64);
        items[37] = stack(Material.COBBLE_WALL, 64);
        items[38] = stack(Material.WATER_BUCKET, 1);
        items[39] = stack(Material.LAVA_BUCKET, 1);
      }
      items[36] = stack(mode == 5 ? Material.DIAMOND_SWORD : Material.IRON_SWORD, 1);
      return items;
    }
    if (mode == 2 || mode == 3 || mode == 4) {
      if (mode == 4) {
        for (int row = 0; row < 2; row++) {
          int base = row * 9;
          items[base + 4] = stack(Material.BOWL, 64);
          items[base + 5] = stack(Material.RED_MUSHROOM, 64);
          items[base + 6] = stack(Material.BROWN_MUSHROOM, 64);
          items[base + 7] = stack(Material.LAVA_BUCKET, 1);
        }
        items[8] = stack(Material.STONE_PICKAXE, 1);
        items[17] = stack(Material.STONE_AXE, 1);
        items[18] = stack(Material.IRON_HELMET, 1);
        items[19] = stack(Material.IRON_LEGGINGS, 1);
        items[20] = stack(Material.IRON_CHESTPLATE, 1);
        items[21] = stack(Material.IRON_BOOTS, 1);
        items[36] = stack(Material.DIAMOND_SWORD, 1);
        items[37] = stack(Material.COBBLE_WALL, 64);
        items[38] = stack(Material.WATER_BUCKET, 1);
        items[39] = stack(Material.LAVA_BUCKET, 1);
        items[40] = stack(Material.WOOD, 64);
      } else {
        for (int row = 0; row < 3; row++) {
          int base = row * 9;
          items[base] = stack(Material.IRON_HELMET, 1);
          items[base + 1] = stack(Material.IRON_CHESTPLATE, 1);
          items[base + 2] = stack(Material.IRON_LEGGINGS, 1);
          items[base + 3] = stack(Material.IRON_BOOTS, 1);
        }
        for (int base : new int[] {0, 9}) {
          items[base + 4] = stack(Material.BOWL, 64);
          for (int col = 5; col <= 7; col++)
            items[base + col] =
                mode == 2
                    ? new ItemStack(Material.INK_SACK, 64, (short) 3)
                    : stack(col == 6 ? Material.BROWN_MUSHROOM : Material.RED_MUSHROOM, 64);
        }
        items[8] = stack(mode == 2 ? Material.BOWL : Material.BROWN_MUSHROOM, 64);
        items[17] =
            stack(mode == 2 ? Material.IRON_INGOT : Material.BROWN_MUSHROOM, mode == 2 ? 30 : 64);
        if (mode == 3) items[26] = stack(Material.BOWL, 64);
        items[36] = stack(Material.DIAMOND_SWORD, 1);
        items[37] = stack(Material.IRON_CHESTPLATE, 1);
        items[44] = stack(Material.IRON_LEGGINGS, 1);
      }
      return items;
    }
    items[0] = stack(Material.IRON_HELMET, 1);
    items[1] = stack(Material.IRON_CHESTPLATE, 1);
    items[2] = stack(Material.IRON_LEGGINGS, 1);
    items[3] = stack(Material.IRON_BOOTS, 1);
    items[4] = stack(Material.BOWL, 64);
    items[5] = stack(Material.BROWN_MUSHROOM, 64);
    items[6] = stack(Material.RED_MUSHROOM, 64);
    items[7] = new ItemStack(Material.INK_SACK, 64, (short) 3);
    items[8] = stack(Material.LAVA_BUCKET, 1);
    items[16] = stack(Material.WOOD_PICKAXE, 1);
    items[17] = stack(Material.LAVA_BUCKET, 1);
    items[25] = stack(Material.STONE_AXE, 1);
    items[26] = stack(Material.WEB, 3);
    items[36] = stack(Material.DIAMOND_SWORD, 1);
    items[37] = stack(Material.COBBLE_WALL, 64);
    items[38] = stack(Material.LAVA_BUCKET, 1);
    items[39] = stack(Material.WATER_BUCKET, 1);
    items[44] = stack(Material.WOOD, 64);
    if (mode == 4) items[37] = stack(Material.DIAMOND_PICKAXE, 1);
    return items;
  }

  void edit(Player player, int mode, boolean reset) {
    edit(player, mode, reset, () -> modeMenu(player, false), "Editor de kit");
  }

  void edit(Player player, int mode, boolean reset, Runnable back, String backTitle) {
    YamlConfiguration stored = shared.get(player.getUniqueId(), "kit-layouts");
    layouts.set(player.getUniqueId().toString(), null);
    for (Map.Entry<String, Object> entry : stored.getValues(true).entrySet()) {
      if (!(entry.getValue() instanceof org.bukkit.configuration.ConfigurationSection))
        layouts.set(player.getUniqueId() + "." + entry.getKey(), entry.getValue());
    }
    Menu menu = new Menu("edit", 54, "Editor de kit: " + modes[mode], mode);
    menu.back = back;
    menu.backTitle = backTitle;
    ItemStack[] contents = defaults(mode);
    if (!reset
        && (mode < 2 || stored.getInt("layout-version." + mode, 0) >= 2)
        && layouts.isList(path(player, mode))) {
      List<?> saved = layouts.getList(path(player, mode));
      for (int i = 0; i < 45; i++)
        contents[i] =
            i < saved.size() && saved.get(i) instanceof ItemStack
                ? ((ItemStack) saved.get(i)).clone()
                : null;
    }
    if (mode == 2 || mode == 3) {
      for (int i = 0; i < contents.length; i++) {
        if (contents[i] != null && contents[i].getType() == Material.MUSHROOM_SOUP)
          contents[i] = null;
      }
    }
    for (int i = 0; i < contents.length; i++) {
      if (contents[i] != null && contents[i].getType() == Material.COBBLESTONE)
        contents[i] = new ItemStack(Material.COBBLE_WALL, contents[i].getAmount());
      if (contents[i] != null
          && (contents[i].getType() == Material.FENCE
              || contents[i].getType() == Material.LADDER)) {
        contents[i] = new ItemStack(Material.INK_SACK, contents[i].getAmount(), (short) 3);
      }
    }
    for (int i = 0; i < 45; i++) if (i < 27 || i >= 36) menu.inventory.setItem(i, contents[i]);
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
    menu.inventory.setItem(49, item(Material.ARROW, 1, 0, "§aVoltar", "§7Para " + backTitle + "."));
    menu.inventory.setItem(
        50,
        item(
            Material.STAINED_CLAY,
            1,
            5,
            "§aSalvar formato",
            "§7Salve todas as alterações feitas",
            "§7em seu inventário."));
    selectedSlot.remove(player.getUniqueId());
    player.openInventory(menu.inventory);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void use(PlayerInteractEvent event) {
    if (event.getAction() != Action.RIGHT_CLICK_AIR
        && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    ItemStack held = event.getItem();
    if (held == null || !held.hasItemMeta()) return;
    String name = held.getItemMeta().getDisplayName();
    Player player = event.getPlayer();
    if (held.getType() == Material.ANVIL && "§aEditar inventário".equals(name)) {
      event.setCancelled(true);
      modeMenu(player, false);
    } else if (held.getType() == Material.EMERALD && "§aLoja".equals(name)) {
      event.setCancelled(true);
      shop(player);
    } else if (held.getType() == Material.BLAZE_ROD && "§aDesafiar jogador".equals(name)) {
      event.setCancelled(true);
      player.sendMessage("§eClique em um jogador com a varinha para desafiá-lo.");
    }
  }

  @EventHandler
  public void target(PlayerInteractEntityEvent event) {
    if (!(event.getRightClicked() instanceof Player)) return;
    ItemStack held = event.getPlayer().getItemInHand();
    if (held == null
        || held.getType() != Material.BLAZE_ROD
        || !held.hasItemMeta()
        || !"§aDesafiar jogador".equals(held.getItemMeta().getDisplayName())) return;
    event.setCancelled(true);
    modeMenu(event.getPlayer(), true);
  }

  private boolean editable(int slot) {
    return slot >= 0 && slot < 45 && (slot < 27 || slot >= 36);
  }

  @EventHandler
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    Player player = (Player) event.getWhoClicked();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    int slot = event.getRawSlot();
    if (menu.type.equals("modes") && slot >= 10 && slot < 15) edit(player, slot - 10, false);
    else if (menu.type.equals("challenge") && slot >= 10 && slot < 15)
      player.sendMessage("§eOs duelos estarão disponíveis quando as arenas forem configuradas.");
    else if (menu.type.equals("shop")) {
      int index = (slot / 9 - 1) * 7 + (slot % 9 - 1);
      if (slot >= 10
          && slot < 35
          && slot % 9 >= 1
          && slot % 9 <= 7
          && index >= 0
          && index < kits.size()) {
        Kit kit = kits.get(index);
        player.sendMessage(
            plugin.coins(player) < kit.price
                ? "§cVocê não possui coins o suficiente."
                : "§eA compra deste kit estará disponível com a implementação das habilidades.");
      }
    } else if (menu.type.equals("edit")) {
      if (slot == 49) menu.back.run();
      else if (slot == 48) edit(player, menu.mode, true, menu.back, menu.backTitle);
      else if (slot == 50) {
        List<ItemStack> saved = new ArrayList<>();
        for (int i = 0; i < 45; i++) saved.add(editable(i) ? menu.inventory.getItem(i) : null);
        String key = path(player, menu.mode);
        Object previous = layouts.get(key);
        layouts.set(key, saved);
        try {
          YamlConfiguration row = shared.get(player.getUniqueId(), "kit-layouts");
          row.set(Integer.toString(menu.mode), saved);
          row.set("layout-version." + menu.mode, 2);
          shared
              .save(player.getUniqueId(), "kit-layouts", row)
              .thenRun(
                  () ->
                      Bukkit.getScheduler()
                          .runTask(
                              plugin,
                              () -> {
                                if (!player.isOnline()) return;
                                player.sendMessage("§aFormato do inventário salvo!");
                                if (player.getOpenInventory().getTopInventory() == menu.inventory)
                                  menu.back.run();
                              }));
        } catch (IllegalStateException ex) {
          layouts.set(key, previous);
          player.sendMessage("§cNão foi possível salvar o formato.");
        }
      } else if (editable(slot)
          && (event.isLeftClick() || event.isRightClick())
          && !event.isShiftClick()) {
        Integer previous = selectedSlot.remove(player.getUniqueId());
        if (previous == null) {
          selectedSlot.put(player.getUniqueId(), slot);
          player.playSound(player.getLocation(), Sound.CLICK, 0.4f, 1.2f);
        } else if (previous != slot) {
          ItemStack a = menu.inventory.getItem(previous), b = menu.inventory.getItem(slot);
          menu.inventory.setItem(previous, b);
          menu.inventory.setItem(slot, a);
          Bukkit.getScheduler()
              .runTask(
                  plugin,
                  () -> {
                    if (player.isOnline()
                        && player.getOpenInventory().getTopInventory() == menu.inventory)
                      player.updateInventory();
                  });
        }
      }
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  @EventHandler
  public void close(InventoryCloseEvent event) {
    selectedSlot.remove(event.getPlayer().getUniqueId());
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    selectedSlot.remove(event.getPlayer().getUniqueId());
  }

  private static final class Menu implements InventoryHolder {
    final String type;
    final int mode;
    final Inventory inventory;
    Runnable back;
    String backTitle;

    Menu(String type, int size, String title, int mode) {
      this.type = type;
      this.mode = mode;
      inventory = Bukkit.createInventory(this, size, title);
    }

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }

  private static final class Kit {
    final String name;
    final Material icon;
    final long price;
    final String[] lore;

    Kit(String name, Material icon, long price, String... lore) {
      this.name = name;
      this.icon = icon;
      this.price = price;
      this.lore = lore;
    }
  }
}
