package dev.eterea.spawners;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * variaveis.yml — como cada variável sai para o jogador (mesmo padrão
 * do EtereaFarmer): nome do mob, nome dos upgrades, status, moeda e
 * formato de valor. Gerado preenchido na primeira subida; seção/chave
 * nova de versão futura entra por append sem apagar edição nenhuma.
 * Arquivo quebrado = reload recusado, versão anterior mantida.
 */
public final class Variaveis {

    /** seção -> chave -> padrão (ordem = ordem no arquivo). */
    private static final Map<String, Map<String, String>> PADROES = new LinkedHashMap<>();
    /** moeda -> campo -> padrão (seção moedas, aninhada). */
    private static final Map<String, Map<String, String>> MOEDAS = new LinkedHashMap<>();
    private static final Map<String, String> COMENTARIOS = new LinkedHashMap<>();

    static {
        secao("textos", "Textos genéricos que as variáveis entregam ({possui}, {clique}...).",
                "sim", "Sim", "nao", "Não",
                "nivel-maximo", "Máximo",
                "clique-comprar", "&aClique para comprar",
                "clique-ativar", "&aClique para ativar",
                "clique-desativar", "&eClique para desativar",
                "ja-possui", "&aJá possui",
                "valor-desconhecido", "?",
                "pilha-singular", "spawner",
                "pilha-plural", "spawners");
        secao("status", "Estado dos toggles ({estado} nos botões e no /info).",
                "ativado", "&aAtivado",
                "desativado", "&cDesativado",
                "nao-possui", "&cNão possui",
                "possui-ativado", "&aJá possui ▪ Ativado",
                "possui-desativado", "&eJá possui ▪ Desativado",
                "ativo-config", "&aAtivado &8(config)",
                "bloqueado", "&cBloqueado");
        secao("nomes-upgrades", "Nome de cada upgrade/toggle ({upgrade}).",
                "quantidade", "Quantidade",
                "velocidade-minima", "Velocidade Mínima",
                "velocidade-maxima", "Velocidade Máxima",
                "sem-ia", "Sem IA",
                "silencioso", "Silencioso",
                "ignorar-luz", "Ignorar Luz",
                "ignorar-condicoes", "Ignorar Condições");
        secao("nomes-mobs", "Nome PT-BR do mob do spawner ({spawner}). Vale acima do nome do RoseStacker; tipo fora da lista usa o nome dele.",
                "PIG", "Porco", "SHEEP", "Ovelha", "CHICKEN", "Galinha",
                "COW", "Vaca", "SQUID", "Lula", "SPIDER", "Aranha",
                "ZOMBIE", "Zumbi", "SKELETON", "Esqueleto", "CREEPER", "Creeper",
                "BLAZE", "Blaze", "ZOMBIFIED_PIGLIN", "Piglin-Zumbi",
                "MAGMA_CUBE", "Cubo de Magma", "SLIME", "Slime",
                "BREEZE", "Vórtice", "GLOW_SQUID", "Lula-Brilhante",
                "ENDERMAN", "Enderman", "GUARDIAN", "Guardião",
                "WITCH", "Bruxa", "IRON_GOLEM", "Golem de Ferro",
                "WITHER_SKELETON", "Esqueleto Wither", "RABBIT", "Coelho");
        secao("formato-numeros", "Separadores dos números (custo, saldo, pilha).",
                "separador-milhar", ".",
                "separador-decimal", ",");

        moeda("essencia", "Essência", "✦");
        moeda("cash", "Cash", "◆");
        COMENTARIOS.put("moedas",
                "Moeda: nome ({moeda}), símbolo ({simbolo}) e formato do valor formatado\n"
                + "# ({custo-formatado}, {saldo-formatado}, {valor-formatado}).\n"
                + "# posicao: antes = ✦ 45 · depois = 45 ✦");
    }

