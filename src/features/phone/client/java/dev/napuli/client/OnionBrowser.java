package dev.napuli.client;

import dev.napuli.VicoliMarket;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Navigation for the game's internal sites and explicit hand-off to an installed Tor Browser. */
final class OnionBrowser {
    private static final String STARTPAGE = "https://www.startpage.com/";
    private static final Pattern ONION = Pattern.compile("[a-z2-7]{56}\\.onion");

    record Site(String name, String id, String host, int color) {
        List<VicoliMarket.Product> products() {
            return VicoliMarket.PRODUCTS.stream().filter(product -> switch (id) {
                case "doraemon" -> !product.category().equals("Armeria") && !product.category().equals("Tabacchi");
                case "armeria" -> product.category().equals("Armeria");
                case "tabacchi" -> product.category().equals("Tabacchi");
                default -> false;
            }).toList();
        }

        String price(VicoliMarket.Product product) {
            return id.equals("tabacchi") ? product.price() + " €" : VicoliMarket.xmr(product.price());
        }
    }

    static final List<Site> SITES = List.of(
            new Site("Doraemon", "doraemon", "doraemoni4sctx3ppf24pr52c6sibvhujicegvwwzx2ixpixb3nvsnad.onion", 0xff286da8),
            new Site("Armeria", "armeria", "armeriatwlpxgkjktfx4vprkyy5bhzhcqwaa26vsvdy2lgrg77kgi5qd.onion", 0xff6d5059),
            new Site("Tabacchi", "tabacchi", "tabacchiueoosr3fmn3gvgzxk5zycgeojssipyjrru6vq7hysvvczhyd.onion", 0xff316a59),
            new Site("SoloFans", "solofans", "solofans7zqisebpl67xsydi24hcep2wjd7gzyhnr73x4zal6lbt2yqd.onion", 0xff8151a1));

    record Page(Site site, String query, URI external) {
        boolean home() { return site == null && query.isEmpty() && external == null; }
        String address() {
            if (site != null) return site.host();
            if (external != null) return external.toString();
            return query;
        }
        List<Site> results() {
            if (query.isBlank()) return SITES;
            String wanted = folded(query);
            return SITES.stream().filter(site -> folded(site.name()).contains(wanted) || site.host().contains(wanted)
                    || site.products().stream().anyMatch(product -> folded(product.name()).contains(wanted))).toList();
        }
        URI externalAddress() {
            if (external != null) return external;
            if (query.isEmpty()) return URI.create(STARTPAGE);
            return URI.create(STARTPAGE + "sp/search?query=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
        }
    }

    private final List<Page> history = new ArrayList<>(List.of(new Page(null, "", null)));
    private int index;

    Page current() { return history.get(index); }
    boolean canBack() { return index > 0; }
    boolean canForward() { return index + 1 < history.size(); }
    void back() { if (canBack()) index--; }
    void forward() { if (canForward()) index++; }
    void open(Site site) { visit(new Page(site, "", null)); }

    void navigate(String value) {
        String typed = value.strip();
        URI address = address(typed);
        String host = address == null ? "" : address.getHost();
        for (var site : SITES) {
            if (site.host().equalsIgnoreCase(host) || site.name().equalsIgnoreCase(typed)) {
                open(site);
                return;
            }
        }
        visit(new Page(null, address == null ? typed : "", address));
    }

    private void visit(Page page) {
        if (page.equals(current())) return;
        history.subList(index + 1, history.size()).clear();
        history.add(page);
        if (history.size() > 64) history.removeFirst();
        index = history.size() - 1;
    }

    private static URI address(String value) {
        if (!(value.contains("://") || value.toLowerCase(Locale.ROOT).contains(".onion"))) return null;
        try {
            var uri = URI.create(value.contains("://") ? value : "http://" + value);
            if (uri.getHost() == null || uri.getRawUserInfo() != null) return null;
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            boolean onion = ONION.matcher(host).matches();
            if (host.endsWith(".onion") && !onion) return null;
            return "https".equalsIgnoreCase(uri.getScheme()) || onion && "http".equalsIgnoreCase(uri.getScheme()) ? uri : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static String folded(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    static boolean launch(URI uri) {
        try {
            var path = executable();
            if (path == null) return false;
            new ProcessBuilder(path.toString(), "-new-tab", uri.toASCIIString()).directory(path.getParent().toFile()).start();
            return true;
        } catch (IOException | InvalidPathException | SecurityException ignored) {
            return false;
        }
    }

    private static Path executable() {
        String configured = System.getProperty("napuli.torBrowserExecutable", "");
        if (!configured.isBlank()) {
            var path = Path.of(configured);
            return path.isAbsolute() && Files.isRegularFile(path) && Files.isExecutable(path) ? path : null;
        }
        if (!System.getProperty("os.name").startsWith("Windows")) return null;
        var path = Path.of(System.getProperty("user.home"), "Desktop", "Tor Browser", "Browser", "firefox.exe");
        return Files.isRegularFile(path) && Files.isExecutable(path) ? path : null;
    }
}
