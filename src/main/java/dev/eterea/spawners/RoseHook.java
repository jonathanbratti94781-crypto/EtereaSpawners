package dev.eterea.spawners;

import dev.rosewood.rosestacker.api.RoseStackerAPI;
import dev.rosewood.rosestacker.nms.spawner.StackedSpawnerTile;
import dev.rosewood.rosestacker.stack.StackedSpawner;
import dev.rosewood.rosestacker.stack.settings.SpawnerStackSettings;
import org.bukkit.block.Block;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ponte com o RoseStacker.
 *
 * O RoseStacker sobrescreve delay/quantidade/alcances a partir do
 * config global em updateSpawnerProperties (criar/empilhar/mudar
 * tamanho). Por isso os upgrades vivem no nosso SQLite e são
 * REAPLICADOS depois de cada update dele.
 *
 * Ignorar luz/condições: as condições vêm de SpawnerStackSettings
 * (compartilhado por tipo de mob). Para valer só num spawner,
 * clonamos o objeto de settings daquele spawner pelo CONSTRUTOR
 * REAL do RoseStacker (mesma config raiz + mesmo tipo), filtramos
 * a lista de condições do clone e
 * trocamos a referência interna do StackedSpawner. O objeto
 * original (compartilhado) nunca é mutado. Se a reflexão falhar
 * numa versão futura, retornamos false e a compra é recusada
 * sem cobrar (fail-closed) — nunca vendemos o que não funciona.
 */
public final class RoseHook {
    private final EtereaSpawners plugin;
    /** Settings originais por localização, para restaurar. */
    private final Map<String, SpawnerStackSettings> originais = new HashMap<>();
    /** Clone já aplicado por localização + assinatura do filtro.
     *  Sem isto, TODA reaplicação (comprar Quantidade/Velocidade,
     *  abrir GUI, empilhar) clonava de novo — foi assim que a compra
     *  de Velocidade caiu no clone/Unsafe e derrubou a JVM. */
    private final Map<String, SpawnerStackSettings> clones = new HashMap<>();
    private final Map<String, String> assinaturas = new HashMap<>();
    private boolean tecnicaOk = true;
    private boolean tecnicaTestada;

    private static final Set<String> TAGS_LUZ = Set.of(
            "DarknessConditionTag", "LightnessConditionTag",
            "TotalDarknessConditionTag", "NoSkylightAccessConditionTag",
            "SkylightAccessConditionTag");
    // Mantidas mesmo com ignorar-condições (ver SpawnPosition):
    // AirConditionTag (espaço livre p/ o mob, senão nasce dentro da
    // terra) e MaxNearbyEntityConditionTag (teto de entidades).

    public RoseHook(EtereaSpawners plugin) { this.plugin = plugin; }

    public StackedSpawner stackedSpawner(Block block) {
        try {
            return RoseStackerAPI.getInstance().getStackedSpawner(block);
        } catch (Throwable e) {
            return null;
        }
    }

    public boolean tecnicaCondicoesOk() { return tecnicaOk; }

    /**
     * Reaplica delay mínimo/máximo e o filtro de condições.
     * Quantidade entra no PreStackedSpawnerSpawnEvent.
     * Retorna false se o filtro de condições era necessário e falhou.
     */
    public boolean apply(StackedSpawner spawner, SpawnerData data) {
        Settings s = plugin.settings();
        StackedSpawnerTile tile = spawner.getSpawnerTile();
        SpawnerStackSettings settings = spawner.getStackSettings();

        // Config dele: delays por tipo em -1 (vale o global). A base
        // real é o que o RoseStacker pôs no tile; capturamos quando
        // o nível é 0 (tile = global) e guardamos no registro.
        if (data.velocidadeMinima == 0 && tile.getMinSpawnDelay() > 0)
            data.baseDelayMin = tile.getMinSpawnDelay();
        if (data.velocidadeMaxima == 0 && tile.getMaxSpawnDelay() > 0)
            data.baseDelayMax = tile.getMaxSpawnDelay();
        Settings.UpgradeCfg velMin = s.upgrades.get("velocidade-minima");
        Settings.UpgradeCfg velMax = s.upgrades.get("velocidade-maxima");
        // Base real do tile/RoseStacker manda; delay-base do config é
        // só o fallback quando a base real é desconhecida (-1).
        int baseMin = data.baseDelayMin > 0 ? data.baseDelayMin
                : settings.getMinSpawnDelay() > 0 ? settings.getMinSpawnDelay()
                : velMin.delayBase();
        int baseMax = data.baseDelayMax > 0 ? data.baseDelayMax
                : settings.getMaxSpawnDelay() > 0 ? settings.getMaxSpawnDelay()
                : velMax.delayBase();
        int effMin = UpgradeMath.effectiveDelay(baseMin, velMin.reducaoTicksPorNivel(),
                data.velocidadeMinima, velMin.delayMinimo());
        int effMax = UpgradeMath.effectiveDelay(baseMax, velMax.reducaoTicksPorNivel(),
                data.velocidadeMaxima, velMax.delayMinimo());
        if (effMax < effMin) effMax = effMin;
        tile.setMinSpawnDelay(effMin);
        tile.setMaxSpawnDelay(effMax);
        if (tile.getDelay() > effMax) tile.setDelay(effMax);

        return applyConditions(spawner, data);
    }

