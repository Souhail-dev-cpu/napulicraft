package dev.napuli.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.Napuli;
import dev.napuli.PistolaItem;
import dev.napuli.WeaponAction;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;

public final class WeaponClient {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Napuli.id("weapons"));
    private static final KeyMapping AIM = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.napuli.weapon.aim", InputConstants.KEY_Z, CATEGORY));
    private static final KeyMapping RELOAD = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.napuli.weapon.reload", InputConstants.KEY_I, CATEGORY));

    private record Motion(InteractionHand hand, PistolaItem.Profile profile, boolean reload, int start, int duration) {}
    private static LocalPlayer player;
    private static ClientLevel level;
    private static InteractionHand aimHand;
    private static PistolaItem.Profile aimingProfile;
    private static Motion motion;
    private static int tick;
    private static float aim, previousAim, appliedKick;

    private WeaponClient() {}

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(WeaponClient::tick);
        ClientPlayNetworking.registerGlobalReceiver(WeaponAction.TYPE, (packet, context) -> {
            var client = context.client();
            sync(client);
            var profile = profile(player, packet.hand());
            if (profile == null || profile.ordinal() != packet.profile()) return;
            motion = new Motion(packet.hand(), profile, packet.reloading(), tick, Math.clamp(packet.ticks(), 1, 60));
        });
    }

    private static void sync(Minecraft client) {
        if (client.player == player && client.level == level) return;
        if (player == client.player && player != null) clearKick();
        player = client.player;
        level = client.level;
        motion = null;
        aimHand = null;
        aimingProfile = null;
        aim = previousAim = appliedKick = 0;
        tick = 0;
    }

    private static void tick(Minecraft client) {
        sync(client);
        tick++;
        if (motion != null && (tick - motion.start() > motion.duration()
                || profile(player, motion.hand()) != motion.profile())) motion = null;
        boolean playing = player != null && player.isAlive() && !player.isSpectator()
                && client.gui.screen() == null && !player.isUsingItem();
        InteractionHand heldHand = profile(player, InteractionHand.MAIN_HAND) != null
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var heldProfile = profile(player, heldHand);
        boolean reload = false;
        while (RELOAD.consumeClick()) reload = true;
        if (reload && playing && heldProfile != null && ClientPlayNetworking.canSend(WeaponAction.Reload.TYPE)) {
            ClientPlayNetworking.send(new WeaponAction.Reload(heldHand == InteractionHand.OFF_HAND));
        }

        if (heldProfile != aimingProfile || heldHand != aimHand) {
            previousAim = aim = 0;
            aimHand = heldHand;
            aimingProfile = heldProfile;
        }
        boolean firstPerson = firstPerson(client);
        boolean holdAim = playing && firstPerson && heldProfile != null && AIM.isDown()
                && (motion == null || !motion.reload());
        previousAim = aim;
        aim = Mth.approach(aim, holdAim ? 1 : 0, holdAim ? .23f : .31f);

        if (!playing || !firstPerson || CompanionOptions.current.reducedMotion) {
            clearKick();
        } else {
            float desired = motion != null && !motion.reload() ? shotCurve(progress(motion, 0)) * pitchKick(motion.profile()) : 0;
            float pitch = player.getXRot();
            float adjusted = Math.clamp(pitch + appliedKick - desired, -90, 90);
            if (adjusted != pitch) player.setXRot(adjusted);
            appliedKick -= adjusted - pitch;
        }
    }

    private static PistolaItem.Profile profile(LocalPlayer player, InteractionHand hand) {
        return player != null && player.getItemInHand(hand).getItem() instanceof PistolaItem firearm
                ? firearm.profile() : null;
    }

    private static boolean firstPerson(Minecraft client) {
        return player != null && client.options.getCameraType().isFirstPerson() && client.getCameraEntity() == player;
    }

    private static void clearKick() {
        if (player != null && appliedKick != 0) player.setXRot(Math.clamp(player.getXRot() + appliedKick, -90, 90));
        appliedKick = 0;
    }

    public static float aim(InteractionHand hand, PistolaItem.Profile profile, float partialTick) {
        if (profile != aimingProfile || hand != aimHand) return 0;
        float progress = Mth.lerp(partialTick, previousAim, aim);
        return progress * progress * (3 - 2 * progress);
    }

    public static float zoom(float fov, float partialTick) {
        var client = Minecraft.getInstance();
        if (aimingProfile == null || !firstPerson(client)) return fov;
        float multiplier = switch (aimingProfile) {
            case PISTOL -> .86f;
            case REVOLVER -> .84f;
            case CARBINE -> .75f;
        };
        return fov * Mth.lerp(aim(aimHand, aimingProfile, partialTick), 1, multiplier);
    }

    public static float recoil(InteractionHand hand, PistolaItem.Profile profile, float partialTick) {
        return forHand(hand, profile) && !motion.reload()
                ? shotCurve(progress(motion, partialTick)) * (CompanionOptions.current.reducedMotion ? .42f : 1) : 0;
    }

    public static float reload(InteractionHand hand, PistolaItem.Profile profile, float partialTick) {
        return forHand(hand, profile) && motion.reload() ? progress(motion, partialTick) : -1;
    }

    private static boolean forHand(InteractionHand hand, PistolaItem.Profile profile) {
        return motion != null && motion.hand() == hand && motion.profile() == profile;
    }

    private static float progress(Motion action, float partialTick) {
        return Math.clamp((tick - action.start() + partialTick) / action.duration(), 0, 1);
    }

    private static float shotCurve(float progress) {
        float remaining = 1 - progress;
        return remaining * remaining;
    }

    private static float pitchKick(PistolaItem.Profile profile) {
        return switch (profile) {
            case PISTOL -> 2.5f;
            case REVOLVER -> 4.5f;
            case CARBINE -> 3.2f;
        };
    }
}
