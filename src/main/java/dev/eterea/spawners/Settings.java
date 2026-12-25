package dev.eterea.spawners;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Configuração completa (config.yml + messages.yml + menus.yml).
 * Carregamento fail-closed: qualquer erro aborta e o reload
 * mantém a configuração anterior.
 */
public final class Settings {

    public static final List<String> UPGRADES =
            List.of("quantidade", "velocidade-minima", "velocidade-maxima");
    public static final List<String> TOGGLES =
            List.of("sem-ia", "silencioso", "ignorar-luz", "ignorar-condicoes");

    public record UpgradeCfg(String id, String moeda, double fator,
                             double multiplicadorNivel, double expoentePilha,
                             int nivelMaximo, int efeitoPorNivel,
                             int delayBase, int reducaoTicksPorNivel,
                             int delayMinimo,
                             String permissao) {}

    public record ToggleCfg(String id, String moeda, long custo,
                            boolean multiplicarPilha, boolean habilitado,
                            String permissao, boolean vendaHabilitada,
                            boolean posicaoVisivel) {}

    public record MenuItem(String icone, String iconeFallback, String nome,
                           List<String> lore, boolean glow, String acao,
                           Map<String, MenuItem> variantes,
                           Integer modelo, String fonte) {
        public MenuItem(String icone, String iconeFallback, String nome,
                        List<String> lore, boolean glow, String acao) {
            this(icone, iconeFallback, nome, lore, glow, acao, Map.of(), null, null);
        }
        public MenuItem(String icone, String iconeFallback, String nome,
                        List<String> lore, boolean glow, String acao,
                        Map<String, MenuItem> variantes) {
            this(icone, iconeFallback, nome, lore, glow, acao, variantes, null, null);
        }
        /**
         * Variante visual completa (possui-ativado/possui-desativado/
         * nao-possui/nivel-maximo): icone/nome/lore/glow/modelo/fonte
         * da variante vencem; campo ausente herda do botão base.
         */
        public MenuItem variante(String chave) {
            MenuItem v = variantes.get(chave);
            if (v == null) return this;
            return new MenuItem(
                    v.icone != null ? v.icone : icone,
                    v.iconeFallback != null ? v.iconeFallback : iconeFallback,
                    v.nome != null ? v.nome : nome,
                    v.lore != null && !v.lore.isEmpty() ? v.lore : lore,
                    v.glow, acao, variantes,
                    v.modelo != null ? v.modelo : modelo,
                    v.fonte != null ? v.fonte : fonte);
        }
        public MenuItem comLore(List<String> novaLore) {
            return new MenuItem(icone, iconeFallback, nome, novaLore, glow,
                    acao, variantes, modelo, fonte);
        }
    }

    public record MenuDef(String titulo, List<String> layout,
                          MenuItem filler, Map<Character, MenuItem> itens) {}

    public boolean exigirEconomia = true;
    public boolean silkPreserva = true;
    public boolean confirmarCompra = true;
    public String permissaoUpgrade = "eterea.spawners.upgrade";
    public String permissaoAdmin = "eterea.spawners.admin";
    public String comandoPagamento = "eco remove {player} {moeda} {valor}";
    /** auto | eterea | vault (ver EconomyHook). */
    public String provedorPagamento = "auto";
    /** Moedas que debitam do saldo único do Vault no fallback. */
    public List<String> vaultMoedas = List.of("essencia", "cash");
    public Variaveis variaveis;
    public double divisor = 1000;
    public long valorPadrao = 50000;
    public final Map<String, Long> valores = new LinkedHashMap<>();
    public final Map<String, UpgradeCfg> upgrades = new LinkedHashMap<>();
    public final Map<String, ToggleCfg> toggles = new LinkedHashMap<>();
    public final Map<String, String> mensagens = new LinkedHashMap<>();
    public final Map<String, MenuDef> menus = new LinkedHashMap<>();
    /** Avisos de migração de config antigo (logados na subida/reload). */
    public final List<String> migracoes = new ArrayList<>();

    public long valorSpawner(String entityType) {
        return valores.getOrDefault(entityType.toUpperCase(Locale.ROOT), valorPadrao);
    }

