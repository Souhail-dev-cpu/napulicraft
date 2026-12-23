package dev.napuli;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * A gesture of the whole body, for players and residents alike. The server says who does what, the clients draw the key frames of
 * SportMotion. A new sport adds its moves here and their frames there: nothing else has to change.
 */
public record SportAction(int actor, int move, boolean left) implements CustomPacketPayload {
    /** ticks = how long it lasts, contact = the tick at which foot, head or hand meets the ball */
    public enum Move {
        PASS(10, 3), DRIVE(15, 4), CURL(15, 4), CHIP(13, 4), ROULETTE(13, 0), FEINT(10, 0), SIDE_STEP(9, 0), BENCH_IDLE(25, 0), BENCH_PRESS(16, 0),
        BENCH_STOP(1, 0), CHEST_PRESS(16, 0), SHOULDER_PRESS(16, 0),
        // football
        CROSS(16, 4), VOLLEY(15, 4), HEADER(19, 7), SLIDE(24, 5), TACKLE(10, 3), THROW_IN(19, 10),
        DIVE_HIGH(36, 8), DIVE_LOW(31, 6), CATCH_HIGH(18, 5), CATCH_LOW(15, 4), GOAL_THROW(17, 8), KEEPER_READY(12, 0),
        CELEBRATE(44, 0), DESPAIR(44, 0),
        // basketball
        DRIBBLE(10, 5), DEFEND(14, 0), JUMP_SHOT(23, 9), LAYUP(23, 10), DUNK(26, 10), BLOCK(18, 6), STEAL(11, 3), CHEST_PASS(12, 4), HOLD_BALL(12, 0),
        // the petrol pump attendant
        CAP(26, 0), NOZZLE_CARRY(12, 0), NOZZLE_IN(14, 9), NOZZLE_HOLD(14, 0), WIPE(44, 0), HAND_OVER(18, 7),
        // boxing and kickboxing
        STANCE(14, 0), GUARD(10, 0), JAB(9, 3), STRAIGHT(12, 4), HOOK(13, 5), UPPERCUT(14, 5), BODY_HOOK(13, 5), FRONT_KICK(15, 6), LOW_KICK(14, 5), ROUND_KICK(17, 6), HIGH_KICK(19, 7), SPIN_KICK(20, 9),
        SLIP(10, 0), BACK_STEP(10, 0), HIT_HEAD(10, 0), HIT_BODY(11, 0), STAGGER(24, 0), KNOCKDOWN(24, 0), LYING(20, 0), GET_UP(24, 0),
        // judo
        JUDO_STANCE(16, 0), REACH(12, 5), GRIP(16, 0), PULL(10, 4), SWAY(10, 0), BRACE(12, 0), SEOI(32, 14), FALL_OVER(24, 16), OSOTO(24, 9), FALL_BACK(20, 12), SWEEP(18, 6), FALL_SIDE(20, 11), REI(28, 0),
        // karate
        KARATE_STANCE(14, 0), KARATE_GUARD(12, 0), KIZAMI(11, 3), GYAKU(14, 4), DOWN_PUNCH(20, 6), AGE_UKE(14, 3), GEDAN_BARAI(16, 5), SHUTO_UKE(17, 6), OI_ZUKI(16, 5),
        // volleyball
        VOLLEY_READY(14, 0), BUMP(14, 5), VOLLEY_SET(15, 5), SPIKE(24, 8), BUMP_DIVE(34, 6), TOSS(22, 11), SERVE_HIT(14, 2),
        // tennis
        TENNIS_READY(14, 0), FOREHAND(17, 6), BACKHAND(17, 6), SMASH(18, 6);

        public final int ticks, contact;
        Move(int ticks, int contact) { this.ticks = ticks; this.contact = contact; }
    }

    public static final Type<SportAction> TYPE = new Type<>(Napuli.id("sport_action"));
    static final StreamCodec<ByteBuf, SportAction> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SportAction::actor, ByteBufCodecs.VAR_INT, SportAction::move,
            ByteBufCodecs.BOOL, SportAction::left, SportAction::new);

    /** left = the mirror image: left foot, dive to the left, left hand */
    static void play(LivingEntity actor, Move move, boolean left) {
        if (actor == null) return;
        var packet = new SportAction(actor.getId(), move.ordinal(), left);
        for (ServerPlayer viewer : PlayerLookup.tracking(actor)) {
            if (viewer != actor && ServerPlayNetworking.canSend(viewer, TYPE)) ServerPlayNetworking.send(viewer, packet);
        }
        if (actor instanceof ServerPlayer player && ServerPlayNetworking.canSend(player, TYPE))
            ServerPlayNetworking.send(player, packet);
    }

    @Override public Type<SportAction> type() { return TYPE; }
}
