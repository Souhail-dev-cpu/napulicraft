package dev.napuli.client;

import dev.napuli.DuelView;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** What the coach asks: which sport today. */
final class DojoScreen extends NapoliScreen {
    private static final String[] NAMES = {"Boxe", "Kickboxing", "Judo", "Karate · kumite", "Karate · kata"}, COMMANDS = {"boxe", "kickboxing", "judo", "karate", "kata"},
            ABOUT = {"Solo pugni: jab, diretto, gancio, montante. 3 round da un minuto.", "Pugni e calci: low kick, circolare, calcio girato. 3 round.", "Presa, squilibrio a tempo e proiezione. Ippon e hai vinto.",
            "Pugno 1, calcio al corpo 2, alla testa 3. A +8 finisce.", "La forma da soli, a tempo. Cinque giudici danno il voto."};
    private final DuelView.Menu menu;
    DojoScreen(DuelView.Menu m) { super(Component.literal("Maestro Totonno")); menu = m; }
    @Override protected Component subtitle() { return Component.literal("Vuo' cumbattere? Scegli 'a disciplina."); }
    @Override protected void init() {
        layout(310, 246);
        for (int i = 0; i < 5; i++) { int k = i; button(left + panelWidth - 92, top + 43 + i * 34, 80, Component.literal("Comincia"), () -> { onClose(); minecraft.player.connection.sendCommand(COMMANDS[k]); }); }
        button(left + panelWidth - 92, bottom - 27, 80, Component.literal("Chiudi"), this::onClose);
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        for (int i = 0; i < 5; i++) {
            int y = top + 39 + i * 34, won = menu.won()[i];
            g.fill(left + 10, y, left + panelWidth - 10, y + 31, SURFACE);
            g.text(font, NAMES[i] + (i >= 2 ? " · cintura " + DuelView.BELTS.get(i == 2 ? menu.belt() : menu.karate()) : "") + (i == 4 ? " · superati " : " · vinte ") + won, left + 16, y + 4, GOLD, false);
            var lines = font.split(Component.literal(ABOUT[i]), panelWidth - 122);
            for (int k = 0; k < Math.min(2, lines.size()); k++) g.text(font, lines.get(k), left + 16, y + 14 + k * 9, TEXT, false);
        }
    }
}
