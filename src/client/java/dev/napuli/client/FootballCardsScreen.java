package dev.napuli.client;

import dev.napuli.FootballCards;
import dev.napuli.UltimateGallery;
import dev.napuli.NapoliResident;
import dev.napuli.Napuli;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

final class FootballCardsScreen extends NapoliScreen {
    private static final int PROMO = 0xffffd28a;
    private static final int GAP = 8, CARD_HEIGHT = 154;

    private final FootballCards packet;
    private final UltimateGallery gallery;
    private int page, pages, columns, perPage, cardWidth, cardHeight;

    private FootballCardsScreen(FootballCards packet) {
        super(label(packet.weekly() ? "weekly" : "catalog"));
        this.packet = packet;
        this.gallery = null;
    }

    private FootballCardsScreen(UltimateGallery gallery) {
        super(Component.literal(gallery.title()));
        this.gallery = gallery;
        this.packet = new FootballCards(0, 0, false, gallery.entries().stream().map(UltimateGallery.Entry::card).toList());
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(UltimateGallery.TYPE, (packet, context) ->
                context.client().gui.setScreen(new FootballCardsScreen(packet)));
        ClientPlayNetworking.registerGlobalReceiver(FootballCards.TYPE, (packet, context) ->
                context.client().gui.setScreen(new FootballCardsScreen(packet)));
    }

    private static MutableComponent label(String key, Object... args) {
        return Component.translatable("napuli.football.cards." + key, args);
    }

    @Override protected Component subtitle() {
        if (gallery != null) return Component.literal(gallery.subtitle());
        if (!packet.weekly()) return label("catalog_help");
        return label(packet.week() == packet.currentWeek() ? "current_week" : "week", packet.week() + 1, packet.cards().size());
    }

    @Override protected void init() {
        layout(546, 272);
        int available = panelWidth - 24;
        columns = Math.clamp((available + GAP) / (114 + GAP), 1, 4);
        cardWidth = Math.min(126, (available - (columns - 1) * GAP) / columns);
        int gridHeight = panelHeight - 63 - 35;
        int rows = gridHeight >= 2 * CARD_HEIGHT + GAP ? 2 : 1;
        cardHeight = Math.min(CARD_HEIGHT, (gridHeight - (rows - 1) * GAP) / rows);
        perPage = columns * rows;
        pages = Math.max(1, (packet.cards().size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);

        int half = (available - GAP) / 2;
        if (gallery == null) {
            var catalog = button(left + 12, top + 38, half, 18, label("catalog"), () -> command("calcio carte"));
            var weekly = button(left + 12 + half + GAP, top + 38, half, 18, label("weekly"), () -> command("calcio totw"));
            markSelected(packet.weekly() ? weekly : catalog);
        } else if (!gallery.previous().isEmpty() || !gallery.next().isEmpty()) {
            button(left + 12, top + 38, half, 18, Component.literal("◀ Gruppo"), () -> command(gallery.previous()))
                    .active = !gallery.previous().isEmpty();
            button(left + 12 + half + GAP, top + 38, half, 18, Component.literal("Gruppo ▶"), () -> command(gallery.next()))
                    .active = !gallery.next().isEmpty();
        }
        int footer = bottom - 26;
        int controls = packet.weekly() ? 5 : 3;
        int cell = (available - (controls - 1) * 4) / controls;
        int x = left + 12;
        button(x, footer, cell, 18, label("previous_page"), () -> turnPage(-1)).active = page > 0;
        button(x + cell + 4, footer, cell, 18, label("next_page"), () -> turnPage(1)).active = page + 1 < pages;
        if (packet.weekly()) {
            button(x + 2 * (cell + 4), footer, cell, 18, label("older"), () -> openWeek(-1)).active = packet.week() > 0;
            button(x + 3 * (cell + 4), footer, cell, 18, label("newer"), () -> openWeek(1)).active = packet.week() < packet.currentWeek();
        }
        button(x + (controls - 1) * (cell + 4), footer, cell, 18, gallery == null ? Component.translatable("gui.done") : Component.literal("Indietro"),
                () -> { if (gallery == null) onClose(); else command(gallery.back()); });

        if (cardHeight >= 36) {
            int first = page * perPage;
            for (int index = first; index < Math.min(first + perPage, packet.cards().size()); index++) {
                int slot = index - first;
                var card = packet.cards().get(index);
                var entry = gallery == null ? null : gallery.entries().get(index);
                addRenderableWidget(new Button(cardX(slot), cardY(slot), cardWidth, cardHeight,
                        Component.literal(card.name()), b -> {
                            if (entry != null && !entry.select().isEmpty()) command(entry.select());
                            else openCard(card, entry);
                        }, s -> s.get()) {
                    @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
                        if (isFocused()) border(g, getX(), getY(), getWidth(), getHeight(), ACCENT);
                    }
                });
            }
        }
    }

