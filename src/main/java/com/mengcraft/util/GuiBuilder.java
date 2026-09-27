package com.mengcraft.util;

import com.google.common.base.Preconditions;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang.StringUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.google.common.base.Preconditions.checkArgument;
import static com.google.common.base.Preconditions.checkNotNull;

public class GuiBuilder {

    public static final int INVENTORY_MAX_SIZE = 54;
    public static final int BAG_MAX_SIZE = 36;
    public static final Button EMPTY_BUTTON = new Button(new ItemStack(Material.AIR));
    private static Plugin plugin;

    private final Map<Character, Supplier<Button>> buttons = Maps.newHashMap();
    private String name = "";
    private char[] contents;
    private Consumer<InventoryClickEvent> onClick;
    private Consumer<InventoryClickEvent> onDrop;
    private Consumer<InventoryCloseEvent> onClose;

    public GuiBuilder name(String name) {
        checkNotNull(name, "name must not be null");
        this.name = name;
        return this;
    }

    public GuiBuilder onClick(Consumer<InventoryClickEvent> onClick) {
        this.onClick = onClick;
        return this;
    }

    public GuiBuilder onDrop(Consumer<InventoryClickEvent> onDrop) {
        this.onDrop = onDrop;
        return this;
    }

    public GuiBuilder onClose(Consumer<InventoryCloseEvent> onClose) {
        this.onClose = onClose;
        return this;
    }

    public GuiBuilder contents(List<String> contents) {
        StringBuilder b = new StringBuilder();
        for (String content : contents) {
            checkArgument(content.length() == 9, "content length must equals 9");
            b.append(content);
        }
        this.contents = b.toString().toCharArray();
        return this;
    }

    public GuiBuilder contents(String contents) {
        checkArgument(contents.length() % 9 == 0, "content length must be multiple of 9");
        this.contents = contents.toCharArray();
        return this;
    }

    public GuiBuilder setSymbol(String symbol, Button binding) {
        return setSymbol(symbol, () -> binding);
    }

    public GuiBuilder setSymbol(String symbol, Supplier<Button> factory) {
        checkArgument(symbol.length() == 1, "symbol must single char");
        buttons.put(symbol.charAt(0), factory);
        return this;
    }

    public GuiBuilder symbol(Character symbol, Button binding) {
        return symbol(symbol, () -> binding);
    }

    public GuiBuilder symbol(Character symbol, Supplier<Button> factory) {
        buttons.put(symbol, factory);
        return this;
    }

    public Context build() {
        Context gui = new Context(name);
        build(gui);
        return gui;
    }

    void build(Context gui) {
        gui.builder = this;
        gui.onClick = onClick;
        gui.onDrop = onDrop;
        if (gui.onClose instanceof RoleOnClose let) {
            let.old = onClose;
        } else {
            gui.onClose = onClose;
        }
        gui.buttons = Lists.newArrayListWithCapacity(contents.length);
        for (Character symbol : contents) {
            Supplier<Button> btn = buttons.get(symbol);
            gui.buttons.add(btn == null ? EMPTY_BUTTON : btn.get());
        }
    }

    public static GuiBuilder builder() {
        return new GuiBuilder();
    }

    public static void enable(Plugin plugin) {
        Preconditions.checkState(GuiBuilder.plugin == null);
        GuiBuilder.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(new Events(), plugin);
    }

    public static boolean isEnabled() {
        return plugin != null;
    }

    @AllArgsConstructor
    public static class Button implements Consumer<InventoryClickEvent> {

        @Getter
        private final ItemStack icon;
        private Consumer<InventoryClickEvent> onClick;

        public Button(ItemStack icon) {
            this(icon, null);
        }

        public Button onClick(Consumer<InventoryClickEvent> onClick) {
            this.onClick = onClick;
            return this;
        }

