package dev.eterea.spawners;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cores hex &#RRGGBB (por letra, padrão do servidor) + códigos & legados. */
public final class Texts {
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern LEGACY = Pattern.compile("&([0-9a-fk-orA-FK-OR])");

    private Texts() {}

    public static String color(String text) {
        if (text == null) return "";
        Matcher m = HEX.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String hex = m.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) rep.append('§').append(c);
            m.appendReplacement(sb, Matcher.quoteReplacement(rep.toString()));
        }
        m.appendTail(sb);
        return LEGACY.matcher(sb.toString()).replaceAll("§$1");
    }

    public static String fill(String template, Map<String, String> values) {
        String out = template == null ? "" : template;
        for (var e : values.entrySet()) out = out.replace("{" + e.getKey() + "}", e.getValue());
        return color(out);
    }

    /** Número inteiro com separador de milhar PT-BR (1.234). */
    public static String num(long value) {
        return String.format(java.util.Locale.forLanguageTag("pt-BR"), "%,d", value);
    }
}
