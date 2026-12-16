package dev.multidim.client;

import dev.multidim.guide.GuidePayload;
import dev.multidim.item.KeyData;
import dev.multidim.item.KeyItem;
import dev.multidim.registry.ModRegistries;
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
 */
public class GuideScreen extends Screen {
    private static final int BOOK_W = 192, TEXT_X = 36, TEXT_W = 114, TOP = 2;
    /** Contents lines: fewer on the first page, which also has the title and help text. */
    private static final int FIRST_CONTENTS_LINES = 7, CONTENTS_LINES = 11;
    private static final int INK = 0x000000, SOFT = 0x5A5A5A, TITLE = 0x2B1B6B, LINK = 0x2B3FA8, FADED = 0x8A8A8A;
    private static final Component ARROW = Component.literal(" → ");

    private final List<GuidePayload.Entry> chain;
    private final boolean lightAnywhere;
    /** Overworld, Nether, then every chain dimension: what the contents pages list. */
    private final List<ResourceLocation> allDimensions = new ArrayList<>();
    private final int contentsPages;
    private int page;
    private PageButton forward, back;

    private record Area(int x, int y, int w, int h, @Nullable ItemStack stack, List<Component> lines, int targetPage) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Area> areas = new ArrayList<>();

    public GuideScreen(GuidePayload payload) {
        super(Component.translatable("item.multidim.guide"));
        this.chain = payload.entries();
        this.lightAnywhere = payload.lightAnywhere();
        allDimensions.add(ResourceLocation.withDefaultNamespace("overworld"));
        allDimensions.add(ResourceLocation.withDefaultNamespace("the_nether"));
        chain.forEach(e -> allDimensions.add(ResourceLocation.parse(e.dimension())));
        this.contentsPages = 1 + Mth.positiveCeilDiv(Math.max(0, allDimensions.size() - FIRST_CONTENTS_LINES), CONTENTS_LINES);
    }

    private int links() {
        return Math.max(0, chain.size() - 1);
    }

    private int pageCount() {
        return contentsPages + links() * 2;
    }

