package dev.eterea.spawners;

import java.util.LinkedHashMap;
import java.util.Map;

/** Upgrades de um spawner (uma linha no SQLite, chave = mundo,x,y,z). */
public final class SpawnerData {
    public String world;
    public int x, y, z;
    public String type = "";
    public int quantidade;
    public int velocidadeMinima;
    public int velocidadeMaxima;
    // Posse dos toggles (comprado uma vez, nunca recobra).
    public boolean semIa;
    public boolean silencioso;
    public boolean ignorarLuz;
    public boolean ignorarCondicoes;
    // Ligado/desligado do toggle comprado (1.1.0). Registro antigo
    // (1.0.0) migra com tudo ligado: quem comprou, estava valendo.
    public boolean semIaAtivo = true;
    public boolean silenciosoAtivo = true;
    public boolean ignorarLuzAtivo = true;
    public boolean ignorarCondicoesAtivo = true;
    public int baseDelayMin;
    public int baseDelayMax;
    public long investidoEssencia;
    public long investidoCash;

    public SpawnerData() {}

    public SpawnerData(String world, int x, int y, int z, String type) {
        this.world = world; this.x = x; this.y = y; this.z = z; this.type = type;
    }

    public String key() { return world + "," + x + "," + y + "," + z; }

    public int level(String upgrade) {
        return switch (upgrade) {
            case "quantidade" -> quantidade;
            case "velocidade-minima" -> velocidadeMinima;
            case "velocidade-maxima" -> velocidadeMaxima;
            default -> 0;
        };
    }

    public void setLevel(String upgrade, int level) {
        switch (upgrade) {
            case "quantidade" -> quantidade = level;
            case "velocidade-minima" -> velocidadeMinima = level;
            case "velocidade-maxima" -> velocidadeMaxima = level;
            default -> { }
        }
    }

    /** Comprado (posse), independente de ligado/desligado. */
    public boolean owns(String toggle) {
        return switch (toggle) {
            case "sem-ia" -> semIa;
            case "silencioso" -> silencioso;
            case "ignorar-luz" -> ignorarLuz;
            case "ignorar-condicoes" -> ignorarCondicoes;
            default -> false;
        };
    }

    public void setOwns(String toggle, boolean value) {
        switch (toggle) {
            case "sem-ia" -> semIa = value;
            case "silencioso" -> silencioso = value;
            case "ignorar-luz" -> ignorarLuz = value;
            case "ignorar-condicoes" -> ignorarCondicoes = value;
            default -> { }
        }
    }

    /** Interruptor do toggle comprado (só vale se possuir). */
    public boolean switchOn(String toggle) {
        return switch (toggle) {
            case "sem-ia" -> semIaAtivo;
            case "silencioso" -> silenciosoAtivo;
            case "ignorar-luz" -> ignorarLuzAtivo;
            case "ignorar-condicoes" -> ignorarCondicoesAtivo;
            default -> false;
        };
    }

    public void setSwitch(String toggle, boolean value) {
        switch (toggle) {
            case "sem-ia" -> semIaAtivo = value;
            case "silencioso" -> silenciosoAtivo = value;
            case "ignorar-luz" -> ignorarLuzAtivo = value;
            case "ignorar-condicoes" -> ignorarCondicoesAtivo = value;
            default -> { }
        }
    }

    /** Efeito valendo agora: comprado E ligado. */
    public boolean toggle(String toggle) {
        return owns(toggle) && switchOn(toggle);
    }

    /** Compat: define posse (ligar junto quando compra/admin liga). */
    public void setToggle(String toggle, boolean value) {
        setOwns(toggle, value);
        if (value) setSwitch(toggle, true);
    }

    public boolean isEmpty() {
        return quantidade == 0 && velocidadeMinima == 0 && velocidadeMaxima == 0
                && !semIa && !silencioso && !ignorarLuz && !ignorarCondicoes;
    }

    /** Serialização compacta p/ PDC do item (silk touch). */
    public String serialize() {
        return quantidade + ";" + velocidadeMinima + ";" + velocidadeMaxima + ";"
                + (semIa ? 1 : 0) + ";" + (silencioso ? 1 : 0) + ";"
                + (ignorarLuz ? 1 : 0) + ";" + (ignorarCondicoes ? 1 : 0) + ";"
                + investidoEssencia + ";" + investidoCash + ";"
                + (semIaAtivo ? 1 : 0) + ";" + (silenciosoAtivo ? 1 : 0) + ";"
                + (ignorarLuzAtivo ? 1 : 0) + ";" + (ignorarCondicoesAtivo ? 1 : 0);
    }

    public static SpawnerData deserialize(String world, int x, int y, int z,
                                          String type, String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] p = raw.split(";");
        if (p.length < 7) return null;
        try {
            SpawnerData d = new SpawnerData(world, x, y, z, type);
            d.quantidade = Integer.parseInt(p[0]);
            d.velocidadeMinima = Integer.parseInt(p[1]);
            d.velocidadeMaxima = Integer.parseInt(p[2]);
            d.semIa = "1".equals(p[3]);
            d.silencioso = "1".equals(p[4]);
            d.ignorarLuz = "1".equals(p[5]);
            d.ignorarCondicoes = "1".equals(p[6]);
            if (p.length > 7) d.investidoEssencia = Long.parseLong(p[7]);
            if (p.length > 8) d.investidoCash = Long.parseLong(p[8]);
            // Item antigo (1.0.0) sem os interruptores: tudo ligado.
            if (p.length > 9) d.semIaAtivo = "1".equals(p[9]);
            if (p.length > 10) d.silenciosoAtivo = "1".equals(p[10]);
            if (p.length > 11) d.ignorarLuzAtivo = "1".equals(p[11]);
            if (p.length > 12) d.ignorarCondicoesAtivo = "1".equals(p[12]);
            return d;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Placeholders crus; o texto final vem do variaveis.yml. */
    public Map<String, String> placeholders(Variaveis v) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("quantidade", String.valueOf(quantidade));
        m.put("velocidade-minima", String.valueOf(velocidadeMinima));
        m.put("velocidade-maxima", String.valueOf(velocidadeMaxima));
        for (String t : Settings.TOGGLES) {
            m.put(t, v.statusToggle(owns(t), switchOn(t)));
            m.put(t + "-possui", owns(t) ? v.texto("sim") : v.texto("nao"));
            m.put(t + "-ligado", toggle(t) ? v.texto("sim") : v.texto("nao"));
        }
        return m;
    }
}
