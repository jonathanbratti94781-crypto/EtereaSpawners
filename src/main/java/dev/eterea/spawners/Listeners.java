package dev.eterea.spawners;

import dev.rosewood.rosestacker.event.PostStackedSpawnerSpawnEvent;
import dev.rosewood.rosestacker.event.PreStackedSpawnerSpawnEvent;
import dev.rosewood.rosestacker.event.SpawnerStackEvent;
import dev.rosewood.rosestacker.event.SpawnerUnstackEvent;
import dev.rosewood.rosestacker.event.StackGUIOpenEvent;
import dev.rosewood.rosestacker.stack.StackedEntity;
import dev.rosewood.rosestacker.stack.StackedSpawner;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;

/** Eventos do RoseStacker + Bukkit. */
public final class Listeners implements Listener {
    private final EtereaSpawners plugin;
    /** Upgrades aguardando o item dropado do silk touch, por localização. */
    private final Map<String, SpawnerData> pendingSilk = new HashMap<>();

    public Listeners(EtereaSpawners plugin) { this.plugin = plugin; }

    // ---------- GUI: substitui a informativa do RoseStacker ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGuiOpen(StackGUIOpenEvent event) {
        if (!(event.getStack() instanceof StackedSpawner spawner)) return;
        event.setCancelled(true);
        plugin.reapply(spawner);
        plugin.menu().open(event.getPlayer(), spawner);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Menu.Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize())
            return;
        Settings.MenuDef def = plugin.settings().menus.get(holder.menuId);
        if (def == null) return;
        int row = event.getRawSlot() / 9, col = event.getRawSlot() % 9;
        if (row >= def.layout().size()) return;
        char letter = def.layout().get(row).charAt(col);
        Settings.MenuItem item = def.itens().get(letter);
        if (item == null) return;

        Block block = holder.spawnerLoc.getBlock();
        StackedSpawner spawner = plugin.rose().stackedSpawner(block);
        if (spawner == null || block.getType() != Material.SPAWNER) {
            player.closeInventory();
            return;
        }
        String acao = item.acao();
        if (acao.equals("fechar")) {
            player.closeInventory();
        } else if (acao.equals("cancelar")) {
            plugin.menu().open(player, spawner);
        } else if (acao.equals("confirmar")) {
            if (holder.pendingAction != null)
                plugin.purchase(player, spawner, holder.pendingAction, true);
        } else if (acao.startsWith("comprar:") || acao.startsWith("toggle:")) {
            // Toggle já comprado: liga/desliga direto, sem confirmação
            // e sem cobrar. Compra nova passa pela confirmação.
            SpawnerData data = plugin.dataFor(spawner);
            boolean alternar = acao.startsWith("toggle:")
                    && data.owns(acao.substring("toggle:".length()));
            if (!alternar && plugin.settings().confirmarCompra)
                plugin.menu().openConfirm(player, spawner, acao);
            else
                plugin.purchase(player, spawner, acao, false);
        }
    }

    // ---------- Geração: quantidade extra + reaplicar ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPreSpawn(PreStackedSpawnerSpawnEvent event) {
        StackedSpawner spawner = event.getStack();
        SpawnerData data = plugin.existingData(spawner);
        if (data == null) return;
        plugin.rose().apply(spawner, data);
        int bonus = UpgradeMath.quantityBonus(
                plugin.settings().upgrades.get("quantidade").efeitoPorNivel(),
                data.quantidade);
        if (bonus > 0) event.setSpawnAmount(event.getSpawnAmount() + bonus);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPostSpawn(PostStackedSpawnerSpawnEvent event) {
        SpawnerData data = plugin.existingData(event.getStack());
        if (data == null) return;
        boolean relocar = data.toggle("ignorar-condicoes")
                && plugin.settings().toggles.get("ignorar-condicoes").posicaoVisivel();
        if (!data.toggle("sem-ia") && !data.toggle("silencioso") && !relocar) return;
        for (StackedEntity stack : event.getSpawnedStacks())
            applyEntity(event.getStack(), stack, data, relocar);
        for (StackedEntity stack : event.getModifiedStacks())
            applyEntity(event.getStack(), stack, data, relocar);
    }

    private void applyEntity(StackedSpawner spawner, StackedEntity stack,
                             SpawnerData data, boolean relocar) {
        LivingEntity entity = stack.getEntity();
        if (entity == null) return;
        if (data.toggle("sem-ia")) entity.setAI(false);
        if (data.toggle("silencioso")) entity.setSilent(true);
        if (relocar) relocateIfBuried(spawner, entity);
    }

    /**
     * Rede de segurança do Ignorar Condições: se o mob nasceu dentro
     * de bloco sólido, teleporta para o espaço livre mais perto do
     * spawner, dentro do alcance de spawn do RoseStacker.
     */
    private void relocateIfBuried(StackedSpawner spawner, LivingEntity entity) {
        if (!isBuried(entity, entity.getLocation())) return;
        Block base = spawner.getBlock();
        int range = spawner.getStackSettings().getSpawnRange();
        if (range <= 0) range = 4;
        SpawnPosition.Offset spot = SpawnPosition.firstFree(range, o -> {
            org.bukkit.Location candidate = new org.bukkit.Location(base.getWorld(),
                    base.getX() + o.dx() + 0.5, base.getY() + o.dy(),
                    base.getZ() + o.dz() + 0.5);
            return !isBuried(entity, candidate);
        });
        if (spot == null) return;
        entity.teleport(new org.bukkit.Location(base.getWorld(),
                base.getX() + spot.dx() + 0.5, base.getY() + spot.dy(),
                base.getZ() + spot.dz() + 0.5,
                entity.getLocation().getYaw(), entity.getLocation().getPitch()));
    }

    /** Algum bloco oclusivo intersectando a caixa do mob nessa posição? */
    private boolean isBuried(LivingEntity entity, org.bukkit.Location at) {
        org.bukkit.util.BoundingBox box = entity.getBoundingBox().clone()
                .shift(at.clone().subtract(entity.getLocation()));
        int minX = (int) Math.floor(box.getMinX()), maxX = (int) Math.floor(box.getMaxX() - 1e-7);
        int minY = (int) Math.floor(box.getMinY()), maxY = (int) Math.floor(box.getMaxY() - 1e-7);
        int minZ = (int) Math.floor(box.getMinZ()), maxZ = (int) Math.floor(box.getMaxZ() - 1e-7);
        for (int x = minX; x <= maxX; x++)
            for (int y = minY; y <= maxY; y++)
                for (int z = minZ; z <= maxZ; z++) {
                    Material m = at.getWorld().getBlockAt(x, y, z).getType();
                    if (m.isOccluding()) return true;
                }
        return false;
    }

    // ---------- Empilhar/desempilhar/chunk: reaplicar após o update dele ----------
    @EventHandler(priority = EventPriority.MONITOR)
    public void onStack(SpawnerStackEvent event) {
        later(() -> plugin.reapply(event.getStack()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnstack(SpawnerUnstackEvent event) {
        later(() -> plugin.reapply(event.getStack()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        later(() -> {
            try {
                for (StackedSpawner spawner : dev.rosewood.rosestacker.api.RoseStackerAPI
                        .getInstance().getStackedSpawners().values()) {
                    Block b = spawner.getBlock();
                    if (b.getWorld().equals(event.getWorld())
                            && b.getX() >> 4 == event.getChunk().getX()
                            && b.getZ() >> 4 == event.getChunk().getZ())
                        plugin.reapply(spawner);
                }
            } catch (Throwable ignored) {}
        });
    }

    // ---------- Quebrar / silk touch / colocar ----------
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.SPAWNER) return;
        SpawnerData data = plugin.store().get(block.getWorld().getName(),
                block.getX(), block.getY(), block.getZ());
        if (data == null || data.isEmpty()) return;
        boolean silk = event.getPlayer().getInventory().getItemInMainHand()
                .containsEnchantment(Enchantment.SILK_TOUCH);
        if (silk && plugin.settings().silkPreserva) {
            pendingSilk.put(data.key(), data);
            later(() -> pendingSilk.remove(data.key()));
        } else {
            plugin.store().delete(data.world, data.x, data.y, data.z,
                    silk ? "quebrado com silk touch (preservação desligada)"
                         : "quebrado sem silk touch");
            plugin.rose().forget(data.key());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDropItem(BlockDropItemEvent event) {
        Block block = event.getBlock();
        String key = block.getWorld().getName() + "," + block.getX() + ","
                + block.getY() + "," + block.getZ();
        SpawnerData data = pendingSilk.remove(key);
        if (data == null) return;
        for (org.bukkit.entity.Item drop : event.getItems()) {
            ItemStack stack = drop.getItemStack();
            if (stack.getType() != Material.SPAWNER) continue;
            ItemMeta meta = stack.getItemMeta();
            if (meta == null) continue;
            meta.getPersistentDataContainer().set(plugin.pdcKey(),
                    PersistentDataType.STRING, data.serialize());
            stack.setItemMeta(meta);
            drop.setItemStack(stack);
            break;
        }
        plugin.store().delete(data.world, data.x, data.y, data.z,
                "upgrades transferidos pro item (silk touch)");
        plugin.rose().forget(key);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.SPAWNER) return;
        ItemStack hand = event.getItemInHand();
        if (!hand.hasItemMeta()) return;
        String raw = hand.getItemMeta().getPersistentDataContainer()
                .get(plugin.pdcKey(), PersistentDataType.STRING);
        if (raw == null) return;
        Block b = event.getBlockPlaced();
        later(() -> {
            StackedSpawner spawner = plugin.rose().stackedSpawner(b);
            String type = spawner != null && spawner.getSpawnerTile().getSpawnedType() != null
                    ? spawner.getSpawnerTile().getSpawnedType().name() : "";
            SpawnerData data = SpawnerData.deserialize(b.getWorld().getName(),
                    b.getX(), b.getY(), b.getZ(), type, raw);
            if (data == null) return;
            plugin.store().save(data);
            if (spawner != null) plugin.reapply(spawner);
        });
    }

    // ---------- Explosão/pistão: limpar órfão ----------
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (Block b : event.blockList()) cleanIfSpawner(b, "explosão");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (Block b : event.blockList()) cleanIfSpawner(b, "explosão");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) cleanIfSpawner(b, "pistão");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) cleanIfSpawner(b, "pistão");
    }

    private void cleanIfSpawner(Block b, String motivo) {
        if (b.getType() != Material.SPAWNER) return;
        String key = b.getWorld().getName() + "," + b.getX() + "," + b.getY() + "," + b.getZ();
        plugin.store().delete(b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), motivo);
        plugin.rose().forget(key);
    }

    private void later(Runnable task) {
        plugin.getServer().getScheduler().runTask(plugin, task);
    }
}
