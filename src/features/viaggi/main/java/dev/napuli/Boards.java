package dev.napuli;

import com.mojang.math.Transformation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.joml.Vector3f;

/** Lines of text on a real board. */
final class Boards {
    static void style(Display.TextDisplay t) {
        t.setBackgroundColor(0); t.setFlags(Display.TextDisplay.FLAG_ALIGN_LEFT); t.setLineWidth(400); t.setNoGravity(true); t.setPermanentlyInvulnerable(true);
        t.setTransformation(new Transformation(null, null, new Vector3f(.94f), null));
        t.setBrightnessOverride(net.minecraft.util.Brightness.FULL_BRIGHT);
    }
    static void text(Display.TextDisplay t, Component line) { if (!line.equals(t.getText())) t.setText(line); }
    private Boards() {}
}
