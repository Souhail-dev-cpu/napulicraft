package dev.napuli;

import java.util.Comparator;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import static dev.napuli.CityText.t;

/** A roadside inspection reserves one patrol officer until the check ends. */
final class PoliceInspection {
    private static final AttachmentType<Check> SUBJECT = AttachmentRegistry.create(Napuli.id("police_inspection_subject"));
    private static final AttachmentType<Check> OFFICER = AttachmentRegistry.create(Napuli.id("police_inspection_officer"));
    private static final AttachmentType<Long> RETRY = AttachmentRegistry.create(Napuli.id("police_inspection_retry"));
    private static final int TIMEOUT = 260;
    private static final int TEST_TICKS = 60;

    private static final class Check {
        final UUID subject;
        final UUID officer;
        final Vec3 orderedAt;
        final long expires;
        long testingSince;
        Vec3 testPosition;

        Check(ServerPlayer player, NapoliResident officer, long now) {
            subject = player.getUUID();
            this.officer = officer.getUUID();
            orderedAt = player.position();
            expires = now + TIMEOUT;
        }
    }

    static void tick(ServerPlayer player, long now) {
        if (now % 5 != 0) return;
        var check = player.getAttached(SUBJECT);
        if (!eligible(player)) {
            if (check != null) cancel(player, "interrupted");
            return;
        }
        if (check == null) {
            if (now % 20 == 0 && now >= player.getAttachedOrElse(RETRY, 0L)) begin(player, now);
            return;
        }
        if (player.position().distanceToSqr(check.orderedAt) > 13 * 13) {
            cancel(player, "left");
            return;
        }
        if (now >= check.expires || !(player.level().getEntity(check.officer) instanceof NapoliResident officer)
                || officer.getAttached(OFFICER) != check || !onDuty(officer)) {
            cancel(player, "interrupted");
            return;
        }

        officer.getLookControl().setLookAt(player.getX(), player.getEyeY(), player.getZ());
        if (player.isPassenger() || !PoliceTactics.canGrab(officer, player)) {
            check.testPosition = null;
            if (now % 10 == 0) approach(officer, player);
            return;
        }

        officer.getNavigation().stop();
        if (check.testPosition == null || player.position().distanceToSqr(check.testPosition) > .65 * .65) {
            check.testPosition = player.position();
            check.testingSince = now;
            officer.animate(CityGestures.Gesture.EXAMINE, TEST_TICKS);
        }
        long remaining = TEST_TICKS - (now - check.testingSince);
        if (remaining > 0) {
            player.sendOverlayMessage(t("vicoli.check_progress", (remaining + 19) / 20));
            return;
        }

        release(player, check);
        VicoliMarket.clearImpairment(player);
        player.sendSystemMessage(t("vicoli.check_positive"));
        Carabinieri.completeInspection(player);
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative() && VicoliMarket.impaired(player)
                && !Carabinieri.isWanted(player) && !Carabinieri.isJailed(player) && !Carabinieri.restrained(player);
    }

    private static boolean onDuty(NapoliResident officer) {
        return officer.isAlive() && !officer.isNoAi() && !officer.isPassenger() && !officer.isSleeping()
                && !Carabinieri.npcJailed(officer) && !PhoneServices.temporary(officer);
    }

    private static void begin(ServerPlayer player, long now) {
        var city = player.level();
        var nearby = Carabinieri.carabinieri(city, player.blockPosition(), 6).stream()
                .filter(officer -> officer.distanceToSqr(player) <= 6 * 6 && onDuty(officer)
                        && !Carabinieri.chasing(city, officer) && officer.hasLineOfSight(player))
                .sorted(Comparator.comparingDouble(player::distanceToSqr)).toList();
        for (var officer : nearby) {
            if (!PoliceTactics.canGrab(officer, player) && !approach(officer, player)) continue;
            var check = new Check(player, officer, now);
            player.setAttached(SUBJECT, check);
            officer.setAttached(OFFICER, check);
            PoliceDispatch.invalidate(city);
            officer.animate(CityGestures.Gesture.WAVE, 20);
            player.sendSystemMessage(t(player.isPassenger() ? "vicoli.check_dismount" : "vicoli.check_stop"));
            return;
        }
    }

    private static boolean approach(NapoliResident officer, ServerPlayer player) {
        var navigation = officer.getNavigation();
        var path = navigation.createPath(player, 0);
        return path != null && path.canReach() && navigation.moveTo(path, .95);
    }

    static boolean holds(NapoliResident officer) {
        var check = officer.getAttached(OFFICER);
        if (check == null) return false;
        var city = (ServerLevel) officer.level();
        var player = city.getServer().getPlayerList().getPlayer(check.subject);
        if (player != null && player.level() == city && player.getAttached(SUBJECT) == check) return true;
        releaseOfficer(officer);
        return false;
    }

    static void unload(NapoliResident officer) {
        var check = officer.removeAttached(OFFICER);
        if (check == null) return;
        var city = (ServerLevel) officer.level();
        var player = city.getServer().getPlayerList().getPlayer(check.subject);
        if (player != null && player.level() == city && player.getAttached(SUBJECT) == check) cancel(player, "interrupted");
        PoliceDispatch.invalidate(city);
    }

    static void cancel(ServerPlayer player, String reason) {
        var check = player.getAttached(SUBJECT);
        if (check == null) return;
        release(player, check);
        player.setAttached(RETRY, player.level().getGameTime() + 120);
        player.sendSystemMessage(t("vicoli.check_" + reason));
    }

    private static void release(ServerPlayer player, Check check) {
        player.removeAttached(SUBJECT);
        if (player.level().getEntity(check.officer) instanceof NapoliResident officer && officer.getAttached(OFFICER) == check)
            releaseOfficer(officer);
    }

    private static void releaseOfficer(NapoliResident officer) {
        officer.removeAttached(OFFICER);
        officer.getNavigation().stop();
        officer.animate(CityGestures.Gesture.NONE, 0);
        PoliceDispatch.invalidate((ServerLevel) officer.level());
    }

    private PoliceInspection() {}
}