    private boolean applyConditions(StackedSpawner spawner, SpawnerData data) {
        String key = data.key();
        // Efetivo = comprado E ligado; desligado volta ao padrão dele.
        if (!data.toggle("ignorar-luz") && !data.toggle("ignorar-condicoes")) {
            SpawnerStackSettings original = originais.remove(key);
            clones.remove(key);
            assinaturas.remove(key);
            if (original != null) {
                try { setSettings(spawner, original); } catch (Exception ignored) {}
            }
            return true;
        }
        String assinatura = data.toggle("ignorar-luz") + "/" + data.toggle("ignorar-condicoes");
        SpawnerStackSettings atual = spawner.getStackSettings();
        // Já filtrado e o RoseStacker não trocou o settings: nada a
        // fazer. Comprar nível/GUI/reaplicar NÃO clona de novo.
        if (atual == clones.get(key) && assinatura.equals(assinaturas.get(key)))
            return true;
        try {
            // Se o atual não é nosso clone nem o original guardado, o
            // RoseStacker substituiu o settings (stack/chunk/reload):
            // o atual vira o novo original.
            SpawnerStackSettings original = atual == clones.get(key)
                    ? originais.getOrDefault(key, atual) : atual;
            SpawnerStackSettings clone = cloneSettings(original);
            List<?> requirements = (List<?>) field(clone, "spawnRequirements").get(clone);
            List<Object> filtradas = new ArrayList<>();
            for (Object tag : requirements) {
                String nome = tag.getClass().getSimpleName();
                if (data.toggle("ignorar-condicoes")) {
                    // Ignora bloco/luz/bioma/etc., mas mantém espaço
                    // livre (air) e o teto de entidades próximas.
                    if (SpawnPosition.keepTag(nome)) filtradas.add(tag);
                    continue;
                }
                if (data.toggle("ignorar-luz") && TAGS_LUZ.contains(nome)) continue;
                filtradas.add(tag);
            }
            setField(clone, "spawnRequirements", filtradas);
            originais.put(key, original);
            clones.put(key, clone);
            assinaturas.put(key, assinatura);
            setSettings(spawner, clone);
            if (!tecnicaTestada) {
                tecnicaTestada = true;
                plugin.getLogger().info("Ignorar luz/condições ativo via clone de "
                        + "settings por spawner (RoseStacker "
                        + plugin.getServer().getPluginManager()
                                .getPlugin("RoseStacker").getPluginMeta().getVersion() + ").");
            }
            return true;
        } catch (Throwable e) {
            tecnicaOk = false;
            plugin.getLogger().warning("Falha ao filtrar condições do spawner " + key
                    + " (" + e + "). Ignorar luz/condições desativado nesta versão "
                    + "do RoseStacker; compras desses toggles serão recusadas.");
            return false;
        }
    }

    public void forget(String key) {
        originais.remove(key);
        clones.remove(key);
        assinaturas.remove(key);
    }

    private void setSettings(StackedSpawner spawner, SpawnerStackSettings settings)
            throws Exception {
        field(spawner, "stackSettings").set(spawner, settings);
    }

    /**
     * Clone seguro, SEM sun.misc.Unsafe (a 1.1.0 usava
     * allocateInstance/putObject e derrubou a JVM do servidor com
     * EXCEPTION_ACCESS_VIOLATION no Java 25). Aqui o clone nasce pelo
     * construtor público real do SpawnerStackSettings, lendo a mesma
     * config raiz do RoseStacker e o mesmo tipo de spawner — logo
     * todos os campos finais nascem com os mesmos valores do
     * original. Só a lista de condições do clone é trocada depois,
     * via reflexão comum (Field.set em campo final de instância,
     * módulo sem nome: no máximo lança exceção, nunca crasha a JVM).
     * Qualquer falha vira exceção e o chamador recusa sem cobrar.
     */
    private SpawnerStackSettings cloneSettings(SpawnerStackSettings original) throws Exception {
        Object section = field(original, "settingsConfiguration").get(original);
        Object root = section.getClass().getMethod("getRoot").invoke(section);
        // getRoot() devolve o YamlConfiguration cru; reconstruímos um
        // CommentedFileConfiguration independente a partir dele, para
        // o construtor ler os mesmos valores sem tocar no config real
        // do RoseStacker (setDefaults escreve só na cópia).
        String yaml = (String) root.getClass().getMethod("saveToString").invoke(root);
        Class<?> configClass = Class.forName(
                "dev.rosewood.rosestacker.lib.rosegarden.config.CommentedFileConfiguration");
        Object rootCopy = configClass
                .getMethod("loadConfiguration", java.io.Reader.class)
                .invoke(null, new java.io.StringReader(yaml));
        SpawnerStackSettings clone = SpawnerStackSettings.class
                .getConstructor(configClass,
                        Class.forName("dev.rosewood.rosestacker.nms.spawner.SpawnerType"))
                .newInstance(rootCopy, original.getSpawnerType());
        // Sanidade: o clone tem que nascer igual ao original.
        if (clone.getSpawnerType() != original.getSpawnerType()
                || clone.getMinSpawnDelay() != original.getMinSpawnDelay()
                || clone.getMaxSpawnDelay() != original.getMaxSpawnDelay()
                || clone.getSpawnRange() != original.getSpawnRange()
                || clone.getMaxStackSize() != original.getMaxStackSize()
                || clone.getSpawnRequirements().size()
                        != original.getSpawnRequirements().size())
            throw new IllegalStateException("clone de settings divergiu do original");
        return clone;
    }

    private Field field(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    /** Reflexão comum; campo final de instância aceita set após
     *  setAccessible em módulo sem nome. Falha = exceção (fail-closed),
     *  nunca crash nativo. */
    private void setField(Object target, String name, Object value) throws Exception {
        field(target, name).set(target, value);
    }
}
