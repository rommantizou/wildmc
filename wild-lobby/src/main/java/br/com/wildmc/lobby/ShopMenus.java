package br.com.wildmc.lobby;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.shop.*;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.md_5.bungee.api.chat.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.map.*;

final class ShopMenus implements Listener, CommandExecutor {
  private final WildLobbyPlugin plugin;
  private final ShopService shop;
  private final ShopBooks books;
  private final ShopCouponInput coupons;
  private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
  private final Map<UUID, BufferedImage> images = new HashMap<>();
  private final Set<UUID> viewing = new HashSet<>();
  private MapView map;

  ShopMenus(WildLobbyPlugin plugin) {
    this.plugin = plugin;
    books = new ShopBooks(plugin);
    coupons = new ShopCouponInput(plugin);
    shop =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(ShopService.class);
  }

  void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    plugin.getCommand("loja").setExecutor(this);
  }

  private static final class Session {
    String rank, product, supporter = "";
    String category = "ranks";
    int orderPage;
    ShopService.Payment payment;
  }

  private static final class Menu implements InventoryHolder {
    final Inventory inventory;
    final String page;

    Menu(String page, String title, int size) {
      this.page = page;
      inventory = Bukkit.createInventory(this, size, title);
    }

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }

  private ItemStack item(Material material, int data, String name, String... lore) {
    ItemStack item = new ItemStack(material, 1, (short) data);
    ItemMeta meta = item.getItemMeta();
    meta.setDisplayName(name);
    meta.setLore(Arrays.asList(lore));
    item.setItemMeta(meta);
    return item;
  }

  void open(Player player) {
    sessions.put(player.getUniqueId(), new Session());
    ranks(player);
  }

  private void ranks(Player player) {
    Session session = sessions.get(player.getUniqueId());
    session.rank = null;
    session.category = "ranks";
    Menu menu = catalog();
    int column = 0;
    for (String rank : Arrays.asList("native", "wild", "savage")) {
      ShopProduct product = shop.product(rank + "-mensal");
      if (product == null) continue;
      List<String> lore = new ArrayList<>(Arrays.asList("§8Planos", ""));
      lore.addAll(product.benefits);
      lore.add("");
      lore.add("§eClique para ver mais.");
      int slot = 29 + column++ * 2;
      menu.inventory.setItem(
          slot, item(Material.INK_SACK, dye(rank), product.name, lore.toArray(new String[0])));
      menu.inventory.setItem(
          slot + 9,
          item(
              Material.PAPER,
              0,
              "§aVantagens do " + ChatColor.stripColor(product.name),
              "",
              "§eClique para inspecionar."));
    }
    player.openInventory(menu.inventory);
  }

  private Menu catalog() {
    return catalog("ranks");
  }

  private Menu catalog(String category) {
    String title =
        category.equals("clans")
            ? "Clan Tags"
            : category.equals("medals")
                ? "Medalhas"
                : category.equals("orders") ? "Meus pedidos" : "Ranks";
    Menu menu = new Menu(category, "Loja: " + title, 54);
    String[] categories = {"ranks", "clans", "medals", "orders"};
    String[] names = {"Ranks", "Clan Tags", "Medalhas", "Meus pedidos"};
    Material[] icons = {Material.EMERALD, Material.NAME_TAG, Material.DOUBLE_PLANT, Material.BOOK};
    int[] slots = {1, 2, 3, 7};
    int selected = 10;
    for (int i = 0; i < categories.length; i++) {
      boolean active = category.equals(categories[i]);
      menu.inventory.setItem(
          slots[i],
          item(
              icons[i],
              0,
              "§a" + names[i],
              "",
              active ? "§cVocê está aqui." : "§eClique para ver!"));
      if (active) selected = slots[i] + 9;
    }
    for (int slot = 9; slot < 18; slot++)
      menu.inventory.setItem(
          slot, item(Material.STAINED_GLASS_PANE, slot == selected ? 5 : 15, " "));
    return menu;
  }

  private void clans(Player player) {
    Session session = sessions.get(player.getUniqueId());
    session.category = "clans";
    session.rank = null;
    Menu menu = catalog("clans");
    int slot = 29;
    for (ShopProduct product : shop.products()) {
      if (!product.isClanTag()) continue;
      menu.inventory.setItem(
          slot++,
          item(
              Material.INK_SACK,
              dye(product.rank),
              product.name + " §7(" + product.term + ")",
              "§8Permanente.",
              "",
              "§7Preço: §aR$ " + money(product.price),
              "",
              "§eClique para comprar!"));
      if (slot > 33) break;
    }
    player.openInventory(menu.inventory);
  }

  private void medals(Player player) {
    Session session = sessions.get(player.getUniqueId());
    session.category = "medals";
    Menu menu = catalog("medals");
    menu.inventory.setItem(31, item(Material.BARRIER, 0, "§cNão há produtos disponíveis :("));
    player.openInventory(menu.inventory);
  }

  private void orders(Player player, int page) {
    Session session = sessions.get(player.getUniqueId());
    session.category = "orders";
    session.orderPage = page;
    Menu loading = catalog("orders");
    loading.inventory.setItem(31, item(Material.WATCH, 0, "§eCarregando pedidos..."));
    player.openInventory(loading.inventory);
    shop.orders(
        player.getUniqueId(),
        page,
        (orders, error) -> {
          if (!player.isOnline()
              || sessions.get(player.getUniqueId()) != session
              || player.getOpenInventory().getTopInventory() != loading.inventory) return;
          Menu menu = catalog("orders");
          if (error != null) menu.inventory.setItem(31, item(Material.BARRIER, 0, error));
          else if (orders.isEmpty())
            menu.inventory.setItem(31, item(Material.BARRIER, 0, "§cSeu carrinho está vazio."));
          else {
            for (int i = 0; i < Math.min(27, orders.size()); i++) {
              ShopService.Order order = orders.get(i);
              ShopProduct product = shop.product(order.product);
              String name =
                  product == null ? order.product : product.name + " §7(" + product.term + ")";
              String status =
                  order.status.equals("approved")
                      ? "§aAprovado"
                      : order.status.equals("test_approved")
                          ? "§aAprovado (teste)"
                          : order.status.equals("pending")
                              ? "§eAguardando pagamento"
                              : order.status.equals("creating")
                                  ? "§eEm processamento"
                                  : "§c" + order.status;
              String date =
                  new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm")
                      .format(new Date(order.createdAt));
              menu.inventory.setItem(
                  18 + i,
                  item(
                      Material.PAPER,
                      0,
                      name,
                      "§7Pedido: §f" + order.reference,
                      "§7Data: §f" + date,
                      "§7Total: §aR$ " + money(order.amount),
                      "§7Status: " + status));
            }
          }
          if (page > 0) menu.inventory.setItem(45, item(Material.ARROW, 0, "§aPágina anterior"));
          if (orders.size() > 27)
            menu.inventory.setItem(53, item(Material.ARROW, 0, "§aPróxima página"));
          player.openInventory(menu.inventory);
        });
  }

  private int dye(String rank) {
    if (rank.equals("clan:sapphire")) return 4;
    if (rank.equals("clan:diamond")) return 12;
    if (rank.equals("clan:amethyst")) return 5;
    if (rank.equals("clan:ruby")) return 1;
    if (rank.equals("clan:emerald")) return 10;
    return rank.equals("native") ? 10 : rank.equals("wild") ? 14 : 1;
  }

  private void plans(Player player, String rank) {
    Session session = sessions.get(player.getUniqueId());
    session.rank = rank;
    Menu menu = catalog();
    int index = 0;
    for (ShopProduct product : shop.products()) {
      if (!product.rank.equals(rank)) continue;
      List<String> lore = new ArrayList<>();
      lore.add("§8" + duration(product));
      lore.add("");
      lore.addAll(product.benefits);
      lore.add("");
      lore.add("§7Preço: §aR$ " + money(product.price));
      lore.add("");
      lore.add("§eClique para comprar!");
      ItemStack icon =
          item(
              Material.INK_SACK,
              dye(rank),
              product.name + " §7(" + product.term + ")",
              lore.toArray(new String[0]));
      icon.setAmount(index + 1);
      menu.inventory.setItem(29 + index++ * 2, icon);
    }
    player.openInventory(menu.inventory);
  }

  private String duration(ShopProduct product) {
    if (product.days == 0) return "Permanente.";
    int months = product.days / 30;
    return months + (months == 1 ? " mês" : " meses") + " ou " + product.days + " dias.";
  }

  private Menu purchase(String page, String title) {
    Menu menu = new Menu(page, title, 36);
    menu.inventory.setItem(30, item(Material.ARROW, 0, "§aVoltar"));
    return menu;
  }

  private void purchaseInfo(Menu menu, Player player) {
    Session session = sessions.get(player.getUniqueId());
    ShopProduct product = shop.product(session.product);
    if (product == null) return;
    String term =
        product.days == 0
            ? "Vitalício"
            : product.days / 30 + (product.days == 30 ? " mês" : " meses");
    menu.inventory.setItem(
        31,
        item(
            Material.INK_SACK,
            dye(product.rank),
            product.name + " §7(" + term + ")",
            "",
            "§7Total: §aR$ " + money(shop.amount(product, session.supporter))));
  }

  private void supporter(Player player) {
    Menu menu = purchase("supporter", "Compra: Código de apoiador");
    purchaseInfo(menu, player);
    menu.inventory.setItem(
        12,
        item(
            Material.STAINED_CLAY,
            5,
            "§aUsar código de apoiador",
            "§7Apoie um criador de conteúdo.",
            "",
            "§eClique para informar."));
    menu.inventory.setItem(
        14,
        item(
            Material.STAINED_CLAY,
            14,
            "§cNão usar código de apoiador",
            "§7Não utilizar código de apoiador.",
            "",
            "§eClique para não usar."));
    player.openInventory(menu.inventory);
  }

  private void method(Player player) {
    Session session = sessions.get(player.getUniqueId());
    ShopProduct product = shop.product(session.product);
    Menu menu = purchase("method", "Compra: Método de pagamento");
    purchaseInfo(menu, player);
    BigDecimal amount = shop.amount(product, session.supporter);
    menu.inventory.setItem(
        13,
        item(
            Material.INK_SACK,
            6,
            "§9Pix",
            "",
            "§7Pedido:",
            " "
                + product.name
                + " §7("
                + (product.days == 0
                    ? "Vitalício"
                    : product.days / 30 + (product.days == 30 ? " mês" : " meses"))
                + ")",
            "",
            "§7Sub-total: §eR$ " + money(product.price),
            "§7Desconto: §c-R$ " + money(product.price.subtract(amount)),
            "§7Total: §aR$ " + money(amount),
            "",
            "§aClique para selecionar!"));
    player.openInventory(menu.inventory);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    Player player = (Player) event.getWhoClicked();
    Session session = sessions.get(player.getUniqueId());
    if (session == null) return;
    int slot = event.getRawSlot();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    if (slot < 0 || slot >= menu.inventory.getSize()) return;
    if (Arrays.asList("ranks", "clans", "medals", "orders").contains(menu.page)) {
      if (slot == 1) {
        ranks(player);
        return;
      }
      if (slot == 2) {
        clans(player);
        return;
      }
      if (slot == 3) {
        medals(player);
        return;
      }
      if (slot == 7) {
        orders(player, 0);
        return;
      }
    }
    if (menu.page.equals("clans")) {
      if (slot < 29 || slot > 33) return;
      List<ShopProduct> products = new ArrayList<>();
      for (ShopProduct product : shop.products()) if (product.isClanTag()) products.add(product);
      int index = slot - 29;
      if (index < products.size()) {
        ShopProduct product = products.get(index);
        session.product = product.id;
        session.rank = product.rank;
        supporter(player);
      }
      return;
    }
    if (menu.page.equals("medals")) return;
    if (menu.page.equals("orders")) {
      if (slot == 45 && menu.inventory.getItem(slot) != null)
        orders(player, Math.max(0, session.orderPage - 1));
      if (slot == 53 && menu.inventory.getItem(slot) != null) orders(player, session.orderPage + 1);
      return;
    }
    if (menu.page.equals("ranks")) {
      if (session.rank == null && (slot == 38 || slot == 40 || slot == 42)) {
        books.open(player, Arrays.asList("native", "wild", "savage").get((slot - 38) / 2));
        return;
      }
      if (slot != 29 && slot != 31 && slot != 33) return;
      int index = (slot - 29) / 2;
      if (session.rank == null) {
        plans(player, Arrays.asList("native", "wild", "savage").get(index));
        return;
      }
      List<ShopProduct> products = new ArrayList<>();
      for (ShopProduct product : shop.products())
        if (product.rank.equals(session.rank)) products.add(product);
      if (index < products.size()) {
        session.product = products.get(index).id;
        supporter(player);
      }
      return;
    }
    if (slot == 30) {
      if (menu.page.equals("supporter")) {
        if (session.category.equals("clans")) clans(player);
        else plans(player, session.rank);
      } else if (menu.page.equals("method")) supporter(player);
      else method(player);
      return;
    }
    if (menu.page.equals("supporter")) {
      if (slot == 12) coupon(player);
      if (slot == 14) {
        session.supporter = "";
        method(player);
      }
    } else if (menu.page.equals("method") && slot == 13) {
      if (!shop.available(session.product)) {
        player.sendMessage("§cA loja está temporariamente indisponível.");
        return;
      }
      Menu loading = new Menu("loading", "Compra: Carregando...", 27);
      int[] cells = {3, 4, 5, 14, 23, 22, 21, 12};
      for (int cell : cells)
        loading.inventory.setItem(cell, item(Material.STAINED_GLASS_PANE, 15, " "));
      loading.inventory.setItem(cells[0], item(Material.STAINED_GLASS_PANE, 5, " "));
      player.openInventory(loading.inventory);
      org.bukkit.scheduler.BukkitTask[] animation = new org.bukkit.scheduler.BukkitTask[1];
      int[] frame = {0};
      animation[0] =
          Bukkit.getScheduler()
              .runTaskTimer(
                  plugin,
                  () -> {
                    if (!player.isOnline()
                        || player.getOpenInventory().getTopInventory().getHolder() != loading) {
                      animation[0].cancel();
                      return;
                    }
                    loading.inventory.setItem(
                        cells[frame[0]], item(Material.STAINED_GLASS_PANE, 15, " "));
                    frame[0] = (frame[0] + 1) % cells.length;
                    loading.inventory.setItem(
                        cells[frame[0]], item(Material.STAINED_GLASS_PANE, 5, " "));
                    player.updateInventory();
                  },
                  1L,
                  6L);
      shop.checkout(
          player,
          session.product,
          session.supporter,
          (payment, error) -> {
            animation[0].cancel();
            if (sessions.get(player.getUniqueId()) != session) return;
            if (payment == null) {
              player.closeInventory();
              player.sendMessage(error);
              return;
            }
            session.payment = payment;
            if (sessions.get(player.getUniqueId()) == session) payment(player, session);
          });
    }
  }

  private void payment(Player player, Session session) {
    showQr(player, session.payment);
    player.sendMessage("§a----------------------------------------");
    player.sendMessage("                §2§lPAGAMENTO");
    player.sendMessage("");
    player.sendMessage("            §eEscaneie o §aQR Code §ecom o");
    player.sendMessage("             §eaplicativo do seu banco.");
    player.sendMessage("");
    TextComponent link = new TextComponent(" §cClique aqui para fazer o pagamento via o site.");
    if (session.payment.url.startsWith("https://www.mercadopago.com.br/"))
      link.setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, session.payment.url));
    player.spigot().sendMessage(link);
    player.sendMessage("");
    player.sendMessage("§a----------------------------------------");
  }

  private void coupon(Player player) {
    Session session = sessions.get(player.getUniqueId());
    coupons.open(
        player,
        value -> {
          if (sessions.get(player.getUniqueId()) != session) return;
          if (value.length() > 32 || !shop.validSupporter(value)) {
            player.sendMessage("§cCódigo de apoiador inválido.");
            coupon(player);
            return;
          }
          session.supporter = value.toLowerCase(Locale.ROOT);
          method(player);
        });
  }

  @EventHandler
  public void paymentApproved(ShopService.PaymentApprovedEvent event) {
    Player player = Bukkit.getPlayer(event.playerId);
    if (player != null) restore(player);
  }

  private void showQr(Player player, ShopService.Payment payment) {
    try {
      BufferedImage qr = PaymentQr.render(payment.code, new java.io.File("server-icon.png"));
      if (map == null) {
        map = Bukkit.createMap(player.getWorld());
        for (MapRenderer renderer : new ArrayList<>(map.getRenderers()))
          map.removeRenderer(renderer);
        map.addRenderer(
            new MapRenderer(true) {
              @Override
              public void render(MapView view, MapCanvas canvas, Player viewer) {
                BufferedImage image = images.get(viewer.getUniqueId());
                if (image != null) canvas.drawImage(0, 0, image);
              }
            });
      }
      player.closeInventory();
      restore(player);
      int slot = 2;
      ItemStack previous = player.getInventory().getItem(slot);
      if (previous != null && previous.getType() != Material.AIR) {
        slot = -1;
        for (int i = 0; i < 9; i++) {
          ItemStack current = player.getInventory().getItem(i);
          if (current == null || current.getType() == Material.AIR) {
            slot = i;
            break;
          }
        }
      }
      if (slot < 0) {
        player.sendMessage("§cLibere um espaço na hotbar para receber o QR Code.");
        return;
      }
      images.put(player.getUniqueId(), qr);
      viewing.add(player.getUniqueId());
      ItemStack item = new ItemStack(Material.MAP, 1, map.getId());
      net.minecraft.server.v1_8_R3.ItemStack tagged = CraftItemStack.asNMSCopy(item);
      net.minecraft.server.v1_8_R3.NBTTagCompound tag =
          tagged.hasTag() ? tagged.getTag() : new net.minecraft.server.v1_8_R3.NBTTagCompound();
      tag.setBoolean("wildShopQr", true);
      tagged.setTag(tag);
      player.getInventory().setItem(slot, CraftItemStack.asCraftMirror(tagged));
      player.sendMap(map);
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (images.get(player.getUniqueId()) == qr) restore(player);
              },
              42000L);
    } catch (Exception ex) {
      player.sendMessage("§cNão foi possível exibir o mapa. Use o link do Pix no chat.");
    }
  }

  private void restore(Player player) {
    viewing.remove(player.getUniqueId());
    images.remove(player.getUniqueId());
    for (int i = 0; i < player.getInventory().getSize(); i++)
      if (qrItem(player.getInventory().getItem(i))) player.getInventory().setItem(i, null);
  }

  private boolean qrItem(ItemStack item) {
    if (item == null || item.getType() != Material.MAP) return false;
    net.minecraft.server.v1_8_R3.ItemStack stack = CraftItemStack.asNMSCopy(item);
    return stack.hasTag() && stack.getTag().getBoolean("wildShopQr");
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void protectMap(InventoryClickEvent event) {
    ItemStack hotbar =
        event.getHotbarButton() >= 0
            ? event.getWhoClicked().getInventory().getItem(event.getHotbarButton())
            : null;
    if (qrItem(event.getCurrentItem()) || qrItem(event.getCursor()) || qrItem(hotbar))
      event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void dropMap(PlayerDropItemEvent event) {
    if (qrItem(event.getItemDrop().getItemStack())) event.setCancelled(true);
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    restore(event.getPlayer());
  }

  @EventHandler
  public void death(org.bukkit.event.entity.PlayerDeathEvent event) {
    event.getDrops().removeIf(this::qrItem);
    restore(event.getEntity());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void frame(PlayerInteractEntityEvent event) {
    if (qrItem(event.getPlayer().getItemInHand())) event.setCancelled(true);
  }

  @EventHandler
  public void world(PlayerChangedWorldEvent event) {
    restore(event.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    restore(event.getPlayer());
    sessions.remove(event.getPlayer().getUniqueId());
  }

  @EventHandler
  public void disable(org.bukkit.event.server.PluginDisableEvent event) {
    if (event.getPlugin() == plugin) {
      for (Player player : Bukkit.getOnlinePlayers()) restore(player);
      sessions.clear();
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu
        || qrItem(event.getOldCursor())) event.setCancelled(true);
  }

  private String money(BigDecimal amount) {
    return amount.toPlainString().replace('.', ',');
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (sender instanceof Player) open((Player) sender);
    else sender.sendMessage("Use dentro do jogo.");
    return true;
  }
}
