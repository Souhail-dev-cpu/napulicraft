package dev.napuli.client;

import dev.napuli.DuelView;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** What the coach asks: which sport today. */
final class DojoScreen extends NapoliScreen {
    private static final String[] NAMES = {"Boxe", "Kickboxing", "Judo"}, COMMANDS = {"boxe", "kickboxing", "judo"},
            ABOUT = {"Solo pugni: jab, diretto, gancio, montante. 3 round da un minuto.", "Pugni e calci: low kick, circolare, calcio girato. 3 round.", "Presa, squilibrio a tempo e proiezione. Ippon e hai vinto."};
    private final DuelView.Menu menu;
    DojoScreen(DuelView.Menu m) { super(Component.literal("Maestro Totonno")); menu = m; }
    @Override protected Component subtitle() { return Component.literal("Vuo' cumbattere? Scegli 'a disciplina."); }
    @Override protected void init() {
        layout(310, 196);
        for (int i = 0; i < 3; i++) { int k = i; button(left + panelWidth - 92, top + 46 + i * 38, 80, Component.literal("Comincia"), () -> { onClose(); minecraft.player.connection.sendCommand(COMMANDS[k]); }); }
        button(left + panelWidth - 92, bottom - 27, 80, Component.literal("Chiudi"), this::onClose);
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        for (int i = 0; i < 3; i++) {
            int y = top + 42 + i * 38, won = menu.won()[i];
            g.fill(left + 10, y, left + panelWidth - 10, y + 34, SURFACE);
            g.text(font, NAMES[i] + (i == 2 ? " · cintura " + DuelView.BELTS.get(menu.belt()) : "") + " · vinte " + won, left + 16, y + 4, GOLD, false);
            var lines = font.split(Component.literal(ABOUT[i]), panelWidth - 122);
            for (int k = 0; k < Math.min(2, lines.size()); k++) g.text(font, lines.get(k), left + 16, y + 14 + k * 9, TEXT, false);
        }
    }
}