        @Override
        public void accept(InventoryClickEvent evt) {
            if (onClick != null) {
                onClick.accept(evt);
            }
        }
    }

    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    public static class Context implements InventoryHolder {

        protected final String name;
        private GuiBuilder builder;
        protected List<Button> buttons;
        protected Inventory inventory;
        private Consumer<InventoryCloseEvent> onClose;
        private Consumer<InventoryClickEvent> onClick;
        private Consumer<InventoryClickEvent> onDrop;
        private boolean locked;
        private boolean calling;
        private long lockMillis;
        private int guiSize;

        public void lock() {
            locked = true;
        }

        public void lock(long millis) {
            locked = true;
            lockMillis = System.currentTimeMillis() + millis;
        }

        public void unlock() {
            locked = false;
        }

        public boolean locked() {
            if (locked) {
                if (lockMillis == 0) {
                    return true;
                }
                long millis = System.currentTimeMillis();
                if (millis < lockMillis) {
                    return true;
                }
                lockMillis = 0;
                locked = false;
            }
            return false;
        }

        @Override
        public Inventory getInventory() {
            if (inventory == null) {
                guiSize = Math.min(buttons.size(), INVENTORY_MAX_SIZE);
                inventory = Bukkit.createInventory(this, guiSize, name);
                fillItems();
            }
            return inventory;
        }

        void fillItems() {
            for (int slot = 0; slot < guiSize; slot++) {
                fill(slot, buttons.get(slot));
            }
        }

        void fillPlayerItems(Player pl) {
            int size = buttons.size();
            ItemStack[] contents = new ItemStack[BAG_MAX_SIZE];
            for (int slot = INVENTORY_MAX_SIZE; slot < size; slot++) {
                int pSlot = slot - INVENTORY_MAX_SIZE;
                pSlot = pSlot < 27 ?
                        pSlot + 9 :
                        pSlot - 27;
                contents[pSlot] = buttons.get(slot).icon;
            }
            pl.getInventory().setStorageContents(contents);
        }

        void fill(int slot, Button btn) {
            inventory.setItem(slot, btn.icon);
        }

        void onClick(InventoryClickEvent event) {
            event.setCancelled(true);
            if (locked()) {
                return;
            }
            int slot = event.getRawSlot();
            if (slot < 0) {
                if (onDrop != null) {
                    callButton(onDrop, event);
                }
            } else if (slot < buttons.size()) {
                callButton(buttons.get(slot), event);
            } else if (onClick != null) {
                callButton(onClick, event);
            }
        }

        void callButton(Consumer<InventoryClickEvent> callable, InventoryClickEvent event) {
            calling = true;
            try {
                callable.accept(event);
            } finally {
                calling = false;
            }
        }

        void onClose(InventoryCloseEvent e) {
            if (onClose != null) {
                calling = true;
                try {
                    onClose.accept(e);
                } finally {
                    calling = false;
                }
            }
        }

        void refill(int slot) {
            char content = builder.contents[slot];
            Supplier<Button> supplier = builder.buttons.get(content);
            Button fillButton = supplier == null ?
                    EMPTY_BUTTON :
                    supplier.get();
            buttons.set(slot, fillButton);
            fill(slot, fillButton);
        }

        void refill(int slot, Button btn) {
            buttons.set(slot, btn);
            fill(slot, btn);
        }
    }

    public static abstract class Gui {

        protected Context context;

        protected abstract void onBuild(Player player, GuiBuilder builder);

        @Nullable
        public InventoryView open(Player player) {
            if (context == null) {
                GuiBuilder builder = builder();
                onBuild(player, builder);
                context = builder.build();
            }
            return player.openInventory(context.getInventory());
        }

        public void open(RoleContext context) {
            context.open(this);
        }

        protected Button emptyButton() {
            return EMPTY_BUTTON;
        }

        protected Button button(Material type, String lines) {
            ItemStack item = new ItemStack(type);
            if (!StringUtils.isEmpty(lines)) {
                ItemMeta meta = item.getItemMeta();
                String[] split = StringUtils.split(lines, '\n');
                meta.setDisplayName(split[0]);
                if (split.length > 1) {
                    meta.setLore(Arrays.asList(Arrays.copyOfRange(split, 1, split.length)));
                }
                item.setItemMeta(meta);
            }
            return button(item);
        }

