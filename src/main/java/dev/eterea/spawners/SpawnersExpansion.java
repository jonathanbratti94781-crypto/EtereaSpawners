package dev.eterea.spawners;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

/**
 * Placeholders: %etereaspawners_essencia%, %etereaspawners_cash% e as
 * versões _formatado (com símbolo, pelo variaveis.yml).
 */
public final class SpawnersExpansion extends PlaceholderExpansion {
    private final EtereaSpawners plugin;

    public SpawnersExpansion(EtereaSpawners plugin) { this.plugin = plugin; }

    @Override public @NotNull String getIdentifier() { return "etereaspawners"; }
    @Override public @NotNull String getAuthor() { return "BrattiMc"; }
    @Override public @NotNull String getVersion() { return plugin.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        String moeda = params.toLowerCase().replace("_formatado", "");
        if (moeda.equals("essencia") || moeda.equals("cash")) {
            java.math.BigDecimal bal = plugin.economy()
                    .balance(player.getUniqueId(), moeda);
            if (bal == null) return "0";
            return params.toLowerCase().endsWith("_formatado")
                    ? plugin.settings().variaveis.formatValor(moeda, bal)
                    : plugin.settings().variaveis.formatNumero(moeda, bal);
        }
        return null;
    }
}
