package dev.eterea.spawners;

/**
 * Matemática pura de custo/efeito (testável sem servidor).
 *
 * Custo do próximo nível = valor-do-spawner / divisor x fator
 *   x multiplicadorNivel^(nível atual) x tamanhoPilha^expoentePilha,
 * arredondado para cima, mínimo 1.
 */
public final class UpgradeMath {
    private UpgradeMath() {}

    public static long levelCost(long spawnerValue, double divisor, double factor,
                                 double levelMultiplier, double stackExponent,
                                 int currentLevel, int stackSize) {
        if (spawnerValue <= 0 || divisor <= 0) return 1;
        double cost = (spawnerValue / divisor) * factor
                * Math.pow(levelMultiplier, Math.max(0, currentLevel))
                * Math.pow(Math.max(1, stackSize), stackExponent);
        return Math.max(1, (long) Math.ceil(cost - 1e-9));
    }

    public static long toggleCost(long baseCost, boolean multiplyStack, int stackSize) {
        long cost = multiplyStack ? baseCost * Math.max(1, stackSize) : baseCost;
        return Math.max(0, cost);
    }

    /**
     * Delay efetivo linear em ticks: base real menos passo x nível,
     * nunca abaixo do piso nem acima da base. Base menor que o piso
     * fica na base (upgrade não aumenta delay).
     */
    public static int effectiveDelay(int baseDelay, int reductionTicksPerLevel,
                                     int level, int floor) {
        if (baseDelay <= 0) return baseDelay;
        long value = (long) baseDelay
                - (long) Math.max(0, reductionTicksPerLevel) * Math.max(0, level);
        int piso = Math.min(Math.max(0, floor), baseDelay);
        return (int) Math.max(piso, Math.min(baseDelay, value));
    }

    /** Segundos de um delay em ticks, PT-BR, sem zero à toa (190 -> "9,5"). */
    public static String delaySeconds(int ticks) {
        double seconds = Math.max(0, ticks) / 20.0;
        if (seconds == Math.rint(seconds)) return String.valueOf((long) seconds);
        return String.format(java.util.Locale.ROOT, "%.2f", seconds)
                .replaceAll("0+$", "").replaceAll("\\.$", "").replace('.', ',');
    }

    /** Mobs extras por geração. */
    public static int quantityBonus(int effectPerLevel, int level) {
        return Math.max(0, effectPerLevel) * Math.max(0, level);
    }
}
