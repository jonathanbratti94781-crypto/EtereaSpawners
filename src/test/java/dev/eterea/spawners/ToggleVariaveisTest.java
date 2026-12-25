package dev.eterea.spawners;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ToggleVariaveisTest {

    @Test
    void compradoLigaDesligaSemPerderPosse() {
        SpawnerData d = new SpawnerData("world", 0, 0, 0, "PIG");
        assertFalse(d.owns("sem-ia"));
        assertFalse(d.toggle("sem-ia"));
        d.setToggle("sem-ia", true); // compra
        assertTrue(d.owns("sem-ia"));
        assertTrue(d.toggle("sem-ia"));
        d.setSwitch("sem-ia", false); // desliga: posse fica
        assertTrue(d.owns("sem-ia"));
        assertFalse(d.toggle("sem-ia"));
        assertFalse(d.isEmpty()); // registro não some desligado
        d.setSwitch("sem-ia", true); // religa sem recobrar
        assertTrue(d.toggle("sem-ia"));
    }

    @Test
    void serializacaoGuardaInterruptorEItemAntigoMigraLigado() {
        SpawnerData d = new SpawnerData("world", 1, 2, 3, "PIG");
        d.setToggle("ignorar-condicoes", true);
        d.setSwitch("ignorar-condicoes", false);
        d.setToggle("ignorar-luz", true);
        SpawnerData back = SpawnerData.deserialize("world", 9, 9, 9, "PIG", d.serialize());
        assertTrue(back.owns("ignorar-condicoes"));
        assertFalse(back.toggle("ignorar-condicoes"));
        assertTrue(back.toggle("ignorar-luz"));

        // Item da 1.0.0: sem os campos de interruptor -> tudo ligado.
        SpawnerData antigo = SpawnerData.deserialize("world", 0, 0, 0, "PIG",
                "0;0;0;1;0;1;1;0;75");
        assertTrue(antigo.toggle("sem-ia"));
        assertTrue(antigo.toggle("ignorar-luz"));
        assertTrue(antigo.toggle("ignorar-condicoes"));
    }

    @Test
    void ignorarCondicoesMantemArETeto() {
        assertTrue(SpawnPosition.keepTag("AirConditionTag"));
        assertTrue(SpawnPosition.keepTag("MaxNearbyEntityConditionTag"));
        assertFalse(SpawnPosition.keepTag("DarknessConditionTag"));
        assertFalse(SpawnPosition.keepTag("BlockConditionTag"));
        assertFalse(SpawnPosition.keepTag("BiomeConditionTag"));
        assertFalse(SpawnPosition.keepTag("FluidConditionTag"));
    }

    @Test
    void posicaoLivreMaisPertoDoSpawner() {
        // Só livre a 2 blocos no eixo x, mesma altura.
        SpawnPosition.Offset spot = SpawnPosition.firstFree(4,
                o -> o.dx() == 2 && o.dy() == 0 && o.dz() == 0);
        assertNotNull(spot);
        assertEquals(2, spot.dx());
        // Nada livre -> null (não teleporta pra dentro da terra).
        assertNull(SpawnPosition.firstFree(4, o -> false));
        // Candidatos nunca são o próprio bloco do spawner.
        assertTrue(SpawnPosition.candidates(4).stream()
                .noneMatch(o -> o.dx() == 0 && o.dy() == 0 && o.dz() == 0));
    }

    @Test
    void variaveisPadraoPtBr(@TempDir Path dir) throws Exception {
        Variaveis v = Variaveis.load(dir.toFile());
        assertTrue(new File(dir.toFile(), "variaveis.yml").exists());
        assertEquals("Porco", v.nomeMob("PIG"));
        assertEquals("Esqueleto Wither", v.nomeMob("WITHER_SKELETON"));
        assertNull(v.nomeMob("WARDEN")); // fora da lista: fallback RoseStacker
        assertEquals("Ignorar Condições", v.nomeUpgrade("ignorar-condicoes"));
        assertEquals("Essência", v.moedaNome("essencia"));
        assertEquals("45 ✦", v.formatValor("essencia", 45));
        assertEquals("✦", v.moedaSimbolo("essencia"));
        assertEquals("◆", v.moedaSimbolo("cash"));
        assertEquals("1.234 ◆", v.formatValor("cash", 1234));
        assertEquals("&aJá possui ▪ Ativado", v.statusToggle(true, true));
        assertEquals("&eJá possui ▪ Desativado", v.statusToggle(true, false));
        assertEquals("&cNão possui", v.statusToggle(false, true));
    }

    @Test
    void variaveisAppendPreservaEdicao(@TempDir Path dir) throws Exception {
        File f = new File(dir.toFile(), "variaveis.yml");
        Files.writeString(f.toPath(), """
                textos:
                  sim: 'SIM!'
                moedas:
                  essencia:
                    simbolo: 'E'
                """);
        Variaveis v = Variaveis.load(dir.toFile());
        assertEquals("SIM!", v.texto("sim"));          // edição mantida
        assertEquals("Não", v.texto("nao"));           // chave nova entrou
        assertEquals("Porco", v.nomeMob("PIG"));       // seção nova entrou
        assertEquals("45 E", v.formatValor("essencia", 45)); // símbolo dele
        assertEquals("E", v.moedaSimbolo("essencia"));
        assertEquals("Essência", v.moedaNome("essencia"));    // campo novo
        String texto = Files.readString(f.toPath());
        assertTrue(texto.contains("SIM!"));
        assertTrue(texto.contains("nomes-mobs:"));
    }

    @Test
    void variaveisQuebradoFalhaSemReescrever(@TempDir Path dir) throws Exception {
        File f = new File(dir.toFile(), "variaveis.yml");
        Files.writeString(f.toPath(), "textos: [quebrado\n");
        assertThrows(Exception.class, () -> Variaveis.load(dir.toFile()));
        assertEquals("textos: [quebrado\n", Files.readString(f.toPath()));
    }
}
