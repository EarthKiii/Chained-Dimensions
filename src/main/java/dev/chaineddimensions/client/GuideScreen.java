package dev.chaineddimensions.client;

import dev.chaineddimensions.guide.GuidePayload;
import dev.chaineddimensions.guide.KnownChain;
import dev.chaineddimensions.item.KeyData;
import dev.chaineddimensions.item.KeyItem;
import dev.chaineddimensions.registry.ModRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

/**
 * The Dimensional Atlas. Page layout:
 * <ol>
 *   <li>Contents: the whole chain, Overworld to the last dimension (click a dimension to jump to it).</li>
 *   <li>For each step "A -> B": a Key page (recipe, ingredients and where to find them), then a Portal page
 *       (frame picture, frame block, where to light it).</li>
 * </ol>
 * Progressive: a step's pages only exist once the player has been to its "from" dimension, and the name of a
 * dimension they have not reached yet reads "???" (unless the server reveals the whole chain).
 */
public class GuideScreen extends Screen {
    private static final int BOOK_W = 192, TEXT_X = 36, TEXT_W = 114, TOP = 2;
    /** Contents lines: fewer on the first page, which also has the title and help text. */
    private static final int FIRST_CONTENTS_LINES = 7, CONTENTS_LINES = 11;
    /** Lowest y a line of text may start at, above the page buttons. */
    private static final int BOTTOM = TOP + 147;
    private static final int INK = 0x000000, SOFT = 0x5A5A5A, TITLE = 0x2B1B6B, LINK = 0x2B3FA8, FADED = 0x8A8A8A;
    private static final Component ARROW = Component.literal(" → ");
    private static final Component UNKNOWN = Component.literal("???");

    private final List<GuidePayload.Entry> chain;
    private final boolean lightAnywhere;
    /** Overworld, Nether, then every chain dimension: what the contents pages list. */
    private final List<ResourceLocation> allDimensions = new ArrayList<>();
    private final int contentsPages;
    /** Chain indices of the steps the atlas shows ("from" discovered), in order. */
    private final List<Integer> steps = new ArrayList<>();
    private final boolean partial;
    private int page;
    private PageButton forward, back;

    private record Area(int x, int y, int w, int h, @Nullable ItemStack stack, List<Component> lines, int targetPage) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Area> areas = new ArrayList<>();

    public GuideScreen(GuidePayload payload) {
        super(Component.translatable("item.chained_dimensions.guide"));
        this.chain = payload.entries();
        this.lightAnywhere = payload.lightAnywhere();
        allDimensions.add(ResourceLocation.withDefaultNamespace("overworld"));
        allDimensions.add(ResourceLocation.withDefaultNamespace("the_nether"));
        chain.forEach(e -> allDimensions.add(e.dimensionId()));
        for (int i = 0; i + 1 < chain.size(); i++) {
            if (chain.get(i).discovered()) steps.add(i);
        }
        this.partial = chain.stream().anyMatch(e -> !e.discovered());
        this.contentsPages = 1 + Mth.positiveCeilDiv(Math.max(0, allDimensions.size() - FIRST_CONTENTS_LINES), CONTENTS_LINES);
    }

    private int pageCount() {
        return contentsPages + steps.size() * 2;
    }

