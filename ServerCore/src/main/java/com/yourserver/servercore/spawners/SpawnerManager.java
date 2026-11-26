package com.yourserver.servercore.spawners;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;

/** Spawner items that remember their mob, placing them, and mining them with Silk Touch. */
public class SpawnerManager implements Listener {

    private final ServerCore plugin;
    private final NamespacedKey typeKey;

    public SpawnerManager(ServerCore plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "spawner_type");
    }

    // ---------------------------------------------------------------- items

    public ItemStack createItem(EntityType type, int amount) {
        ItemStack item = new ItemStack(Material.SPAWNER, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String mob = pretty(type);
            meta.displayName(Text.item(plugin.getConfig().getString("spawners.item-name", "<yellow><mob> Spawner"), Text.ph("mob", mob)));
            meta.lore(Text.itemLines(plugin.getConfig().getStringList("spawners.item-lore"), Text.ph("mob", mob)));
            meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, type.getKey().getKey());
            item.setItemMeta(meta);
        }
        return item;
    }

    public EntityType typeOf(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return parse(meta.getPersistentDataContainer().get(typeKey, PersistentDataType.STRING));
    }

    /** "zombie", "CAVE_SPIDER", "minecraft:blaze" -> EntityType, or null. */
    public EntityType parse(String name) {
        if (name == null || name.isBlank()) return null;
        String key = name.toLowerCase(Locale.ROOT).replace("minecraft:", "").trim();
        EntityType type = Registry.ENTITY_TYPE.get(NamespacedKey.minecraft(key));
        if (type == null || !type.isSpawnable() || !type.isAlive()) return null;
        return type;
    }

    public static String pretty(EntityType type) {
        StringBuilder sb = new StringBuilder();
        for (String word : type.getKey().getKey().split("_")) {
            if (word.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- events

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (block.getType() != Material.SPAWNER) return;
        EntityType type = typeOf(event.getItemInHand());
        if (type == null) return;
        BlockState state = block.getState();
        if (state instanceof CreatureSpawner spawner) {
            spawner.setSpawnedType(type);
            spawner.update(true, false);
        }
        if (stacking()) plugin.spawnerStorage().create(block, type, event.getPlayer().getUniqueId());
    }

    private boolean stacking() {
        return plugin.getConfig().getBoolean("spawner-stacking.enabled", true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.SPAWNER) return;
        Player player = event.getPlayer();
        SpawnerStorage.Stacked owned = plugin.spawnerStorage().get(block);
        if (owned != null && !plugin.spawnerStorage().canAccess(player, owned)) {
            event.setCancelled(true);
            Text.send(player, "spawner-not-yours");
            return;
        }
        boolean canMine = player.getGameMode() != GameMode.CREATIVE
                && plugin.getConfig().getBoolean("spawners.allow-mining", true)
                && player.hasPermission("servercore.spawner.mine");
        if (!canMine) {
            // Broken without dropping (creative, or mining disabled): forget the stored data.
            if (owned != null) plugin.spawnerStorage().remove(block);
            return;
        }

        ItemStack tool = player.getInventory().getItemInMainHand();
        boolean pickaxe = tool.getType().name().endsWith("_PICKAXE");
        boolean silk = tool.containsEnchantment(Enchantment.SILK_TOUCH);
        if (plugin.getConfig().getBoolean("spawners.require-silk-touch", true) && !(pickaxe && silk)) {
            // Protect the spawner instead of letting it break for nothing.
            event.setCancelled(true);
            Text.send(player, "spawner-need-silk");
            return;
        }

        SpawnerStorage.Stacked stacked = plugin.spawnerStorage().get(block);
        if (stacked != null) {
            if (!plugin.spawnerStorage().canAccess(player, stacked)) {
                event.setCancelled(true);
                Text.send(player, "spawner-not-yours");
                return;
            }
            if (stacked.totalItems() > 0) {
                event.setCancelled(true);
                Text.send(player, "spawner-not-empty");
                return;
            }
            event.setExpToDrop(0);
            event.setDropItems(false);
            int left = stacked.stack();
            while (left > 0) {
                int batch = Math.min(64, left);
                left -= batch;
                for (ItemStack over : player.getInventory().addItem(createItem(stacked.type(), batch)).values()) {
                    block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), over);
                }
            }
            plugin.spawnerStorage().remove(block);
            Text.send(player, "spawner-mined-stack", Text.ph("amount", stacked.stack()), Text.ph("mob", pretty(stacked.type())));
            return;
        }

        if (!(block.getState() instanceof CreatureSpawner spawner)) return;
        EntityType type = spawner.getSpawnedType();
        if (type == null) return;
        event.setExpToDrop(0);
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), createItem(type, 1));
        Text.send(player, "spawner-mined", Text.ph("mob", pretty(type)));
    }

    /** Right-click a stacked spawner: stack more onto it, or open its storage. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onStackedInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.SPAWNER) return;
        SpawnerStorage.Stacked sp = plugin.spawnerStorage().get(block);
        if (sp == null) return;
        Player player = event.getPlayer();
        ItemStack hand = event.getItem();

        // Sneaking with a normal block lets you build against the spawner like vanilla.
        if (player.isSneaking() && hand != null && hand.getType().isBlock() && hand.getType() != Material.SPAWNER) return;
        event.setCancelled(true);
        if (!plugin.spawnerStorage().canAccess(player, sp)) {
            Text.send(player, "spawner-not-yours");
            return;
        }

        EntityType handType = typeOf(hand);
        if (handType != null) {
            if (handType != sp.type()) {
                Text.send(player, "spawner-wrong-type", Text.ph("mob", pretty(sp.type())));
                return;
            }
            int room = plugin.spawnerStorage().maxStack() - sp.stack();
            if (room <= 0) {
                Text.send(player, "spawner-max-stack", Text.ph("max", plugin.spawnerStorage().maxStack()));
                return;
            }
            int add = Math.min(room, player.isSneaking() ? hand.getAmount() : 1);
            hand.setAmount(hand.getAmount() - add);
            sp.stack += add;
            plugin.spawnerStorage().markDirty();
            Text.send(player, "spawner-stacked", Text.ph("amount", add), Text.ph("stack", sp.stack()), Text.ph("mob", pretty(sp.type())));
            return;
        }
        new SpawnerMenu(plugin, block, sp).open(player);
    }

    /** Stacked spawners make loot instead of mobs. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(SpawnerSpawnEvent event) {
        if (event.getSpawner() != null && plugin.spawnerStorage().get(event.getSpawner().getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> b.getType() == Material.SPAWNER && plugin.spawnerStorage().get(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> b.getType() == Material.SPAWNER && plugin.spawnerStorage().get(b) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEggUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        if (event.getClickedBlock().getType() != Material.SPAWNER) return;
        ItemStack item = event.getItem();
        if (item == null || !item.getType().name().endsWith("_SPAWN_EGG")) return;
        if (!plugin.getConfig().getBoolean("spawners.block-spawn-egg-change", true)) return;
        if (event.getPlayer().hasPermission("servercore.spawner.eggchange")) return;
        event.setCancelled(true);
        Text.send(event.getPlayer(), "spawner-egg-blocked");
    }
}
