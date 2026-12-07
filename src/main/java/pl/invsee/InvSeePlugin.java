package pl.invsee;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /invsee <gracz>
 *
 * Uklad GUI (54 sloty):
 *  0-26  - ekwipunek (gorne 3 rzedy gracza)
 *  27-35 - hotbar
 *  36    - helm
 *  37    - napiersnik
 *  38    - spodnie
 *  39    - buty
 *  40    - offhand
 *  45-48 - crafting 2x2 (tylko gdy cel nie ma otwartego innego okna)
 *  reszta - wypelniacze (nieedytowalne)
 */
public class InvSeePlugin extends JavaPlugin implements Listener, CommandExecutor {

    private static final int SIZE = 54;
    private static final int[] CRAFT_SLOTS = {45, 46, 47, 48};

    private static class Session {
        final Player viewer;
        final Player target;
        final Inventory gui;
        boolean dirty;
        boolean craftingAvailable;

        Session(Player viewer, Player target, Inventory gui) {
            this.viewer = viewer;
            this.target = target;
            this.gui = gui;
        }
    }

    private final Map<UUID, Session> sessions = new HashMap<>();

    @Override
    public void onEnable() {
        getCommand("invsee").setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);

        // odswiezanie widoku na zywo (gdy cel cos zmieni)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Session s : new ArrayList<>(sessions.values())) {
                if (!s.target.isOnline()) {
                    s.viewer.closeInventory();
                    continue;
                }
                if (s.dirty) continue;
                if (s.viewer.getItemOnCursor().getType() != Material.AIR) continue;
                fill(s);
            }
        }, 5L, 5L);
    }

    @Override
    public void onDisable() {
        for (Session s : new ArrayList<>(sessions.values())) {
            write(s);
            s.viewer.closeInventory();
        }
        sessions.clear();
    }

    // ------------------------------------------------------------ komenda

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player viewer)) {
            sender.sendMessage("Tylko dla graczy.");
            return true;
        }
        if (!viewer.hasPermission("invsee.use")) {
            viewer.sendMessage(Component.text("Brak uprawnien.", NamedTextColor.RED));
            return true;
        }
        if (args.length != 1) {
            viewer.sendMessage(Component.text("Uzycie: /invsee <gracz>", NamedTextColor.RED));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            viewer.sendMessage(Component.text("Gracz nie jest online.", NamedTextColor.RED));
            return true;
        }

        Inventory gui = Bukkit.createInventory(null, SIZE,
                Component.text("InvSee: " + target.getName()));
        Session s = new Session(viewer, target, gui);
        sessions.put(viewer.getUniqueId(), s);
        fill(s);
        viewer.openInventory(gui);
        return true;
    }

    // ------------------------------------------------------------ wypelnianie / zapis

    private boolean isEditable(Session s, int slot) {
        if (slot >= 0 && slot <= 40) return true;
        for (int c : CRAFT_SLOTS) {
            if (c == slot) return s.craftingAvailable;
        }
        return false;
    }

    private ItemStack filler() {
        ItemStack it = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text("Wypełniacz", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        m.lore(List.of(Component.text("To tylko wypełniacz – nie można go edytować.",
                NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        it.setItemMeta(m);
        return it;
    }

    private CraftingInventory craftingOf(Player target) {
        Inventory top = target.getOpenInventory().getTopInventory();
        if (top instanceof CraftingInventory ci && top.getType() == InventoryType.CRAFTING) {
            return ci;
        }
        return null;
    }

    private void setIfDiff(Inventory inv, int slot, ItemStack item) {
        ItemStack cur = inv.getItem(slot);
        if (cur == null && item == null) return;
        if (cur != null && cur.equals(item)) return;
        inv.setItem(slot, item);
    }

    /** cel -> GUI */
    private void fill(Session s) {
        PlayerInventory inv = s.target.getInventory();
        Inventory gui = s.gui;

        for (int i = 0; i < 27; i++) setIfDiff(gui, i, inv.getItem(i + 9));
        for (int i = 0; i < 9; i++) setIfDiff(gui, 27 + i, inv.getItem(i));
        setIfDiff(gui, 36, inv.getHelmet());
        setIfDiff(gui, 37, inv.getChestplate());
        setIfDiff(gui, 38, inv.getLeggings());
        setIfDiff(gui, 39, inv.getBoots());
        setIfDiff(gui, 40, inv.getItemInOffHand());

        CraftingInventory ci = craftingOf(s.target);
        s.craftingAvailable = ci != null;
        for (int i = 0; i < 4; i++) {
            if (ci != null) {
                ItemStack[] matrix = ci.getMatrix();
                setIfDiff(gui, CRAFT_SLOTS[i], i < matrix.length ? matrix[i] : null);
            } else {
                gui.setItem(CRAFT_SLOTS[i], filler());
            }
        }

        for (int slot = 0; slot < SIZE; slot++) {
            if (!isEditable(s, slot)) {
                boolean isCraft = false;
                for (int c : CRAFT_SLOTS) if (c == slot) isCraft = true;
                if (!isCraft) setIfDiff(gui, slot, filler());
            }
        }
    }

    /** GUI -> cel */
    private void write(Session s) {
        if (!s.target.isOnline()) return;
        PlayerInventory inv = s.target.getInventory();
        Inventory gui = s.gui;

        for (int i = 0; i < 27; i++) inv.setItem(i + 9, gui.getItem(i));
        for (int i = 0; i < 9; i++) inv.setItem(i, gui.getItem(27 + i));
        inv.setHelmet(gui.getItem(36));
        inv.setChestplate(gui.getItem(37));
        inv.setLeggings(gui.getItem(38));
        inv.setBoots(gui.getItem(39));
        inv.setItemInOffHand(gui.getItem(40));

        if (s.craftingAvailable) {
            CraftingInventory ci = craftingOf(s.target);
            if (ci != null) {
                ItemStack[] matrix = new ItemStack[ci.getMatrix().length];
                for (int i = 0; i < matrix.length && i < 4; i++) {
                    matrix[i] = gui.getItem(CRAFT_SLOTS[i]);
                }
                ci.setMatrix(matrix);
            }
        }
        s.target.updateInventory();
        s.dirty = false;
    }

    private void scheduleWrite(Session s) {
        s.dirty = true;
        Bukkit.getScheduler().runTask(this, () -> {
            if (sessions.get(s.viewer.getUniqueId()) == s) write(s);
        });
    }

    // ------------------------------------------------------------ eventy

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player viewer)) return;
        Session s = sessions.get(viewer.getUniqueId());
        if (s == null || e.getView().getTopInventory() != s.gui) return;

        if (!viewer.hasPermission("invsee.edit")) {
            e.setCancelled(true);
            return;
        }

        boolean inTop = e.getClickedInventory() == s.gui;

        // Shift-click dziala: sloty-wypelniacze sa zajete (szyby), wiec itemy
        // trafia tylko w wolne/edytowalne sloty. Blokujemy tylko double-click
        // (zbieranie do kursora), bo moglby zabrac szyby-wypelniacze.
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true);
            return;
        }

        if (inTop) {
            if (!isEditable(s, e.getRawSlot())) {
                e.setCancelled(true);
                return;
            }
        }
        scheduleWrite(s);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player viewer)) return;
        Session s = sessions.get(viewer.getUniqueId());
        if (s == null || e.getView().getTopInventory() != s.gui) return;

        if (!viewer.hasPermission("invsee.edit")) {
            e.setCancelled(true);
            return;
        }
        for (int raw : e.getRawSlots()) {
            if (raw < SIZE && !isEditable(s, raw)) {
                e.setCancelled(true);
                return;
            }
        }
        scheduleWrite(s);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player viewer)) return;
        Session s = sessions.get(viewer.getUniqueId());
        if (s == null || e.getInventory() != s.gui) return;
        if (viewer.hasPermission("invsee.edit")) write(s);
        sessions.remove(viewer.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        sessions.remove(p.getUniqueId());
        for (Session s : new ArrayList<>(sessions.values())) {
            if (s.target.getUniqueId().equals(p.getUniqueId())) {
                s.viewer.closeInventory();
            }
        }
    }
}