    /** Key page of the step that leads into chain entry {@code chainIndex} (>= 1). */
    private int keyPageFor(int chainIndex) {
        return contentsPages + (chainIndex - 1) * 2;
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
            int step = (page - contentsPages) / 2;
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
            y = text(g, Component.translatable("item.multidim.guide").withStyle(ChatFormatting.BOLD), x, y, TITLE, 1) + 2;
            y = text(g, Component.translatable("guide.multidim.contents.help"), x, y, SOFT, 3) + 4;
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
            Component name = Component.literal((i + 1) + ". ").append(KeyItem.dimensionName(dim));
            boolean modded = chainIndex >= 1;
            g.drawString(font, font.substrByWidth(name, TEXT_W).getString(), x, y, modded ? LINK : FADED, false);
            List<Component> tip = new ArrayList<>();
            tip.add(KeyItem.dimensionName(dim));
            if (modded) {
                tip.add(Component.translatable("guide.multidim.contents.open").withStyle(ChatFormatting.GRAY));
                if (chainIndex == chain.size() - 1) tip.add(Component.translatable("guide.multidim.contents.last").withStyle(ChatFormatting.GRAY));
            } else {
                tip.add(Component.translatable("guide.multidim.contents.vanilla").withStyle(ChatFormatting.GRAY));
            }
            areas.add(new Area(x, y - 1, TEXT_W, 10, null, tip, modded ? keyPageFor(chainIndex) : -1));
            y += 10;
        }
    }

    // ------------------------------------------------------------------ key page

    private void renderKeyPage(GuiGraphics g, int x, GuidePayload.Entry from, GuidePayload.Entry to, float partialTick) {
        int y = header(g, x, from, to, "guide.multidim.key.title");

        Item creature = item(from.creatureDrop()), loot = item(from.rareLoot());
        ItemStack a = new ItemStack(creature), b = new ItemStack(loot);
        ItemStack key = new ItemStack(ModRegistries.KEY.get());
        if (creature != Items.AIR && loot != Items.AIR) {
            key.set(ModRegistries.KEY_DATA.get(), new KeyData(ResourceLocation.parse(from.dimension()), ResourceLocation.parse(to.dimension()),
                    ResourceLocation.parse(from.creatureDrop()), ResourceLocation.parse(from.rareLoot())));
        }

        // Recipe row, centred: [creature] + [loot] = [key]
        int rowW = 16 + 10 + 16 + 10 + 16;
        int rx = x + (TEXT_W - rowW) / 2;
        slot(g, a, rx, y, hintLines(a, sourceHint(from.creatureSource(), false)));
        g.drawString(font, "+", rx + 18, y + 4, SOFT, false);
        slot(g, b, rx + 26, y, hintLines(b, sourceHint(from.lootSource(), true)));
        g.drawString(font, "=", rx + 44, y + 4, SOFT, false);
        slot(g, key, rx + 52, y, List.of());
        y += 22;

        y = ingredient(g, x, y, "guide.multidim.key.creature", a, sourceHint(from.creatureSource(), false));
        y = ingredient(g, x, y + 3, "guide.multidim.key.loot", b, sourceHint(from.lootSource(), true));
        if (creature == Items.AIR || loot == Items.AIR) {
            text(g, Component.translatable("guide.multidim.missing"), x, y + 3, 0xA02020, 3);
        } else {
            text(g, Component.translatable("guide.multidim.key.craft"), x, y + 3, SOFT, 2);
        }
    }

    private int ingredient(GuiGraphics g, int x, int y, String labelKey, ItemStack stack, @Nullable Component hint) {
        y = text(g, Component.translatable(labelKey), x, y, SOFT, 1);
        Component name = stack.isEmpty() ? Component.literal("?") : stack.getHoverName();
        y = text(g, name, x + 4, y, INK, 2);
        if (hint != null) y = text(g, hint, x + 4, y, SOFT, 2);
        return y;
    }

    // ------------------------------------------------------------------ portal page

    private void renderPortalPage(GuiGraphics g, int x, GuidePayload.Entry from, GuidePayload.Entry to, float partialTick) {
        int y = header(g, x, from, to, "guide.multidim.portal.title");

        Block frame = from.frameBlock().isEmpty() ? Blocks.AIR : BuiltInRegistries.BLOCK.get(ResourceLocation.parse(from.frameBlock()));
        ItemStack frameStack = new ItemStack(frame);
        int cell = 10, cols = 4, rows = 5;
        int fx = x + (TEXT_W - cols * cell) / 2, fy = y;

        // Animated gradient inside, like the real portal.
        int colorA = DominantColors.of(item(from.creatureDrop())), colorB = DominantColors.of(item(from.rareLoot()));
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
        y = text(g, Component.translatable("guide.multidim.portal.frame", frameName), x, y, INK, 2);
        Component where = lightAnywhere
                ? Component.translatable("guide.multidim.portal.light_anywhere")
                : Component.translatable("guide.multidim.portal.light", dimName(from));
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
     * "From: Alpha Yeti" for an entity id, "Found in chests: Hedge Maze" for a loot table id, or the text as is.
     */
    @Nullable
    private static Component sourceHint(String source, boolean loot) {
        if (source == null || source.isBlank()) return null;
        ResourceLocation id = ResourceLocation.tryParse(source);
        if (id != null && !loot && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            return Component.translatable("guide.multidim.source.entity", BuiltInRegistries.ENTITY_TYPE.get(id).getDescription());
        }
        if (id != null && loot && source.contains("/")) {
            String path = id.getPath();
            String last = path.substring(path.lastIndexOf('/') + 1);
            return Component.translatable("guide.multidim.source.loot", pretty(last));
        }
        return Component.literal(source);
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

    private static Component dimName(GuidePayload.Entry e) {
        return KeyItem.dimensionName(ResourceLocation.parse(e.dimension()));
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
