package dev.eterea.spawners;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Provedor de economia (softdepend, tudo por reflexão):
 *
 * 1. EtereaEconomy presente -> manda ele: saldo pela API, débito pelo
 *    comando customizável do config (comportamento da 1.0.0).
 * 2. Sem EtereaEconomy, com Vault -> saldo/débito pela API do Vault.
 *    Vault é moeda única: as moedas do config listadas em
 *    pagamento.vault.moedas debitam todas do mesmo saldo Vault;
 *    moeda fora da lista é recusada sem cobrar (fail-closed).
 * 3. Sem nenhum -> nenhuma compra cobra (fail-closed se
 *    exigir-economia: true).
 *
 * pagamento.provedor: auto (padrão) | eterea | vault força um deles.
 */
public final class EconomyHook {

    public enum Provider { ETEREA, VAULT, NENHUM }

    private final EtereaSpawners plugin;
    private Object etereaApi;
    private Object vaultApi;
    private boolean warnedMissing;

    public EconomyHook(EtereaSpawners plugin) { this.plugin = plugin; }

    public Provider provider() {
        String forcado = plugin.settings().provedorPagamento;
        if ("eterea".equalsIgnoreCase(forcado))
            return etereaAvailable() ? Provider.ETEREA : Provider.NENHUM;
        if ("vault".equalsIgnoreCase(forcado))
            return vaultAvailable() ? Provider.VAULT : Provider.NENHUM;
        if (etereaAvailable()) return Provider.ETEREA;
        if (vaultAvailable()) return Provider.VAULT;
        return Provider.NENHUM;
    }

    public String providerName() {
        return switch (provider()) {
            case ETEREA -> "EtereaEconomy";
            case VAULT -> "Vault (fallback)";
            case NENHUM -> "nenhum";
        };
    }

    // ---------- EtereaEconomy ----------
    public boolean etereaAvailable() {
        if (etereaApi != null) return true;
        try {
            Class<?> apiClass = Class.forName("dev.eterea.economy.api.EconomyAPI");
            RegisteredServiceProvider<?> rsp =
                    Bukkit.getServicesManager().getRegistration(apiClass);
            if (rsp != null) etereaApi = rsp.getProvider();
        } catch (Throwable ignored) {
            etereaApi = null;
        }
        return etereaApi != null;
    }

    public boolean hasCurrency(String currency) {
        if (!etereaAvailable()) return false;
        try {
            Object result = etereaApi.getClass()
                    .getMethod("hasCurrency", String.class).invoke(etereaApi, currency);
            return Boolean.TRUE.equals(result);
        } catch (Throwable e) {
            return false;
        }
    }

    // ---------- Vault ----------
    public boolean vaultAvailable() {
        if (vaultApi != null) return true;
        try {
            Class<?> apiClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp =
                    Bukkit.getServicesManager().getRegistration(apiClass);
            if (rsp != null) vaultApi = rsp.getProvider();
        } catch (Throwable ignored) {
            vaultApi = null;
        }
        return vaultApi != null;
    }

    /** Moeda aceita pelo provedor ativo? (Vault: só as mapeadas.) */
    public boolean currencyAccepted(String currency) {
        return switch (provider()) {
            case ETEREA -> hasCurrency(currency);
            case VAULT -> plugin.settings().vaultMoedas.stream()
                    .anyMatch(currency::equalsIgnoreCase);
            case NENHUM -> false;
        };
    }

    /** Saldo no provedor ativo, ou null se indisponível/moeda recusada. */
    public BigDecimal balance(UUID player, String currency) {
        return switch (provider()) {
            case ETEREA -> etereaBalance(player, currency);
            case VAULT -> vaultBalance(player, currency);
            case NENHUM -> null;
        };
    }

    private BigDecimal etereaBalance(UUID player, String currency) {
        if (!hasCurrency(currency)) return null;
        try {
            Object result = etereaApi.getClass()
                    .getMethod("balance", UUID.class, String.class)
                    .invoke(etereaApi, player, currency);
            return result instanceof BigDecimal bd ? bd : null;
        } catch (Throwable e) {
            return null;
        }
    }

    private BigDecimal vaultBalance(UUID player, String currency) {
        if (!currencyAccepted(currency)) return null;
        try {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(player);
            Object result = vaultApi.getClass()
                    .getMethod("getBalance", OfflinePlayer.class)
                    .invoke(vaultApi, offline);
            return result instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Débito direto no Vault. Retorna true só se o Vault confirmou
     * (transactionSuccess); qualquer falha = false, sem upgrade.
     */
    public boolean withdrawVault(UUID player, String currency, long amount) {
        if (provider() != Provider.VAULT || !currencyAccepted(currency)) return false;
        try {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(player);
            Object response = vaultApi.getClass()
                    .getMethod("withdrawPlayer", OfflinePlayer.class, double.class)
                    .invoke(vaultApi, offline, (double) amount);
            if (response == null) return false;
            Object ok = response.getClass().getMethod("transactionSuccess").invoke(response);
            return Boolean.TRUE.equals(ok);
        } catch (Throwable e) {
            plugin.getLogger().warning("Vault: falha ao debitar " + amount
                    + " (" + currency + "): " + e);
            return false;
        }
    }

    public boolean warnOnceMissing() {
        if (warnedMissing) return false;
        warnedMissing = true;
        return true;
    }
}
