package dev.eterea.spawners;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpgradeMathTest {

    @Test
    void custoAncoraNoValorDoSpawner() {
        // Porco 45000 / 1000 = 45 Essência nível 1 velocidade, pilha 1
        assertEquals(45, UpgradeMath.levelCost(45000, 1000, 1.0, 2.0, 1.0, 0, 1));
        // Wither 8.000.000 / 1000 = 8000
        assertEquals(8000, UpgradeMath.levelCost(8_000_000, 1000, 1.0, 2.0, 1.0, 0, 1));
        // Etéreo 12.000.000 / 1000 = 12000
        assertEquals(12000, UpgradeMath.levelCost(12_000_000, 1000, 1.0, 2.0, 1.0, 0, 1));
    }

    @Test
    void quantidadeCustaUmaVezEMeia() {
        assertEquals(68, UpgradeMath.levelCost(45000, 1000, 1.5, 2.0, 1.0, 0, 1)); // ceil(67.5)
    }

    @Test
    void cadaNivelDobra() {
        assertEquals(45, UpgradeMath.levelCost(45000, 1000, 1.0, 2.0, 1.0, 0, 1));
        assertEquals(90, UpgradeMath.levelCost(45000, 1000, 1.0, 2.0, 1.0, 1, 1));
        assertEquals(180, UpgradeMath.levelCost(45000, 1000, 1.0, 2.0, 1.0, 2, 1));
        assertEquals(720, UpgradeMath.levelCost(45000, 1000, 1.0, 2.0, 1.0, 4, 1));
    }

    @Test
    void custoMultiplicaPelaPilha() {
        // Pilha de 10 paga 10x: o upgrade vale pros 10 spawners
        assertEquals(450, UpgradeMath.levelCost(45000, 1000, 1.0, 2.0, 1.0, 0, 10));
        assertEquals(80000, UpgradeMath.levelCost(8_000_000, 1000, 1.0, 2.0, 1.0, 0, 10));
        // Expoente 0.5 = raiz da pilha
        assertEquals(450, UpgradeMath.levelCost(45000, 1000, 1.0, 2.0, 0.5, 0, 100));
    }

    @Test
    void toggleCusto() {
        assertEquals(20, UpgradeMath.toggleCost(20, false, 10));
        assertEquals(200, UpgradeMath.toggleCost(20, true, 10));
    }

    @Test
    void velocidadeMinimaLinear200a20Em18Niveis() {
        assertEquals(200, UpgradeMath.effectiveDelay(200, 10, 0, 20));
        assertEquals(190, UpgradeMath.effectiveDelay(200, 10, 1, 20));
        assertEquals(150, UpgradeMath.effectiveDelay(200, 10, 5, 20)); // nível antigo vale
        assertEquals(30, UpgradeMath.effectiveDelay(200, 10, 17, 20));
        assertEquals(20, UpgradeMath.effectiveDelay(200, 10, 18, 20));
        assertEquals(20, UpgradeMath.effectiveDelay(200, 10, 99, 20)); // piso segura
    }

    @Test
    void velocidadeMaximaLinear800a60Em19Niveis() {
        assertEquals(800, UpgradeMath.effectiveDelay(800, 40, 0, 60));
        assertEquals(760, UpgradeMath.effectiveDelay(800, 40, 1, 60));
        assertEquals(600, UpgradeMath.effectiveDelay(800, 40, 5, 60));
        assertEquals(80, UpgradeMath.effectiveDelay(800, 40, 18, 60));
        assertEquals(60, UpgradeMath.effectiveDelay(800, 40, 19, 60)); // piso no 19
        assertEquals(60, UpgradeMath.effectiveDelay(800, 40, 99, 60));
    }

    @Test
    void passoAplicaSobreBaseRealDiferente() {
        // Tipo com base 300/1000 no RoseStacker: mesmo passo em ticks.
        assertEquals(250, UpgradeMath.effectiveDelay(300, 10, 5, 20));
        assertEquals(800, UpgradeMath.effectiveDelay(1000, 40, 5, 60));
        // Base menor que o piso nunca sobe.
        assertEquals(50, UpgradeMath.effectiveDelay(50, 10, 5, 60));
        assertEquals(0, UpgradeMath.effectiveDelay(0, 10, 5, 20));
    }

    @Test
    void delayEmSegundosPtBr() {
        assertEquals("1", UpgradeMath.delaySeconds(20));
        assertEquals("3", UpgradeMath.delaySeconds(60));
        assertEquals("9,5", UpgradeMath.delaySeconds(190));
        assertEquals("40", UpgradeMath.delaySeconds(800));
    }

    @Test
    void quantidadeBonus() {
        assertEquals(0, UpgradeMath.quantityBonus(1, 0));
        assertEquals(4, UpgradeMath.quantityBonus(1, 4));
        assertEquals(10, UpgradeMath.quantityBonus(1, 10)); // nível máximo novo
    }

    @Test
    void serializacaoSilkTouch() {
        SpawnerData d = new SpawnerData("world", 1, 2, 3, "PIG");
        d.quantidade = 3;
        d.velocidadeMinima = 5;
        d.semIa = true;
        d.ignorarCondicoes = true;
        d.investidoEssencia = 1234;
        SpawnerData back = SpawnerData.deserialize("world", 9, 9, 9, "PIG", d.serialize());
        assertEquals(3, back.quantidade);
        assertEquals(5, back.velocidadeMinima);
        assertTrue(back.semIa);
        assertTrue(back.ignorarCondicoes);
        assertEquals(1234, back.investidoEssencia);
        assertNull(SpawnerData.deserialize("world", 0, 0, 0, "PIG", "lixo"));
        assertNull(SpawnerData.deserialize("world", 0, 0, 0, "PIG", null));
    }
}
