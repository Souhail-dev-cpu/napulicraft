package dev.napuli;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

final class PrisonSecurity {
    private static final AttachmentType<Control> CONTROL = AttachmentRegistry.create(Napuli.id("prison_control"));
    private static final String SENTINEL = "napuli_prison_sentinel";

    private static final class Control {
        UUID escort;
        long gateUntil, alarmUntil;
        final Map<BlockPos,Long> cellDoors = new HashMap<>();
    }

    static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) ->
                !(level instanceof ServerLevel city && player instanceof ServerPlayer p && blocksConstruction(city, p, pos)));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(level instanceof ServerLevel city) || !(player instanceof ServerPlayer p))
                return InteractionResult.PASS;
            var pos = hit.getBlockPos();
            if (PrisonCampus.inside(city) && PrisonVisitorDesk.interact(p,pos,hand)) return InteractionResult.SUCCESS;
            if (PrisonCampus.inside(city) && PrisonLife.use(city,p,pos,hand)) return InteractionResult.SUCCESS;
            if (blocksConstruction(city, p, pos) || blocksConstruction(city, p, pos.relative(hit.getDirection()))) {
                if (gate(city, pos) || gate(city, pos.below()))
                    p.sendOverlayMessage(Component.translatable("napuli.prison.escort_only"));
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer p) || !Carabinieri.isJailed(p) && !Carabinieri.restrained(p)
                    && (!PrisonCampus.inside(p.level()) || staff(p)))
                return InteractionResult.PASS;
            var item = p.getItemInHand(hand);
            return item.is(Items.ENDER_PEARL) || item.is(Items.CHORUS_FRUIT) || item.is(Items.FIREWORK_ROCKET)
                    || item.is(Items.WIND_CHARGE) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
                !(source.getEntity() instanceof ServerPlayer p && (Carabinieri.isJailed(p) || Carabinieri.restrained(p)
                        || PrisonCampus.inside(p.level()) && !staff(p))));
    }

    private static boolean gate(ServerLevel city, BlockPos pos) {
        return NapoliPrison.OUTER_GATE.equals(PrisonCampus.gatehouse(city) ? PrisonCampus.drawn(pos) : pos);
    }

    static boolean blocksConstruction(ServerLevel city, ServerPlayer player, BlockPos pos) {
        return NapoliPrison.installed(city) && (PrisonCampus.inside(city) || PrisonCampus.grounds(city, pos))
                && (Carabinieri.isJailed(player) || Carabinieri.restrained(player) || !staff(player));
    }

    private static boolean staff(ServerPlayer p) { return p.isCreative() || p.isSpectator(); }

    static boolean sentinel(NapoliResident npc) { return npc.entityTags().contains(SENTINEL); }

    private static void staffPosts(ServerLevel city) {
        for (var post : NapoliPrison.POSTS) {
            if (city.players().stream().noneMatch(p -> post.distToCenterSqr(p.position()) <= 32 * 32)
                    || !PlayerNavigator.free(city, post)) continue;
            if (!city.getEntitiesOfClass(NapoliResident.class, new AABB(post).inflate(2), PrisonSecurity::sentinel).isEmpty())
                continue;
            var guard = NapoliResident.create(city, NapoliResident.Role.CARABINIERE, post, 180);
            guard.addTag(SENTINEL);
            guard.setCustomName(Component.translatable("napuli.prison.guard"));
            guard.setNoAi(true);
            city.addFreshEntity(guard);
        }
    }

    /** A single escort holds the chamber until both occupants are on the far side. */
    static boolean transfer(ServerLevel city, ServerPlayer p, BlockPos openGate) {
        return (Carabinieri.restrained(p)||PrisonRelease.active(p)) && p.level()==city && transfer(city,p.getUUID(),openGate);
    }

    static boolean transfer(ServerLevel city,NapoliResident npc,BlockPos openGate){
        return CityPublicOrder.jailed(city,npc.getUUID())&&transfer(city,npc.getUUID(),openGate);
    }

    private static boolean transfer(ServerLevel city,UUID id,BlockPos openGate){
        if (!NapoliPrison.OUTER_GATE.equals(openGate) && !NapoliPrison.INNER_GATE.equals(openGate)) return false;
        var control = city.getAttachedOrCreate(CONTROL, Control::new);
        if (control.escort != null && !control.escort.equals(id) && city.getGameTime() < control.gateUntil)
            return false;
        var other = openGate.equals(NapoliPrison.OUTER_GATE) ? NapoliPrison.INNER_GATE : NapoliPrison.OUTER_GATE;
        if (!door(city, other, false) || !door(city, openGate, true)) return false;
        control.escort = id;
        control.gateUntil = city.getGameTime() + 10;
        return true;
    }

    static void endTransfer(ServerLevel city,net.minecraft.world.entity.Entity escort) {
        var control = city.getAttached(CONTROL);
        if (control != null && escort.getUUID().equals(control.escort)) closeTransfer(city, control);
    }

    static boolean cellDoor(ServerLevel city,BlockPos cell){
        return openForPassage(city,NapoliPrison.cellDoor(cell));
    }

    static boolean openForPassage(ServerLevel city,BlockPos gate){
        if(!door(city,gate,true))return false;
        city.getAttachedOrCreate(CONTROL,Control::new).cellDoors.put(gate,city.getGameTime()+20);
        return true;
    }

    private static void closeTransfer(ServerLevel city, Control control) {
        door(city, NapoliPrison.OUTER_GATE, false);
        door(city, NapoliPrison.INNER_GATE, false);
        control.escort = null;
    }

    private static boolean door(ServerLevel city, BlockPos lower, boolean open) {
        if (!city.hasChunkAt(lower)) return false;
        var state = city.getBlockState(lower);
        var upper = city.getBlockState(lower.above());
        if (!state.is(Blocks.IRON_DOOR) || !upper.is(Blocks.IRON_DOOR)) return false;
        if (state.getValue(DoorBlock.OPEN) != open || upper.getValue(DoorBlock.OPEN) != open) {
            city.setBlock(lower, state.setValue(DoorBlock.OPEN, open).setValue(DoorBlock.POWERED, false),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            city.setBlock(lower.above(), upper.setValue(DoorBlock.OPEN, open).setValue(DoorBlock.POWERED, false),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            CityEffects.sound(city, null, lower, open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE,
                    SoundSource.BLOCKS, .85f, .9f);
        }
        return true;
    }

    static void tick(ServerLevel city) {
        if (!NapoliPrison.installed(city) || PrisonCampus.gatehouse(city)) return;
        var control = city.getAttachedOrCreate(CONTROL, Control::new);
        long now = city.getGameTime();
        if (now % 40 == 0) staffPosts(city);
        var escort = control.escort == null ? null : city.getEntity(control.escort);
        boolean authorized=escort instanceof ServerPlayer p && (Carabinieri.restrained(p) || PrisonRelease.active(p))
                || escort instanceof NapoliResident npc && CityPublicOrder.jailed(city,npc.getUUID());
        if (!authorized || !escort.isAlive() || now >= control.gateUntil) closeTransfer(city, control);
        control.cellDoors.entrySet().removeIf(entry->now>=entry.getValue()&&door(city,entry.getKey(),false));
        if (now%20==0 && !control.cellDoors.containsKey(NapoliPrison.YARD_GATE)) door(city,NapoliPrison.YARD_GATE,false);
        if(now%20==0)for(var cell:NapoliPrison.CELLS){
            var gate=NapoliPrison.cellDoor(cell);
            if(!control.cellDoors.containsKey(gate))door(city,gate,false);
        }
        for (var p : city.players()) {
            if (!p.isAlive() || staff(p) || Carabinieri.isJailed(p)
                    || (PrisonCampus.inside(city) ? PrisonVisitorDesk.publicArea(p) : !NapoliPrison.restricted(p.blockPosition()))
                    || p.getUUID().equals(control.escort) || PrisonEscort.inWing(p)) continue;
            var exit = NapoliPrison.GATE;
            p.stopRiding();
            if (!p.teleportTo(city, exit.getX() + .5, exit.getY(), exit.getZ() + .5, Set.of(), 180, 0, true))
                continue;
            if (control.alarmUntil <= now)
                CityEffects.sound(city, null, NapoliPrison.ALARM, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 2, .65f);
            control.alarmUntil = now + 100;
            p.sendOverlayMessage(Component.translatable("napuli.prison.restricted"));
        }
        if (!city.hasChunkAt(NapoliPrison.ALARM)) return;
        var lamp = city.getBlockState(NapoliPrison.ALARM);
        boolean lit = control.alarmUntil > now;
        if (lamp.is(Blocks.REDSTONE_LAMP) && lamp.getValue(BlockStateProperties.LIT) != lit)
            city.setBlock(NapoliPrison.ALARM, lamp.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_CLIENTS);
    }

    private PrisonSecurity() {}
}
