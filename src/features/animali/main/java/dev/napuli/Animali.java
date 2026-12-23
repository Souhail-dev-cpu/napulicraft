package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;

/** Strays that belong to a street and learn to trust who feeds them, pets that belong to somebody and need him, and the vet. */
final class Animali {
    static final int CELL = 96, TRUST = 3, MOST = 4; private static final long DAY = 24000;
    static Item KIBBLE;
    // ---------------------------------------------------------------- the strays: always the same ones in the same street
    record Stray(String id, boolean dog, int kind, String name, BlockPos at) {}
    private static final String[] DOGS = {"Zorro", "Pezza", "Nerone", "Cicciotto", "Bobby", "Stellina", "Macchia", "Ringo", "Lilla", "Totò", "Briciola", "Pasquale"}, CATS = {"Micia", "Tigre", "Pallina", "Nerina", "Romeo", "Cenere", "Baffone", "Sciuscià", "Matilde", "Gigino"};
    private static final AttachmentType<Long> STRAY = AttachmentRegistry.create(Napuli.id("randagio")); private static final AttachmentType<String> WHO = AttachmentRegistry.create(Napuli.id("randagio_nome"));
    private static final AttachmentType<List<String>> ADOPTED = AttachmentRegistry.<List<String>>builder().persistent(Codec.STRING.listOf()).buildAndRegister(Napuli.id("randagi_adottati"));
    private static final AttachmentType<Map<String, Integer>> KNOWN = AttachmentRegistry.<Map<String, Integer>>builder().persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath().buildAndRegister(Napuli.id("randagi_fiducia"));
    private static final Map<Long, List<Stray>> CELLS = new HashMap<>(); private static final Map<String, TamableAnimal> OUT = new HashMap<>(); private static final Map<String, Long> LUNCH = new HashMap<>();
    static boolean stray(Entity e) { return e.hasAttached(STRAY); }
    static List<Stray> cell(int cx, int cz) {
        return CELLS.computeIfAbsent((long) cx << 32 | cz & 0xffffffffL, k -> {
            var dice = new java.util.Random(cx * 341873128712L ^ cz * 132897987541L ^ 77); dice.nextInt(); var l = new ArrayList<Stray>(); if (dice.nextInt(100) < 34) add(l, cx, cz, "d", true, dice); int cats = dice.nextInt(100) < 52 ? 1 + dice.nextInt(2) : 0; for (int i = 0; i < cats; i++) add(l, cx, cz, "g" + i, false, dice); return List.copyOf(l);
        });
    }
    private static void add(List<Stray> to, int cx, int cz, String tail, boolean dog, java.util.Random dice) {
        var map = RealMap.get(); int kind = dice.nextInt(dog ? Cane.KINDS.length : 11); String name = dog ? DOGS[dice.nextInt(DOGS.length)] : CATS[dice.nextInt(CATS.length)];
        for (int n = 0; n < 40; n++) { int x = cx * CELL + dice.nextInt(CELL), z = cz * CELL + dice.nextInt(CELL), s = map.surface(x, z); if (map.inside(x, z) && map.buildingId(x, z) == 0 && (s == RealMap.SIDEWALK || s == RealMap.PLAZA || s == RealMap.GRASS || s == RealMap.BASOLI)) { to.add(new Stray(cx + "_" + cz + "_" + tail, dog, kind, name, DailyLife.ground(x, z))); return; } }
    }
    static TamableAnimal make(ServerLevel level, boolean dog, int kind) { if (dog) { var c = Napuli.CANE.create(level, EntitySpawnReason.EVENT); c.kind(kind); return c; } var g = Napuli.GATTO.create(level, EntitySpawnReason.EVENT); g.kind(kind); return g; }
    private static void streets(ServerLevel city) {
        var gone = city.getServer().overworld().getAttachedOrElse(ADOPTED, List.of()); OUT.values().removeIf(a -> { if (!a.isAlive() || a.level() != city) return true; if (stray(a) && city.players().stream().noneMatch(p -> p.distanceToSqr(a) < 110 * 110)) { a.discard(); return true; } return !stray(a); });
        for (var p : city.players()) { int cx = Math.floorDiv(p.getBlockX(), CELL), cz = Math.floorDiv(p.getBlockZ(), CELL); for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (var s : cell(cx + dx, cz + dz)) if (OUT.size() < 24 && !OUT.containsKey(s.id) && !gone.contains(s.id) && s.at.distToCenterSqr(p.position()) < 72 * 72 && city.hasChunkAt(s.at) && DailyLife.free(city, s.at)) spawn(city, s); }
    }
    static TamableAnimal spawn(ServerLevel city, Stray s) { var a = make(city, s.dog, s.kind); a.setAttached(STRAY, 1L); a.setAttached(WHO, s.id); a.snapTo(s.at.getX() + .5, s.at.getY(), s.at.getZ() + .5, city.getRandom().nextFloat() * 360, 0); a.setHomeTo(s.at, 16); a.setCustomName(Component.literal(s.name)); if (!city.addFreshEntity(a)) return null; OUT.put(s.id, a); return a; }
    static int trust(ServerPlayer p, String id) { return p.getAttachedOrElse(KNOWN, Map.of()).getOrDefault(id, 0); }

