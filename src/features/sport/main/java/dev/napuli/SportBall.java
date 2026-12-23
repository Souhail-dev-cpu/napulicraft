package dev.napuli;

import com.mojang.math.Transformation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** A ball that everybody sees, turning on itself for the way it covers. Shared by the games. */
final class SportBall {
    static Display.ItemDisplay create(ServerLevel city, String model, float shadow) {
        var ball = new Display.ItemDisplay(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display")), city) {
            @Override public boolean shouldBeSaved() { return false; }
        };
        var stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL, Napuli.id(model));
        ball.setItemStack(stack);
        ball.setItemTransform(ItemDisplayContext.FIXED);
        ball.setPosRotInterpolationDuration(2);
        ball.setTransformationInterpolationDuration(2);
        ball.setWidth(1); ball.setHeight(1);
        ball.setShadowRadius(shadow);
        ball.setNoGravity(true);
        ball.setPermanentlyInvulnerable(true);
        return ball;
    }
    private final Quaternionf turn = new Quaternionf();
    /** to this place (centre of the ball), rolling as far as it goes */
    void move(Display.ItemDisplay ball, Vec3 to, double radius) {
        var way = to.subtract(ball.position());
        double flat = way.horizontalDistance();
        if (flat > .02 && flat < 3) {
            turn.premul(new Quaternionf().rotationAxis((float) Math.min(flat / radius, 1.4), (float) (way.z / flat), 0, (float) (-way.x / flat)));
            ball.setTransformationInterpolationDelay(0);
            ball.setTransformation(new Transformation(null, new Quaternionf(turn), null, null));
        }
        ball.setPos(to);
    }
}