    /** Mensagens novas da 1.1.0: messages.yml antigo não precisa editar. */
    private static final Map<String, String> MSG_PADRAO = Map.of(
            "toggle-alternado", "{prefixo}&a{upgrade}: &f{estado}&a (sem custo, já era seu).",
            "ja-possui-config", "{prefixo}&e{upgrade} já está ativo pela configuração do servidor.",
            "venda-desativada", "{prefixo}&e{upgrade} não está à venda no momento.",
            "moeda-vault", "{prefixo}&cA moeda &f{moeda}&c não está mapeada para o Vault (pagamento.vault.moedas). Avise um admin.");

    public String msg(String chave) {
        return mensagens.getOrDefault(chave, MSG_PADRAO.getOrDefault(chave, chave));
    }

    public static Settings load(File dataFolder) {
        List<String> erros = new ArrayList<>();
        Settings s = new Settings();

        YamlConfiguration cfg = loadYaml(new File(dataFolder, "config.yml"), erros);
        YamlConfiguration msg = loadYaml(new File(dataFolder, "messages.yml"), erros);
        YamlConfiguration menusYml = loadYaml(new File(dataFolder, "menus.yml"), erros);
        if (!erros.isEmpty()) throw new IllegalStateException(String.join("; ", erros));

        ConfigurationSection geral = cfg.getConfigurationSection("geral");
        if (geral != null) {
            s.exigirEconomia = geral.getBoolean("exigir-economia", true);
            s.silkPreserva = geral.getBoolean("silk-touch-preserva", true);
            s.confirmarCompra = geral.getBoolean("confirmar-compra", true);
            s.permissaoUpgrade = geral.getString("permissao-upgrade", s.permissaoUpgrade);
            s.permissaoAdmin = geral.getString("permissao-admin", s.permissaoAdmin);
        }
        s.comandoPagamento = cfg.getString("pagamento.comando", s.comandoPagamento);
        s.provedorPagamento = cfg.getString("pagamento.provedor", "auto");
        if (!List.of("auto", "eterea", "vault").contains(
                s.provedorPagamento.toLowerCase(Locale.ROOT)))
            erros.add("pagamento.provedor deve ser auto, eterea ou vault");
        List<String> vm = cfg.getStringList("pagamento.vault.moedas");
        if (!vm.isEmpty()) s.vaultMoedas = vm;
        if (s.comandoPagamento == null || s.comandoPagamento.isBlank())
            erros.add("pagamento.comando vazio");

        ConfigurationSection valores = cfg.getConfigurationSection("valores");
        if (valores != null) {
            s.divisor = valores.getDouble("divisor", 1000);
            s.valorPadrao = valores.getLong("valor-padrao", 50000);
            ConfigurationSection spawners = valores.getConfigurationSection("spawners");
            if (spawners != null)
                for (String k : spawners.getKeys(false))
                    s.valores.put(k.toUpperCase(Locale.ROOT), spawners.getLong(k));
        }
        if (s.divisor <= 0) erros.add("valores.divisor deve ser > 0");

        // Modelo linear em ticks (1.2.0): padrões por upgrade.
        // Config antigo (sem modelo-niveis e sem as chaves novas) é
        // migrado em memória: nível máximo/passo/piso novos valem sem
        // reescrever o arquivo; moeda/fator/multiplicador/expoente/
        // efeito/permissão editados são preservados.
        Map<String, int[]> padraoLinear = Map.of(
                "quantidade", new int[]{10, 0, 0, 0},
                "velocidade-minima", new int[]{18, 200, 10, 20},
                "velocidade-maxima", new int[]{19, 800, 40, 60});
        for (String id : UPGRADES) {
            ConfigurationSection sec = cfg.getConfigurationSection("upgrades." + id);
            if (sec == null) { erros.add("upgrades." + id + " ausente"); continue; }
            int[] padrao = padraoLinear.get(id);
            boolean modeloNovo = "linear-ticks".equalsIgnoreCase(
                    sec.getString("modelo-niveis", ""))
                    || sec.contains("delay-base")
                    || sec.contains("reducao-ticks-por-nivel")
                    || sec.contains("delay-minimo");
            int nivelMaximo = modeloNovo
                    ? sec.getInt("nivel-maximo", padrao[0]) : padrao[0];
            if (!modeloNovo)
                s.migracoes.add("upgrades." + id + ": modelo antigo migrado para "
                        + "linear em ticks (nivel-maximo " + nivelMaximo
                        + (padrao[1] > 0 ? ", delay-base " + padrao[1]
                                + ", -" + padrao[2] + " ticks/nível, piso "
                                + padrao[3] : "") + "). Custos/moedas/permissões "
                        + "do config foram preservados; para fixar valores "
                        + "próprios, copie o bloco do config-exemplo.");
            UpgradeCfg u = new UpgradeCfg(id,
                    sec.getString("moeda", "essencia"),
                    sec.getDouble("fator", 1.0),
                    sec.getDouble("multiplicador-nivel", 2.0),
                    sec.getDouble("expoente-pilha", 1.0),
                    nivelMaximo,
                    sec.getInt("efeito-por-nivel", 1),
                    sec.getInt("delay-base", padrao[1]),
                    sec.getInt("reducao-ticks-por-nivel", padrao[2]),
                    sec.getInt("delay-minimo", padrao[3]),
                    sec.getString("permissao", ""));
            if (u.nivelMaximo() < 0) erros.add(id + ".nivel-maximo negativo");
            if (u.efeitoPorNivel() < 0) erros.add(id + ".efeito-por-nivel negativo");
            if (u.delayBase() < 0) erros.add(id + ".delay-base negativo");
            if (u.reducaoTicksPorNivel() < 0)
                erros.add(id + ".reducao-ticks-por-nivel negativo");
            if (u.delayMinimo() < 0) erros.add(id + ".delay-minimo negativo");
            s.upgrades.put(id, u);
        }
        for (String id : TOGGLES) {
            ConfigurationSection sec = cfg.getConfigurationSection("toggles." + id);
            if (sec == null) { erros.add("toggles." + id + " ausente"); continue; }
            // ignorar-luz: venda desligada por padrão na 1.1.0 (core fica,
            // quem já comprou mantém e liga/desliga). Os outros vendem.
            boolean vendaPadrao = !id.equals("ignorar-luz");
            s.toggles.put(id, new ToggleCfg(id,
                    sec.getString("moeda", "cash"),
                    sec.getLong("custo", 0),
                    sec.getBoolean("multiplicar-pilha", false),
                    sec.getBoolean("habilitado", true),
                    sec.getString("permissao", ""),
                    sec.getBoolean("venda-habilitada", vendaPadrao),
                    sec.getBoolean("posicao-visivel", true)));
        }

        for (String k : msg.getKeys(false)) s.mensagens.put(k, msg.getString(k, ""));

        for (String menuId : List.of("principal", "confirmacao")) {
            ConfigurationSection sec = menusYml.getConfigurationSection(menuId);
            if (sec == null) { erros.add("menus." + menuId + " ausente"); continue; }
            List<String> layout = sec.getStringList("layout");
            if (layout.isEmpty() || layout.size() > 6)
                erros.add(menuId + ".layout deve ter 1-6 linhas");
            for (String row : layout)
                if (row.length() != 9) erros.add(menuId + ".layout linha sem 9 colunas: '" + row + "'");
            MenuItem filler = parseItem(sec.getConfigurationSection("filler"), erros, menuId + ".filler");
            Map<Character, MenuItem> itens = new LinkedHashMap<>();
            ConfigurationSection itensSec = sec.getConfigurationSection("itens");
            if (itensSec != null)
                for (String k : itensSec.getKeys(false))
                    if (k.length() == 1)
                        itens.put(k.charAt(0), parseItem(
                                itensSec.getConfigurationSection(k), erros, menuId + "." + k));
            s.menus.put(menuId, new MenuDef(sec.getString("titulo", menuId), layout, filler, itens));
        }

        migrarLoreAntiga(s);
        try {
            s.variaveis = Variaveis.load(dataFolder);
        } catch (Exception e) {
            erros.add("variaveis.yml: " + e.getMessage());
        }
        if (!erros.isEmpty()) throw new IllegalStateException(String.join("; ", erros));
        return s;
    }