    // ---------------------------------------------------------------- the pets
    record Pet(String id, boolean dog, int kind, String name, long fed, boolean chip, long vaccine, boolean ill, String dimension, BlockPos at, int life) {
        static final Codec<Pet> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("id").forGetter(Pet::id), Codec.BOOL.fieldOf("dog").forGetter(Pet::dog), Codec.INT.fieldOf("kind").forGetter(Pet::kind), Codec.STRING.fieldOf("name").forGetter(Pet::name), Codec.LONG.fieldOf("fed").forGetter(Pet::fed), Codec.BOOL.fieldOf("chip").forGetter(Pet::chip), Codec.LONG.fieldOf("vaccine").forGetter(Pet::vaccine), Codec.BOOL.fieldOf("ill").forGetter(Pet::ill), Codec.STRING.fieldOf("dimension").forGetter(Pet::dimension), BlockPos.CODEC.fieldOf("at").forGetter(Pet::at), Codec.INT.fieldOf("life").forGetter(Pet::life)).apply(i, Pet::new));
        Pet fed(long now) { return new Pet(id, dog, kind, name, now, chip, vaccine, ill, dimension, at, life); } Pet named(String n) { return new Pet(id, dog, kind, n, fed, chip, vaccine, ill, dimension, at, life); } Pet cared(boolean c, long v, boolean i) { return new Pet(id, dog, kind, name, fed, c, v, i, dimension, at, life); } Pet moved(String d, BlockPos p) { return new Pet(id, dog, kind, name, fed, chip, vaccine, ill, d, p, life); } Pet again() { return new Pet(id, dog, kind, name, fed, chip, vaccine, ill, dimension, at, life + 1); }
        /** days since the last meal */
        double hunger(long now) { return Math.max(0, now - fed) / (double) DAY; }
    }
    static final AttachmentType<List<Pet>> PETS = AttachmentRegistry.<List<Pet>>builder().persistent(Pet.CODEC.listOf()).copyOnDeath().buildAndRegister(Napuli.id("animali"));
    private static final AttachmentType<String> PET = AttachmentRegistry.<String>builder().persistent(Codec.STRING).buildAndRegister(Napuli.id("animale")); private static final AttachmentType<Integer> LIFE = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).buildAndRegister(Napuli.id("animale_vita"));
    private static final Map<String, TamableAnimal> HOME = new HashMap<>();
    static long now(ServerLevel l) { return l.getOverworldClockTime(); }
    static List<Pet> pets(ServerPlayer p) { return p.getAttachedOrElse(PETS, List.of()); }
    static Pet pet(ServerPlayer p, String id) { for (var x : pets(p)) if (x.id.equals(id)) return x; return null; }
    static void put(ServerPlayer p, Pet x) { var l = new ArrayList<>(pets(p)); l.removeIf(o -> o.id.equals(x.id)); l.add(x); l.sort(Comparator.comparing(Pet::id)); p.setAttached(PETS, List.copyOf(l)); }
    static Pet own(ServerPlayer p, TamableAnimal a, boolean dog, int kind, String name) {
        var x = new Pet(UUID.randomUUID().toString(), dog, kind, name, now(p.level()), false, -1, false, ScooterGarage.dimension(p.level()), a.blockPosition(), 0); put(p, x); mark(p, a, x); return x;
    }
    private static void mark(ServerPlayer p, TamableAnimal a, Pet x) { a.removeAttached(STRAY); a.removeAttached(WHO); a.clearHome(); a.setNoGravity(false); a.setAttached(PET, x.id); a.setAttached(LIFE, x.life); a.tame(p); a.setOrderedToSit(false); a.setInSittingPose(false); a.setCustomName(Component.literal(x.name)); HOME.put(x.id, a); }
    /** twice a second for everybody: where he is, whether he has eaten; a copy left behind by a whistle goes away */
    static void live(TamableAnimal a, ServerLevel level) {
        if ((a.tickCount + a.getId()) % 40 != 0 || !a.hasAttached(PET) || !(a.getOwner() instanceof ServerPlayer p)) return; var x = pet(p, a.getAttached(PET)); if (x == null || x.life != a.getAttachedOrElse(LIFE, 0)) { a.discard(); return; } HOME.put(x.id, a);
        var dim = ScooterGarage.dimension(level); if (!x.dimension.equals(dim) || x.at.distSqr(a.blockPosition()) > 9) put(p, x.moved(dim, a.blockPosition())); double h = x.hunger(now(level));
        if ((h > 1.2 || x.ill) && a.getRandom().nextInt(7) == 0) { a.playSound(x.dog ? SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("entity.wolf.whine")) : SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("entity.cat.hiss")), .5f, x.dog ? 1 : 1.5f); level.sendParticles(ParticleTypes.SMOKE, a.getX(), a.getEyeY() + .35, a.getZ(), 4, .1, .05, .1, .01); }
        if (h > 2.5 && !x.ill) { put(p, x.cared(x.chip, x.vaccine, true)); NapoliNotice.show(p, DailyLife.line(x.name + " sta male: non mangia da troppo. Portalo dal veterinario.")); } a.setSpeed(x.ill ? .16f : .3f); var sp = a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED); if (sp != null) sp.setBaseValue(x.ill ? .19 : .3);
    }
    static void played(ServerPlayer p, TamableAnimal a) { Physique.extra(p, 1.3f); var x = a.hasAttached(PET) ? pet(p, a.getAttached(PET)) : null; if (x != null) p.sendOverlayMessage(Component.literal(x.name + " te l'ha riportato! Lancialo ancora.")); }
    private static boolean eats(TamableAnimal a, ItemStack s) { return a.isFood(s) || s.is(KIBBLE); }
    private static void hearts(ServerLevel l, TamableAnimal a) { l.sendParticles(ParticleTypes.HEART, a.getX(), a.getEyeY() + .3, a.getZ(), 4, .25, .2, .25, 0); }
    private static void consume(ServerPlayer p, InteractionHand hand) { var s = p.getItemInHand(hand); if (s.is(KIBBLE)) s.hurtAndBreak(1, p, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND); else s.consume(1, p); }

    static InteractionResult touch(TamableAnimal a, Player who, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS; if (!(who instanceof ServerPlayer p)) return InteractionResult.SUCCESS; var level = p.level(); var s = p.getItemInHand(hand); boolean food = eats(a, s); if (s.is(Items.LEAD)) return InteractionResult.PASS;
        if (stray(a)) {
            var id = a.getAttached(WHO); int t = trust(p, id); String name = a.hasCustomName() ? a.getCustomName().getString() : "Randagio"; if (!food) { if (t >= TRUST) { if (pets(p).size() < MOST) return offer(p, a, id, name); p.sendOverlayMessage(Component.literal("Hai già " + MOST + " animali a casa.")); return InteractionResult.SUCCESS; } p.sendOverlayMessage(Component.literal(name + (t == 0 ? " ti guarda da lontano: portagli da mangiare" : " si fida un poco (" + t + " su " + TRUST + "): torna con da mangiare"))); return InteractionResult.SUCCESS; }
            long next = LUNCH.getOrDefault(p.getUUID() + id, 0L) - level.getGameTime(); if (next > 0) { p.sendOverlayMessage(Component.literal(name + " ha la pancia piena, torna tra " + Math.max(1, next / 1200) + (next < 2400 ? " minuto" : " minuti"))); return InteractionResult.SUCCESS; }
            consume(p, hand); LUNCH.put(p.getUUID() + id, level.getGameTime() + 2400); var m = new HashMap<>(p.getAttachedOrElse(KNOWN, Map.of())); m.put(id, Math.min(TRUST, t + 1)); p.setAttached(KNOWN, Map.copyOf(m)); hearts(level, a); level.playSound(null, a, SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, .7f, 1.2f);
            NapoliNotice.show(p, DailyLife.line(t + 1 >= TRUST ? name + " ti viene dietro: cliccalo a mani vuote e portalo a casa." : name + " mangia dalla tua mano. Si fida " + (t + 1) + " su " + TRUST + ".")); return InteractionResult.SUCCESS;
        }
        if (!a.isOwnedBy(p)) { p.sendOverlayMessage(Component.literal("È già di qualcuno. Ma una carezza la prende volentieri.")); hearts(level, a); return InteractionResult.SUCCESS; } var x = a.hasAttached(PET) ? pet(p, a.getAttached(PET)) : null; if (x == null) return InteractionResult.PASS;
        if (food) { if (x.hunger(now(level)) < .12) { p.sendOverlayMessage(Component.literal(x.name + " è pieno.")); return InteractionResult.SUCCESS; } consume(p, hand); put(p, x.fed(now(level))); hearts(level, a); level.playSound(null, a, SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, .7f, 1.2f); p.sendOverlayMessage(Component.literal(x.name + " ha mangiato.")); return InteractionResult.SUCCESS; }
        if (p.isSecondaryUseActive()) { menu(p); return InteractionResult.SUCCESS; } a.setOrderedToSit(!a.isOrderedToSit()); a.getNavigation().stop(); hearts(level, a); p.sendOverlayMessage(Component.literal(x.name + (a.isOrderedToSit() ? " aspetta qui" : " viene con te") + " · accovacciato + clic: la sua scheda")); return InteractionResult.SUCCESS;
    }
    private static InteractionResult offer(ServerPlayer p, TamableAnimal a, String id, String name) { boolean dog = a instanceof Cane; CityCompanion.show(p, "animale", name, List.of(new CompanionBoard.Entry("Portalo a casa", dog ? "Mangia una volta al giorno, vuole passeggiare. Il guinzaglio te lo regala il vicinato." : "Mangia una volta al giorno e fa quello che gli pare.", "animali adotta/" + id), new CompanionBoard.Entry("Lascialo dove sta", "È il " + (dog ? "cane" : "gatto") + " del quartiere: ci pensano un po' tutti.", ""))); return InteractionResult.SUCCESS; }
    static Pet adopt(ServerPlayer p, String id) {
        var a = OUT.get(id); if (a == null || !stray(a) || trust(p, id) < TRUST || pets(p).size() >= MOST || a.distanceToSqr(p) > 12 * 12) return null; boolean dog = a instanceof Cane; int kind = a instanceof Cane c ? c.kind() : kindOf(id); var world = p.level().getServer().overworld(); var gone = new ArrayList<>(world.getAttachedOrElse(ADOPTED, List.of())); gone.add(id); world.setAttached(ADOPTED, List.copyOf(gone)); OUT.remove(id);
        var x = own(p, a, dog, kind, a.getCustomName().getString()); hearts(p.level(), a); if (dog) NapoliKitchen.give(p, new ItemStack(Items.LEAD)); NapoliNotice.show(p, DailyLife.line(x.name + " adesso è di casa. /animali per la sua scheda" + (dog ? "; lancia un bastone e te lo riporta." : "."))); return x;
    }
    private static int kindOf(String id) { var s = id.split("_"); for (var c : cell(Integer.parseInt(s[0]), Integer.parseInt(s[1]))) if (c.id.equals(id)) return c.kind; return 0; }
    /** he comes running when he hears the whistle; with the microchip somebody brings him back from anywhere */
    static TamableAnimal whistle(ServerPlayer p, Pet x) {
        var level = p.level(); var a = HOME.get(x.id); boolean here = a != null && a.isAlive() && a.level() == level; double far = x.dimension.equals(ScooterGarage.dimension(level)) ? Math.sqrt(x.at.distSqr(p.blockPosition())) : 1e9;
        if (!x.chip && far > 160) { CityCompanion.fail(p, DailyLife.line("Troppo lontano, non ti sente. Col microchip te lo riportavano.")); return null; } var to = p.position(); if (here) { a.setOrderedToSit(false); a.setInSittingPose(false); a.snapTo(to.x, to.y, to.z, p.getYRot(), 0); return a; }
        x = x.again().moved(ScooterGarage.dimension(level), p.blockPosition()); put(p, x); var n = make(level, x.dog, x.kind); n.snapTo(to.x, to.y, to.z, p.getYRot(), 0); mark(p, n, x); level.addFreshEntity(n); return n;
    }

    // ---------------------------------------------------------------- pages
    private static String state(Pet x, long now) { double h = x.hunger(now); return x.ill ? "Sta male, portalo dal veterinario" : h < .5 ? "Sazio e contento" : h < 1.2 ? "Un po' di fame" : h < 2.5 ? "Ha fame!" : "Digiuno da giorni"; }
    static int menu(ServerPlayer p) {
        var rows = new ArrayList<CompanionBoard.Entry>(); long now = now(p.level());
        for (int i = 0; i < pets(p).size(); i++) { var x = pets(p).get(i); rows.add(new CompanionBoard.Entry(DailyLife.line(x.name + " · " + (x.dog ? "cane " + Cane.KINDS[Math.floorMod(x.kind, Cane.KINDS.length)] : "gatto")), DailyLife.line(state(x, now) + " · " + (x.dimension.equals(ScooterGarage.dimension(p.level())) ? DailyLife.away(p.blockPosition(), x.at) : "in un altro posto") + (x.chip ? " · microchip" : " · senza microchip")), "animali segui/" + i, "Fischia", "animali fischia/" + i)); }
        if (rows.isEmpty()) rows.add(new CompanionBoard.Entry("Nessun animale", "Dai da mangiare tre volte allo stesso randagio (crocchette, carne o pesce) e ti viene dietro. Oppure passa dal veterinario: il canile è pieno.", "")); else rows.add(new CompanionBoard.Entry("Cambia nome", "Scrivi /animali nome 1 e il nome nuovo", ""));
        rows.add(Uffici.row(p, "veterinario", "Veterinario")); return CityCompanion.show(p, "animali", "I miei animali", rows);
    }
    private static boolean near(ServerPlayer p, Pet x) { var s = SalesRooms.address(p); return s != null && x.at.distSqr(s) < 90 * 90 && x.dimension.equals(RealNaples.LEVEL.identifier().toString()); }
    static boolean shop(String name) { var n = name.toLowerCase(Locale.ROOT); return n.contains("animal") || n.contains("pet house") || n.contains("petzone") || n.contains("pet mornin") || n.contains("zoomiguana"); }
    static boolean served(ServerPlayer p) { if (Uffici.in(p, "veterinario")) return true; var a = p.level().dimension() == SalesRooms.LEVEL ? SalesRooms.address(p) : null; var s = a == null ? null : SalesRooms.find(a, null); return s != null && shop(s.name()); }
    static int vet(ServerPlayer p) {
        if (!served(p)) return 0; boolean doctor = Uffici.in(p, "veterinario"); var rows = new ArrayList<CompanionBoard.Entry>(); long today = NapoliBroadcast.day(p.level());
        if (doctor) for (int i = 0; i < pets(p).size(); i++) { var x = pets(p).get(i); if (!near(p, x)) { rows.add(new CompanionBoard.Entry(x.name + " non è qui", "Portalo fino alla porta e fallo sedere", "")); continue; }
            if (x.ill) rows.add(new CompanionBoard.Entry("Cura " + x.name + " · 25 €", "Visita, antibiotico e una carezza", "animali cura/" + i)); if (x.vaccine < 0 || today - x.vaccine > 90) rows.add(new CompanionBoard.Entry("Vaccina " + x.name + " · 35 €", "Vale novanta giorni: senza, ogni tanto si ammala", "animali vaccina/" + i)); if (!x.chip) rows.add(new CompanionBoard.Entry("Microchip a " + x.name + " · 20 €", "Per il cane è obbligatorio per legge. Se si perde, te lo riportano ovunque.", "animali chip/" + i)); if (!x.ill && x.chip && today - x.vaccine <= 90) rows.add(new CompanionBoard.Entry(x.name + " sta una bellezza", "Vaccinato e registrato", "")); }
        if (doctor && pets(p).size() < MOST) { rows.add(new CompanionBoard.Entry("Un cane dal canile · 20 €", "Paghi solo il microchip, che è già fatto", "animali canile/cane")); rows.add(new CompanionBoard.Entry("Un gatto dal gattile · 20 €", "Paghi solo il microchip, che è già fatto", "animali canile/gatto")); }
        rows.add(new CompanionBoard.Entry("Crocchette · 8 €", "Un sacchetto, sedici ciotole, per cani e gatti", "animali compra/crocchette")); rows.add(new CompanionBoard.Entry("Guinzaglio · 5 €", "Per portarlo a spasso senza perderlo", "animali compra/guinzaglio"));
        return CityCompanion.show(p, "veterinario", (doctor ? "Veterinario" : "Negozio di animali") + " · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    private static boolean pay(ServerPlayer p, int n) { if (NapoliStreet.cash(p) < n) { CityCompanion.fail(p, DailyLife.line("Ti servono " + n + " €.")); return false; } NapoliStreet.credit(p, -n, "vet", "Animali"); return true; }
    static int act(ServerPlayer p, String text) {
        if (text.startsWith("nome ")) { var w = text.split(" ", 3); try { var x = pets(p).get(Integer.parseInt(w[1]) - 1); var name = w[2].strip(); if (name.isEmpty() || name.length() > 16) return CityCompanion.fail(p, DailyLife.line("Un nome da 1 a 16 lettere.")); put(p, x.named(name)); var a = HOME.get(x.id); if (a != null) a.setCustomName(Component.literal(name)); return menu(p); } catch (RuntimeException e) { return CityCompanion.fail(p, DailyLife.line("Scrivi: /animali nome 1 Fuffi")); } }
        var w = text.split("/", 2); if (w.length < 2) return menu(p); if (w[0].equals("adotta")) return adopt(p, w[1]) == null ? CityCompanion.fail(p, DailyLife.line("Se n'è andato: avvicinati di nuovo.")) : 1;
        if (w[0].equals("compra")) { if (!served(p)) return 0; boolean k = w[1].equals("crocchette"); if (!pay(p, k ? 8 : 5)) return 0; NapoliKitchen.give(p, new ItemStack(k ? KIBBLE : Items.LEAD)); return vet(p); }
        if (w[0].equals("canile")) { if (!Uffici.in(p, "veterinario") || pets(p).size() >= MOST || !pay(p, 20)) return 0; boolean dog = w[1].equals("cane"); var r = p.getRandom(); int kind = r.nextInt(dog ? Cane.KINDS.length : 11); String name = dog ? DOGS[r.nextInt(DOGS.length)] : CATS[r.nextInt(CATS.length)]; put(p, new Pet(UUID.randomUUID().toString(), dog, kind, name, now(p.level()), true, NapoliBroadcast.day(p.level()), false, RealNaples.LEVEL.identifier().toString(), SalesRooms.address(p), -1)); if (dog) NapoliKitchen.give(p, new ItemStack(Items.LEAD)); NapoliNotice.show(p, DailyLife.line(name + " ti aspetta fuori: esci e fischia da /animali.")); return vet(p); }
        Pet x; int i; try { i = Integer.parseInt(w[1]); x = pets(p).get(i); } catch (RuntimeException e) { return 0; }
        switch (w[0]) {
            case "segui" -> { if (!x.dimension.equals(ScooterGarage.dimension(p.level()))) return CityCompanion.fail(p, DailyLife.line(x.name + " non è qui in giro.")); CityCompanion.pin(p, new CityCompanion.Goal("animale", x.at, Component.literal(x.name))); return 1; }
            case "fischia" -> { p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1, 1.8f); return whistle(p, x) == null ? 0 : 1; }
            case "cura", "vaccina", "chip" -> { if (!Uffici.in(p, "veterinario") || !near(p, x) || !pay(p, w[0].equals("cura") ? 25 : w[0].equals("vaccina") ? 35 : 20)) return 0; put(p, x.cared(x.chip || w[0].equals("chip"), w[0].equals("vaccina") ? NapoliBroadcast.day(p.level()) : x.vaccine, x.ill && !w[0].equals("cura"))); if (w[0].equals("cura")) put(p, pet(p, x.id).fed(now(p.level()))); return vet(p); }
            default -> { return menu(p); }
        }
    }
    private static final Map<UUID, Long> SEEN = new HashMap<>();
    private static void day(ServerPlayer p, long today) { if (Objects.equals(SEEN.put(p.getUUID(), today), today)) return; for (var x : pets(p)) if (!x.ill && (x.vaccine < 0 || today - x.vaccine > 90) && p.getRandom().nextInt(25) == 0) { put(p, x.cared(x.chip, x.vaccine, true)); NapoliNotice.show(p, DailyLife.line(x.name + " non sta bene. Serve il veterinario.")); } }
    static void register() {
        KIBBLE = DailyLife.item("crocchette", Item::new, new Item.Properties().durability(16)); ServerLifecycleEvents.SERVER_STOPPED.register(s -> { OUT.clear(); HOME.clear(); LUNCH.clear(); SEEN.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> { var city = server.getLevel(RealNaples.LEVEL); if (city == null || server.getTickCount() % 40 != 21) return; streets(city); long today = NapoliBroadcast.day(city); for (var p : server.getPlayerList().getPlayers()) day(p, today); });
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("animali").executes(c -> menu(c.getSource().getPlayerOrException())).then(Commands.argument("azione", StringArgument.greedyString()).executes(c -> act(c.getSource().getPlayerOrException(), StringArgument.getString(c, "azione"))))));
    }
    static TamableAnimal out(String id) { return OUT.get(id); }
    private Animali() {}
}
