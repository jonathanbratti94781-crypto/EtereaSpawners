package dev.eterea.spawners;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MenuVarianteTest {

    /** Lore do menus.yml antigo dele (sem variantes), toggle já comprado. */
    private static final List<String> LORE_ANTIGA = List.of(
            "",
            "&7Mobs nascem sem fazer som.",
            "",
            "&7ᴄᴜꜱᴛᴏ: &f{custo} {moeda}",
            "&7ꜱᴇᴜ ꜱᴀʟᴅᴏ: &f{saldo} {moeda}",
            "",
            "&aClique para comprar");

    @Test
    void toggleCompradoSemVarianteNaoMostraCustoSaldoComprar() {
        List<String> lore = Menu.lorePadraoPossui(LORE_ANTIGA);
        String tudo = String.join("\n", lore);
        assertFalse(tudo.contains("{custo"), tudo);
        assertFalse(tudo.contains("{saldo"), tudo);
        assertFalse(tudo.toLowerCase().contains("clique para comprar"), tudo);
        assertTrue(tudo.contains("Mobs nascem sem fazer som."));
        assertTrue(tudo.contains("{estado}"));
        assertTrue(tudo.contains("{clique}"));
    }

    @Test
    void nivelMaximoSemVarianteNaoMostraCusto() {
        List<String> lore = Menu.lorePadraoMaximo(List.of(
                "&7+1 mob por geração a cada nível.",
                "&7Próximo nível: &f{proximo}",
                "&7Custo: &f{custo-formatado} {moeda}",
                "&7Seu saldo: &f{saldo-formatado} {moeda}",
                "",
                "{clique}"));
        String tudo = String.join("\n", lore);
        assertFalse(tudo.contains("{custo"), tudo);
        assertFalse(tudo.contains("{saldo"), tudo);
        assertFalse(tudo.contains("{proximo}"), tudo);
        assertTrue(tudo.contains("{clique}")); // texto de nível máximo
    }

    @Test
    void varianteCompletaTrocaItemECampoAusenteHerda() {
        Settings.MenuItem base = new Settings.MenuItem(
                "NOTE_BLOCK", "STONE", "&eSilencioso", LORE_ANTIGA, false,
                "toggle:silencioso",
                Map.of("possui-ativado", new Settings.MenuItem(
                        "BELL", null, "&aSilencioso Ativado",
                        List.of("&aJá possui ▪ Ativado", "", "{clique}"),
                        true, "toggle:silencioso", Map.of(), 7, "minecraft:default"),
                        "possui-desativado", new Settings.MenuItem(
                        null, null, null, List.of(), false,
                        "toggle:silencioso")),
                3, null);
        Settings.MenuItem ativado = base.variante("possui-ativado");
        assertEquals("BELL", ativado.icone());
        assertEquals("&aSilencioso Ativado", ativado.nome());
        assertTrue(ativado.glow());
        assertEquals(7, ativado.modelo());
        assertEquals("minecraft:default", ativado.fonte());
        assertEquals("toggle:silencioso", ativado.acao());

        Settings.MenuItem desativado = base.variante("possui-desativado");
        assertEquals("NOTE_BLOCK", desativado.icone()); // herdou
        assertEquals("&eSilencioso", desativado.nome()); // herdou
        assertEquals(3, desativado.modelo()); // herdou
    }
}