    /**
     * Menus da 1.1.x diziam "10% por nível": troca só essas linhas
     * conhecidas pelo modelo linear, sem tocar no resto do menus.yml
     * dele (o arquivo não é reescrito).
     */
    private static void migrarLoreAntiga(Settings s) {
        MenuDef principal = s.menus.get("principal");
        if (principal == null) return;
        Map<Character, MenuItem> itens = new LinkedHashMap<>(principal.itens());
        boolean mudou = false;
        for (var e : itens.entrySet()) {
            MenuItem item = e.getValue();
            List<String> lore = new ArrayList<>();
            for (String linha : item.lore()) {
                switch (linha) {
                    case "&7Reduz o delay mínimo em 10% por nível." -> {
                        lore.add("&7Reduz o delay mínimo em {reducao-ticks} ticks por nível.");
                        lore.add("&7Delay mínimo atual: &b{delay-atual} ticks &8({delay-atual-segundos}s)");
                        lore.add("&7Próximo nível: &b{delay-proximo} ticks &8({delay-proximo-segundos}s)");
                        mudou = true;
                    }
                    case "&7Reduz o delay máximo em 10% por nível." -> {
                        lore.add("&7Reduz o delay máximo em {reducao-ticks} ticks por nível.");
                        lore.add("&7Delay máximo atual: &b{delay-atual} ticks &8({delay-atual-segundos}s)");
                        lore.add("&7Próximo nível: &b{delay-proximo} ticks &8({delay-proximo-segundos}s)");
                        mudou = true;
                    }
                    case "&7Delay mínimo atual: &b{delay-min} ticks",
                         "&7Delay máximo atual: &b{delay-max} ticks" -> mudou = true; // já entrou acima
                    case "&7Extra atual: &b+{quantidade-extra}" -> {
                        lore.add(linha);
                        lore.add("&7Extra no próximo nível: &b+{quantidade-proxima-extra}");
                        mudou = true;
                    }
                    default -> lore.add(linha);
                }
            }
            if (!lore.equals(item.lore()))
                itens.put(e.getKey(), item.comLore(lore));
        }
        if (mudou) {
            s.menus.put("principal", new MenuDef(principal.titulo(),
                    principal.layout(), principal.filler(), itens));
            s.migracoes.add("menus.yml: lore antiga de velocidade (10%/nível) "
                    + "ajustada em memória para ticks/segundos; arquivo intacto.");
        }
    }

