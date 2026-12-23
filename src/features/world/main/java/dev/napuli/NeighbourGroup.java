package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.*;

class NeighbourGroup {
    final ServerLevel level;
    final BlockPos at;
    final List<NapoliResident> people = new ArrayList<>();
    final List<Display.ItemDisplay> props = new ArrayList<>();
    int age;
    private final List<BlockPos> lamps = new ArrayList<>();

    NeighbourGroup(ServerLevel level, BlockPos at) {
        this.level = level;
        this.at = at;
    }

    NapoliResident actor(BlockPos pos, float yaw, NapoliResident.Role role, int look, String name, String line) {
        var npc = NapoliResident.create(level,role,pos,yaw);
        npc.gatheringLine = line;
        npc.setEmploymentAppearance(role,look);
        npc.setNoAi(true);
        npc.setCustomName(Component.literal(name));
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        level.addFreshEntity(npc);
        people.add(npc);
        return npc;
    }

    void say(int index, String line, CityGestures.Gesture gesture) {
        var npc = people.get(index);
        if (!npc.isAlive()) return;
        npc.gatheringLine = line;
        npc.animate(gesture,36);
        for (var player : level.players())
            if (player.distanceToSqr(npc) < 225) NpcSpeech.ambient(player,npc,Component.literal(line));
    }

    void tick() {
        age++;
        if (age % 120 == 40)
            for (var npc : people) if (npc.gesture()!=CityGestures.Gesture.TABLE_MOVE) npc.animate(CityGestures.Gesture.NONE,0);
    }

    Display.ItemDisplay prop(String id, double x, double y, double z) {
        var item = new Display.ItemDisplay(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display")),level) {
            @Override public boolean shouldBeSaved() { return false; }
        };
        var stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL,Napuli.id(id));
        item.setItemStack(stack);
        item.setItemTransform(ItemDisplayContext.FIXED);
        item.setNoGravity(true);
        item.setPos(at.getX()+.5+x,at.getY()+y,at.getZ()+.5+z);
        level.addFreshEntity(item);
        props.add(item);
        return item;
    }

    /** invisible light, as strong as the bulbs that are drawn there */
    void lamp(double x, double y, double z, int strength) {
        var p = BlockPos.containing(x, y, z);
        if (!level.getBlockState(p).isAir()) return;
        level.setBlock(p, net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL, strength), 2 | 16);
        lamps.add(p);
    }
    void darken() { for (var p : lamps) if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.LIGHT)) level.removeBlock(p, false); lamps.clear(); }

    void clearProps() {
        props.forEach(Display.ItemDisplay::discard);
        props.clear();
    }

    void close() {
        for (var npc : people) {
            CityMovement.stand(npc);
            npc.discard();
        }
        clearProps();
        darken();
    }
}
