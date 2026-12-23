package dev.napuli;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/** Lying down on a sunbed, a towel or a couch, seen by everybody. The angle is how far the back leans. */
public final class Sdraiati {
    private static final AttachmentType<Float> BACK = AttachmentRegistry.<Float>builder().syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all()).buildAndRegister(Napuli.id("sdraiato"));
    public static float back(Entity e) { return e.getAttachedOrElse(BACK, 0f); }
    /** seat = where the hips rest */
    static boolean lie(LivingEntity n, Vec3 seat, float yaw, float back) {
        if (!CityMovement.sitAt(n, BlockPos.containing(seat.x, seat.y - .9, seat.z), .3, .5)) return false; var seatOn = n.getVehicle(); seatOn.setPos(seat.x, seat.y - .6 + n.getVehicleAttachmentPoint(seatOn).y, seat.z); n.setYRot(yaw); n.setYBodyRot(yaw); n.setYHeadRot(yaw); if (back > 0) n.setAttached(BACK, back); else up(n); return true;
    }
    /** on any chair that is not a block: seat = the top of it */
    static boolean sit(LivingEntity n, Vec3 seat, float yaw) { return lie(n, seat, yaw, 0); }
    static void up(LivingEntity n) { if (n.hasAttached(BACK)) n.removeAttached(BACK); }
    /** the attachment has to exist before anybody connects */
    static void register() { BACK.identifier(); }
    private Sdraiati() {}
}
