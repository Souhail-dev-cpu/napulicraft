package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.phys.Vec3;

/** The fighting sports on this side: eyes locked on the other one, a view from the shoulder, the two mouse buttons for the blows, bars and combinations on screen. */
public final class DuelClient {
    private static final int ART = 0, PHASE = 1, RIVAL = 2, MINE = 3, HIS = 4, BREATH = 5, HIS_BREATH = 6, POINTS = 7, HIS_POINTS = 8, ROUND = 9, SECONDS = 10, COMBO = 11, COUNT = 12, RISE = 13, MARK = 14, BEAT = 15;
    /** phases and requests, as the server counts them */
    private static final int WAIT = 0, FIGHT = 1, DOWN = 2, COUNTING = 3, OVER = 4, APART = 5, GRIP = 6, JUDO = 2, KARATE = 3, KATA = 4;
    private static DuelView now;
    private static int remaining, saidFor, comboFor, combo;
    private static String said = "";
    private static float phase;
    private static boolean lock = true, guard, jump;
    private static CameraType before;
    private static long frame;
    private static float yaw, pitch;

    public static boolean fighting() { return remaining > 0 && now != null; }
    public static boolean locked() { return fighting() && (kata() || lock && rival() != null); }
    private static boolean kata() { return now.v()[ART] == KATA; }
    private static Entity rival() { var mc = Minecraft.getInstance(); return mc.level == null ? null : mc.level.getEntity(now.v()[RIVAL]); }
    private static boolean judo() { return now.v()[ART] == JUDO; }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DuelView.TYPE, (packet, ctx) -> {
            if (!fighting()) { lock = true; var p = ctx.player(); if (p != null) { yaw = p.getYRot(); pitch = p.getXRot(); } }
            now = packet; remaining = 12; phase = packet.v()[MARK] / 1000f;
            if (!packet.said().isEmpty()) { said = packet.said(); saidFor = 6; }
            if (packet.v()[COMBO] > 1) { combo = packet.v()[COMBO]; comboFor = 24; }
        });
        ClientPlayNetworking.registerGlobalReceiver(DuelView.Gear.TYPE, (packet, ctx) -> { for (int i = 0; i + 1 < packet.worn().length; i += 2) WORN.put(packet.worn()[i], new int[] {packet.worn()[i + 1], clock + 30}); });
        ClientPlayNetworking.registerGlobalReceiver(DuelView.Menu.TYPE, (packet, ctx) -> ctx.client().setScreenAndShow(new DojoScreen(packet)));
        ClientTickEvents.START_CLIENT_TICK.register(mc -> { if (fighting() && mc.gui.screen() == null && mc.player != null) hands(mc); });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) { remaining = 0; WORN.clear(); } else if (remaining > 0) remaining--;
            clock++; WORN.values().removeIf(w -> w[1] < clock);
            if (saidFor > 0) saidFor--; if (comboFor > 0) comboFor--;
            if (now != null && now.v()[BEAT] > 0) phase += 2f / now.v()[BEAT];
            if (fighting() && before == null) { before = mc.options.getCameraType(); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            else if (!fighting() && before != null) { if (mc.level != null) mc.options.setCameraType(before); before = null; guard = false; }
        });
        HudElementRegistry.addLast(Napuli.id("duel"), DuelClient::draw);
    }
    private static int dir(Options o) { return o.keyLeft.isDown() ? 3 : o.keyRight.isDown() ? 4 : o.keyDown.isDown() ? 2 : o.keyUp.isDown() ? 1 : 0; }
    private static void act(int what, int dir) { ClientPlayNetworking.send(new DuelView.Act(what, dir)); }
    private static void hands(Minecraft mc) {
        var o = mc.options;
        while (o.keyAttack.consumeClick()) act(0, dir(o));
        while (o.keyUse.consumeClick()) act(1, dir(o));
        while (o.keyPickItem.consumeClick()) lock = !lock;
        boolean g = o.keyShift.isDown(), j = o.keyJump.isDown();
        if (g != guard) { act(g ? 2 : 3, 0); guard = g; }
        if (j && !jump) act(4, dir(o));
        jump = j;
    }

    // ---------------------------------------------------------------- the lock
    /** before every frame: the player looks at the other, wherever they both go */
    public static void aim(float partial) {
        long t = System.nanoTime(); float dt = Math.min(.1f, (t - frame) / 1e9f); frame = t;
        var p = Minecraft.getInstance().player;
        if (p == null || !locked()) { if (p != null) { yaw = p.getYRot(); pitch = p.getXRot(); } return; }
        if (kata()) { float k = 1 - (float) Math.exp(-dt * 9); yaw += Mth.wrapDegrees(now.v()[ROUND] - yaw) * k; pitch += -pitch * k; p.setYRot(yaw); p.setXRot(pitch); p.yRotO = yaw; p.xRotO = pitch; p.yBodyRot = p.yBodyRotO = yaw; p.yHeadRot = p.yHeadRotO = yaw; return; }
        var to = rival().getPosition(partial).add(0, 1.35, 0).subtract(p.getEyePosition(partial));
        float y = (float) Math.toDegrees(Math.atan2(-to.x, to.z)), x = (float) Math.clamp(-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -30, 30), k = 1 - (float) Math.exp(-dt * 14);
        yaw += Mth.wrapDegrees(y - yaw) * k; pitch += (x - pitch) * k;
        p.setYRot(yaw); p.setXRot(pitch); p.yRotO = yaw; p.xRotO = pitch; p.yBodyRot = p.yBodyRotO = yaw; p.yHeadRot = p.yHeadRotO = yaw;
    }
    private static float camera; private static Vec3 middle; private static double away; private static long cameraFrame;
    public static float viewYaw() { return camera; }
    public static float viewPitch() { return 12; }
    /** the two of them in the frame, a little from the side: the blows are seen, not hidden by the back of who throws them */
    public static Vec3 eye() { return middle.subtract(Vec3.directionFromRotation(viewPitch(), camera).scale(away)); }
    public static void follow(float partial) {
        long t = System.nanoTime(); float dt = (t - cameraFrame) / 1e9f; cameraFrame = t;
        var p = Minecraft.getInstance().player; var o = rival();
        if (kata()) { middle = p.getPosition(partial).add(0, .45, 0); camera = 156; away = 5.4; return; }
        var to = p.getPosition(partial).lerp(o.getPosition(partial), .5).add(0, judo() ? .6 : .72, 0);
        double far = (judo() ? 4.5 : 4) + Math.min(2.5, Math.max(0, p.distanceTo(o) - 1.2) * .8);
        // from whichever side is nearer to where the camera already is: when they change places it does not swing round
        float a = yaw + 58, b = yaw - 58, side = Math.abs(Mth.wrapDegrees(a - camera)) <= Math.abs(Mth.wrapDegrees(b - camera)) + 8 ? a : b;
        if (dt > .5f || middle == null || middle.distanceTo(to) > 6) { camera = yaw + 58; middle = to; away = far; return; }
        camera += Mth.wrapDegrees(side - camera) * (1 - (float) Math.exp(-dt * 5)); double k = 1 - Math.exp(-dt * 8);
        middle = middle.lerp(to, k); away += (far - away) * k;
    }

    // ---------------------------------------------------------------- gloves, shorts, jackets
    private static final Map<Integer, int[]> WORN = new HashMap<>();
    private static int clock;
    private static final Map<Integer, ItemStack[]> SUITS = new HashMap<>();
    private static ItemStack racket;
    private static ItemStack racket() { if (racket == null) { racket = new ItemStack(Items.PAPER); racket.set(DataComponents.ITEM_MODEL, Napuli.id("racchetta")); } return racket; }
    private static ItemStack[] suit(int gear) {
        return SUITS.computeIfAbsent(gear, k -> {
            String id = k == DuelView.Gear.RED ? "guantoni_rossi" : k == DuelView.Gear.BLUE ? "guantoni_blu" : k == DuelView.Gear.AKA ? "karategi_rosso" : k == DuelView.Gear.AO ? "karategi_blu" : k == DuelView.Gear.BLUE_GI ? "judogi_ospite" : "judogi_" + DuelView.BELTS.get(Math.clamp(k - DuelView.Gear.WHITE_GI, 0, 6));
            var r = new ItemStack[2];
            for (int i = 0; i < 2; i++) {
                var slot = i == 0 ? EquipmentSlot.CHEST : EquipmentSlot.LEGS;
                r[i] = new ItemStack(i == 0 ? Items.LEATHER_CHESTPLATE : Items.LEATHER_LEGGINGS);
                r[i].set(DataComponents.EQUIPPABLE, Equippable.builder(slot).setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, Napuli.id(id))).build());
            }
            return r;
        });
    }
    /** who fights wears the clothes of his sport, whatever he has on */
    public static void dress(LivingEntity who, HumanoidRenderState state) {
        if (fighting() && who.getId() == now.v()[RIVAL]) state.nameTag = null;
        var gear = WORN.get(who.getId());
        if (gear == null) return;
        if (gear[0] == DuelView.Gear.RACKET) {
            state.rightHandItemState.clear(); state.leftHandItemState.clear();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(state.rightHandItemState, racket(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, who);
            return;
        }
        var s = suit(gear[0]);
        state.chestEquipment = s[0]; state.legsEquipment = s[1]; state.headEquipment = ItemStack.EMPTY; state.feetEquipment = ItemStack.EMPTY;
        state.rightHandItemState.clear(); state.leftHandItemState.clear();
    }

    // ---------------------------------------------------------------- on screen
    private static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, float k, int colour, boolean fromRight) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xee0e161d);
        int n = Math.round(w * Math.clamp(k, 0, 1));
        g.fill(fromRight ? x + w - n : x, y, fromRight ? x + w : x + n, y + h, colour);
    }
    private static void centre(GuiGraphicsExtractor g, Font f, String s, int y, int colour) { g.text(f, s, (g.guiWidth() - f.width(s)) / 2, y, colour, true); }
    private static String t(String key, Object... with) { return Component.translatable("napuli.duel." + key, with).getString(); }
    private static void draw(GuiGraphicsExtractor g) {
        if (!fighting()) return;
        var mc = Minecraft.getInstance(); var f = mc.font; int[] v = now.v();
        int W = 96, c = g.guiWidth() / 2, y = g.guiHeight() - 82, l = c - 16 - W, r = c + 16;
        boolean judo = judo();
        if (kata()) { form(g, mc, f, v, c, y); return; }
        boolean karate = v[ART] == KARATE;
        // the two of them, bar against bar
        g.text(f, f.plainSubstrByWidth(mc.player.getGameProfile().name(), W), l, y - 10, 0xffffffff, true);
        String him = f.plainSubstrByWidth(now.rival(), W); g.text(f, him, r + W - f.width(him), y - 10, 0xffffffff, true);
        int good = judo ? 0xff6fb7e0 : 0xff5cc46c, low = karate ? 0xffd6392f : 0xffe0563c, his = karate ? 0xff2f6fd0 : v[HIS] > 30 ? good : low; if (karate) good = low;
        bar(g, l, y, W, 7, v[MINE] / 100f, v[MINE] > 30 ? good : low, true); bar(g, r, y, W, 7, v[HIS] / 100f, his, false);
        bar(g, l, y + 10, W, 2, v[BREATH] / 100f, 0xfff0c04a, true); bar(g, r, y + 10, W, 2, v[HIS_BREATH] / 100f, 0xfff0c04a, false);
        String time = v[SECONDS] / 60 + ":" + String.format("%02d", v[SECONDS] % 60);
        centre(g, f, time, y - 10, 0xffffe9b0); if (!judo && !karate) centre(g, f, "R" + v[ROUND], y, 0xffffffff);
        if (karate) { // the red dot of who scored first, the warnings under the bars
            if (v[ROUND] == 1) g.text(f, "SENSHU", l - 40, y, 0xffffd34a, true); if (v[ROUND] == 2) g.text(f, "SENSHU", r + W + 5, y, 0xffffd34a, true);
            for (int i = 0; i < v[RISE]; i++) g.fill(l + i * 8, y + 15, l + i * 8 + 6, y + 19, 0xffffa23c); for (int i = 0; i < v[MARK]; i++) g.fill(r + W - 6 - i * 8, y + 15, r + W - i * 8, y + 19, 0xffffa23c);
        }
        String score = v[POINTS] + " - " + v[HIS_POINTS]; if (judo || karate) centre(g, f, score, y, 0xffffffff);
        // what just happened
        if (saidFor > 0) centre(g, f, said, y - 24, 0xffffffff);
        if (comboFor > 0 && !judo) { var m = g.pose(); m.pushMatrix(); m.translate(l, y - 28); m.scale(2, 2); g.text(f, "x" + combo, 0, 0, combo > 3 ? 0xffff7a3c : 0xffffd34a, true); m.popMatrix(); }
        if (v[PHASE] == WAIT && v[COUNT] > 0 && v[COUNT] <= 3) big(g, f, "" + v[COUNT], 0xffffffff);
        if (v[PHASE] == DOWN || v[PHASE] == COUNTING) {
            big(g, f, "" + Math.max(1, v[COUNT]), 0xffff7a5c);
            if (v[PHASE] == DOWN) { centre(g, f, t("rise", mc.options.keyAttack.getTranslatedKeyMessage()), g.guiHeight() / 2 - 14, 0xffffffff); bar(g, c - 40, g.guiHeight() / 2, 80, 5, v[RISE] / 100f, 0xff5cc46c, false); }
        }
        if (v[PHASE] == GRIP) beat(g, c, y - 44, phase % 2 > 1 ? 2 - phase % 2 : phase % 2);
        // once it is known, out of the way of the fight
        if (!karate || v[PHASE] == WAIT || v[SECONDS] > 110) keys(g, f, mc.options, v, judo);
        mark(g, mc);
    }
    /** the kata: what to do, the beat, how it is going */
    private static void form(GuiGraphicsExtractor g, Minecraft mc, Font f, int[] v, int c, int y) {
        if (saidFor > 0) centre(g, f, said, y - 10, 0xffffffff);
        if (v[PHASE] == GRIP) {
            beat(g, c, y + 8, Math.clamp(phase, 0, 1));
            var o = mc.options; var key = (v[COUNT] == 0 ? o.keyAttack : v[COUNT] == 1 ? o.keyUse : o.keyShift).getTranslatedKeyMessage().getString();
            int colour = v[RISE] == 1 ? 0xff7d8b92 : v[COUNT] == 0 ? 0xffffd34a : v[COUNT] == 1 ? 0xffff7a3c : 0xff6fb7e0; String what = "[" + key + "] " + t(v[COUNT] == 0 ? "punch" : v[COUNT] == 1 ? "kick" : "block");
            var m = g.pose(); m.pushMatrix(); m.translate(c - f.width(what), y - 32); m.scale(2, 2); g.text(f, what, 0, 0, colour, true); m.popMatrix();
        }
        bar(g, c - 60, y + 24, 120, 4, v[MINE] / 100f, v[MINE] > 55 ? 0xff5cc46c : 0xffe0563c, false);
        centre(g, f, v[POINTS] + "/" + v[HIS_POINTS], y + 31, 0xffe5ffc9);
    }
    private static void beat(GuiGraphicsExtractor g, int c, int b, float at) {
            int w = 120, x = c - w / 2;
            g.fill(x - 1, b - 1, x + w + 1, b + 7, 0xee0e161d);
            g.fill(x + Math.round(w * .26f), b, x + Math.round(w * .74f), b + 6, 0xff8a7430); g.fill(x + Math.round(w * .4f), b, x + Math.round(w * .6f), b + 6, 0xff46b266);
            int m = x + Math.round(w * at); g.fill(m - 1, b - 3, m + 1, b + 9, 0xffffffff);
    }
    private static void big(GuiGraphicsExtractor g, Font f, String s, int colour) { var m = g.pose(); m.pushMatrix(); m.translate(g.guiWidth() / 2f - f.width(s) * 1.5f, g.guiHeight() / 2f - 52); m.scale(3, 3); g.text(f, s, 0, 0, colour, true); m.popMatrix(); }
    private static void keys(GuiGraphicsExtractor g, Font f, Options o, int[] v, boolean judo) {
        var light = o.keyAttack.getTranslatedKeyMessage(); var heavy = o.keyUse.getTranslatedKeyMessage(); var shift = o.keyShift.getTranslatedKeyMessage(); var space = o.keyJump.getTranslatedKeyMessage(); var middle = o.keyPickItem.getTranslatedKeyMessage();
        String title = List.of("Boxe", "Kickboxing", "Judo", "Karate", "Kata").get(v[ART]);
        var lines = judo ? v[PHASE] == GRIP ? List.of(t("pull", light), t("throw", heavy), t("throw_osoto", o.keyUp.getTranslatedKeyMessage()), t("throw_seoi", o.keyDown.getTranslatedKeyMessage()), t("throw_sweep", o.keyLeft.getTranslatedKeyMessage(), o.keyRight.getTranslatedKeyMessage()), t("brace", shift))
                : List.of(t("grab", light), t("dodge", space), t("lock", middle)) : v[ART] == KARATE ? List.of(t("punches", light), t("kicks", heavy), t("sweep"), t("jodan"), t("ura"), t("guard", shift), t("dodge", space)) : List.of(t("light", light), t("heavy", heavy), t("guard", shift), t("dodge", space), t("lock", middle));
        int w = f.width(title), x = 6, y = 8;
        for (var s : lines) w = Math.max(w, f.width(s));
        g.fill(x - 4, y - 4, x + w + 5, y + 13 + 11 * lines.size(), 0xee15222e); g.fill(x - 4, y - 4, x + w + 5, y - 2, 0xffd6453c);
        g.text(f, title, x, y, 0xfff4d7b8, true);
        for (int i = 0; i < lines.size(); i++) g.text(f, lines.get(i), x, y + 13 + 11 * i, 0xffe5ffc9, true);
    }
    /** the mark of the lock, over his head */
    private static void mark(GuiGraphicsExtractor g, Minecraft mc) {
        if (!locked() || kata()) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var o = rival(); var s = mc.gameRenderer.projectPointToScreen(o.getPosition(partial).add(0, o.getBbHeight() + .45, 0));
        if (s.z > 1) return;
        int x = (int) ((s.x + 1) / 2 * g.guiWidth()), y = (int) ((1 - s.y) / 2 * g.guiHeight());
        for (int i = 0; i < 5; i++) g.fill(x - 4 + i, y + i, x + 5 - i, y + i + 1, 0xffe8442e);
    }
    private DuelClient() {}
}
