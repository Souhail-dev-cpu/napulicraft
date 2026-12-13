package dev.napuli;

import java.util.UUID;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;

public final class SpeechGameTest {
    @GameTest public void directRepliesPreserveTheirPriorityAcrossTheNetwork(GameTestHelper h){
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
        try{var packet=new NpcSpeech(UUID.randomUUID(),Component.literal("A presto!"),true);NpcSpeech.CODEC.encode(buffer,packet);
            h.assertTrue(NpcSpeech.CODEC.decode(buffer).equals(packet),"The client receives both the reply and the instruction to replace stale lines");
            h.assertTrue(!new NpcSpeech(packet.speaker(),packet.message()).immediate(),"Ambient speech retains its ordinary ordered queue");
        }finally{buffer.release();}h.succeed();
    }
    @GameTest public void speechPacketPreservesSpeakerAndClientTranslation(GameTestHelper h){
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
        try{var packet=new NpcSpeech(UUID.randomUUID(),Component.translatable("napuli.street.meme_ritardo"));NpcSpeech.CODEC.encode(buffer,packet);var decoded=NpcSpeech.CODEC.decode(buffer);
            h.assertTrue(decoded.equals(packet),"The packet retains the exact NPC identity and translatable message instead of flattening it on the server");
        }finally{buffer.release();}h.succeed();
    }
    @GameTest public void speechIsRestrictedToNearbyLivingSpeakers(GameTestHelper h){
        var city=h.getLevel();var pos=h.absolutePos(new BlockPos(1,2,1));var npc=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,pos,0);npc.setNoAi(true);
        try{HousingCapacityGameTest.withPlayers(h,2,players->{var near=players.get(0);var far=players.get(1);near.setPos(pos.getX()+1,pos.getY(),pos.getZ());far.setPos(pos.getX()+NpcSpeech.RANGE+2,pos.getY(),pos.getZ());
            h.assertTrue(NpcSpeech.say(near,npc,Component.literal("Ciao!")),"A nearby player can receive the reply, including a vanilla fallback");
            h.assertTrue(!NpcSpeech.say(far,npc,Component.literal("Ciao!")),"A distant multiplayer participant cannot receive this conversation");
            npc.discard();h.assertTrue(!NpcSpeech.say(near,npc,Component.literal("Ciao!")),"A removed NPC cannot produce a new speech bubble");
        });}finally{npc.discard();}h.succeed();
    }

    @GameTest public void streetsIncludeChildrenTeensAdultsAndSeniorsOfBothSexes(GameTestHelper h) {
        var ages = new boolean[2][4];
        var tones = new java.util.HashSet<Integer>();
        for (int i = 0; i < 1000; i++) {
            var p = VirtualPopulation.profile(42, VirtualPopulation.passerIndex(i));
            ages[p.female() ? 1 : 0][p.age() < 13 ? 0 : p.age() < 18 ? 1 : p.age() < 65 ? 2 : 3] = true;
            if (p.student()) {
                h.assertTrue(p.job() == null && p.balance(100) == p.savings(), "Students have no wages or work shifts");
                tones.add((RosterAppearance.texture(RosterAppearance.look(0, i)) * 719) % 8);
            }
            h.assertTrue(p.female() == ((i & 1) != 0), "Pedestrian profile matches its outfit");
            var worker = VirtualPopulation.profile(42, VirtualPopulation.serviceIndex(i));
            h.assertTrue(!worker.student() && worker.job() != null, "Workers are adults");
        }
        for (var group : ages) for (boolean represented : group) h.assertTrue(represented, "Each age group is represented");
        h.assertTrue(tones.size() == 8, "Children and teenagers use the full resident skin palette");
        for (int member = 2; member < 4; member++) {
            var years = new java.util.HashSet<Integer>();
            for (int family = 0; family < 28; family++) years.add(NapoliCivicLife.householdAge(family, member));
            for (int age = 1; age < 18; age++)
                h.assertTrue(years.contains(age), "Civic families include children and teenagers aged " + age);
        }
        h.succeed();
    }

    @GameTest public void ambientStoriesHaveOptionalGuestsAndRotateWithoutRepetition(GameTestHelper h) {
        var dialogue = new StreetDialogue();
        var random = net.minecraft.util.RandomSource.create(52);
        var openings = new java.util.HashSet<String>();
        for (var topic : StreetDialogue.Topic.values()) {
            for (int i = 0; i < topic.scripts.size(); i++) {
                var script = dialogue.draw(topic, random);
                h.assertTrue(openings.add(script.opening()), "Each story plays once before its deck resets");
                for (String line : java.util.List.of(script.opening(), script.reply(), script.guest(),
                        script.welcome(), script.followUp(), script.ending())) {
                    h.assertTrue(!line.isBlank() && line.length() <= 80, "Every speaker gets a readable line");
                }
            }
        }
        h.assertTrue(openings.size() >= 50, "A varied street repertoire");
        h.succeed();
    }

    @GameTest public void talkingToOneResidentReleasesBothSpeakers(GameTestHelper h) {
        var city = h.getLevel();
        var a = NapoliResident.create(city, NapoliResident.Role.PASSERBY, h.absolutePos(new BlockPos(1,2,1)), 0);
        var b = NapoliResident.create(city, NapoliResident.Role.PASSERBY, h.absolutePos(new BlockPos(3,2,1)), 0);
        var scene = new NeighbourScenes.Conversation(a,b,StreetDialogue.Topic.CITY.scripts.getFirst(),false,false,false);
        h.assertTrue(NeighbourScenes.participating(a) && NeighbourScenes.participating(b), "Both speakers are busy");
        NeighbourScenes.interrupt(b);
        h.assertTrue(!NeighbourScenes.participating(a) && !NeighbourScenes.participating(b) && !scene.tick(city),
                "A player interaction frees the partner and prevents stale lines");
        h.succeed();
    }

    @GameTest(structure = "napuli:police_arena", maxTicks = 950, padding = 22)
    public void aThirdNeighbourJoinsAndAHecklerRunsInAndBackOut(GameTestHelper h) {
        var city = h.getLevel();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            h.setBlock(x, 83, z, net.minecraft.world.level.block.Blocks.STONE_BRICKS);
        var viewer = PhoneServicesGameTest.player(h, "StreetViewer");
        var at = h.absolutePos(new BlockPos(7,84,13));
        viewer.teleportTo(city, at.getX()+.5, at.getY(), at.getZ()+.5, java.util.Set.of(), 180, 0, true);
        var first = actor(h, 6, 8, 3);
        var second = actor(h, 9, 8, 13);
        var guest = actor(h, 6, 2, 15);
        var runner = actor(h, 14, 5, 2);
        var origin = runner.position();
        guest.setNoAi(true);
        runner.setNoAi(true);
        var script = StreetDialogue.Topic.PHONE.scripts.getFirst();
        var scene = new NeighbourScenes.Conversation(first, second, script, true, true, true);
        h.runBeforeTestEnd(scene::finish);
        var heard = new java.util.ArrayList<String>();
        var timing = new long[]{0};
        var fled = new boolean[1];
        h.onEachTick(() -> {
            if (script.opening().equals(scene.line) && h.getTick() - timing[0] >= 95) guest.setNoAi(false);
            if (script.welcome().equals(scene.line) && h.getTick() - timing[0] >= 95) runner.setNoAi(false);
            if (h.getTick() % 5 == 0) scene.tick(city);
            if (scene.line != null && (heard.isEmpty() || !heard.getLast().equals(scene.line))) {
                timing[0] = h.getTick();
                heard.add(scene.line);
                if (script.guest().equals(scene.line)) h.assertTrue(scene.speaker == guest && first.distanceToSqr(guest) <= 12,
                        "The guest arrives on foot before speaking");
                if (NeighbourScenes.SHOUT.equals(scene.line)) h.assertTrue(scene.speaker == runner && first.distanceToSqr(runner) <= 12
                        && runner.gesture() == CityGestures.Gesture.SHOUT, "The runner stops and shouts near the speakers");
            }
            if (heard.contains(NeighbourScenes.SHOUT) && runner.isSprinting() && runner.distanceToSqr(origin) < 9) fled[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(heard.equals(java.util.List.of(script.opening(),script.reply(),script.guest(),script.welcome(),
                    NeighbourScenes.SHOUT,script.followUp(),script.ending())), "The group takes turns. Heard " + heard);
            h.assertTrue(fled[0] && !runner.isSprinting(), "The heckler runs away and resumes walking");
            for (var npc : java.util.List.of(first,second,guest,runner))
                h.assertTrue(!NeighbourScenes.hold(npc), "All residents return to their schedules");
        });
    }

    private static NapoliResident actor(GameTestHelper h, int x, int z, int variant) {
        var npc = NapoliResident.create(h.getLevel(), NapoliResident.Role.PASSERBY, h.absolutePos(new BlockPos(x,84,z)), 0);
        npc.setEmploymentAppearance(NapoliResident.Role.PASSERBY, variant);
        if (variant == 2) npc.setUUID(new UUID(98,2));
        h.assertTrue(h.getLevel().addFreshEntity(npc), "A neighbour enters the test street");
        h.runBeforeTestEnd(npc::discard);
        return npc;
    }
}
