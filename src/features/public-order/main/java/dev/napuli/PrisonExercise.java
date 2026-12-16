package dev.napuli;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Leave the cell, cross the yard gate, then retrace the route for roll call. */
final class PrisonExercise {
    private enum Stage { OUT, CROSS, BREAK, RETURN, ADMIT }
    private static final AttachmentType<Stage> STAGE = AttachmentRegistry.create(Napuli.id("prison_exercise"));

    static boolean active(ServerPlayer p) { return p.hasAttached(STAGE); }
    static boolean onBreak(ServerPlayer p) { return p.getAttached(STAGE)==Stage.BREAK; }

    static void tick(ServerLevel city, ServerPlayer p, BlockPos cell, boolean yard, long left) {
        var stage = p.getAttached(STAGE);
        var gate = NapoliPrison.YARD_GATE;
        var pos = p.blockPosition();
        var door = NapoliPrison.cellDoor(cell);
        if (stage == null) {
            city.getChunkAt(gate);
            city.getChunkAt(cell);
            stage = !yard ? Stage.RETURN : PrisonCampus.inside(city) && PrisonCampus.common(pos) ? Stage.BREAK : Stage.OUT;
            p.setAttached(STAGE,stage);
            if (yard && !PrisonVisits.visiting(p)) p.sendSystemMessage(Component.translatable("napuli.prison.walk_out"));
        }
        if (!yard && (stage == Stage.OUT || stage == Stage.CROSS || stage == Stage.BREAK)) {
            stage = Stage.RETURN;
            p.setAttached(STAGE,stage);
            p.sendSystemMessage(Component.translatable("napuli.prison.roll_call"));
        }
        if (stage == Stage.BREAK) {
            if (PrisonVisits.visiting(p)) {
                PrisonVisits.guide(city,p);
                return;
            }
            if (NapoliPrison.inYard(pos) || PrisonCampus.inside(city) && PrisonCampus.common(pos)) return;
            p.setAttached(STAGE,Stage.OUT);
            return;
        }
        if (stage == Stage.OUT) {
            if (NapoliPrison.inCell(cell,pos) || pos.equals(door)) {
                if (PrisonEscort.fetch(city,p,cell) && PrisonSecurity.cellDoor(city,cell)) PrisonEscort.leaveCell(city,p,cell);
            } else if (PrisonEscort.accompany(city,p,gate.north(2))) p.setAttached(STAGE,Stage.CROSS);
            return;
        }
        if (stage == Stage.CROSS) {
            if (PrisonSecurity.openForPassage(city,gate) && PrisonEscort.accompany(city,p,gate.south(3))) {
                p.setAttached(STAGE,Stage.BREAK);
                PrisonEscort.finish(city,p);
                if (!PrisonVisits.visiting(p)) p.sendSystemMessage(Component.translatable("napuli.prison.yard",(left+19)/20));
            }
            return;
        }
        if (PrisonCampus.inside(city) && PrisonCampus.common(pos) && !NapoliPrison.inYard(pos)) {
            PrisonCampus.returnFromRooms(city,p);
        } else if (p.getY() < NapoliPrison.GROUND + .5 && p.getZ() > gate.getZ() - 1.35) {
            if (PrisonSecurity.openForPassage(city,gate)) PrisonEscort.accompany(city,p,gate.north(2));
        } else if (stage == Stage.RETURN && !NapoliPrison.inCell(cell,pos) && !pos.equals(door)) {
            if (PrisonEscort.accompany(city,p,PrisonEscort.front(cell))) p.setAttached(STAGE,Stage.ADMIT);
        } else if (PrisonSecurity.cellDoor(city,cell) && PrisonEscort.enterCell(city,p,cell)) {
            finish(city,p);
        }
    }

    static void finish(ServerLevel city, ServerPlayer p) {
        if (p.removeAttached(STAGE) != null) PrisonEscort.finish(city,p);
    }

    private PrisonExercise() {}
}
