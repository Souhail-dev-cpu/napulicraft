package dev.napuli;

import java.util.*;

/** The ninety numbers of the Neapolitan Smorfia: the name, and what it means. */
public final class Smorfia {
    private static final String[] NAMES = ("L'Italia|Italia;'A piccerella|bambina;'A gatta|gatta, gatto;'O puorco|maiale;'A mano|mano;Chella ca guarda 'nterra|quella che guarda in terra;'O vaso 'e creta|vaso;'A Maronna|Madonna;'A figliata|figliolanza, parto;'E fasule|fagioli;"
        + "'E suricille|topi, topolini;'O surdato|soldato;Sant'Antonio|santo;'O mbriaco|ubriaco, vino;'O guaglione|ragazzo;'O culo|sedere;'A disgrazzia|sfortuna, disgrazia;'O sanghe|sangue;'A resata|risata, ridere;'A festa|festa, ballo;"
        + "'A femmena annura|donna nuda;'O pazzo|pazzo, matto;'O scemo|scemo;'E gguardie|guardie, carabinieri, polizia;Natale|Natale, regali;Nanninella|Anna;'O cantero|vaso da notte, bagno;'E zizze|seno, latte;'O pate d''e criature|padre;'E ppalle d''o tenente|palle, pallone;"
        + "'O padrone 'e casa|padrone di casa, affitto;'O capitone|capitone, anguilla;Ll'anne 'e Cristo|Cristo, anni;'A capa|testa;L'aucelluzz'|uccellino, uccello;'E castagnelle|nacchere, castagne;'O monaco|monaco, frate;'E mmazzate|botte, rissa;'A funa 'nganna|corda, cappio;'A paposcia|noia, ernia;"
        + "'O curtiello|coltello;'O ccafè|caffè;Onna pereta for' 'o barcone|donna al balcone;'E ccancelle|prigione, carcere;'O vino buono|vino;'E denare|denaro, soldi;'O muorto|morto;'O muorto che parla|morto che parla, fantasma;'O piezzo 'e carne|carne;'O ppane|pane;"
        + "'O ciardino|giardino;'A mamma|mamma, madre;'O viecchio|vecchio, nonno;'O cappiello|cappello;'A museca|musica, canzone;'A caduta|caduta, cadere;'O scartellato|gobbo;'O paccotto|pacco, regalo;'E pile|peli, capelli;'O lamento|lamento;"
        + "'O cacciatore|cacciatore, fucile;'O muorto acciso|morto ammazzato, omicidio;'A sposa|sposa, matrimonio;'A sciammeria|marsina, giacca;'O chianto|pianto, piangere;'E ddoie zetelle|due zitelle;'O totaro int''a chitarra|totano, pesce, chitarra;'A zuppa cotta|zuppa, minestra;Sott'e 'ncoppa|sottosopra;'O palazzo|palazzo, casa;"
        + "L'ommo 'e niente|uomo da niente;'A maraviglia|meraviglia, stupore;'O spitale|ospedale;'A rotta|grotta;Pulecenella|Pulcinella;'A funtana|fontana, acqua;'E riavulille|diavoli, gambe;'A bella figliola|bella ragazza;'O mariuolo|ladro, furto;'A vocca|bocca;"
        + "'E sciure|fiori;'A tavula 'mbandita|tavola, pranzo, cena;'O maletiempo|maltempo, pioggia, temporale;'A cchiesa|chiesa;Ll'anime 'o priatorio|anime del purgatorio;'A puteca|bottega, negozio;'E perucchie|pidocchi;'E casecavalle|caciocavallo, formaggio;'A vecchia|vecchia, nonna;'A paura|paura, spavento").split(";");

    public static String name(int n) { return NAMES[n - 1].split("[|]")[0]; }
    public static String meaning(int n) { return NAMES[n - 1].split("[|]")[1]; }
    /** the numbers of a word: "gatto" finds the 3 */
    public static List<Integer> find(String words) {
        String q = CompanionBoard.normalize(words);
        if (q.length() < 2) return List.of();
        var out = new ArrayList<Integer>();
        for (int n = 1; n <= 90; n++) if (CompanionBoard.normalize(NAMES[n - 1].replace('|', ' ')).contains(q)) out.add(n);
        return out;
    }
    static int size() { return NAMES.length; }
    private Smorfia() {}
}