    private int cardX(int slot) {
        int start = left + (panelWidth - columns * cardWidth - (columns - 1) * GAP) / 2;
        return start + (slot % columns) * (cardWidth + GAP);
    }

    private int cardY(int slot) { return top + 63 + (slot / columns) * (cardHeight + GAP); }

    private void openCard(FootballCards.Card card, UltimateGallery.Entry entry) {
        var description = Component.translatable(card.role());
        if (!card.club().isEmpty()) description.append(" · ").append(card.club()).append(" · ").append((card.division().length() > 1 ? Component.literal(card.division()) : label("serie", card.division())));
        var keeper = card.keeperRatings();
        var details = keeper == null
                ? new FootballAttributesScreen(this, card.name(), description, card.overall(),
                        card.ratings(), card.overallBoost(), card.baseRatings())
                : new FootballAttributesScreen(this, card.name(), description, card.overall(),
                        card.overallBoost(), keeper, card.keeperBase());
        if (entry != null && card.games() > 0 && java.util.Set.of("future", "tots", "toty", "weekly").contains(entry.style())) {
            details.withMatchRecord(Component.literal(card.games() + " presenze · " + card.goals() + " gol · "
                    + card.assists() + " assist · voto " + card.average() / 10 + "," + card.average() % 10));
        }
        minecraft.gui.setScreen(details);
    }

    private void turnPage(int direction) {
        page += direction;
        rebuildWidgets();
    }

    private void openWeek(int offset) { command("calcio totw " + (packet.week() + 1 + offset)); }

