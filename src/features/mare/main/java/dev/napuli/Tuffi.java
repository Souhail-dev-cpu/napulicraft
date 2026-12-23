package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Dives off the rocks: the higher, the more turns, the cleaner the entry, the better; the boys of Marechiaro give the marks. */
final class Tuffi {
    static final AttachmentType<Float> BEST = AttachmentRegistry.<Float>builder().persistent(Codec.FLOAT).copyOnDeath().buildAndRegister(Napuli.id("mare_tuffo"));
    enum Style {
        HEAD("di testa", 1.3f), FEET("a candela", .5f), BOMB("a bomba", .2f), BELLY("di panza", -2.6f);
        final String name; final float worth; Style(String name, float worth) { this.name = name; this.worth = worth; }
    }
    record Dive(double height, double turns, Style style, float mark) {}
    /** out of ten; height alone never makes a ten */
    static Dive judge(double height, double turns, float pitch, boolean curled) {
        var style = curled ? Style.BOMB : pitch > 48 ? Style.HEAD : pitch > 14 && height > 4 && turns < .3 ? Style.BELLY : Style.FEET;
        double base = 7.2 * (1 - Math.exp(-height / 6)), air = Math.min(2, turns * .9); return new Dive(height, turns, style, (float) Math.clamp(Math.round((base + air + style.worth) * 10) / 10., 0, 10));
    }
    private static final class Air { double top, turns; float yaw; }
    private static final Map<UUID, Air> UP = new HashMap<>();
    static void tick(ServerPlayer p) {
        if (p.onGround() || p.isPassenger() || p.onClimbable() || p.getAbilities().flying || p.isSpectator()) { UP.remove(p.getUUID()); return; }
        var a = UP.get(p.getUUID()); if (p.isInWater()) { if (a != null) { UP.remove(p.getUUID()); splash(p, a); } return; }
        if (a == null) { a = new Air(); a.top = p.getY(); a.yaw = p.getYRot(); UP.put(p.getUUID(), a); } a.top = Math.max(a.top, p.getY()); a.turns += Math.abs(Mth.wrapDegrees(p.getYRot() - a.yaw)) / 360; a.yaw = p.getYRot();
    }
    private static void splash(ServerPlayer p, Air a) {
        double height = a.top - 63; if (height < 2.4 || !RealCoast.sea(p.getBlockX(), p.getBlockZ())) return; var city = p.level(); var d = judge(height, a.turns, p.getXRot(), p.isShiftKeyDown()); var at = p.position();
        int drops = d.style == Style.BOMB ? 160 : d.style == Style.BELLY ? 110 : 45; city.sendParticles(ParticleTypes.SPLASH, at.x, 63, at.z, drops, .6, .3, .6, .4); city.sendParticles(ParticleTypes.CLOUD, at.x, 63.1, at.z, drops / 10, .4, .1, .4, .05); city.playSound(null, p.blockPosition(), d.style == Style.BOMB ? SoundEvents.PLAYER_SPLASH_HIGH_SPEED : SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 1, d.style == Style.HEAD ? 1.3f : .8f);
        if (d.style == Style.BELLY && height > 5) p.hurtServer(city, city.damageSources().fall(), 2); float best = p.getAttachedOrElse(BEST, 0f); boolean record = d.mark > best; if (record) p.setAttached(BEST, d.mark); Physique.extra(p, 2.2f);
        NapoliNotice.show(p, DailyLife.line("Tuffo " + d.style.name + " da " + Math.round(height) + " metri" + (d.turns >= .8 ? ", " + (int) Math.round(d.turns) + (d.turns < 1.5 ? " avvitamento" : " avvitamenti") : "") + ": " + String.format(Locale.ITALY, "%.1f", d.mark) + (record ? " · il tuo migliore!" : "")));
        for (var g : CityScenes.open()) if (g instanceof Boys b && b.near(p)) b.marks(p, d, record);
    }
    /** three boys on the rocks who have seen better, always */
    static final class Boys extends NeighbourGroup {
        private static final String[] NAMES = {"Ciro 'o scuoglio", "Lello", "Nennella"}; private Dive last; private int when = -999; private boolean best; private UUID who;
        Boys(ServerLevel city, Vec3 at, Vec3 sea) { super(city, BlockPos.containing(at)); float yaw = CityScenes.yaw(sea.x - at.x, sea.z - at.z); for (int i = 0; i < 3; i++) { var spot = CityScenes.on(at.x + (i - 1) * 1.3, at.z + (i % 2) * .8); CityScenes.person(this, spot, yaw, 61 + i * 34, NAMES[i], "Menate, ca l'acqua è bbona!"); } }
        boolean near(ServerPlayer p) { return p.position().distanceToSqr(Vec3.atCenterOf(at)) < 45 * 45; }
        void marks(ServerPlayer p, Dive d, boolean record) { last = d; when = age; best = record; who = p.getUUID(); }
        @Override void tick() {
            super.tick(); int since = age - when; if (last != null && since % 22 == 12 && since < 66) { int i = since / 22; float v = Math.clamp(Math.round((last.mark + (i - 1) * .5f) * 2) / 2f, 0, 10); say(i, last.style == Style.BELLY ? new String[] {"Mamma mia che panzata! " + v, "T'hê fatto male? " + v, "'A panza rossa rossa! " + v}[i] : new String[] {v + "! ", "Pe' me è " + v, v + ", ma se pò fà meglio"}[i], v > 6 ? CityGestures.Gesture.HAPPY : CityGestures.Gesture.SHOUT); }
            if (last != null && since == 80 && best && last.mark >= 6 && level.getServer().getPlayerList().getPlayer(who) instanceof ServerPlayer p) { say(0, "Chisto è nu campione! Tiene, pigliate nu cafè.", CityGestures.Gesture.WAVE); NapoliStreet.credit(p, 2, "gift", "Tuffo a Marechiaro"); }
            if (since > 100 && age % 300 == 50) say(age / 300 % 3, new String[] {"Menate, ca l'acqua è bbona!", "'E capa! 'E capa t'hê menà!", "Chi se mena d' 'o scoglio cchiù ghiàuto?"}[age / 300 % 3], CityGestures.Gesture.SHOUT);
        }
    }
    private Tuffi() {}
}