    private static MenuItem parseItem(ConfigurationSection sec, List<String> erros, String path) {
        if (sec == null) return new MenuItem("STONE", "STONE", " ", List.of(), false, "info");
        String icone = sec.getString("icone", "STONE");
        String fallback = sec.getString("icone-fallback", "STONE");
        if (!icone.toLowerCase(Locale.ROOT).startsWith("oraxen:")
                && Material.matchMaterial(icone) == null)
            erros.add(path + ".icone inválido: " + icone);
        if (Material.matchMaterial(fallback) == null) fallback = "STONE";
        Map<String, MenuItem> variantes = new LinkedHashMap<>();
        ConfigurationSection varSec = sec.getConfigurationSection("variantes");
        if (varSec != null)
            for (String k : varSec.getKeys(false)) {
                ConfigurationSection v = varSec.getConfigurationSection(k);
                if (v == null) continue;
                String vIcone = v.getString("icone");
                if (vIcone != null && !vIcone.toLowerCase(Locale.ROOT).startsWith("oraxen:")
                        && Material.matchMaterial(vIcone) == null) {
                    erros.add(path + ".variantes." + k + ".icone inválido: " + vIcone);
                    vIcone = null;
                }
                variantes.put(k, new MenuItem(vIcone,
                        v.getString("icone-fallback"),
                        v.getString("nome"),
                        v.getStringList("lore"),
                        v.getBoolean("glow", sec.getBoolean("glow", false)),
                        sec.getString("acao", "info"), Map.of(),
                        v.contains("modelo") ? v.getInt("modelo") : null,
                        v.getString("fonte")));
            }
        return new MenuItem(icone, fallback, sec.getString("nome", " "),
                sec.getStringList("lore"), sec.getBoolean("glow", false),
                sec.getString("acao", "info"), variantes,
                sec.contains("modelo") ? sec.getInt("modelo") : null,
                sec.getString("fonte"));
    }

    private static YamlConfiguration loadYaml(File file, List<String> erros) {
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (Exception e) {
            erros.add(file.getName() + ": " + e.getMessage());
        }
        return y;
    }
}
