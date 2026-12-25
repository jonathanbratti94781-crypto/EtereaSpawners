package dev.eterea.spawners;

import dev.rosewood.rosestacker.stack.StackedSpawner;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * EtereaSpawners 1.2.0 — upgrades de spawner sobre o RoseStacker.
 * Uso interno do servidor (sem venda). Autor: BrattiMc.
 *
 * Só quantidade, velocidade mínima e velocidade máxima como
 * níveis (pagos com Essência) e toggles sem IA / silencioso /
 * ignorar luz / ignorar condições (Cash). Sem ativar spawner
 * sem jogador perto.
 */
public final class EtereaSpawners extends JavaPlugin {
    private Settings settings;
    private UpgradeStore store;
    private RoseHook rose;
    private EconomyHook economy;
    private Menu menu;
    private NamespacedKey pdcKey;
    private boolean rosePresent;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);
        saveResource("menus.yml", false);
        pdcKey = new NamespacedKey(this, "upgrades");
        try {
            settings = Settings.load(getDataFolder());
        } catch (Exception e) {
            getLogger().severe("Configuração inválida, plugin desativado: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        settings.migracoes.forEach(m -> getLogger().info("Migração 1.2.0: " + m));
        store = new UpgradeStore(this);
        try {
            store.open();
        } catch (Exception e) {
            getLogger().severe("Falha no SQLite, plugin desativado: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        rose = new RoseHook(this);
        economy = new EconomyHook(this);
        menu = new Menu(this);
        rosePresent = getServer().getPluginManager().getPlugin("RoseStacker") != null;
        if (!rosePresent)
            getLogger().warning("RoseStacker não encontrado: upgrades ficam "
                    + "guardados, mas nada é aplicado até ele voltar.");
        else
            getServer().getPluginManager().registerEvents(new Listeners(this), this);

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            try { new SpawnersExpansion(this).register(); }
            catch (Throwable e) { getLogger().warning("PlaceholderAPI: " + e.getMessage()); }
        }
        getLogger().info("EtereaSpawners " + getPluginMeta().getVersion()
                + " ativo (" + store.size() + " spawner(s) com upgrades). "
                + "Economia: " + economy.providerName() + ".");
    }

    @Override
    public void onDisable() {
        if (store != null) store.close();
    }

    public Settings settings() { return settings; }
    public UpgradeStore store() { return store; }
    public RoseHook rose() { return rose; }
    public EconomyHook economy() { return economy; }
    public Menu menu() { return menu; }
    public NamespacedKey pdcKey() { return pdcKey; }

    // ---------- dados ----------
    public SpawnerData existingData(StackedSpawner spawner) {
        Block b = spawner.getBlock();
        return store.get(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    public SpawnerData dataFor(StackedSpawner spawner) {
        Block b = spawner.getBlock();
        String type = spawner.getSpawnerTile().getSpawnedType() != null
                ? spawner.getSpawnerTile().getSpawnedType().name() : "";
        SpawnerData data = store.getOrCreate(b.getWorld().getName(),
                b.getX(), b.getY(), b.getZ(), type);
        if (!type.isEmpty() && !type.equals(data.type)) {
            if (!data.type.isEmpty() && !data.isEmpty())
                getLogger().info("Tipo do spawner em " + data.key() + " mudou de "
                        + data.type + " para " + type + "; upgrades mantidos.");
            data.type = type;
        }
        return data;
    }

    public void reapply(StackedSpawner spawner) {
        if (spawner == null) return;
        Block b = spawner.getBlock();
        SpawnerData data = existingData(spawner);
        if (data == null) return;
        if (b.getType() != Material.SPAWNER) {
            store.delete(data.world, data.x, data.y, data.z, "bloco não é mais spawner");
            rose.forget(data.key());
            return;
        }
        rose.apply(spawner, data);
        store.save(data); // persiste base de delay capturada
    }

    // ---------- custos ----------
    public long levelCost(String upgrade, StackedSpawner spawner, SpawnerData data) {
        Settings.UpgradeCfg cfg = settings.upgrades.get(upgrade);
        String type = spawner.getSpawnerTile().getSpawnedType() != null
                ? spawner.getSpawnerTile().getSpawnedType().name() : data.type;
        return UpgradeMath.levelCost(settings.valorSpawner(type), settings.divisor,
                cfg.fator(), cfg.multiplicadorNivel(), cfg.expoentePilha(),
                data.level(upgrade), spawner.getStackSize());
    }

    public long toggleCost(String toggle, StackedSpawner spawner) {
        Settings.ToggleCfg cfg = settings.toggles.get(toggle);
        return UpgradeMath.toggleCost(cfg.custo(), cfg.multiplicarPilha(),
                spawner.getStackSize());
    }

    // ---------- compra ----------
    public void purchase(Player player, StackedSpawner spawner, String action,
                         boolean confirmed) {
        boolean isToggle = action.startsWith("toggle:");
        String id = action.substring(action.indexOf(':') + 1);
        SpawnerData data = dataFor(spawner);
        Variaveis v = settings.variaveis;
        String nome = v.nomeUpgrade(id);

        String permissao = isToggle ? settings.toggles.get(id).permissao()
                : settings.upgrades.get(id).permissao();
        if (permissao == null || permissao.isBlank()) permissao = settings.permissaoUpgrade;
        if (!player.hasPermission(permissao) && !player.hasPermission(settings.permissaoAdmin)) {
            send(player, "sem-permissao", Map.of());
            return;
        }

        String moeda;
        long custo;
        if (isToggle) {
            Settings.ToggleCfg cfg = settings.toggles.get(id);
            if (!cfg.habilitado()) {
                send(player, "toggle-desativado", Map.of("upgrade", nome));
                return;
            }
            if (data.owns(id)) {
                // Já comprou: clique liga/desliga, sem pagar de novo.
                boolean ligar = !data.switchOn(id);
                if (ligar && (id.equals("ignorar-luz") || id.equals("ignorar-condicoes"))
                        && !rose.tecnicaCondicoesOk()) {
                    send(player, "tecnica-indisponivel", Map.of("upgrade", nome));
                    return;
                }
                data.setSwitch(id, ligar);
                boolean ok = rose.apply(spawner, data);
                if (!ok && ligar && (id.equals("ignorar-luz")
                        || id.equals("ignorar-condicoes"))) {
                    data.setSwitch(id, false);
                    store.save(data);
                    send(player, "tecnica-indisponivel", Map.of("upgrade", nome));
                    menu.open(player, spawner);
                    return;
                }
                store.save(data);
                send(player, "toggle-alternado", Map.of("upgrade", nome,
                        "estado", v.status(ligar ? "ativado" : "desativado")));
                menu.open(player, spawner);
                return;
            }
            if (id.equals("sem-ia")
                    && spawner.getStackSettings().isMobAIDisabled()) {
                send(player, "ja-possui-config", Map.of("upgrade", nome));
                return;
            }
            if (!cfg.vendaHabilitada()) {
                send(player, "venda-desativada", Map.of("upgrade", nome));
                return;
            }
            if ((id.equals("ignorar-luz") || id.equals("ignorar-condicoes"))
                    && !rose.tecnicaCondicoesOk()) {
                send(player, "tecnica-indisponivel", Map.of("upgrade", nome));
                return;
            }
            moeda = cfg.moeda();
            custo = toggleCost(id, spawner);
        } else {
            Settings.UpgradeCfg cfg = settings.upgrades.get(id);
            if (data.level(id) >= cfg.nivelMaximo()) {
                send(player, "nivel-maximo", Map.of("upgrade", nome));
                return;
            }
            moeda = cfg.moeda();
            custo = levelCost(id, spawner, data);
        }

        // Transacional: aplica ANTES de debitar. Se aplicar falhar,
        // nada é cobrado; se cobrar falhar, o upgrade é revertido.
        // Nunca mais débito sem upgrade (nem upgrade sem débito).
        int nivelAnterior = isToggle ? 0 : data.level(id);
        if (isToggle) data.setToggle(id, true); // posse + ligado
        else data.setLevel(id, nivelAnterior + 1);
        boolean aplicado = rose.apply(spawner, data);
        if (!aplicado) {
            if (isToggle) data.setOwns(id, false);
            else data.setLevel(id, nivelAnterior);
            rose.apply(spawner, data);
            send(player, "tecnica-indisponivel", Map.of("upgrade", nome));
            menu.open(player, spawner);
            return;
        }
        if (!charge(player, moeda, custo, id, isToggle ? 1 : nivelAnterior + 1,
                spawner, data)) {
            if (isToggle) data.setOwns(id, false);
            else data.setLevel(id, nivelAnterior);
            rose.apply(spawner, data);
            menu.open(player, spawner);
            return;
        }

        if (isToggle) {
            if (moeda.equalsIgnoreCase("cash")) data.investidoCash += custo;
            store.save(data);
            send(player, "compra-toggle", Map.of("upgrade", nome,
                    "estado", v.status("ativado"),
                    "valor", v.formatNumero(moeda, custo),
                    "valor-formatado", v.formatValor(moeda, custo),
                    "moeda", v.moedaNome(moeda), "moeda-id", moeda,
                    "simbolo", v.moedaSimbolo(moeda)));
        } else {
            if (moeda.equalsIgnoreCase("essencia")) data.investidoEssencia += custo;
            store.save(data);
            send(player, "compra-nivel", Map.of("upgrade", nome,
                    "nivel", String.valueOf(data.level(id)),
                    "valor", v.formatNumero(moeda, custo),
                    "valor-formatado", v.formatValor(moeda, custo),
                    "moeda", v.moedaNome(moeda), "moeda-id", moeda,
                    "simbolo", v.moedaSimbolo(moeda)));
        }
        menu.open(player, spawner);
    }

    /**
     * Cobrança fail-closed pelo provedor ativo (ver EconomyHook):
     * EtereaEconomy = saldo pela API + débito pelo comando customizável;
     * Vault (fallback) = saldo + débito direto pela API do Vault;
     * nenhum = recusa sem cobrar (se exigir-economia).
     */
    private boolean charge(Player player, String moeda, long custo, String upgrade,
                           int nivel, StackedSpawner spawner, SpawnerData data) {
        if (custo <= 0) return true;
        Variaveis v = settings.variaveis;
        EconomyHook.Provider provider = economy.provider();
        if (provider == EconomyHook.Provider.NENHUM) {
            if (settings.exigirEconomia) {
                if (economy.warnOnceMissing())
                    getLogger().warning("Sem EtereaEconomy nem Vault e "
                            + "exigir-economia=true: compras recusadas.");
                send(player, "economia-ausente", Map.of());
                return false;
            }
            // exigir-economia=false: comportamento antigo, só o comando.
            dispatchPaymentCommand(player, moeda, custo, upgrade, nivel, data);
            return true;
        }
        if (!economy.currencyAccepted(moeda)) {
            if (provider == EconomyHook.Provider.VAULT) {
                getLogger().warning("Moeda '" + moeda + "' fora de "
                        + "pagamento.vault.moedas: compra recusada sem cobrar.");
                send(player, "moeda-vault", Map.of("moeda", v.moedaNome(moeda), "simbolo", v.moedaSimbolo(moeda)));
            } else {
                getLogger().warning("Moeda '" + moeda + "' não existe no EtereaEconomy. "
                        + "Crie a moeda (ver LEIA-ME) ou ajuste o config.");
                send(player, "moeda-inexistente", Map.of("moeda", v.moedaNome(moeda), "simbolo", v.moedaSimbolo(moeda)));
            }
            return false;
        }
        BigDecimal saldo = economy.balance(player.getUniqueId(), moeda);
        if (saldo == null || saldo.compareTo(BigDecimal.valueOf(custo)) < 0) {
            send(player, "sem-saldo", Map.of(
                    "valor", v.formatNumero(moeda, custo),
                    "valor-formatado", v.formatValor(moeda, custo),
                    "moeda", v.moedaNome(moeda), "moeda-id", moeda,
                    "simbolo", v.moedaSimbolo(moeda),
                    "saldo", saldo == null ? "0" : v.formatNumero(moeda, saldo),
                    "saldo-formatado", saldo == null ? "0" : v.formatValor(moeda, saldo)));
            return false;
        }
        if (provider == EconomyHook.Provider.VAULT) {
            if (!economy.withdrawVault(player.getUniqueId(), moeda, custo)) {
                send(player, "economia-ausente", Map.of());
                return false;
            }
            return true;
        }
        dispatchPaymentCommand(player, moeda, custo, upgrade, nivel, data);
        return true;
    }

    private void dispatchPaymentCommand(Player player, String moeda, long custo,
                                        String upgrade, int nivel, SpawnerData data) {
        String comando = settings.comandoPagamento
                .replace("{player}", player.getName())
                .replace("{valor}", String.valueOf(custo))
                .replace("{moeda}", moeda)
                .replace("{upgrade}", upgrade)
                .replace("{nivel}", String.valueOf(nivel))
                .replace("{spawner}", data.type);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), comando);
    }

    public void send(Player player, String chave, Map<String, String> valores) {
        Map<String, String> m = new LinkedHashMap<>(valores);
        m.put("prefixo", settings.msg("prefixo"));
        player.sendMessage(Texts.fill(settings.msg(chave), m));
    }

    // ---------- comandos ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label,
                             String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "info";
        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission(settings.permissaoAdmin)) {
                    sender.sendMessage(Texts.color(settings.msg("sem-permissao")
                            .replace("{prefixo}", settings.msg("prefixo"))));
                    return true;
                }
                try {
                    settings = Settings.load(getDataFolder());
                    settings.migracoes.forEach(m ->
                            getLogger().info("Migração 1.2.0: " + m));
                    getLogger().info("Economia: " + economy.providerName() + ".");
                    sender.sendMessage(Texts.color(settings.msg("reload-ok")
                            .replace("{prefixo}", settings.msg("prefixo"))));
                } catch (Exception e) {
                    getLogger().warning("Reload recusado (config anterior mantida): "
                            + e.getMessage());
                    sender.sendMessage(Texts.color(settings.msg("reload-erro")
                            .replace("{prefixo}", settings.msg("prefixo"))));
                }
                return true;
            }
            case "info", "definir", "toggle" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Comando apenas para jogadores.");
                    return true;
                }
                StackedSpawner spawner = targetedSpawner(player);
                if (spawner == null) {
                    send(player, rosePresent ? "nao-e-spawner" : "sem-rosestacker", Map.of());
                    return true;
                }
                SpawnerData data = dataFor(spawner);
                if (sub.equals("info")) {
                    Map<String, String> m = new LinkedHashMap<>(data.placeholders(settings.variaveis));
                    m.put("spawner", displayName(spawner));
                    m.put("pilha", String.valueOf(spawner.getStackSize()));
                    m.put("pilha-texto", spawner.getStackSize() == 1
                            ? settings.variaveis.texto("pilha-singular")
                            : settings.variaveis.texto("pilha-plural"));
                    send(player, "info", m);
                    menu.open(player, spawner);
                } else {
                    if (!player.hasPermission(settings.permissaoAdmin)) {
                        send(player, "sem-permissao", Map.of());
                        return true;
                    }
                    if (args.length < 3) {
                        player.sendMessage("Uso: /etereaspawners " + sub
                                + " <upgrade|toggle> <nivel|on|off|remover>");
                        return true;
                    }
                    String id = args[1].toLowerCase();
                    if (sub.equals("definir") && settings.upgrades.containsKey(id)) {
                        int nivel = parseInt(args[2], 0);
                        data.setLevel(id, Math.max(0, Math.min(nivel,
                                settings.upgrades.get(id).nivelMaximo())));
                        rose.apply(spawner, data);
                        store.save(data);
                        send(player, "definido", Map.of("upgrade",
                                settings.variaveis.nomeUpgrade(id),
                                "nivel", String.valueOf(data.level(id))));
                    } else if (sub.equals("toggle") && settings.toggles.containsKey(id)) {
                        // on = concede posse e liga; off = desliga mantendo
                        // a posse; remover = tira a posse (admin).
                        if (args[2].equalsIgnoreCase("remover")) {
                            data.setOwns(id, false);
                            data.setSwitch(id, true);
                        } else {
                            boolean on = args[2].equalsIgnoreCase("on")
                                    || args[2].equalsIgnoreCase("true");
                            if (on) data.setToggle(id, true);
                            else data.setSwitch(id, false);
                        }
                        rose.apply(spawner, data);
                        store.save(data);
                        send(player, "definido", Map.of("upgrade",
                                settings.variaveis.nomeUpgrade(id),
                                "nivel", settings.variaveis.statusToggle(
                                        data.owns(id), data.switchOn(id))));
                    } else {
                        player.sendMessage("Upgrade/toggle desconhecido: " + id);
                    }
                }
                return true;
            }
            default -> {
                sender.sendMessage("Uso: /etereaspawners [reload|info|definir|toggle]");
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command,
                                      String alias, String[] args) {
        if (args.length == 1)
            return List.of("reload", "info", "definir", "toggle").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("definir"))
            return new ArrayList<>(settings.upgrades.keySet());
        if (args.length == 2 && args[0].equalsIgnoreCase("toggle"))
            return new ArrayList<>(settings.toggles.keySet());
        return List.of();
    }

    public StackedSpawner targetedSpawner(Player player) {
        if (!rosePresent) return null;
        Block target = player.getTargetBlockExact(8);
        if (target == null || target.getType() != Material.SPAWNER) return null;
        return rose.stackedSpawner(target);
    }

    /**
     * Nome PT-BR do mob: variaveis.yml manda; fora da lista, o nome
     * configurado no RoseStacker; por último, o tipo legível.
     */
    public String displayName(StackedSpawner spawner) {
        String type = spawner.getSpawnerTile().getSpawnedType() != null
                ? spawner.getSpawnerTile().getSpawnedType().name() : "";
        String nome = settings.variaveis.nomeMob(type);
        if (nome != null) return Texts.color(nome);
        try {
            String rose = spawner.getStackSettings().getDisplayName();
            if (rose != null && !rose.isBlank()) return Texts.color(rose);
        } catch (Throwable ignored) {}
        return Variaveis.prettify(type);
    }

    private int parseInt(String raw, int fallback) {
        try { return Integer.parseInt(raw); } catch (Exception e) { return fallback; }
    }
}
