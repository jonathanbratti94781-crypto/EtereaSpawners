package dev.eterea.spawners;

import dev.rosewood.rosestacker.stack.StackedSpawner;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** GUI de upgrades (substitui a informativa do RoseStacker). */
public final class Menu {

    public static final class Holder implements InventoryHolder {
        public final Location spawnerLoc;
        public final String menuId;
        /** "comprar:quantidade" / "toggle:sem-ia" aguardando confirmação. */
        public String pendingAction;
        private Inventory inventory;

        Holder(Location loc, String menuId, String pendingAction) {
            this.spawnerLoc = loc;
            this.menuId = menuId;
            this.pendingAction = pendingAction;
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final EtereaSpawners plugin;

    public Menu(EtereaSpawners plugin) { this.plugin = plugin; }

    public void open(Player player, StackedSpawner spawner) {
        open(player, spawner, "principal", null);
    }

    public void openConfirm(Player player, StackedSpawner spawner, String action) {
        open(player, spawner, "confirmacao", action);
    }

    private void open(Player player, StackedSpawner spawner, String menuId, String pending) {
        Settings s = plugin.settings();
        Settings.MenuDef def = s.menus.get(menuId);
        if (def == null) return;
        SpawnerData data = plugin.dataFor(spawner);
        Map<String, String> base = basePlaceholders(player, spawner, data);

        Holder holder = new Holder(spawner.getBlock().getLocation(), menuId, pending);
        Inventory inv = Bukkit.createInventory(holder, def.layout().size() * 9,
                Texts.fill(def.titulo(), base));
        holder.inventory = inv;

        for (int row = 0; row < def.layout().size(); row++) {
            String line = def.layout().get(row);
            for (int col = 0; col < 9; col++) {
                char letter = line.charAt(col);
                Settings.MenuItem item = letter == ' ' ? def.filler() : def.itens().get(letter);
                if (item == null) item = def.filler();
                // Ignorar Luz fora da venda (1.1.0): botão some, exceto
                // para spawner que já comprou (liga/desliga o que é dele).
                if (item.acao().equals("toggle:ignorar-luz")
                        && !s.toggles.get("ignorar-luz").vendaHabilitada()
                        && !data.owns("ignorar-luz"))
                    item = def.filler();
                item = varianteDe(item, spawner, data);
                inv.setItem(row * 9 + col,
                        build(item, placeholdersFor(item, player, spawner, data, base, pending)));
            }
        }
        player.openInventory(inv);
    }

    /**
     * Variante visual do botão conforme posse/estado. Toggle comprado
     * usa possui-ativado/possui-desativado; upgrade no teto usa
     * nivel-maximo. Sem variante (menus.yml antigo) ou variante sem
     * lore, a lore padrão de já possui/máximo entra no lugar: nunca
     * mostra custo "-"/saldo/"Clique para comprar" depois de comprado.
     */
    private Settings.MenuItem varianteDe(Settings.MenuItem item,
                                         StackedSpawner spawner, SpawnerData data) {
        if (item.acao().startsWith("toggle:")) {
            String id = item.acao().substring("toggle:".length());
            boolean configAtivo = id.equals("sem-ia") && !data.owns(id)
                    && spawner.getStackSettings().isMobAIDisabled();
            if (data.owns(id) || configAtivo) {
                String chave = data.owns(id) && !data.switchOn(id)
                        ? "possui-desativado" : "possui-ativado";
                Settings.MenuItem v = item.variante(chave);
                Settings.MenuItem def = item.variantes().get(chave);
                if (def == null || def.lore() == null || def.lore().isEmpty())
                    v = v.comLore(lorePadraoPossui(item.lore()));
                return v;
            }
            return item.variante("nao-possui");
        }
        if (item.acao().startsWith("comprar:")) {
            String id = item.acao().substring("comprar:".length());
            Settings.UpgradeCfg cfg = plugin.settings().upgrades.get(id);
            if (cfg != null && data.level(id) >= cfg.nivelMaximo()) {
                Settings.MenuItem v = item.variante("nivel-maximo");
                Settings.MenuItem def = item.variantes().get("nivel-maximo");
                if (def == null || def.lore() == null || def.lore().isEmpty())
                    v = v.comLore(lorePadraoMaximo(item.lore()));
                return v;
            }
        }
        return item;
    }

    /** Lore de toggle já comprado sem variante: descrição + estado + clique. */
    static List<String> lorePadraoPossui(List<String> base) {
        List<String> lore = semLinhasDeCompra(base);
        lore.add("");
        lore.add("{estado}");
        lore.add("");
        lore.add("{clique}");
        return lore;
    }

    /** Lore de upgrade no nível máximo sem variante. */
    static List<String> lorePadraoMaximo(List<String> base) {
        List<String> lore = semLinhasDeCompra(base);
        lore.add("");
        lore.add("{clique}");
        return lore;
    }

    /** Remove custo/saldo/clique-para-comprar da lore base, mantém a descrição. */
    static List<String> semLinhasDeCompra(List<String> base) {
        List<String> lore = new ArrayList<>();
        if (base != null)
            for (String linha : base) {
                String l = linha == null ? "" : linha;
                String low = l.toLowerCase(Locale.ROOT);
                if (l.contains("{custo") || l.contains("{saldo")
                        || l.contains("{clique}") || l.contains("{proximo}")
                        || low.contains("clique para comprar")
                        || low.contains("custo:") || low.contains("saldo:"))
                    continue;
                lore.add(l);
            }
        while (!lore.isEmpty() && lore.get(lore.size() - 1).isBlank())
            lore.remove(lore.size() - 1);
        return lore;
    }

    private Map<String, String> basePlaceholders(Player player, StackedSpawner spawner,
                                                 SpawnerData data) {
        Settings s = plugin.settings();
        Variaveis v = s.variaveis;
        Map<String, String> m = new LinkedHashMap<>();
        // Nome PT-BR do variaveis.yml (fallback: nome do RoseStacker).
        m.put("spawner", plugin.displayName(spawner));
        m.put("spawner-tipo", data.type);
        m.put("pilha", String.valueOf(spawner.getStackSize()));
        m.put("pilha-texto", spawner.getStackSize() == 1
                ? v.texto("pilha-singular") : v.texto("pilha-plural"));
        m.put("delay-min", String.valueOf(spawner.getSpawnerTile().getMinSpawnDelay()));
        m.put("delay-max", String.valueOf(spawner.getSpawnerTile().getMaxSpawnDelay()));
        m.put("delay-min-segundos", UpgradeMath.delaySeconds(
                spawner.getSpawnerTile().getMinSpawnDelay()));
        m.put("delay-max-segundos", UpgradeMath.delaySeconds(
                spawner.getSpawnerTile().getMaxSpawnDelay()));
        m.put("quantidade-extra", String.valueOf(UpgradeMath.quantityBonus(
                s.upgrades.get("quantidade").efeitoPorNivel(), data.quantidade)));
        m.put("saldo-essencia", saldo(player, "essencia"));
        m.put("saldo-cash", saldo(player, "cash"));
        m.put("saldo-essencia-formatado", saldoFormatado(player, "essencia"));
        m.put("saldo-cash-formatado", saldoFormatado(player, "cash"));
        m.put("moeda-essencia", v.moedaNome("essencia"));
        m.put("moeda-cash", v.moedaNome("cash"));
        m.put("simbolo-essencia", v.moedaSimbolo("essencia"));
        m.put("simbolo-cash", v.moedaSimbolo("cash"));
        m.putAll(data.placeholders(v));
        return m;
    }

    private Map<String, String> placeholdersFor(Settings.MenuItem item, Player player,
                                                StackedSpawner spawner, SpawnerData data,
                                                Map<String, String> base, String pending) {
        Map<String, String> m = new LinkedHashMap<>(base);
        String acao = item.acao();
        String alvo = null;
        if (acao.startsWith("comprar:") || acao.startsWith("toggle:"))
            alvo = acao.substring(acao.indexOf(':') + 1);
        else if (pending != null && pending.contains(":"))
            alvo = pending.substring(pending.indexOf(':') + 1);
        if (alvo == null) return m;

        Settings s = plugin.settings();
        Variaveis v = s.variaveis;
        m.put("upgrade", v.nomeUpgrade(alvo));
        m.put("upgrade-id", alvo);
        if (s.upgrades.containsKey(alvo)) {
            Settings.UpgradeCfg cfg = s.upgrades.get(alvo);
            int nivel = data.level(alvo);
            boolean maximo = nivel >= cfg.nivelMaximo();
            long custo = plugin.levelCost(alvo, spawner, data);
            m.put("nivel", String.valueOf(nivel));
            m.put("max", String.valueOf(cfg.nivelMaximo()));
            m.put("proximo", maximo ? v.texto("nivel-maximo") : String.valueOf(nivel + 1));
            m.put("custo", maximo ? "-" : v.formatNumero(cfg.moeda(), custo));
            m.put("custo-formatado", maximo ? "-" : v.formatValor(cfg.moeda(), custo));
            m.put("moeda", v.moedaNome(cfg.moeda()));
            m.put("moeda-id", cfg.moeda());
            m.put("simbolo", v.moedaSimbolo(cfg.moeda()));
            m.put("saldo", saldo(player, cfg.moeda()));
            m.put("saldo-formatado", saldoFormatado(player, cfg.moeda()));
            m.put("estado", nivel + "/" + cfg.nivelMaximo());
            // Delay linear em ticks (velocidade) / extra (quantidade).
            int baseDelayValor = baseDelay(alvo, spawner, data, cfg);
            int atual = UpgradeMath.effectiveDelay(baseDelayValor,
                    cfg.reducaoTicksPorNivel(), nivel, cfg.delayMinimo());
            int proximoDelay = UpgradeMath.effectiveDelay(baseDelayValor,
                    cfg.reducaoTicksPorNivel(), Math.min(nivel + 1, cfg.nivelMaximo()),
                    cfg.delayMinimo());
            m.put("delay-base", String.valueOf(baseDelayValor));
            m.put("reducao-ticks", String.valueOf(cfg.reducaoTicksPorNivel()));
            m.put("delay-minimo", String.valueOf(cfg.delayMinimo()));
            m.put("delay-atual", String.valueOf(atual));
            m.put("delay-atual-segundos", UpgradeMath.delaySeconds(atual));
            m.put("delay-proximo", maximo ? "-" : String.valueOf(proximoDelay));
            m.put("delay-proximo-segundos", maximo ? "-"
                    : UpgradeMath.delaySeconds(proximoDelay));
            m.put("quantidade-proxima-extra", maximo ? "-"
                    : String.valueOf(UpgradeMath.quantityBonus(
                            cfg.efeitoPorNivel(), nivel + 1)));
            m.put("possui", nivel > 0 ? v.texto("sim") : v.texto("nao"));
            m.put("clique", maximo ? v.texto("nivel-maximo") : v.texto("clique-comprar"));
        } else if (s.toggles.containsKey(alvo)) {
            Settings.ToggleCfg cfg = s.toggles.get(alvo);
            boolean possui = data.owns(alvo);
            boolean ligado = data.switchOn(alvo);
            boolean configAtivo = alvo.equals("sem-ia") && !possui
                    && spawner.getStackSettings().isMobAIDisabled();
            long custo = plugin.toggleCost(alvo, spawner);
            m.put("nivel", v.statusToggle(possui, ligado));
            m.put("max", "1");
            m.put("proximo", possui ? v.status(ligado ? "desativado" : "ativado")
                    : v.status("ativado"));
            m.put("custo", possui || configAtivo ? "-" : v.formatNumero(cfg.moeda(), custo));
            m.put("custo-formatado", possui || configAtivo ? "-"
                    : v.formatValor(cfg.moeda(), custo));
            m.put("moeda", v.moedaNome(cfg.moeda()));
            m.put("moeda-id", cfg.moeda());
            m.put("simbolo", v.moedaSimbolo(cfg.moeda()));
            m.put("saldo", saldo(player, cfg.moeda()));
            m.put("saldo-formatado", saldoFormatado(player, cfg.moeda()));
            m.put("estado", configAtivo ? v.status("ativo-config")
                    : v.statusToggle(possui, ligado));
            m.put("possui", possui ? v.texto("sim") : v.texto("nao"));
            m.put("ligado", data.toggle(alvo) || configAtivo
                    ? v.texto("sim") : v.texto("nao"));
            m.put("clique", configAtivo ? v.texto("ja-possui")
                    : possui ? v.texto(ligado ? "clique-desativar" : "clique-ativar")
                    : v.texto("clique-comprar"));
        }
        return m;
    }

    /** Base real do delay: capturada no registro, senão tile/settings/config. */
    private int baseDelay(String alvo, StackedSpawner spawner,
                          SpawnerData data, Settings.UpgradeCfg cfg) {
        if (alvo.equals("velocidade-minima")) {
            if (data.baseDelayMin > 0) return data.baseDelayMin;
            int rose = spawner.getStackSettings().getMinSpawnDelay();
            if (data.velocidadeMinima == 0)
                return spawner.getSpawnerTile().getMinSpawnDelay();
            return rose > 0 ? rose : cfg.delayBase();
        }
        if (alvo.equals("velocidade-maxima")) {
            if (data.baseDelayMax > 0) return data.baseDelayMax;
            int rose = spawner.getStackSettings().getMaxSpawnDelay();
            if (data.velocidadeMaxima == 0)
                return spawner.getSpawnerTile().getMaxSpawnDelay();
            return rose > 0 ? rose : cfg.delayBase();
        }
        return cfg.delayBase();
    }

    private String saldo(Player player, String moeda) {
        BigDecimal bal = plugin.economy().balance(player.getUniqueId(), moeda);
        return bal == null ? plugin.settings().variaveis.texto("valor-desconhecido")
                : plugin.settings().variaveis.formatNumero(moeda, bal);
    }

    private String saldoFormatado(Player player, String moeda) {
        BigDecimal bal = plugin.economy().balance(player.getUniqueId(), moeda);
        return bal == null ? plugin.settings().variaveis.texto("valor-desconhecido")
                : plugin.settings().variaveis.formatValor(moeda, bal);
    }

    private ItemStack build(Settings.MenuItem def, Map<String, String> placeholders) {
        ItemStack stack = icon(def);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Texts.fill(def.nome(), placeholders));
            List<String> lore = new ArrayList<>();
            for (String line : def.lore()) lore.add(Texts.fill(line, placeholders));
            meta.setLore(lore);
            if (def.modelo() != null && def.modelo() > 0)
                meta.setCustomModelData(def.modelo());
            if (def.fonte() != null && !def.fonte().isBlank()) {
                try {
                    net.kyori.adventure.key.Key fonte =
                            net.kyori.adventure.key.Key.key(def.fonte().trim());
                    if (meta.displayName() != null)
                        meta.displayName(meta.displayName().font(fonte));
                    if (meta.lore() != null)
                        meta.lore(meta.lore().stream()
                                .map(c -> c.font(fonte)).toList());
                } catch (Throwable ignored) {
                    // fonte inválida: mantém nome/lore sem fonte
                }
            }
            if (def.glow()) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack icon(Settings.MenuItem def) {
        String icone = def.icone();
        if (icone.toLowerCase(Locale.ROOT).startsWith("oraxen:")) {
            ItemStack oraxen = oraxenItem(icone.substring("oraxen:".length()));
            if (oraxen != null) return oraxen;
            icone = def.iconeFallback();
        }
        Material material = Material.matchMaterial(icone);
        return new ItemStack(material != null ? material : Material.STONE);
    }

    private ItemStack oraxenItem(String id) {
        try {
            Class<?> oraxenItems = Class.forName("io.th0rgal.oraxen.api.OraxenItems");
            Object builder = oraxenItems.getMethod("getItemById", String.class)
                    .invoke(null, id);
            if (builder == null) return null;
            Object stack = builder.getClass().getMethod("build").invoke(builder);
            return stack instanceof ItemStack is ? is : null;
        } catch (Throwable e) {
            return null;
        }
    }
}
