package dev.napuli;

import dev.napuli.CityGestures.Gesture;
import dev.napuli.StreetDialogue.Topic;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Short, local conversations between existing residents. No chunk tickets or extra actors. */
final class NeighbourScenes {
    private static final AttachmentType<Street> STREET = AttachmentRegistry.create(Napuli.id("neighbour_scene"));
    private static final AttachmentType<Conversation> TALK = AttachmentRegistry.create(Napuli.id("neighbour_talk"));
    private static final AttachmentType<Long> REST = AttachmentRegistry.create(Napuli.id("neighbour_break"));
    static final String SHOUT = "IPHONE MERDA!!!";

    private static final class Street {
        final StreetDialogue dialogue = new StreetDialogue();
        final List<Conversation> active = new ArrayList<>();
        long nextHeckle;
        int viewer;
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 5 != 0) return;
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city == null) return;
            var street = city.getAttachedOrCreate(STREET, Street::new);
            street.active.removeIf(scene -> !scene.tick(city));
            if (server.getTickCount() % 20 != 0 || city.players().isEmpty() || street.active.size() >= 12) return;
            // Rotate the discovery budget between players, even on a crowded server.
            int count = city.players().size();
            for (int i = 0; i < Math.min(2, count); i++) {
                var viewer = city.players().get(Math.floorMod(street.viewer++, count));
                if (!viewer.isSpectator() && viewer.isAlive()) discover(city, viewer, street);
            }
        });
    }

    private static boolean available(ServerLevel city, NapoliResident npc) {
        if (!npc.isAlive() || npc.level() != city || npc.isNoAi() || npc.isPassenger() || npc.isSleeping()
                || npc.isInWater() || npc.hurtTime > 0 || npc.getTarget() != null || npc.isOnFire()
                || Pickpocket.holding(npc) || CityConversation.engaged(city, npc.getUUID()) || CityNeighborhood.busy(city,npc.getUUID())
                || VicoliDelivery.delivering(npc) || RoadsideMechanic.assigned(npc) || PhoneServices.temporary(npc)
                || NapoliStreetMemes.actor(npc) || !npc.getMainHandItem().isEmpty()) return false;
        if (npc.role() != NapoliResident.Role.PASSERBY && !npc.role().civic()) return false;
        if (VirtualPopulation.managed(npc)) return true;
        if (!npc.entityTags().isEmpty()) return false;
        var c = NapoliCivicLife.profile(city, npc.getUUID());
        if (c == null) return npc.role() == NapoliResident.Role.PASSERBY;
        return CityConversation.canPause(city, npc, c, CitySimulation.activity(city, c,
                CitySimulation.life(city, c.id()), NapoliBroadcast.time(city)));
    }

    private static boolean free(ServerLevel city, NapoliResident npc) {
        return !npc.hasAttached(TALK) && npc.getAttachedOrElse(REST, 0L) <= city.getGameTime()
                && npc.onGround() && !npc.isSprinting() && available(city, npc) && npc.ageInYears(city) >= 5;
    }

    private static boolean female(ServerLevel city, NapoliResident npc) {
        if (VirtualPopulation.managed(npc)) return VirtualPopulation.activeProfile(city, npc).female();
        var c = NapoliCivicLife.profile(city, npc.getUUID());
        if (c != null) return c.woman();
        return npc.role().female() || npc.role() == NapoliResident.Role.PASSERBY && (npc.variant() & 1) != 0;
    }

    private static void discover(ServerLevel city, ServerPlayer viewer, Street street) {
        for (var scene : street.active) if (scene.first.distanceToSqr(viewer) < 30 * 30) return;
        var people = city.getEntitiesOfClass(NapoliResident.class, viewer.getBoundingBox().inflate(15, 5, 15),
                npc -> viewer.distanceToSqr(npc) < 225 && free(city, npc) && viewer.hasLineOfSight(npc));
        if (people.size() < 2) return;
        people.sort(Comparator.comparingDouble(n -> viewer.distanceToSqr(n)));
        var random = city.getRandom();
        int limit = Math.min(people.size(), 12);
        // Prefer peers, but let neighbours of different generations meet too.
        NapoliResident a = null, b = null;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < limit; i++) {
            var left = people.get(i);
            for (int j = i + 1; j < limit; j++) {
                var right = people.get(j);
                double distance = left.distanceToSqr(right);
                if (distance < 1.5 || distance > 36 || Math.abs(left.getY() - right.getY()) > 1.3) continue;
                int age = left.ageInYears(city), other = right.ageInYears(city);
                double score = distance + (i + j) * 2 + random.nextInt(12);
                if (Math.abs(age - other) < 7) score -= 12;
                if (female(city,left) && female(city,right) && Math.min(age, other) >= 13 && Math.max(age,other) <= 40) score -= 18;
                if (score >= best || !left.hasLineOfSight(right)) continue;
                a = left;
                b = right;
                best = score;
            }
        }
        if (a == null) return;
        var topic = StreetDialogue.topic(a.ageInYears(city), b.ageInYears(city), female(city,a) && female(city,b),
                city.isRaining(), NapoliBroadcast.time(city), random);
        boolean heckle = topic == Topic.PHONE && city.getGameTime() >= street.nextHeckle && random.nextBoolean();
        var scene = new Conversation(a, b, street.dialogue.draw(topic, random), topic == Topic.PHONE,
                random.nextInt(4) != 0, heckle);
        schedule(city, scene);
    }

    static void schedule(ServerLevel city, Conversation scene) {
        city.getAttachedOrCreate(STREET, Street::new).active.add(scene);
    }

    static boolean participating(NapoliResident npc) { return npc.hasAttached(TALK); }

    static boolean hold(NapoliResident npc) {
        var scene = npc.getAttached(TALK);
        if (scene == null) return false;
        if (npc == scene.runner && scene.runningAway) return true;
        var target = scene.speaker == npc ? (npc == scene.first ? scene.second : scene.first) : scene.speaker;
        if (target != null) npc.getLookControl().setLookAt(target, 32, 24);
        return true;
    }

    static void interrupt(NapoliResident npc) {
        var scene = npc.getAttached(TALK);
        if (scene != null) scene.finish();
    }

    private NeighbourScenes() {}

    static final class Conversation {
        final NapoliResident first, second;
        private final StreetDialogue.Exchange script;
        private final boolean phone, invite;
        private boolean heckle, runningAway, finished;
        private long next, runnerDeadline;
        private BlockPos exit;
        private int turn;
        NapoliResident guest, runner, speaker;
        String line;

        Conversation(NapoliResident first, NapoliResident second, StreetDialogue.Exchange script,
                     boolean phone, boolean invite, boolean heckle) {
            this.first = first;
            this.second = second;
            this.script = script;
            this.phone = phone;
            this.invite = invite;
            this.heckle = heckle;
            first.setAttached(TALK, this);
            second.setAttached(TALK, this);
            first.getNavigation().stop();
            second.getNavigation().stop();
            first.animate(Gesture.WAVE, 22);
            speaker = first;
            next = first.level().getGameTime() + 20;
        }

        private boolean present(ServerLevel city, NapoliResident npc) {
            return npc != null && npc.getAttached(TALK) == this && available(city, npc);
        }

        private NapoliResident approach(ServerLevel city, boolean sprint) {
            var choices = city.getEntitiesOfClass(NapoliResident.class, first.getBoundingBox().inflate(14, 3, 14),
                    n -> free(city, n) && n.distanceToSqr(first) >= (sprint ? 36 : 12)
                            && n.distanceToSqr(first) <= (sprint ? 196 : 100)
                            && (!sprint || !female(city,n) && n.ageInYears(city) >= 13 && n.ageInYears(city) <= 40)
                            && first.hasLineOfSight(n));
            choices.sort(Comparator.comparingDouble(n -> first.distanceToSqr(n)));
            for (int i = 0; i < Math.min(3, choices.size()); i++) {
                var npc = choices.get(i);
                var path = npc.getNavigation().createPath(first.blockPosition(), 1);
                if (path == null || !path.canReach() || !npc.getNavigation().moveTo(path, sprint ? 1.36 : .91)) continue;
                npc.setAttached(TALK, this);
                if (sprint) {
                    exit = npc.blockPosition();
                    npc.setSprinting(true);
                    npc.animate(Gesture.DASH, 100);
                }
                return npc;
            }
            return null;
        }

        private void say(ServerLevel city, NapoliResident who, String words) {
            speaker = who;
            line = words;
            var text = Component.literal(words);
            for (var player : city.players()) {
                if (player.distanceToSqr(who) <= 22 * 22 && player.hasLineOfSight(who)) NpcSpeech.ambient(player, who, text);
            }
            next = city.getGameTime() + NpcSpeech.readingTicks(words.length());
        }

        // A guest has the duration of the reply to walk over. Never give a line to a distant actor.
        private boolean guestReady(ServerLevel city) {
            return present(city, guest) && guest.distanceToSqr(first) <= 12 && guest.distanceToSqr(second) <= 49
                    && guest.hasLineOfSight(first) && guest.hasLineOfSight(second);
        }

        private void moveRunner(ServerLevel city, long now) {
            if (!present(city, runner) || now >= runnerDeadline || runningAway && runner.getNavigation().isDone()) {
                release(runner);
                runner = null;
                return;
            }
            if (runningAway) return;
            if (speaker != runner) {
                if (runner.distanceToSqr(first) > 12 || !runner.hasLineOfSight(first)) return;
                runner.getNavigation().stop();
                runner.setSprinting(false);
                runner.animate(Gesture.SHOUT, 24);
                say(city, runner, SHOUT);
                CityEffects.sound(city, null, runner.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.1f, 1.18f);
                runnerDeadline = now + 120;
                city.getAttachedOrCreate(STREET, Street::new).nextHeckle = now + 1800;
            } else if (runner.gestureUntil() <= now) {
                var path = runner.getNavigation().createPath(exit, 0);
                if (path == null || !path.canReach() || !runner.getNavigation().moveTo(path, 1.4)) {
                    release(runner);
                    runner = null;
                    return;
                }
                runner.setSprinting(true);
                runner.animate(Gesture.DASH, 95);
                runningAway = true;
            }
        }

        boolean tick(ServerLevel city) {
            if (finished) return false;
            if (!present(city, first) || !present(city, second) || first.distanceToSqr(second) > 49
                    || !first.hasLineOfSight(second) || city.players().stream().noneMatch(p ->
                    !p.isSpectator() && p.isAlive() && p.distanceToSqr(first) < 24 * 24)) {
                finish();
                return false;
            }
            long now = city.getGameTime();
            if (guest != null) {
                if (!present(city, guest) || turn > 2 && !guestReady(city)) {
                    release(guest);
                    guest = null;
                } else if (guestReady(city)) guest.getNavigation().stop();
            }
            if (runner != null) {
                moveRunner(city, now);
                if (runner != null && !runningAway) return true;
            }
            if (now < next) return true;
            if (turn == 2 && !guestReady(city)) {
                release(guest);
                guest = null;
                turn = 4;
            }
            if (turn == 3 && guest == null) turn = 4;
            if (turn == 4 && heckle) {
                heckle = false;
                if (now >= city.getAttachedOrCreate(STREET, Street::new).nextHeckle) {
                    runner = approach(city, true);
                    if (runner != null) {
                        runnerDeadline = now + 90;
                        return true;
                    }
                }
            }
            switch (turn++) {
                case 0 -> {
                    say(city, first, script.opening());
                    if (phone) first.animate(Gesture.SHOW_PHONE, 72);
                }
                case 1 -> {
                    say(city, second, script.reply());
                    if (invite) guest = approach(city, false);
                }
                case 2 -> say(city, guest, script.guest());
                case 3 -> say(city, second, script.welcome());
                case 4 -> say(city, first, script.followUp());
                case 5 -> {
                    say(city, second, script.ending());
                    first.animate(Gesture.HAPPY, 30);
                }
                default -> {
                    // Only permanent residents have a saved social history.
                    var locals = new ArrayList<NapoliResident>(3);
                    for (var participant : new NapoliResident[]{first, second, guest}) {
                        if (participant == null || NapoliCivicLife.profile(city, participant.getUUID()) == null) continue;
                        CityNeighborhood.enjoyedConversation(city, participant.getUUID());
                        for (var other : locals)
                            CitySimulation.encounter(city, participant.getUUID(), other.getUUID(), NapoliBroadcast.day(city));
                        locals.add(participant);
                    }
                    finish();
                }
            }
            return !finished;
        }

        private void release(NapoliResident npc) {
            if (npc == null || npc.getAttached(TALK) != this) return;
            npc.removeAttached(TALK);
            npc.setAttached(REST, npc.level().getGameTime() + 400);
            if (npc == runner) npc.setSprinting(false);
            if (npc == speaker) speaker = first;
            if (!npc.isRemoved() && npc.level() instanceof ServerLevel city && available(city, npc)) {
                if (npc == runner || npc == guest) npc.getNavigation().stop();
                npc.animate(Gesture.NONE, 0);
            }
        }

        void finish() {
            if (finished) return;
            finished = true;
            release(first);
            release(second);
            release(guest);
            release(runner);
        }
    }
}
