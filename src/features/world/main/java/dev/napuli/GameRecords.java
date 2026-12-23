package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** The honours board of the games hall, printed on the sports page. */
public final class GameRecords {
    public enum Board {
        BOWLING("Bowling, partita migliore", "punti", "Dario", 168), BILIARDO("Biliardo, vittorie di fila", "partite", "Tonino", 3), BATTUTA("Gabbia di battuta, colpo più lungo", "metri", "Mirko", 104),
        FRECCETTE("Freccette, tre tiri", "punti", "Sasà", 100), CANESTRO("Canestro, un minuto", "punti", "Lello", 34), BILIARDINO("Biliardino, vittorie di fila", "partite", "Rosaria", 4);
        public final String label, unit, champion;
        public final int mark;
        Board(String label, String unit, String champion, int mark) { this.label = label; this.unit = unit; this.champion = champion; this.mark = mark; }
    }
    public record Best(String holder, int value, long day) {
        static final Codec<Best> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("holder").forGetter(Best::holder), Codec.INT.fieldOf("value").forGetter(Best::value), Codec.LONG.fieldOf("day").forGetter(Best::day)).apply(i, Best::new));
    }
    private static final AttachmentType<Map<String, Best>> BESTS = AttachmentRegistry.<Map<String, Best>>builder().persistent(Codec.unboundedMap(Codec.STRING, Best.CODEC)).buildAndRegister(Napuli.id("game_records"));

    public static Best best(ServerLevel city, Board board) { return city.getAttachedOrElse(BESTS, Map.of()).getOrDefault(board.name(), new Best(board.champion, board.mark, -1)); }

    /** true when it is a new record: the newspapers hear of it at once */
    static boolean submit(ServerLevel city, Board board, String holder, int value, BlockPos at) {
        if (value <= best(city, board).value) return false;
        var all = new HashMap<>(city.getAttachedOrElse(BESTS, Map.of()));
        all.put(board.name(), new Best(holder, value, NapoliBroadcast.day(city)));
        city.setAttached(BESTS, Map.copyOf(all));
        CityPress.report(city, "Sport", at, "Record di " + holder + ": " + value + " " + board.unit + " (" + board.label.split(",")[0] + ").");
        return true;
    }
    static List<String> lines(ServerLevel city) {
        var out = new ArrayList<String>();
        for (var b : Board.values()) { var r = best(city, b); out.add("R|" + b.label + "|" + r.holder + "|" + r.value + " " + b.unit); }
        return out;
    }
    private GameRecords() {}
}