    private void command(String command) {
        if (minecraft.getConnection() != null) minecraft.getConnection().sendCommand(command);
    }

    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        int gridTop = top + 63;
        if (gallery != null && gallery.previous().isEmpty() && gallery.next().isEmpty() && !gallery.entries().isEmpty()) {
            String hint = gallery.entries().getFirst().select().isEmpty()
                    ? "Seleziona una carta per vedere gli attributi"
                    : "Seleziona una carta da schierare";
            g.text(font, fit(font, hint, panelWidth - 24), left + 12, top + 44, ACCENT, false);
        }
        if (packet.cards().isEmpty()) {
            paragraph(g, label("empty"), left + 12, gridTop + 8, panelWidth - 24, 2, MUTED);
            return;
        }
        int first = page * perPage;
        if (cardHeight < 36) return;
        String pageLabel = label("page", page + 1, pages).getString();
        g.text(font, pageLabel, left + panelWidth - 12 - font.width(pageLabel), top + 10, MUTED, false);
        for (int index = first; index < Math.min(first + perPage, packet.cards().size()); index++) {
            int slot = index - first;
            int x = cardX(slot);
            int y = cardY(slot);
            var card = packet.cards().get(index);
            drawCard(g, card, x, y, cardHeight, gallery == null ? null : gallery.entries().get(index));
            if (mx >= x + 11 && mx < x + 41 && my >= y + 44 && my < y + 53 && !card.identity().country().isBlank())
                showNationality(g, card.identity().country(), mx, my);
        }
    }

    private void showNationality(GuiGraphicsExtractor g, String code, int x, int y) {
        Locale language = Locale.forLanguageTag(minecraft.options.languageCode.replace('_', '-'));
        String country = new Locale.Builder().setRegion(code).build().getDisplayCountry(language);
        g.setTooltipForNextFrame(font, label("nationality").append(" · ").append(country), x, y);
    }

    private void drawCard(GuiGraphicsExtractor g, FootballCards.Card card, int x, int y, int height, UltimateGallery.Entry entry) {
        int width = cardWidth;
        var rarity = card.rarity();
        String style = entry == null ? "" : entry.style();
        boolean weekly = packet.weekly() || style.equals("weekly");
        int tint = switch (style) {
            case "tuono" -> 0xffb7d5ff;
            case "marea" -> 0xff8ff5e1;
            case "vicoli" -> 0xfff6accd;
            case "vesuvio" -> 0xffffc494;
            case "future" -> 0xffe0beff;
            case "road" -> 0xffb2e8ff;
            case "natale" -> 0xffb8f5d0;
            case "capodanno" -> 0xffffe8a4;
            case "pasqua" -> 0xffc6ffdd;
            case "valentino" -> 0xffffbdcc;
            case "tots" -> 0xffb7fff4;
            case "toty" -> 0xffffeba6;
            default -> weekly ? PROMO : rarity.color;
        };
        String edition = style.isEmpty() ? weekly ? "weekly" : rarity.key : style;
        g.blit(Napuli.id("textures/gui/football/" + edition + ".png"), x, y, x + width, y + height, 0, 1, 0, 1);
        int nameAt = y + height - (weekly || entry != null ? 60 : 53);
        int portraitSize = Math.min(36, Math.max(14, nameAt - y - 29));
        drawPortrait(g, card, x + width - portraitSize - 19, y + 17, portraitSize, nameAt);

        String value = Integer.toString(card.overall());
        g.pose().pushMatrix();
        g.pose().translate(x + 12, y + 19);
        g.pose().scale(1.8f);
        g.text(font, value, 0, 0, tint, true);
        g.pose().popMatrix();
        if (card.overallBoost() > 0) g.text(font, "+" + card.overallBoost(), x + 36, y + 25, SUCCESS, true);
        String role = switch (card.role()) {
            case "napuli.football.stats.keeper" -> "POR";
            case "napuli.football.role.attack", "napuli.football.position.attaccante" -> "ATT";
            case "napuli.football.role.defense", "napuli.football.position.difensore" -> "DIF";
            default -> "CEN";
        };
        g.text(font, role, x + 12, y + 35, tint, true);
        if (nameAt - y > 52) {
            drawCountry(g, x + 12, y + 44, card.identity().country());
            String series = card.division().isBlank() ? "—" : (card.division().length() > 1 ? Component.literal(card.division()) : label("serie", card.division())).getString();
            g.text(font, fit(font, series, width - portraitSize - 30), x + 11, y + 54, TEXT, true);
        }
        g.fill(x + 7, nameAt - 1, x + width - 7, y + height - 17, 0xbc0e1520);
        g.fill(x + 9, nameAt, x + width - 9, nameAt + 1, tint);
        centered(g, card.name(), x, nameAt + 2, width, TEXT);
        centered(g, card.club().isBlank() ? label("unsigned").getString() : card.club(), x, nameAt + 13, width, tint);

        var keeper = card.keeperRatings();
        var ratings = keeper == null ? card.ratings().faceValues() : keeper.values();
        String[] attributes = keeper == null ? FootballAttributesScreen.CATEGORIES : FootballAttributesScreen.KEEPER;
        int statsY = nameAt + 24;
        for (int i = 0; i < FootballAttributesScreen.CATEGORIES.length; i++) {
            int cell = (width - 20) / FootballAttributesScreen.CATEGORIES.length;
            int start = x + (width - cell * FootballAttributesScreen.CATEGORIES.length) / 2 + i * cell;
            String abbreviation = label(attributes[i] + "_short").getString();
            g.pose().pushMatrix();
            g.pose().translate(start + cell / 2f, statsY);
            g.pose().scale(.8f);
            g.text(font, abbreviation, -font.width(abbreviation) / 2, 0, MUTED, false);
            g.pose().popMatrix();
            centered(g, ratings[i] >= 0 ? Integer.toString(ratings[i]) : "—", start, statsY + 10, cell, TEXT, 1);
        }
        if (weekly && entry == null) {
            String average = label("decimal", card.average() / 10, card.average() % 10).getString();
            centered(g, label("result", card.goals(), card.assists(), average).getString(), x, y + height - 15, width, PROMO);
        } else if (entry != null) {
            String info = entry.style().isEmpty() ? label(rarity.key).getString() : entry.edition();
            if (entry.copies() > 0) info += " ×" + entry.copies();
            centered(g, info, x, y + height - 15, width, tint);
        }
    }

    private void drawPortrait(GuiGraphicsExtractor g, FootballCards.Card card, int x, int y, int head, int lowerEdge) {
        String source = card.identity().portrait();
        var skin = portrait(source);
        float uv = source.startsWith("npc/") || source.startsWith("football/") ? 128 : 64;
        int shoulders = y + head - 3;
        int bottom = lowerEdge + 3;
        if (bottom >= shoulders + 3) {
            boolean inKit = !card.clubId().isEmpty();
            String jersey = dev.napuli.FootballKeeperRatings.ROLE.equals(card.role()) ? "maglia_portiere"
                    : dev.napuli.FootballKits.visualId(card.clubId(), false);
            Identifier kit = inKit ? Napuli.id("textures/entity/equipment/humanoid/" + jersey + ".png") : skin;
            float w = inKit ? 64 : uv, h = inKit ? 32 : uv;
            int left = x - 6, right = x + head + 6;
            g.blit(kit, left, shoulders, right, bottom, 20 / w, 28 / w, 20 / h, 30 / h);
            int sleeveBottom = shoulders + (bottom - shoulders) * 3 / 4;
            g.blit(kit, left - 8, shoulders + 2, left, sleeveBottom, 44 / w, 48 / w, 20 / h, 26 / h);
            g.blit(kit, right, shoulders + 2, right + 8, sleeveBottom, 48 / w, 44 / w, 20 / h, 26 / h);
        }
        int side = Math.max(3, head / 7);
        g.blit(skin, x + head, y + 2, x + head + side, y + head, 16 / uv, 24 / uv, 8 / uv, 16 / uv);
        g.fill(x + head, y + 2, x + head + side, y + head, 0x5802080f);
        g.blit(skin, x, y, x + head, y + head, 8 / uv, 16 / uv, 8 / uv, 16 / uv);
        g.blit(skin, x, y, x + head, y + head, 40 / uv, 48 / uv, 8 / uv, 16 / uv);
    }

    private void centered(GuiGraphicsExtractor g, String text, int x, int y, int w, int color) {
        centered(g, text, x, y, w, color, 6);
    }

    private void centered(GuiGraphicsExtractor g, String text, int x, int y, int w, int color, int padding) {
        String fitted = fit(font, text, w - 2 * padding);
        g.text(font, fitted, x + (w - font.width(fitted)) / 2, y, color, false);
    }

    private Identifier portrait(String source) {
        if (source.startsWith("football/"))
            return NapuliClient.ResidentRenderer.texture(NapoliResident.Role.FOOTBALL_PLAYER, Integer.parseInt(source.split("/", 3)[1]));
        if (source.startsWith("npc/")) {
            return NapuliClient.ResidentRenderer.texture(NapoliResident.Role.PASSERBY, Integer.parseInt(source.substring(4)));
        }
        if (source.startsWith("player/") && minecraft.getConnection() != null) {
            try {
                var info = minecraft.getConnection().getPlayerInfo(UUID.fromString(source.substring(7)));
                if (info != null) return info.getSkin().body().texturePath();
            } catch (IllegalArgumentException ignored) {
                // A legacy offline profile can lack a Minecraft UUID.
            }
        }
        return DefaultPlayerSkin.getDefaultTexture();
    }

    private void drawCountry(GuiGraphicsExtractor g, int x, int y, String code) {
        switch (code) {
            case "IT" -> {
                g.fill(x, y, x + 5, y + 9, 0xff17905d);
                g.fill(x + 5, y, x + 10, y + 9, 0xfff6f4df);
                g.fill(x + 10, y, x + 15, y + 9, 0xffcf4254);
            }
            case "FR" -> {
                g.fill(x, y, x + 5, y + 9, 0xff274c89);
                g.fill(x + 5, y, x + 10, y + 9, 0xfff6f4df);
                g.fill(x + 10, y, x + 15, y + 9, 0xffcf4254);
            }
            case "AR", "ES" -> {
                boolean argentina = code.equals("AR");
                g.fill(x, y, x + 15, y + 9, argentina ? 0xff67b5ed : 0xffcd3341);
                g.fill(x, y + 3, x + 15, y + 6, argentina ? 0xfff6f4df : 0xffedbd33);
                if (argentina) g.fill(x + 7, y + 4, x + 9, y + 6, 0xffedbd33);
            }
            case "GB" -> {
                g.fill(x, y, x + 15, y + 9, 0xff274c89);
                g.fill(x + 5, y, x + 10, y + 9, 0xfff6f4df);
                g.fill(x, y + 3, x + 15, y + 6, 0xfff6f4df);
                g.fill(x + 7, y, x + 8, y + 9, 0xffcf4254);
                g.fill(x, y + 4, x + 15, y + 5, 0xffcf4254);
            }
            case "DE" -> {
                g.fill(x, y, x + 15, y + 3, 0xff17171d);
                g.fill(x, y + 3, x + 15, y + 6, 0xffcf4254);
                g.fill(x, y + 6, x + 15, y + 9, 0xffedbd33);
            }
            case "BR" -> {
                g.fill(x, y, x + 15, y + 9, 0xff168453);
                g.fill(x + 3, y + 2, x + 12, y + 7, 0xffeccc4d);
                g.fill(x + 6, y + 3, x + 10, y + 6, 0xff235aa8);
            }
            default -> {
                g.text(font, code.isBlank() ? "—" : code, x, y, TEXT, false);
                return;
            }
        }
        g.text(font, code, x + 19, y + 1, TEXT, false);
    }
}
