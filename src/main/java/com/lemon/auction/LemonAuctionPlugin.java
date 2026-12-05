package com.lemon.auction;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LemonAuctionPlugin extends JavaPlugin implements Listener {

    private static final int GUI_SIZE = 54;
    private static final int ITEMS_PER_PAGE = 45;
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Map<Character, Character> SMALL_FONT_MAP = new HashMap<>();

    static {
        SMALL_FONT_MAP.put('a', 'ᴀ');
        SMALL_FONT_MAP.put('b', 'ʙ');
        SMALL_FONT_MAP.put('c', 'ᴄ');
        SMALL_FONT_MAP.put('d', 'ᴅ');
        SMALL_FONT_MAP.put('e', 'ᴇ');
        SMALL_FONT_MAP.put('f', 'ꜰ');
        SMALL_FONT_MAP.put('g', 'ɢ');
        SMALL_FONT_MAP.put('h', 'ʜ');
        SMALL_FONT_MAP.put('i', 'ɪ');
        SMALL_FONT_MAP.put('j', 'ᴊ');
        SMALL_FONT_MAP.put('k', 'ᴋ');
        SMALL_FONT_MAP.put('l', 'ʟ');
        SMALL_FONT_MAP.put('m', 'ᴍ');
        SMALL_FONT_MAP.put('n', 'ɴ');
        SMALL_FONT_MAP.put('o', 'ᴏ');
        SMALL_FONT_MAP.put('p', 'ᴘ');
        SMALL_FONT_MAP.put('q', 'ǫ');
        SMALL_FONT_MAP.put('r', 'ʀ');
        SMALL_FONT_MAP.put('s', 'ꜱ');
        SMALL_FONT_MAP.put('t', 'ᴛ');
        SMALL_FONT_MAP.put('u', 'ᴜ');
        SMALL_FONT_MAP.put('v', 'ᴠ');
        SMALL_FONT_MAP.put('w', 'ᴡ');
        SMALL_FONT_MAP.put('x', 'x');
        SMALL_FONT_MAP.put('y', 'ʏ');
        SMALL_FONT_MAP.put('z', 'ᴢ');
    }

    private final List<ListingItem> listings = new ArrayList<>();
    private final Map<UUID, Integer> playerPages = new HashMap<>();
    private Economy economy;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        if (!setupEconomy()) {
            getLogger().severe("Vault economy plugin not found! Disabling LemonAuction.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("LemonAuction enabled! Target MC versions: 26.2.1 & 1.21.11");
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            return false;
        }
        economy = rsp.getProvider();
        return economy != null;
    }

    private String toSmallFont(String input) {
        if (input == null || !getConfig().getBoolean("gui.small-font", true)) {
            return input;
        }
        StringBuilder out = new StringBuilder(input.length());
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < input.length()) {
                if (input.charAt(i + 1) == '#' && i + 7 < input.length()) {
                    out.append(input, i, i + 8);
                    i += 8;
                    continue;
                }
                out.append(input, i, i + 2);
                i += 2;
                continue;
            }
            if (c == '%') {
                int end = input.indexOf('%', i + 1);
                if (end != -1) {
                    out.append(input, i, end + 1);
                    i = end + 1;
                    continue;
                }
            }
            char mapped = SMALL_FONT_MAP.getOrDefault(Character.toLowerCase(c), c);
            out.append(mapped);
            i++;
        }
        return out.toString();
    }

    private String color(String text) {
        if (text == null) {
            return "";
        }
        String processed = toSmallFont(text);
        Matcher matcher = HEX_PATTERN.matcher(processed);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char ch : hex.toCharArray()) {
                replacement.append('§').append(Character.toLowerCase(ch));
            }
            matcher.appendReplacement(buffer, replacement.toString());
        }
        matcher.appendTail(buffer);
        return ChatColor.translateAlternateColorCodes('&', buffer.toString());
    }

    private String msg(String path) {
        return color(getConfig().getString("messages." + path, "&cMissing message: " + path));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("lemonauction.admin")) {
                sender.sendMessage(msg("no-permission"));
                return true;
            }
            reloadConfig();
            sender.sendMessage(msg("reloaded"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(color("&#FF5E6Coɴʟʏ ᴘʟᴀʏᴇʀꜱ ᴄᴀɴ ᴜꜱᴇ ᴛʜɪꜱ ᴄᴏᴍᴍᴀɴᴅ."));
            return true;
        }

        if (args.length == 0) {
            if (!player.hasPermission("lemonauction.use")) {
                player.sendMessage(msg("no-permission"));
                return true;
            }
            playerPages.put(player.getUniqueId(), 0);
            openAuctionGui(player, 0);
            return true;
        }

        if (args[0].equalsIgnoreCase("sell")) {
            if (!player.hasPermission("lemonauction.sell.use")) {
                player.sendMessage(msg("no-permission"));
                return true;
            }
            if (args.length < 2) {
                player.sendMessage(color("&#FF5E6Cᴜꜱᴀɢᴇ: /" + label + " ꜱᴇʟʟ <ᴘʀɪᴄᴇ>"));
                return true;
            }

            double price;
            try {
                price = Double.parseDouble(args[1]);
            } catch (NumberFormatException e) {
                player.sendMessage(color("&#FF5E6Cᴇɴᴛᴇʀ ᴀ ᴠᴀʟɪᴅ ᴘʀɪᴄᴇ ɴᴜᴍʙᴇʀ."));
                return true;
            }

            if (price <= 0) {
                player.sendMessage(color("&#FF5E6Cᴘʀɪᴄᴇ ᴍᴜꜱᴛ ʙᴇ ɢʀᴇᴀᴛᴇʀ ᴛʜᴀɴ 0."));
                return true;
            }

            ItemStack handItem = player.getInventory().getItemInMainHand();
            if (handItem.getType() == Material.AIR || handItem.getAmount() <= 0) {
                player.sendMessage(color("&#FF5E6Cʜᴏʟᴅ ᴀɴ ɪᴛᴇᴍ ɪɴ ʏᴏᴜʀ ᴍᴀɪɴ ʜᴀɴᴅ ᴛᴏ ꜱᴇʟʟ!"));
                return true;
            }

            ItemStack listedCopy = handItem.clone();
            player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));

            listings.add(new ListingItem(
                    UUID.randomUUID(),
                    player.getUniqueId(),
                    player.getName(),
                    listedCopy,
                    price
            ));

            String itemName = formatItemName(listedCopy);
            String formattedPrice = economy.format(price);

            player.sendMessage(msg("listed")
                    .replace("%amount%", String.valueOf(listedCopy.getAmount()))
                    .replace("%item%", itemName)
                    .replace("%price%", formattedPrice));

            Bukkit.broadcastMessage(msg("broadcast-listed")
                    .replace("%player%", player.getName())
                    .replace("%amount%", String.valueOf(listedCopy.getAmount()))
                    .replace("%item%", itemName)
                    .replace("%price%", formattedPrice));
            return true;
        }

        player.sendMessage(color("&#FFD700/" + label + " &#B8C4D0- ᴏᴘᴇɴ ᴀᴜᴄᴛɪᴏɴ ɢᴜɪ"));
        player.sendMessage(color("&#FFD700/" + label + " ꜱᴇʟʟ <ᴘʀɪᴄᴇ> &#B8C4D0- ꜱᴇʟʟ ɪᴛᴇᴍ ɪɴ ʜᴀɴᴅ"));
        if (player.hasPermission("lemonauction.admin")) {
            player.sendMessage(color("&#FFD700/" + label + " ʀᴇʟᴏᴀᴅ &#B8C4D0- ʀᴇʟᴏᴀᴅ ᴄᴏɴꜰɪɢ"));
        }
        return true;
    }

    private void openAuctionGui(Player player, int page) {
        int totalPages = Math.max(1, (int) Math.ceil((double) listings.size() / ITEMS_PER_PAGE));
        int currentPage = Math.max(0, Math.min(page, totalPages - 1));
        playerPages.put(player.getUniqueId(), currentPage);

        String title = color(getConfig().getString("gui.title", "&#FFD700&l✦ &#FFE866&lʟᴇᴍᴏɴ ᴀᴜᴄᴛɪᴏɴ &#FFD700&l✦"))
                + color(" &8(" + (currentPage + 1) + "/" + totalPages + ")");
        Inventory gui = Bukkit.createInventory(null, GUI_SIZE, title);

        int startIndex = currentPage * ITEMS_PER_PAGE;
        int endIndex = Math.min(listings.size(), startIndex + ITEMS_PER_PAGE);

        List<String> priceLoreTemplate = getConfig().getStringList("gui.price-lore");
        for (int i = startIndex; i < endIndex; i++) {
            ListingItem listing = listings.get(i);
            ItemStack display = listing.getItem().clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                for (String line : priceLoreTemplate) {
                    lore.add(color(line
                            .replace("%seller%", listing.getSellerName())
                            .replace("%price%", economy.format(listing.getPrice()))));
                }
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
            gui.setItem(i - startIndex, display);
        }

        fillBottomBar(gui, currentPage, totalPages, false);
        player.openInventory(gui);
    }

    private void openMyItemsGui(Player player, int page) {
        List<ListingItem> myList = new ArrayList<>();
        for (ListingItem item : listings) {
            if (item.getSellerId().equals(player.getUniqueId())) {
                myList.add(item);
            }
        }

        int totalPages = Math.max(1, (int) Math.ceil((double) myList.size() / ITEMS_PER_PAGE));
        int currentPage = Math.max(0, Math.min(page, totalPages - 1));
        playerPages.put(player.getUniqueId(), currentPage);

        String title = color(getConfig().getString("gui.my-items-title", "&#FFD700&l✦ &#5CE1E6&lᴍʏ ɪᴛᴇᴍꜱ &#FFD700&l✦"))
                + color(" &8(" + (currentPage + 1) + "/" + totalPages + ")");
        Inventory gui = Bukkit.createInventory(null, GUI_SIZE, title);

        int startIndex = currentPage * ITEMS_PER_PAGE;
        int endIndex = Math.min(myList.size(), startIndex + ITEMS_PER_PAGE);

        List<String> myLoreTemplate = getConfig().getStringList("gui.my-item-lore");
        for (int i = startIndex; i < endIndex; i++) {
            ListingItem listing = myList.get(i);
            ItemStack display = listing.getItem().clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                for (String line : myLoreTemplate) {
                    lore.add(color(line.replace("%price%", economy.format(listing.getPrice()))));
                }
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
            gui.setItem(i - startIndex, display);
        }

        fillBottomBar(gui, currentPage, totalPages, true);
        player.openInventory(gui);
    }

    private void fillBottomBar(Inventory gui, int currentPage, int totalPages, boolean isMyItemsView) {
        ItemStack glass = createButton(Material.YELLOW_STAINED_GLASS_PANE, "&#FFD700 ", List.of());
        for (int slot = 45; slot < 54; slot++) {
            gui.setItem(slot, glass);
        }

        if (currentPage > 0) {
            gui.setItem(45, createButton(Material.ARROW, "&#FFE866&lᴘʀᴇᴠɪᴏᴜꜱ ᴘᴀɢᴇ",
                    List.of("&#B8C4D0ɢᴏ ᴛᴏ ᴘᴀɢᴇ &#FFFFFF" + currentPage + "&#B8C4D0/&#FFFFFF" + totalPages)));
        }

        gui.setItem(46, createButton(Material.COMPASS, "&#FFD700&lᴘᴀɢᴇ 1",
                List.of("&#B8C4D0ʀᴇᴛᴜʀɴ ᴛᴏ &#FFFFFFᴘᴀɢᴇ 1")));

        gui.setItem(49, createButton(
                isMyItemsView ? Material.EMERALD : Material.CHEST,
                isMyItemsView ? "&#55FF7F&lᴀʟʟ ᴀᴜᴄᴛɪᴏɴ ɪᴛᴇᴍꜱ" : "&#5CE1E6&lᴍʏ ɪᴛᴇᴍꜱ",
                List.of(isMyItemsView ? "&#B8C4D0ʙᴀᴄᴋ ᴛᴏ ᴍᴀɪɴ ᴀᴜᴄᴛɪᴏɴ" : "&#B8C4D0ᴠɪᴇᴡ ʏᴏᴜʀ ꜱᴇʟʟɪɴɢ ɪᴛᴇᴍꜱ")
        ));

        if (currentPage + 1 < totalPages) {
            gui.setItem(53, createButton(Material.ARROW, "&#FFE866&lɴᴇxᴛ ᴘᴀɢᴇ",
                    List.of("&#B8C4D0ɢᴏ ᴛᴏ ᴘᴀɢᴇ &#FFFFFF" + (currentPage + 2) + "&#B8C4D0/&#FFFFFF" + totalPages)));
        }
    }

    private ItemStack createButton(Material material, String name, List<String> loreLines) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(name));
            if (!loreLines.isEmpty()) {
                List<String> coloredLore = new ArrayList<>();
                for (String line : loreLines) {
                    coloredLore.add(color(line));
                }
                meta.setLore(coloredLore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        String viewTitle = event.getView().getTitle();
        String mainTitleBase = color(getConfig().getString("gui.title", "&#FFD700&l✦ &#FFE866&lʟᴇᴍᴏɴ ᴀᴜᴄᴛɪᴏɴ &#FFD700&l✦"));
        String myTitleBase = color(getConfig().getString("gui.my-items-title", "&#FFD700&l✦ &#5CE1E6&lᴍʏ ɪᴛᴇᴍꜱ &#FFD700&l✦"));

        boolean isMainGui = viewTitle.startsWith(mainTitleBase);
        boolean isMyGui = viewTitle.startsWith(myTitleBase);

        if (!isMainGui && !isMyGui) {
            return;
        }

        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= GUI_SIZE) {
            return;
        }

        int currentPage = playerPages.getOrDefault(player.getUniqueId(), 0);

        if (slot >= ITEMS_PER_PAGE) {
            if (slot == 45 && currentPage > 0) {
                if (isMyGui) openMyItemsGui(player, currentPage - 1);
                else openAuctionGui(player, currentPage - 1);
            } else if (slot == 46) {
                if (isMyGui) openMyItemsGui(player, 0);
                else openAuctionGui(player, 0);
            } else if (slot == 49) {
                if (isMyGui) openAuctionGui(player, 0);
                else openMyItemsGui(player, 0);
            } else if (slot == 53) {
                if (isMyGui) openMyItemsGui(player, currentPage + 1);
                else openAuctionGui(player, currentPage + 1);
            }
            return;
        }

        if (isMyGui) {
            List<ListingItem> myList = new ArrayList<>();
            for (ListingItem item : listings) {
                if (item.getSellerId().equals(player.getUniqueId())) {
                    myList.add(item);
                }
            }
            int index = currentPage * ITEMS_PER_PAGE + slot;
            if (index < 0 || index >= myList.size()) return;

            ListingItem listing = myList.get(index);
            if (listings.remove(listing)) {
                player.getInventory().addItem(listing.getItem().clone());
                player.sendMessage(msg("cancelled").replace("%item%", formatItemName(listing.getItem())));
                openMyItemsGui(player, currentPage);
            }
            return;
        }

        int index = currentPage * ITEMS_PER_PAGE + slot;
        if (index < 0 || index >= listings.size()) {
            return;
        }

        ListingItem listing = listings.get(index);
        if (listing.getSellerId().equals(player.getUniqueId())) {
            player.sendMessage(msg("own-item"));
            return;
        }

        if (!listings.contains(listing)) {
            player.sendMessage(color("&#FF5E6Cɪᴛᴇᴍ ᴀʟʀᴇᴀᴅʏ ꜱᴏʟᴅ."));
            openAuctionGui(player, currentPage);
            return;
        }

        if (!economy.has(player, listing.getPrice())) {
            player.sendMessage(msg("not-enough-money").replace("%price%", economy.format(listing.getPrice())));
            return;
        }

        economy.withdrawPlayer(player, listing.getPrice());
        OfflinePlayer seller = Bukkit.getOfflinePlayer(listing.getSellerId());
        economy.depositPlayer(seller, listing.getPrice());

        listings.remove(listing);
        player.getInventory().addItem(listing.getItem().clone());

        String itemName = formatItemName(listing.getItem());
        String formattedPrice = economy.format(listing.getPrice());

        player.sendMessage(msg("bought")
                .replace("%amount%", String.valueOf(listing.getItem().getAmount()))
                .replace("%item%", itemName)
                .replace("%price%", formattedPrice));

        Player onlineSeller = Bukkit.getPlayer(listing.getSellerId());
        if (onlineSeller != null && onlineSeller.isOnline()) {
            onlineSeller.sendMessage(msg("sold-notify")
                    .replace("%buyer%", player.getName())
                    .replace("%item%", itemName)
                    .replace("%price%", formattedPrice));
        }

        openAuctionGui(player, currentPage);
    }

    private String formatItemName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return toSmallFont(item.getItemMeta().getDisplayName());
        }
        String raw = item.getType().name().toLowerCase().replace('_', ' ');
        return toSmallFont(raw);
    }
}