    /** Key page of the step that leads into chain entry {@code chainIndex} (>= 1), or -1 if the atlas hides it. */
    private int keyPageFor(int chainIndex) {
        int step = steps.indexOf(chainIndex - 1);
        return step < 0 ? -1 : contentsPages + step * 2;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 - 100, 196, 200, 20).build());
        int left = (width - BOOK_W) / 2;
        forward = addRenderableWidget(new PageButton(left + 116, 159, true, b -> turn(1), true));
        back = addRenderableWidget(new PageButton(left + 43, 159, false, b -> turn(-1), true));
        updateButtons();
    }

    private void turn(int delta) {
        page = Mth.clamp(page + delta, 0, pageCount() - 1);
        updateButtons();
    }

    private void updateButtons() {
        forward.visible = page < pageCount() - 1;
        back.visible = page > 0;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_LEFT) {
            turn(-1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_DOWN || key == GLFW.GLFW_KEY_RIGHT) {
            turn(1);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        for (Area a : areas) {
            if (a.targetPage >= 0 && a.contains(mx, my)) {
                page = a.targetPage;
                updateButtons();
                return true;
            }
        }
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
        g.blit(BookViewScreen.BOOK_LOCATION, (width - BOOK_W) / 2, TOP, 0, 0, BOOK_W, BOOK_W);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        areas.clear();
        int x = (width - BOOK_W) / 2 + TEXT_X;

        Component indicator = Component.translatable("book.pageIndicator", page + 1, pageCount());
        g.drawString(font, indicator, (width - BOOK_W) / 2 - font.width(indicator) + BOOK_W - 44, TOP + 16, INK, false);

        if (page < contentsPages) {
            renderContents(g, x, page);
        } else {
            int step = steps.get((page - contentsPages) / 2);
            if ((page - contentsPages) % 2 == 0) renderKeyPage(g, x, chain.get(step), chain.get(step + 1), partialTick);
            else renderPortalPage(g, x, chain.get(step), chain.get(step + 1), partialTick);
        }

        for (Area a : areas) {
            if (!a.contains(mouseX, mouseY)) continue;
            if (a.stack != null && a.lines.isEmpty()) g.renderTooltip(font, a.stack, mouseX, mouseY);
            else if (!a.lines.isEmpty()) g.renderComponentTooltip(font, a.lines, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ contents

    private void renderContents(GuiGraphics g, int x, int contentsPage) {
        int y = TOP + 30;
        int first, lines;
        if (contentsPage == 0) {
            y = text(g, Component.translatable("item.chained_dimensions.guide").withStyle(ChatFormatting.BOLD), x, y, TITLE, 1) + 2;
            Component help = Component.translatable(partial ? "guide.chained_dimensions.contents.help_partial" : "guide.chained_dimensions.contents.help");
            y = text(g, help, x, y, SOFT, 3) + 4;
            first = 0;
            lines = FIRST_CONTENTS_LINES;
        } else {
            y += 4;
            first = FIRST_CONTENTS_LINES + (contentsPage - 1) * CONTENTS_LINES;
            lines = CONTENTS_LINES;
        }
        for (int i = first; i < Math.min(allDimensions.size(), first + lines); i++) {
            ResourceLocation dim = allDimensions.get(i);
            int chainIndex = i - 2; // index in the chain: 0 = End
            boolean modded = chainIndex >= 1;
            Component dimName = modded ? dimName(chain.get(chainIndex)) : KeyItem.dimensionName(dim);
            int target = modded ? keyPageFor(chainIndex) : -1;
            Component name = Component.literal((i + 1) + ". ").append(dimName);
            g.drawString(font, font.substrByWidth(name, TEXT_W).getString(), x, y, target >= 0 ? LINK : FADED, false);
            List<Component> tip = new ArrayList<>();
            tip.add(dimName);
            if (!modded) {
                tip.add(Component.translatable("guide.chained_dimensions.contents.vanilla").withStyle(ChatFormatting.GRAY));
            } else if (target >= 0) {
                tip.add(Component.translatable("guide.chained_dimensions.contents.open").withStyle(ChatFormatting.GRAY));
            } else {
                tip.add(Component.translatable("guide.chained_dimensions.contents.hidden").withStyle(ChatFormatting.GRAY));
            }
            if (modded && chainIndex == chain.size() - 1 && chain.get(chainIndex).discovered()) {
                tip.add(Component.translatable("guide.chained_dimensions.contents.last").withStyle(ChatFormatting.GRAY));
            }
            areas.add(new Area(x, y - 1, TEXT_W, 10, null, tip, target));
            y += 10;
        }
    }

    // ------------------------------------------------------------------ key page

    private void renderKeyPage(GuiGraphics g, int x, GuidePayload.Entry from, GuidePayload.Entry to, float partialTick) {
        int y = header(g, x, from, to, "guide.chained_dimensions.key.title");

        Item creature = item(from.creature().item()), loot = item(from.loot().item());
        ItemStack a = new ItemStack(creature), b = new ItemStack(loot);
        ItemStack key = new ItemStack(ModRegistries.KEY.get());
        if (creature != Items.AIR && loot != Items.AIR) {
            key.set(ModRegistries.KEY_DATA.get(), new KeyData(from.dimensionId(), to.dimensionId(), from.creature().itemId(), from.loot().itemId(),
                    KnownChain.tier(from.dimensionId())));
        }
        Component creatureHint = hint(from.creature()), lootHint = hint(from.loot());

        // Recipe row, centred: [creature] + [loot] = [key]
        int rowW = 16 + 10 + 16 + 10 + 16;
        int rx = x + (TEXT_W - rowW) / 2;
        slot(g, a, rx, y, hintLines(a, creatureHint));
        g.drawString(font, "+", rx + 18, y + 4, SOFT, false);
        slot(g, b, rx + 26, y, hintLines(b, lootHint));
        g.drawString(font, "=", rx + 44, y + 4, SOFT, false);
        slot(g, key, rx + 52, y, List.of());
        y += 22;

        y = ingredient(g, x, y, a, creatureHint);
        y = ingredient(g, x, y + 4, b, lootHint);
        if (creature == Items.AIR || loot == Items.AIR) {
            text(g, Component.translatable("guide.chained_dimensions.missing"), x, y + 3, 0xA02020, 3);
        } else {
            text(g, Component.translatable("guide.chained_dimensions.key.craft"), x, y + 4, SOFT, Math.max(0, Math.floorDiv(BOTTOM - y - 4, 9) + 1));
        }
    }

    /** Item name, then where it comes from and how often (2 lines at most). */
    private int ingredient(GuiGraphics g, int x, int y, ItemStack stack, @Nullable Component hint) {
        Component name = stack.isEmpty() ? Component.literal("?") : stack.getHoverName();
        y = text(g, name, x, y, INK, 1);
        if (hint != null) y = text(g, hint, x + 4, y, SOFT, 2);
        return y;
    }

    // ------------------------------------------------------------------ portal page

    private void renderPortalPage(GuiGraphics g, int x, GuidePayload.Entry from, GuidePayload.Entry to, float partialTick) {
        int y = header(g, x, from, to, "guide.chained_dimensions.portal.title");

        ResourceLocation frameId = from.frameBlock().isEmpty() ? null : ResourceLocation.tryParse(from.frameBlock());
        Block frame = frameId == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(frameId);
        ItemStack frameStack = new ItemStack(frame);
        int cell = 10, cols = 4, rows = 5;
        int fx = x + (TEXT_W - cols * cell) / 2, fy = y;

        // Animated gradient inside, like the real portal.
        int colorA = DominantColors.of(item(from.creature().item())), colorB = DominantColors.of(item(from.loot().item()));
        float time = (minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() + partialTick : 0) / 20F;
        for (int px = 0; px < 2 * cell; px += 2) {
            for (int py = 0; py < 3 * cell; py += 2) {
                float k = 0.5F + 0.5F * Mth.sin(time * 1.6F - (px / (float) cell) * 0.55F - ((3 * cell - py) / (float) cell) * 0.35F);
                int c = lerpColor(colorA, colorB, k);
                g.fill(fx + cell + px, fy + cell + py, fx + cell + px + 2, fy + cell + py + 2, 0xFF000000 | c);
            }
        }
        // Frame blocks around it.
        for (int cx = 0; cx < cols; cx++) {
            for (int cy = 0; cy < rows; cy++) {
                boolean border = cx == 0 || cx == cols - 1 || cy == 0 || cy == rows - 1;
                if (!border) continue;
                g.pose().pushPose();
                g.pose().translate(fx + cx * cell, fy + cy * cell, 0);
                g.pose().scale(cell / 16F, cell / 16F, 1);
                g.renderItem(frameStack, 0, 0);
                g.pose().popPose();
            }
        }
        areas.add(new Area(fx, fy, cols * cell, rows * cell, frameStack.isEmpty() ? null : frameStack, List.of(), -1));
        y += rows * cell + 5;

        Component frameName = frame == Blocks.AIR ? Component.literal("?") : frame.getName();
        y = text(g, Component.translatable("guide.chained_dimensions.portal.frame", frameName), x, y, INK, 2);
        Component where = lightAnywhere
                ? Component.translatable("guide.chained_dimensions.portal.light_anywhere")
                : Component.translatable("guide.chained_dimensions.portal.light", dimName(from));
        text(g, where, x, y + 2, SOFT, 3);
    }

    // ------------------------------------------------------------------ helpers

    /** "To <dimension>" title and "from <dimension>" subtitle; returns the next y. */
    private int header(GuiGraphics g, int x, GuidePayload.Entry from, GuidePayload.Entry to, String sectionKey) {
        int y = TOP + 30;
        y = text(g, Component.translatable(sectionKey).withStyle(ChatFormatting.BOLD), x, y, TITLE, 1);
        y = text(g, dimName(from).copy().append(ARROW).append(dimName(to)), x, y, INK, 2);
        return y + 4;
    }

    private void slot(GuiGraphics g, ItemStack stack, int x, int y, List<Component> tooltip) {
        if (stack.isEmpty()) {
            g.drawString(font, "?", x + 5, y + 4, 0xA02020, false);
        } else {
            g.renderItem(stack, x, y);
        }
        areas.add(new Area(x, y, 16, 16, stack.isEmpty() ? null : stack, tooltip, -1));
    }

    private static List<Component> hintLines(ItemStack stack, @Nullable Component hint) {
        if (stack.isEmpty()) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(stack.getHoverName());
        if (hint != null) lines.add(hint.copy().withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** Draws wrapped text (at most {@code maxLines}) and returns the y below it. */
    private int text(GuiGraphics g, Component text, int x, int y, int color, int maxLines) {
        List<FormattedCharSequence> lines = font.split(text, TEXT_W - (x - ((width - BOOK_W) / 2 + TEXT_X)));
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            g.drawString(font, lines.get(i), x, y, color, false);
            y += 9;
        }
        return y;
    }

    /**
     * Where an ingredient comes from and how often: "Dropped by Alpha Yeti (~2.5% per kill)" for an entity id,
     * "In Hedge Maze chests (~3% of them)" for a loot table id, or the text as is.
     */
    @Nullable
    /** Where to find an ingredient: a creature (its source is an entity) or chests (a loot table): keys may use two of a kind. */
    private static Component hint(GuidePayload.Material m) {
        ResourceLocation sourceId = ResourceLocation.tryParse(m.source() == null ? "" : m.source());
        boolean loot = sourceId == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(sourceId);
        Component where = source(m.source(), loot);
        Component chance = m.chance() <= 0 ? null
                : Component.translatable(loot ? "guide.chained_dimensions.chance.chest" : "guide.chained_dimensions.chance.kill", percent(m.chance()));
        if (where == null) return chance;
        return chance == null ? where : Component.translatable("guide.chained_dimensions.hint", where, chance);
    }

    @Nullable
    private static Component source(String source, boolean loot) {
        if (source == null || source.isBlank()) return null;
        ResourceLocation id = ResourceLocation.tryParse(source);
        if (id != null && !loot && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            return Component.translatable("guide.chained_dimensions.source.entity", BuiltInRegistries.ENTITY_TYPE.get(id).getDescription());
        }
        if (id != null && loot && source.contains("/")) {
            String path = id.getPath();
            String last = path.substring(path.lastIndexOf('/') + 1);
            return Component.translatable("guide.chained_dimensions.source.loot", pretty(last));
        }
        return Component.literal(source);
    }

    /** 0.025 -> "2.5%", 0.3 -> "30%", 0.0012 -> "0.12%". */
    static String percent(float chance) {
        float pct = chance * 100;
        String s = pct >= 10 ? String.valueOf(Math.round(pct))
                : pct >= 1 ? String.format(Locale.ROOT, "%.1f", pct)
                : String.format(Locale.ROOT, "%.2f", pct);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s + "%";
    }

    private static String pretty(String path) {
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("_")) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return sb.toString();
    }

    /** The dimension's name, or "???" if the player has not been there. */
    private static Component dimName(GuidePayload.Entry e) {
        return e.discovered() ? KeyItem.dimensionName(e.dimensionId()) : UNKNOWN;
    }

    private static Item item(String id) {
        if (id == null || id.isEmpty()) return Items.AIR;
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
    }

    private static int lerpColor(int a, int b, float k) {
        int r = (int) Mth.lerp(k, (a >> 16) & 0xFF, (b >> 16) & 0xFF);
        int gr = (int) Mth.lerp(k, (a >> 8) & 0xFF, (b >> 8) & 0xFF);
        int bl = (int) Mth.lerp(k, a & 0xFF, b & 0xFF);
        return r << 16 | gr << 8 | bl;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