    private static void secao(String nome, String comentario, String... pares) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) m.put(pares[i], pares[i + 1]);
        PADROES.put(nome, m);
        COMENTARIOS.put(nome, comentario);
    }

    private static void moeda(String id, String nome, String simbolo) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("nome", nome);
        m.put("simbolo", simbolo);
        m.put("posicao", "depois");
        m.put("espaco", "true");
        m.put("casas-decimais", "0");
        MOEDAS.put(id, m);
    }

    private final YamlConfiguration yaml;

    private Variaveis(YamlConfiguration yaml) { this.yaml = yaml; }

    /**
     * Gera o arquivo se não existir, acrescenta seção/chave que faltar
     * (sem apagar edição) e carrega. Yaml quebrado lança exceção —
     * quem chamou mantém a versão anterior (fail-closed).
     */
    public static Variaveis load(File dataFolder) throws Exception {
        File file = new File(dataFolder, "variaveis.yml");
        if (!file.exists()) {
            Files.writeString(file.toPath(), renderCompleto(), StandardCharsets.UTF_8);
        } else {
            String texto = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            // Valida antes de mexer: quebrado não é reescrito.
            YamlConfiguration check = new YamlConfiguration();
            check.loadFromString(texto);
            String merged = appendFaltantes(texto);
            if (!merged.equals(texto))
                Files.writeString(file.toPath(), merged, StandardCharsets.UTF_8);
        }
        YamlConfiguration y = new YamlConfiguration();
        y.load(file);
        return new Variaveis(y);
    }

    /** Texto padrão completo (também é o variaveis-exemplo.yml). */
    public static String renderCompleto() {
        StringBuilder sb = new StringBuilder();
        sb.append("# EtereaSpawners — variáveis de exibição (variaveis.yml)\n")
          .append("#\n")
          .append("# Aqui você controla como cada variável sai para o jogador:\n")
          .append("# nome do mob, nome dos upgrades, status, moeda e formato.\n")
          .append("# Editar + /etereaspawners reload vale na próxima abertura.\n")
          .append("# Arquivo quebrado mantém a última versão válida (console avisa).\n\n");
        for (String secao : PADROES.keySet()) sb.append(renderSecao(secao));
        sb.append(renderMoedas());
        return sb.toString();
    }

    private static String renderSecao(String secao) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(COMENTARIOS.get(secao)).append('\n');
        sb.append(secao).append(":\n");
        for (var e : PADROES.get(secao).entrySet())
            sb.append("  ").append(e.getKey()).append(": ").append(quote(e.getValue())).append('\n');
        return sb.append('\n').toString();
    }

    private static String renderMoedas() {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(COMENTARIOS.get("moedas")).append('\n');
        sb.append("moedas:\n");
        for (var moeda : MOEDAS.entrySet()) {
            sb.append("  ").append(moeda.getKey()).append(":\n");
            for (var campo : moeda.getValue().entrySet())
                sb.append("    ").append(campo.getKey()).append(": ")
                  .append(quote(campo.getValue())).append('\n');
        }
        return sb.append('\n').toString();
    }

    private static String quote(String v) {
        if (v.equals("true") || v.equals("false") || v.matches("-?\\d+")) return v;
        return "'" + v.replace("'", "''") + "'";
    }

    /** Acrescenta só o que falta, preservando o texto/edições atuais. */
    static String appendFaltantes(String texto) {
        List<String> linhas = new ArrayList<>(List.of(texto.split("\n", -1)));
        for (String secao : PADROES.keySet()) {
            int header = findHeader(linhas, secao, 0);
            if (header < 0) {
                appendBloco(linhas, renderSecao(secao));
                continue;
            }
            int fim = blockEnd(linhas, header, 0);
            List<String> faltantes = new ArrayList<>();
            for (var e : PADROES.get(secao).entrySet())
                if (!hasKey(linhas, header + 1, fim, 2, e.getKey()))
                    faltantes.add("  " + e.getKey() + ": " + quote(e.getValue()));
            linhas.addAll(header + 1, faltantes);
        }
        int header = findHeader(linhas, "moedas", 0);
        if (header < 0) {
            appendBloco(linhas, renderMoedas());
        } else {
            for (var moeda : MOEDAS.entrySet()) {
                int fimMoedas = blockEnd(linhas, header, 0);
                int moedaHeader = findHeader(linhas, moeda.getKey(), 2, header + 1, fimMoedas);
                if (moedaHeader < 0) {
                    List<String> bloco = new ArrayList<>();
                    bloco.add("  " + moeda.getKey() + ":");
                    for (var campo : moeda.getValue().entrySet())
                        bloco.add("    " + campo.getKey() + ": " + quote(campo.getValue()));
                    linhas.addAll(fimMoedas, bloco);
                    continue;
                }
                int fim = blockEnd(linhas, moedaHeader, 2);
                List<String> faltantes = new ArrayList<>();
                for (var campo : moeda.getValue().entrySet())
                    if (!hasKey(linhas, moedaHeader + 1, fim, 4, campo.getKey()))
                        faltantes.add("    " + campo.getKey() + ": " + quote(campo.getValue()));
                linhas.addAll(moedaHeader + 1, faltantes);
            }
        }
        return String.join("\n", linhas);
    }

    private static void appendBloco(List<String> linhas, String bloco) {
        while (!linhas.isEmpty() && linhas.get(linhas.size() - 1).isBlank())
            linhas.remove(linhas.size() - 1);
        linhas.add("");
        for (String l : bloco.split("\n")) linhas.add(l);
    }

    private static int findHeader(List<String> linhas, String nome, int indent) {
        return findHeader(linhas, nome, indent, 0, linhas.size());
    }

    private static int findHeader(List<String> linhas, String nome, int indent,
                                  int from, int to) {
        String prefixo = " ".repeat(indent) + nome + ":";
        for (int i = from; i < to && i < linhas.size(); i++)
            if (linhas.get(i).startsWith(prefixo)
                    && linhas.get(i).substring(prefixo.length()).isBlank())
                return i;
        return -1;
    }

    /** Fim do bloco: próxima linha não-vazia com indent <= o do header. */
    private static int blockEnd(List<String> linhas, int header, int indent) {
        for (int i = header + 1; i < linhas.size(); i++) {
            String l = linhas.get(i);
            if (l.isBlank() || l.stripLeading().startsWith("#")) continue;
            int ind = l.length() - l.stripLeading().length();
            if (ind <= indent) return i;
        }
        return linhas.size();
    }

    private static boolean hasKey(List<String> linhas, int from, int to,
                                  int indent, String chave) {
        String prefixo = " ".repeat(indent) + chave + ":";
        for (int i = from; i < to && i < linhas.size(); i++)
            if (linhas.get(i).startsWith(prefixo)) return true;
        return false;
    }

    // ---------- leitura ----------
    private String get(String secao, String chave) {
        String v = yaml.getString(secao + "." + chave);
        if (v != null) return v;
        Map<String, String> padrao = PADROES.get(secao);
        return padrao != null ? padrao.getOrDefault(chave, chave) : chave;
    }

    public String texto(String chave) { return get("textos", chave); }
    public String status(String chave) { return get("status", chave); }

    public String statusToggle(boolean possui, boolean ligado) {
        if (!possui) return status("nao-possui");
        return status(ligado ? "possui-ativado" : "possui-desativado");
    }

    public String nomeUpgrade(String id) {
        String v = yaml.getString("nomes-upgrades." + id);
        if (v != null && !v.isBlank()) return v;
        return PADROES.get("nomes-upgrades").getOrDefault(id, prettify(id));
    }

    /** Nome do mob do variaveis.yml, ou null se o tipo não estiver lá. */
    public String nomeMob(String entityType) {
        if (entityType == null || entityType.isBlank()) return null;
        String v = yaml.getString("nomes-mobs." + entityType.toUpperCase(Locale.ROOT));
        return v != null && !v.isBlank() ? v : null;
    }

    public String moedaNome(String moeda) {
        String v = yaml.getString("moedas." + moeda.toLowerCase(Locale.ROOT) + ".nome");
        return v != null && !v.isBlank() ? v : prettify(moeda);
    }

    /** Símbolo sozinho da moeda ({simbolo}), do variaveis.yml. */
    public String moedaSimbolo(String moeda) {
        return moedaCampo(moeda, "simbolo", "");
    }

    private String moedaCampo(String moeda, String campo, String padrao) {
        String v = yaml.getString("moedas." + moeda.toLowerCase(Locale.ROOT) + "." + campo);
        if (v != null) return v;
        Map<String, String> m = MOEDAS.get(moeda.toLowerCase(Locale.ROOT));
        return m != null ? m.getOrDefault(campo, padrao) : padrao;
    }

    /** Número no formato da moeda, sem símbolo (1.234). */
    public String formatNumero(String moeda, BigDecimal valor) {
        int casas = parseInt(moedaCampo(moeda, "casas-decimais", "0"), 0);
        casas = Math.max(0, Math.min(6, casas));
        String milhar = get("formato-numeros", "separador-milhar");
        String decimal = get("formato-numeros", "separador-decimal");
        java.text.DecimalFormatSymbols sym = new java.text.DecimalFormatSymbols(Locale.ROOT);
        sym.setGroupingSeparator(milhar.isEmpty() ? '.' : milhar.charAt(0));
        sym.setDecimalSeparator(decimal.isEmpty() ? ',' : decimal.charAt(0));
        java.text.DecimalFormat fmt = new java.text.DecimalFormat(
                casas == 0 ? "#,##0" : "#,##0." + "0".repeat(casas), sym);
        return fmt.format(valor);
    }

    public String formatNumero(String moeda, long valor) {
        return formatNumero(moeda, BigDecimal.valueOf(valor));
    }

    /** Valor com símbolo na posição configurada (45 ✦ / ✦ 45). */
    public String formatValor(String moeda, BigDecimal valor) {
        String numero = formatNumero(moeda, valor);
        String simbolo = moedaCampo(moeda, "simbolo", "");
        if (simbolo.isBlank()) return numero;
        String espaco = Boolean.parseBoolean(moedaCampo(moeda, "espaco", "true")) ? " " : "";
        return "antes".equalsIgnoreCase(moedaCampo(moeda, "posicao", "depois"))
                ? simbolo + espaco + numero
                : numero + espaco + simbolo;
    }

    public String formatValor(String moeda, long valor) {
        return formatValor(moeda, BigDecimal.valueOf(valor));
    }

    /** ID cru -> legível (WITHER_SKELETON -> Wither Skeleton). */
    public static String prettify(String id) {
        if (id == null || id.isBlank()) return "?";
        StringBuilder sb = new StringBuilder();
        for (String parte : id.toLowerCase(Locale.ROOT).split("[_-]")) {
            if (parte.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(parte.charAt(0))).append(parte.substring(1));
        }
        return sb.length() == 0 ? id : sb.toString();
    }

    private static int parseInt(String raw, int fallback) {
        try { return Integer.parseInt(raw.trim()); } catch (Exception e) { return fallback; }
    }
}
