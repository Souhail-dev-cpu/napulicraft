package dev.napuli;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Leave in reverse admission order. Each gate stays open until the escort has cleared it. */
final class PrisonRelease {
    private enum Stage { FETCH, OPEN, WING, INNER, OUTER, EXIT }
    private static final AttachmentType<PrisonRelease> WALK=AttachmentRegistry.create(Napuli.id("prison_release_walk"));
    private Stage stage;
    private long pause;

    static boolean active(ServerPlayer p) { return p.hasAttached(WALK); }

    private PrisonRelease(ServerPlayer p,BlockPos cell) {
        var at=p.blockPosition();
        if (NapoliPrison.inCell(cell,at) || at.equals(NapoliPrison.cellDoor(cell))) stage=Stage.FETCH;
        else if (at.getY()>=NapoliPrison.UPPER || at.getZ()>=NapoliPrison.WING.getZ()) stage=Stage.WING;
        else if (at.getZ()>=NapoliPrison.INNER_GATE.getZ()-1) stage=Stage.INNER;
        else if (at.getZ()>=NapoliPrison.OUTER_GATE.getZ()) stage=Stage.OUTER;
        else stage=Stage.EXIT;
        p.sendSystemMessage(Component.translatable("napuli.prison.release_call"));
    }

    static boolean tick(ServerLevel city,ServerPlayer p,BlockPos cell) {
        var walk=p.getAttachedOrCreate(WALK,()->new PrisonRelease(p,cell));
        long now=city.getGameTime();
        switch (walk.stage) {
            case FETCH -> {
                if (!PrisonEscort.fetch(city,p,cell)) return false;
                walk.pause=now+16;
                walk.stage=Stage.OPEN;
            }
            case OPEN -> {
                if (!PrisonEscort.fetch(city,p,cell) || !PrisonSecurity.cellDoor(city,cell) || now<walk.pause) return false;
                if (PrisonEscort.leaveCell(city,p,cell)) walk.stage=Stage.WING;
            }
            case WING -> {
                if (PrisonEscort.accompany(city,p,NapoliPrison.WING)) walk.stage=Stage.INNER;
            }
            case INNER -> {
                if (PrisonSecurity.transfer(city,p,NapoliPrison.INNER_GATE)
                        && PrisonEscort.accompany(city,p,NapoliPrison.VESTIBULE)) walk.stage=Stage.OUTER;
            }
            case OUTER -> {
                if (PrisonSecurity.transfer(city,p,NapoliPrison.OUTER_GATE)
                        && PrisonEscort.accompany(city,p,NapoliPrison.LOBBY)) {
                    PrisonSecurity.endTransfer(city,p);
                    walk.stage=Stage.EXIT;
                    walk.pause=now+20;
                    p.sendSystemMessage(Component.translatable("napuli.prison.release_desk"));
                }
            }
            case EXIT -> {
                var exit=PrisonCampus.inside(city) ? PrisonCampus.THRESHOLD : PrisonCampus.gate(city);
                return now>=walk.pause && PrisonEscort.accompany(city,p,exit);
            }
        }
        return false;
    }

    static void finish(ServerLevel city,ServerPlayer p) {
        p.removeAttached(WALK);
        PrisonEscort.finish(city,p);
    }
}