        protected Button button(ItemStack item) {
            return new Button(item);
        }

        protected Button button(ItemStack item, Consumer<InventoryClickEvent> callback) {
            return new Button(item, callback);
        }

        protected void lock() {
            context.lock();
        }

        protected void lock(long millis) {
            context.lock(millis);
        }

        protected void unlock() {
            context.unlock();
        }

        protected boolean locked() {
            return context.locked();
        }

        protected void refill(Player player) {
            reload(player);
            context.fillItems();
            if (context.onClose instanceof RoleContext) {
                context.fillPlayerItems(player);
            }
        }

        protected void refill(int slot) {
            context.refill(slot);
        }

        protected void refill(int slot, Button btn) {
            context.refill(slot, btn);
        }

        protected void reload(Player player) {
            Preconditions.checkNotNull(context);
            GuiBuilder builder = builder();
            onBuild(player, builder);
            builder.build(context);
        }

        protected void clear() {
            context = null;
        }

        protected boolean isCalling() {
            return context != null && context.calling;
        }
    }

    @RequiredArgsConstructor
    public static class RoleContext {

        private final Player pl;
        private ItemStack[] contents;
        private Gui gui;

        public static RoleContext of(Player pl) {
            return new RoleContext(pl);
        }

        public void close() {
            if (gui != null) {
                if (gui.context.calling) {
                    Bukkit.getScheduler().runTask(plugin, this::close);
                } else {
                    pl.closeInventory();
                    gui = null;
                }
            }
        }

        public void open(Gui gui) {
            if (this.gui != null && this.gui.isCalling()) {
                Bukkit.getScheduler().runTask(plugin, () -> open(gui));
            } else {
                this.gui = gui;
                if (gui.open(pl) != null) {
                    onPlayerOpen(gui);
                }
            }
        }

        private void onPlayerOpen(Gui gui) {
            if (gui.context.buttons.size() > gui.context.guiSize) {
                if (contents == null) {
                    contents = pl.getInventory().getStorageContents();
                }
                gui.context.fillPlayerItems(pl);
            } else if (contents != null) {
                pl.getInventory().setStorageContents(contents);
                contents = null;
            }
            if (contents != null) {
                Consumer<InventoryCloseEvent> call = gui.context.onClose;
                if (call instanceof RoleOnClose let) {
                    let.all.put(pl.getUniqueId(), this);
                } else {
                    RoleOnClose let = new RoleOnClose(gui, call);
                    let.all.put(pl.getUniqueId(), this);
                    gui.context.onClose = let;
                }
            }
        }
    }

    @AllArgsConstructor
    static class RoleOnClose implements Consumer<InventoryCloseEvent> {

        private final Gui gui;
        private Consumer<InventoryCloseEvent> old;
        private final Map<UUID, RoleContext> all = Maps.newHashMap();

        @Override
        public void accept(InventoryCloseEvent ev) {
            RoleContext value = all.remove(ev.getPlayer().getUniqueId());
            if (value != null && value.gui == gui) {
                value.pl.getInventory().setStorageContents(value.contents);
                value.contents = null;
            }
            if (old != null) {
                old.accept(ev);
            }
        }
    }

    public static class Events implements Listener {

        @EventHandler
        public void onInventoryClick(InventoryClickEvent event) {
            InventoryHolder gui = event.getInventory().getHolder();// Use getHolder(false) if exists
            if (gui instanceof Context) {
                ((Context) gui).onClick(event);
            }
        }

        @EventHandler
        public void onInventoryClose(InventoryCloseEvent event) {
            InventoryHolder gui = event.getInventory().getHolder();
            if (gui instanceof Context) {
                ((Context) gui).onClose(event);
            }
        }
    }
}
