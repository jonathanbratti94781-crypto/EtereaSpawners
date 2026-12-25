package dev.eterea.spawners;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

/** Persistência SQLite por localização + cache em memória. */
public final class UpgradeStore {
    private final EtereaSpawners plugin;
    private Connection db;
    private final Map<String, SpawnerData> cache = new HashMap<>();

    public UpgradeStore(EtereaSpawners plugin) { this.plugin = plugin; }

    public void open() throws Exception {
        Class.forName("org.sqlite.JDBC");
        db = DriverManager.getConnection(
                "jdbc:sqlite:" + new File(plugin.getDataFolder(), "spawners.db"));
        try (Statement st = db.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS spawner_upgrades ("
                    + "world TEXT, x INTEGER, y INTEGER, z INTEGER, type TEXT,"
                    + "quantidade INTEGER, velocidade_minima INTEGER,"
                    + "velocidade_maxima INTEGER, sem_ia INTEGER, silencioso INTEGER,"
                    + "ignorar_luz INTEGER, ignorar_condicoes INTEGER,"
                    + "investido_essencia INTEGER, investido_cash INTEGER,"
                    + "base_delay_min INTEGER DEFAULT 0, base_delay_max INTEGER DEFAULT 0,"
                    + "PRIMARY KEY (world, x, y, z))");
        }
        try (Statement st = db.createStatement()) {
            try { st.executeUpdate("ALTER TABLE spawner_upgrades ADD COLUMN base_delay_min INTEGER DEFAULT 0"); } catch (Exception ignored) {}
            try { st.executeUpdate("ALTER TABLE spawner_upgrades ADD COLUMN base_delay_max INTEGER DEFAULT 0"); } catch (Exception ignored) {}
            // 1.1.0: interruptor ligado/desligado de cada toggle comprado.
            // DEFAULT 1 = registro da 1.0.0 migra ligado (era o comportamento).
            for (String col : new String[]{"sem_ia_ativo", "silencioso_ativo",
                    "ignorar_luz_ativo", "ignorar_condicoes_ativo"})
                try { st.executeUpdate("ALTER TABLE spawner_upgrades ADD COLUMN "
                        + col + " INTEGER DEFAULT 1"); } catch (Exception ignored) {}
        }
        try (Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM spawner_upgrades")) {
            while (rs.next()) {
                SpawnerData d = new SpawnerData(rs.getString("world"),
                        rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                        rs.getString("type"));
                d.quantidade = rs.getInt("quantidade");
                d.velocidadeMinima = rs.getInt("velocidade_minima");
                d.velocidadeMaxima = rs.getInt("velocidade_maxima");
                d.semIa = rs.getInt("sem_ia") == 1;
                d.silencioso = rs.getInt("silencioso") == 1;
                d.ignorarLuz = rs.getInt("ignorar_luz") == 1;
                d.ignorarCondicoes = rs.getInt("ignorar_condicoes") == 1;
                d.investidoEssencia = rs.getLong("investido_essencia");
                d.investidoCash = rs.getLong("investido_cash");
                d.baseDelayMin = rs.getInt("base_delay_min");
                d.baseDelayMax = rs.getInt("base_delay_max");
                d.semIaAtivo = rs.getInt("sem_ia_ativo") == 1;
                d.silenciosoAtivo = rs.getInt("silencioso_ativo") == 1;
                d.ignorarLuzAtivo = rs.getInt("ignorar_luz_ativo") == 1;
                d.ignorarCondicoesAtivo = rs.getInt("ignorar_condicoes_ativo") == 1;
                cache.put(d.key(), d);
            }
        }
    }

    public SpawnerData get(String world, int x, int y, int z) {
        return cache.get(world + "," + x + "," + y + "," + z);
    }

    public SpawnerData getOrCreate(String world, int x, int y, int z, String type) {
        SpawnerData d = get(world, x, y, z);
        if (d == null) {
            d = new SpawnerData(world, x, y, z, type);
            cache.put(d.key(), d);
        }
        return d;
    }

    public void save(SpawnerData d) {
        cache.put(d.key(), d);
        try (PreparedStatement ps = db.prepareStatement(
                "INSERT OR REPLACE INTO spawner_upgrades (world,x,y,z,type,quantidade,"
                + "velocidade_minima,velocidade_maxima,sem_ia,silencioso,ignorar_luz,"
                + "ignorar_condicoes,investido_essencia,investido_cash,base_delay_min,"
                + "base_delay_max,sem_ia_ativo,silencioso_ativo,ignorar_luz_ativo,"
                + "ignorar_condicoes_ativo) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, d.world); ps.setInt(2, d.x); ps.setInt(3, d.y); ps.setInt(4, d.z);
            ps.setString(5, d.type);
            ps.setInt(6, d.quantidade); ps.setInt(7, d.velocidadeMinima);
            ps.setInt(8, d.velocidadeMaxima);
            ps.setInt(9, d.semIa ? 1 : 0); ps.setInt(10, d.silencioso ? 1 : 0);
            ps.setInt(11, d.ignorarLuz ? 1 : 0); ps.setInt(12, d.ignorarCondicoes ? 1 : 0);
            ps.setLong(13, d.investidoEssencia); ps.setLong(14, d.investidoCash);
            ps.setInt(15, d.baseDelayMin); ps.setInt(16, d.baseDelayMax);
            ps.setInt(17, d.semIaAtivo ? 1 : 0); ps.setInt(18, d.silenciosoAtivo ? 1 : 0);
            ps.setInt(19, d.ignorarLuzAtivo ? 1 : 0);
            ps.setInt(20, d.ignorarCondicoesAtivo ? 1 : 0);
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().severe("Falha ao salvar upgrades de " + d.key() + ": " + e.getMessage());
        }
    }

    public void delete(String world, int x, int y, int z, String motivo) {
        SpawnerData removed = cache.remove(world + "," + x + "," + y + "," + z);
        if (removed == null) return;
        try (PreparedStatement ps = db.prepareStatement(
                "DELETE FROM spawner_upgrades WHERE world=? AND x=? AND y=? AND z=?")) {
            ps.setString(1, world); ps.setInt(2, x); ps.setInt(3, y); ps.setInt(4, z);
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().severe("Falha ao apagar upgrades: " + e.getMessage());
        }
        plugin.getLogger().info("Registro de upgrades removido em " + removed.key()
                + " (" + removed.type + "): " + motivo);
    }

    public int size() { return cache.size(); }

    public void close() {
        try { if (db != null) db.close(); } catch (Exception ignored) {}
    }
}
