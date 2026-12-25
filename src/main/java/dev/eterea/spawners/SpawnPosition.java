package dev.eterea.spawners;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Posição visível para o mob com Ignorar Condições.
 *
 * O RoseStacker escolhe um bloco candidato no alcance do spawner e
 * testa as condições nele. A tag "air" (que ele sempre acrescenta)
 * exige que os blocos que intersectam o mob sejam ar/não-oclusivos.
 * Na 1.0.0 o filtro removia TODAS as tags, inclusive "air" — por isso
 * o mob nascia dentro da terra. Na 1.1.0 "air" (e o teto de entidades
 * próximas) são mantidas e, como rede de segurança, quem nascer
 * dentro de bloco sólido é realocado para o espaço livre mais perto
 * do spawner, dentro do alcance de spawn.
 */
public final class SpawnPosition {
    private SpawnPosition() {}

    /** Deslocamento de bloco candidato em relação ao spawner. */
    public record Offset(int dx, int dy, int dz) {
        double dist2() { return dx * dx + dy * dy + dz * dz; }
    }

    /**
     * Candidatos em volta do spawner, do mais perto para o mais longe.
     * Alcance horizontal = spawnRange do RoseStacker; vertical curto
     * (-1..+2) para nascer na altura do spawner, visível, sem cair de
     * longe nem subir teto acima.
     */
    public static List<Offset> candidates(int spawnRange) {
        int r = Math.max(1, Math.min(8, spawnRange));
        List<Offset> out = new ArrayList<>();
        for (int dy = -1; dy <= 2; dy++)
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue; // o próprio spawner
                    out.add(new Offset(dx, dy, dz));
                }
        out.sort(Comparator.comparingDouble(Offset::dist2)
                .thenComparingInt(o -> Math.abs(o.dy())));
        return out;
    }

    /** Primeiro candidato livre, ou null se nenhum servir. */
    public static Offset firstFree(int spawnRange, Predicate<Offset> livre) {
        for (Offset o : candidates(spawnRange))
            if (livre.test(o)) return o;
        return null;
    }

    /** Tags que o Ignorar Condições mantém de propósito. */
    public static boolean keepTag(String simpleName) {
        return simpleName.equals("AirConditionTag")
                || simpleName.equals("MaxNearbyEntityConditionTag");
    }
}
