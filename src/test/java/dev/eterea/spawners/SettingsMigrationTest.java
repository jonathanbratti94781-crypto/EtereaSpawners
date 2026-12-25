package dev.eterea.spawners;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsMigrationTest {

    private static final String MENUS = """
            principal:
              titulo: 'x'
              layout: ['    i    ', '  q m M  ', '   a s c ', '    x    ']
              filler: {icone: GRAY_STAINED_GLASS_PANE, nome: ' '}
              itens:
                m:
                  icone: CLOCK
                  nome: 'VM'
                  lore:
                    - '&7Reduz o delay mínimo em 10% por nível.'
                    - '&7Delay mínimo atual: &b{delay-min} ticks'
                  acao: 'comprar:velocidade-minima'
            confirmacao:
              titulo: 'x'
              layout: ['   i     ', '  y   n  ']
              filler: {icone: GRAY_STAINED_GLASS_PANE, nome: ' '}
              itens: {}
            """;

    private static String config(String upgrades) {
        return """
                geral: {}
                pagamento: {comando: 'eco remove {player} {moeda} {valor}'}
                valores: {divisor: 1000, valor-padrao: 50000, spawners: {PIG: 45000}}
                upgrades:
                %s
                toggles:
                  sem-ia: {moeda: cash, custo: 20}
                  silencioso: {moeda: cash, custo: 10}
                  ignorar-luz: {moeda: cash, custo: 50, venda-habilitada: false}
                  ignorar-condicoes: {moeda: cash, custo: 75}
                """.formatted(upgrades);
    }

    @Test
    void configAntigoMigraSemApagarEdicoes(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("config.yml"), config("""
                  quantidade: {moeda: essencia, fator: 9.9, multiplicador-nivel: 1.4,
                    expoente-pilha: 1.0, nivel-maximo: 4, efeito-por-nivel: 1,
                    permissao: 'minha.permissao'}
                  velocidade-minima: {moeda: essencia, fator: 1.0,
                    multiplicador-nivel: 2.0, expoente-pilha: 1.0, nivel-maximo: 5,
                    reducao-por-nivel: 0.10, delay-minimo-absoluto: 100, permissao: ''}
                  velocidade-maxima: {moeda: essencia, fator: 1.0,
                    multiplicador-nivel: 2.0, expoente-pilha: 1.0, nivel-maximo: 5,
                    reducao-por-nivel: 0.10, delay-minimo-absoluto: 100, permissao: ''}
                """));
        Files.writeString(dir.resolve("messages.yml"), "{}\n");
        Files.writeString(dir.resolve("menus.yml"), MENUS);

        Settings s = Settings.load(dir.toFile());
        assertEquals(10, s.upgrades.get("quantidade").nivelMaximo());
        assertEquals(18, s.upgrades.get("velocidade-minima").nivelMaximo());
        assertEquals(19, s.upgrades.get("velocidade-maxima").nivelMaximo());
        assertEquals(200, s.upgrades.get("velocidade-minima").delayBase());
        assertEquals(10, s.upgrades.get("velocidade-minima").reducaoTicksPorNivel());
        assertEquals(20, s.upgrades.get("velocidade-minima").delayMinimo());
        assertEquals(800, s.upgrades.get("velocidade-maxima").delayBase());
        assertEquals(40, s.upgrades.get("velocidade-maxima").reducaoTicksPorNivel());
        assertEquals(60, s.upgrades.get("velocidade-maxima").delayMinimo());
        // Edições dele preservadas:
        assertEquals(9.9, s.upgrades.get("quantidade").fator());
        assertEquals(1.4, s.upgrades.get("quantidade").multiplicadorNivel());
        assertEquals("minha.permissao", s.upgrades.get("quantidade").permissao());
        assertFalse(s.migracoes.isEmpty());
        // Lore antiga ajustada em memória, arquivo intacto:
        var lore = s.menus.get("principal").itens().get('m').lore();
        assertTrue(lore.stream().anyMatch(l -> l.contains("{reducao-ticks}")));
        assertTrue(lore.stream().noneMatch(l -> l.contains("10%")));
        assertTrue(Files.readString(dir.resolve("menus.yml")).contains("10%"));
    }

    @Test
    void configNovoRespeitaValoresProprios(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("config.yml"), config("""
                  quantidade: {modelo-niveis: linear-ticks, nivel-maximo: 7}
                  velocidade-minima: {modelo-niveis: linear-ticks, nivel-maximo: 3,
                    delay-base: 100, reducao-ticks-por-nivel: 5, delay-minimo: 10}
                  velocidade-maxima: {modelo-niveis: linear-ticks, nivel-maximo: 4,
                    delay-base: 400, reducao-ticks-por-nivel: 25, delay-minimo: 50}
                """));
        Files.writeString(dir.resolve("messages.yml"), "{}\n");
        Files.writeString(dir.resolve("menus.yml"), MENUS);

        Settings s = Settings.load(dir.toFile());
        assertEquals(7, s.upgrades.get("quantidade").nivelMaximo());
        assertEquals(3, s.upgrades.get("velocidade-minima").nivelMaximo());
        assertEquals(5, s.upgrades.get("velocidade-minima").reducaoTicksPorNivel());
        assertEquals(4, s.upgrades.get("velocidade-maxima").nivelMaximo());
        assertTrue(s.migracoes.stream().noneMatch(m -> m.startsWith("upgrades.")));
    }
}
