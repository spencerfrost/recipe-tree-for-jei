package dev.pretzel.jeitree.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.jei.Bookmarks;
import dev.pretzel.jeitree.jei.JeiRecipe;
import dev.pretzel.jeitree.jei.JeiStacks;
import dev.pretzel.jeitree.jei.PlayerInventory;
import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.PickRecipe;
import dev.pretzel.jeitree.tree.Progress;
import dev.pretzel.jeitree.tree.RecipeTree;
import dev.pretzel.jeitree.tree.Stack;
import dev.pretzel.jeitree.tree.TreeCost;
import dev.pretzel.jeitree.tree.TreeNode;
import dev.pretzel.jeitree.tree.TreeRecipe;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The recipe tree screen. Port of EMI's BoMScreen: the goal at the top, one row per
 * recipe step, total cost and leftovers below. Drag to move, scroll to zoom.
 */
public final class RecipeTreeScreen extends Screen {
    private static final int ROW = 40;          // vertical distance between rows
    private static final int GAP = 8;           // horizontal gap between subtrees
    private static final int COST_GAP = 8;
    private static final int COSTS_PER_ROW = 16;
    private static final int LINE = 0xFFFFFFFF, LINE_HOVER = 0xFF8099FF, LINE_DIM = 0xFF808080;
    // Craft mode colours (EMI's): done is green, partly there is purple.
    private static final int DONE_LINE = 0xFF1ACC80, PARTIAL_LINE = 0xFFCC33E6;
    private static final int DONE_FILL = 0x901ACC80, PARTIAL_FILL = 0x90CC33E6;
    private static final int INVENTORY_POLL_TICKS = 10;

    // View state survives reopening the screen, and resets when the tree changes.
    private static int zoom = 0;
    private static double offX, offY;
    private static RecipeTree viewedTree;

    private final Screen parent;
    private RecipeTree tree;
    private TreeCost cost;
    /** Craft mode only: what the inventory covers (its costs are what's still missing). */
    private TreeCost progress;
    private Map<String, Long> inventory = Map.of();
    private int ticks;
    private final List<NodeView> nodes = new ArrayList<>();
    private final List<CostView> costs = new ArrayList<>();
    private final List<CostView> leftovers = new ArrayList<>();
    private int minLeft, maxRight, costTitleY, leftoverTitleY, contentBottom;
    private int batchX, batchY, batchW, batchH;
    private int modeX, bookmarkX, buttonsY;
    private double scrollAcc;

    // Tag picker overlay.
    private Ingredient pickFor;
    private int pickScroll;

    private Component flash;
    private int flashColor;
    private long flashUntil;

    private static List<Component> pendingTooltip;
    private static int pendingX, pendingY;

    public RecipeTreeScreen(Screen parent) {
        super(new TranslatableComponent("jeitree.screen.title"));
        this.parent = parent instanceof RecipeTreeScreen r ? r.parent : parent;
    }

    /** Recomputes after a change made elsewhere (for example a recipe picked in JEI). */
    public RecipeTreeScreen refreshed() {
        rebuild();
        return this;
    }

    public static void registerEvents() {
        // Our tooltip is drawn after JEI's overlay, so the overlay can't cover it.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, RecipeTreeScreen::drawPendingTooltip);
    }

    private static void drawPendingTooltip(ScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.getScreen() instanceof RecipeTreeScreen) || pendingTooltip == null) return;
        event.getScreen().renderComponentTooltip(event.getPoseStack(), pendingTooltip, pendingX, pendingY);
        pendingTooltip = null;
    }

    /** Area JEI treats as "the GUI": its ingredient list and bookmarks go either side of it. */
    public static IGuiProperties guiProperties(RecipeTreeScreen screen) {
        int w = screen.width, h = screen.height;
        int side = Math.max(90, w / 6);
        int left = side, xSize = Math.max(100, w - 2 * side);
        return new IGuiProperties() {
            @Override public Class<? extends Screen> getScreenClass() { return RecipeTreeScreen.class; }
            @Override public int getGuiLeft() { return left; }
            @Override public int getGuiTop() { return 0; }
            @Override public int getGuiXSize() { return xSize; }
            @Override public int getGuiYSize() { return h; }
            @Override public int getScreenWidth() { return w; }
            @Override public int getScreenHeight() { return h; }
        };
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        rebuild();
        if (tree != viewedTree) {
            viewedTree = tree;
            offX = 0;
            offY = (40 - height / 2.0) / scale();
        }
    }

    private void rebuild() {
        tree = TreeManager.tree();
        nodes.clear();
        costs.clear();
        leftovers.clear();
        if (tree == null || !TreeManager.ready()) return;

        cost = tree.cost();
        inventory = PlayerInventory.snapshot(TreeManager.index().stacks());
        progress = TreeManager.craftMode() ? tree.progress(inventory) : null;
        Volume v = build(tree.goal, 0);
        int center = (v.maxRight() + v.minLeft()) / 2;
        for (NodeView n : v.nodes) n.x -= center;
        minLeft = v.minLeft() - center;
        maxRight = v.maxRight() - center;
        nodes.addAll(v.nodes);

        NodeView root = nodes.get(0);
        String bt = "x" + tree.batches();
        batchW = font.width(bt) + 12;
        batchH = 20;
        batchX = root.x + root.width / 2 + 6;
        batchY = root.y - 10;
        maxRight = Math.max(maxRight, batchX + batchW);

        int rows = v.depth();
        costTitleY = rows * ROW + 4;
        modeX = font.width(new TranslatableComponent("jeitree.screen.total")) / 2 + 6;
        bookmarkX = modeX + 16;
        buttonsY = costTitleY - 3;
        int y = layoutCosts(cost.costs(), costs, costTitleY + 12, false);
        leftoverTitleY = y + 8;
        List<TreeCost.Amount> left = cost.remainders();
        contentBottom = left.isEmpty() ? y : layoutCosts(left, leftovers, leftoverTitleY + 12, true);
    }

    private int layoutCosts(List<TreeCost.Amount> amounts, List<CostView> out, int y, boolean leftover) {
        List<CostView> row = new ArrayList<>();
        int x = 0;
        for (TreeCost.Amount a : amounts) {
            if (a.amount <= 0) continue;
            CostView c = new CostView(a, leftover);
            if (row.size() == COSTS_PER_ROW) {
                centerRow(row, x);
                y += 22;
                row.clear();
                x = 0;
            }
            c.x = x;
            c.y = y;
            x += 16 + COST_GAP + GuiDraw.amountOverflow(c.text);
            row.add(c);
            out.add(c);
        }
        centerRow(row, x);
        return y + 20;
    }

    private static void centerRow(List<CostView> row, int width) {
        int off = (width - COST_GAP) / 2;
        for (CostView c : row) c.x -= off;
    }

    /**
     * The node to make raw to break the loop at a loop node: the node above it, which is the
     * one that asked for the repeating ingredient. Falls back to the loop node itself when the
     * node above is the goal.
     */
    private TreeNode loopBreaker(NodeView view) {
        NodeView up = view.parent;
        if (up != null && up.node != tree.goal && up.node.recipe != null) return up.node;
        return view.node;
    }

    private Volume build(TreeNode node, int depth) {
        boolean collapsed = tree.isCollapsed(node);
        if (node.recipe instanceof PickRecipe && node.children.size() == 1 && !collapsed) {
            Volume v = build(node.children.get(0), depth);
            v.nodes.get(0).pick = node;
            return v;
        }
        if (node.recipe != null && !node.children.isEmpty() && !collapsed) {
            Volume left = null;
            for (TreeNode child : node.children) {
                Volume v = build(child, depth + 1);
                if (left == null) left = v; else left.addToRight(v);
            }
            left.addHead(new NodeView(node, depth * ROW));
            return left;
        }
        return new Volume(new NodeView(node, depth * ROW));
    }

    // ------------------------------------------------------------------ view

    private double scale() {
        zoom = Mth.clamp(zoom, -6, 4);
        double gui = minecraft != null ? minecraft.getWindow().getGuiScale() : 2;
        double desired = gui + zoom;
        if (desired < 1) {
            zoom -= (int) Math.round(desired - 1);
            desired = 1;
        }
        return desired / gui;
    }

    private double treeX(double mouseX) { return (mouseX - width / 2.0) / scale() - offX; }
    private double treeY(double mouseY) { return (mouseY - height / 2.0) / scale() - offY; }

    private void clampView() {
        double s = scale();
        double minX = (-width / 2.0 + 30) / s - maxRight, maxX = (width / 2.0 - 30) / s - minLeft;
        double minY = (-height / 2.0 + 30) / s - contentBottom, maxY = (height / 2.0 - 30) / s + 11;
        offX = Mth.clamp(offX, Math.min(minX, maxX), Math.max(minX, maxX));
        offY = Mth.clamp(offY, Math.min(minY, maxY), Math.max(minY, maxY));
    }

    // ------------------------------------------------------------------ render

    @Override
    public void render(PoseStack ps, int mouseX, int mouseY, float partialTick) {
        renderBackground(ps);
        pendingTooltip = null;

        if (tree == null) {
            drawCenteredString(ps, font, new TranslatableComponent("jeitree.screen.empty.1"), width / 2, height / 2 - 16, 0xFFFFFF);
            drawCenteredString(ps, font, new TranslatableComponent("jeitree.screen.empty.2"), width / 2, height / 2, 0xA0A0A0);
            super.render(ps, mouseX, mouseY, partialTick);
            return;
        }

        clampView();
        double s = scale();
        int tx = (int) Math.floor(treeX(mouseX)), ty = (int) Math.floor(treeY(mouseY));
        boolean picking = pickFor != null;
        Hover hover = picking ? null : hoverAt(tx, ty);

        ps.pushPose();
        ps.translate(width / 2.0, height / 2.0, 0);
        ps.scale((float) s, (float) s, 1);
        ps.translate(offX, offY, 0);

        for (NodeView n : nodes) n.renderLines(ps);
        for (NodeView n : nodes) n.render(ps, hover);

        int batchColor = !picking && inBatch(tx, ty) ? 0xFF8099FF : 0xFFFFFFFF;
        font.drawShadow(ps, "x" + tree.batches(), batchX + 6, batchY + batchH / 2f - 4, batchColor);

        drawCenteredString(ps, font, new TranslatableComponent("jeitree.screen.total"), 0, costTitleY, 0xFFFFFF);
        boolean craft = TreeManager.craftMode();
        GuiDraw.smallButton(ps, modeX, buttonsY, !picking && inMode(tx, ty), GuiDraw.Icon.PICKAXE, craft ? 0xFF1ACC80 : 0xFF404040);
        if (Bookmarks.available()) {
            GuiDraw.smallButton(ps, bookmarkX, buttonsY, !picking && inBookmark(tx, ty), GuiDraw.Icon.BOOKMARK, 0xFF404040);
        }
        for (CostView c : costs) c.render(ps);
        if (!leftovers.isEmpty()) {
            drawCenteredString(ps, font, new TranslatableComponent("jeitree.screen.leftovers"), 0, leftoverTitleY, 0xFFFFFF);
            for (CostView c : leftovers) c.render(ps);
        }
        ps.popPose();

        // Help button, bottom-left (JEI's bookmarks are on the left only when there are some).
        int hx = 4, hy = height - 16;
        boolean helpHover = !picking && mouseX >= hx && mouseX < hx + 12 && mouseY >= hy && mouseY < hy + 12;
        fill(ps, hx, hy, hx + 12, hy + 12, helpHover ? 0xC08099FF : 0xC0303030);
        drawCenteredString(ps, font, "?", hx + 6, hy + 2, 0xFFFFFF);

        if (flash != null && System.currentTimeMillis() < flashUntil) {
            drawCenteredString(ps, font, flash, width / 2, height - 24, flashColor);
        }

        if (picking) {
            renderPicker(ps, mouseX, mouseY);
        } else if (hover != null) {
            tooltip(hover.tooltip(), mouseX, mouseY);
        } else if (inBatch(tx, ty)) {
            tooltip(List.of(new TranslatableComponent("jeitree.screen.batches", tree.batches()),
                new TranslatableComponent("jeitree.screen.batches.hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        } else if (inMode(tx, ty)) {
            boolean on = TreeManager.craftMode();
            List<Component> lines = new ArrayList<>();
            lines.add(new TranslatableComponent(on ? "jeitree.screen.mode.craft" : "jeitree.screen.mode.view"));
            lines.add(new TranslatableComponent("jeitree.screen.mode.hint.1").withStyle(ChatFormatting.GRAY));
            lines.add(new TranslatableComponent("jeitree.screen.mode.hint.2").withStyle(ChatFormatting.GRAY));
            tooltip(lines, mouseX, mouseY);
        } else if (Bookmarks.available() && inBookmark(tx, ty)) {
            tooltip(List.of(new TranslatableComponent(TreeManager.craftMode() ? "jeitree.screen.bookmark.missing" : "jeitree.screen.bookmark.all"),
                new TranslatableComponent("jeitree.screen.bookmark.hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        } else if (helpHover) {
            List<Component> help = new ArrayList<>();
            help.add(new TranslatableComponent("jeitree.help"));
            for (int i = 1; i <= 7; i++) help.add(new TranslatableComponent("jeitree.help." + i).withStyle(ChatFormatting.GRAY));
            tooltip(help, mouseX, mouseY);
        }
        super.render(ps, mouseX, mouseY, partialTick);
    }

    private static void tooltip(List<Component> lines, int x, int y) {
        pendingTooltip = lines;
        pendingX = x;
        pendingY = y;
    }

    private boolean inBatch(int tx, int ty) {
        return tx >= batchX && tx < batchX + batchW && ty >= batchY && ty < batchY + batchH;
    }

    private boolean inMode(int tx, int ty) {
        return tree != null && tx >= modeX && tx < modeX + 13 && ty >= buttonsY && ty < buttonsY + 13;
    }

    private boolean inBookmark(int tx, int ty) {
        return tree != null && tx >= bookmarkX && tx < bookmarkX + 13 && ty >= buttonsY && ty < buttonsY + 13;
    }

    @Override
    public void tick() {
        // Craft mode follows the inventory while the screen is open.
        if (tree == null || !TreeManager.craftMode() || !TreeManager.ready() || ++ticks % INVENTORY_POLL_TICKS != 0) return;
        if (!PlayerInventory.snapshot(TreeManager.index().stacks()).equals(inventory)) rebuild();
    }

    // ------------------------------------------------------------------ picker

    private int pickCols() { return Math.min(9, pickFor.stacks().size()); }
    private int pickRows() { return (pickFor.stacks().size() + pickCols() - 1) / pickCols(); }
    private int pickVisibleRows() { return Math.min(6, pickRows()); }
    private int pickW() { return pickCols() * 18 + 12; }
    private int pickH() { return pickVisibleRows() * 18 + 30; }
    private int pickX() { return (width - pickW()) / 2; }
    private int pickY() { return (height - pickH()) / 2; }

    private Stack pickAt(double mx, double my) {
        int gx = pickX() + 6, gy = pickY() + 20;
        int col = (int) Math.floor((mx - gx) / 18), row = (int) Math.floor((my - gy) / 18);
        if (col < 0 || col >= pickCols() || row < 0 || row >= pickVisibleRows()) return null;
        int i = (row + pickScroll) * pickCols() + col;
        return i < pickFor.stacks().size() ? pickFor.stacks().get(i) : null;
    }

    private void renderPicker(PoseStack ps, int mouseX, int mouseY) {
        ps.pushPose();
        ps.translate(0, 0, 300);
        int x = pickX(), y = pickY(), w = pickW(), h = pickH();
        fill(ps, x - 1, y - 1, x + w + 1, y + h + 1, 0xFF8099FF);
        fill(ps, x, y, x + w, y + h, 0xF0101018);
        Component title = new TranslatableComponent("jeitree.screen.pick", GuiDraw.name(pickFor));
        drawCenteredString(ps, font, font.substrByWidth(title, Math.max(w - 8, 60)).getString(), x + w / 2, y + 6, 0xFFFFFF);
        List<Stack> stacks = pickFor.stacks();
        Stack hovered = pickAt(mouseX, mouseY);
        for (int r = 0; r < pickVisibleRows(); r++) {
            for (int c = 0; c < pickCols(); c++) {
                int i = (r + pickScroll) * pickCols() + c;
                if (i >= stacks.size()) break;
                int sx = x + 6 + c * 18, sy = y + 20 + r * 18;
                fill(ps, sx, sy, sx + 17, sy + 17, stacks.get(i) == hovered ? 0x80FFFFFF : 0x40FFFFFF);
                GuiDraw.stack(ps, stacks.get(i), sx, sy);
            }
        }
        if (pickRows() > pickVisibleRows()) {
            String more = (pickScroll + 1) + "-" + (pickScroll + pickVisibleRows()) + " / " + pickRows();
            font.draw(ps, more, x + w - 4 - font.width(more), y + h - 10, 0x808080);
        }
        ps.popPose();
        if (hovered != null) {
            List<Component> lines = GuiDraw.tooltip(hovered);
            lines.add(new TranslatableComponent("jeitree.screen.pick.hint").withStyle(ChatFormatting.GRAY));
            tooltip(lines, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tree == null) return super.mouseClicked(mouseX, mouseY, button);
        if (pickFor != null) {
            Stack s = pickAt(mouseX, mouseY);
            if (s != null && button == 0) {
                tree.resolve(pickFor, new PickRecipe(pickFor, s));
                pickFor = null;
                changed();
                click();
            } else if (!inPicker(mouseX, mouseY)) {
                pickFor = null;
            }
            return true;
        }
        int tx = (int) Math.floor(treeX(mouseX)), ty = (int) Math.floor(treeY(mouseY));
        boolean shift = hasShiftDown();
        if (button == 1 && inBatch(tx, ty)) {
            tree.setBatches(tree.idealBatches(512));
            changed();
            click();
            return true;
        }
        if (button == 0 && inMode(tx, ty)) {
            TreeManager.setCraftMode(!TreeManager.craftMode());
            rebuild();
            click();
            return true;
        }
        if (button == 0 && Bookmarks.available() && inBookmark(tx, ty)) {
            bookmarkCosts();
            click();
            return true;
        }
        Hover h = hoverAt(tx, ty);
        if (h == null) return super.mouseClicked(mouseX, mouseY, button);

        if (h.pickMarker) {
            if (button == 0 && shift) autoResolve(h.view.pick.ingredient);
            else if (button == 0) openPicker(h.view.pick.ingredient);
            else if (button == 1 && shift) {
                tree.reset(h.view.pick.ingredient);
                changed();
            }
            click();
            return true;
        }
        if (h.view != null) {
            TreeNode node = h.view.node;
            if (button == 0 && shift) {
                autoResolve(node.ingredient);
            } else if (button == 0) {
                choose(node.ingredient);
            } else if (button == 1 && shift) {
                if (node.cycle) tree.unresolve(loopBreaker(h.view).ingredient);
                else if (node.recipe != null && node != tree.goal) tree.unresolve(node.ingredient);
                else if (tree.hasOwnResolution(node.ingredient)) tree.reset(node.ingredient);
                changed();
            } else if (button == 1 && node.recipe != null) {
                tree.toggleCollapsed(node.ingredient);
                changed();
            }
            click();
            return true;
        }
        if (h.cost != null && button == 0) {
            if (!h.cost.leftover && shift) autoResolve(h.cost.amount.ingredient);
            else if (!h.cost.leftover) choose(h.cost.amount.ingredient);
            click();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean inPicker(double mx, double my) {
        return mx >= pickX() && my >= pickY() && mx < pickX() + pickW() && my < pickY() + pickH();
    }

    private void openPicker(Ingredient ingredient) {
        pickFor = ingredient.withAmount(1);
        pickScroll = 0;
    }

    /** Pick a recipe for an ingredient: a tag opens the picker, a stack opens JEI. */
    private void choose(Ingredient ingredient) {
        if (!ingredient.isSingle()) {
            openPicker(ingredient);
            return;
        }
        Stack stack = ingredient.first();
        if (TreeManager.index().producing(stack).isEmpty()) {
            flash(new TranslatableComponent("jeitree.screen.no_recipes", GuiDraw.name(stack)), 0xFF8080);
            return;
        }
        ResolveState.start(this, ingredient.withAmount(1));
        showInJei(stack, RecipeIngredientRole.OUTPUT);
    }

    /** Shift+click: pick a recipe (or a tag's stack) from the inventory, without opening JEI. */
    private void autoResolve(Ingredient ingredient) {
        ingredient = ingredient.withAmount(1);
        TreeRecipe recipe = AutoResolve.pick(ingredient, inventory, cost);
        if (recipe == null) {
            flash(new TranslatableComponent("jeitree.screen.no_recipes", GuiDraw.name(ingredient.first())), 0xFF8080);
            return;
        }
        tree.resolve(ingredient, recipe);
        changed();
    }

    /** Adds the raw materials (in craft mode: only what's still missing) to JEI's bookmarks. */
    private void bookmarkCosts() {
        List<TreeCost.Amount> list = (progress != null ? progress : cost).costs();
        int added = 0;
        for (TreeCost.Amount a : list) {
            if (a.amount > 0 && Bookmarks.add(TreeManager.index().runtime(), JeiStacks.typed(GuiDraw.shown(a.ingredient)))) added++;
        }
        if (!Bookmarks.available()) flash(new TranslatableComponent("jeitree.screen.bookmark.failed"), 0xFF8080);
        else flash(new TranslatableComponent("jeitree.screen.bookmark.done", added), 0x80FF80);
    }

    private void flash(Component text, int color) {
        flash = text;
        flashColor = color;
        flashUntil = System.currentTimeMillis() + 2500;
    }

    private static void showInJei(Stack stack, RecipeIngredientRole role) {
        ITypedIngredient<?> typed = JeiStacks.typed(stack);
        if (typed == null) return;
        TreeManager.index().runtime().getRecipesGui().show(TreeManager.index().focus(role, typed));
    }

    private void changed() {
        TreeManager.save();
        rebuild();
    }

    private void click() {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (pickFor == null && (button == 0 || button == 2)) {
            double s = scale();
            offX += dx / s;
            offY += dy / s;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scrollAcc += delta;
        int steps = (int) scrollAcc;
        scrollAcc -= steps;
        if (steps == 0) return true;
        if (pickFor != null) {
            pickScroll = Mth.clamp(pickScroll - steps, 0, pickRows() - pickVisibleRows());
            return true;
        }
        if (tree == null) return true;
        int tx = (int) Math.floor(treeX(mouseX)), ty = (int) Math.floor(treeY(mouseY));
        if (inBatch(tx, ty)) {
            tree.setBatches(tree.batches() + (long) steps * (hasShiftDown() ? 10 : 1));
            changed();
            return true;
        }
        // Zoom around the mouse.
        double beforeX = treeX(mouseX), beforeY = treeY(mouseY);
        zoom += steps;
        offX += treeX(mouseX) - beforeX;
        offY += treeY(mouseY) - beforeY;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (pickFor != null) pickFor = null; else onClose();
            return true;
        }
        if (pickFor == null && tree != null && hasControlDown() && keyCode == GLFW.GLFW_KEY_C) {
            TreeManager.clearTree();
            rebuild();
            return true;
        }
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        if (minecraft != null && minecraft.options.keyInventory.isActiveAndMatches(key)) {
            onClose();
            return true;
        }
        Stack hovered = hoveredStack();
        if (hovered != null) {
            if (matches("key.jei.showRecipe", key)) {
                showInJei(hovered, RecipeIngredientRole.OUTPUT);
                return true;
            }
            if (matches("key.jei.showUses", key)) {
                showInJei(hovered, RecipeIngredientRole.INPUT);
                return true;
            }
            if (Bookmarks.available() && matches("key.jei.bookmark", key)) {
                boolean added = Bookmarks.toggle(TreeManager.index().runtime(), JeiStacks.typed(hovered));
                if (Bookmarks.available()) {
                    flash(new TranslatableComponent(added ? "jeitree.screen.bookmark.added" : "jeitree.screen.bookmark.removed", GuiDraw.name(hovered)), 0x80FF80);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static boolean matches(String name, InputConstants.Key key) {
        for (KeyMapping m : Minecraft.getInstance().options.keyMappings) {
            if (m.getName().equals(name)) return m.isActiveAndMatches(key);
        }
        return false;
    }

    private Stack hoveredStack() {
        if (minecraft == null) return null;
        double mx = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
        double my = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
        if (pickFor != null) return pickAt(mx, my);
        if (tree == null) return null;
        Hover h = hoverAt((int) Math.floor(treeX(mx)), (int) Math.floor(treeY(my)));
        if (h == null) return null;
        if (h.pickMarker) return GuiDraw.shown(h.view.pick.ingredient);
        if (h.view != null) return GuiDraw.shown(h.view.node.ingredient);
        return GuiDraw.shown(h.cost.amount.ingredient);
    }

    @Override
    public void onClose() {
        ResolveState.clear();
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ hover

    private Hover hoverAt(int tx, int ty) {
        for (CostView c : costs) if (c.contains(tx, ty)) return new Hover(c);
        for (CostView c : leftovers) if (c.contains(tx, ty)) return new Hover(c);
        for (NodeView n : nodes) {
            Hover h = n.hover(tx, ty);
            if (h != null) return h;
        }
        return null;
    }

    private final class Hover {
        final NodeView view;
        final boolean pickMarker, onRecipe;
        final CostView cost;

        Hover(NodeView view, boolean pickMarker, boolean onRecipe) {
            this.view = view;
            this.pickMarker = pickMarker;
            this.onRecipe = onRecipe;
            this.cost = null;
        }

        Hover(CostView cost) {
            this.view = null;
            this.pickMarker = false;
            this.onRecipe = false;
            this.cost = cost;
        }

        List<Component> tooltip() {
            List<Component> l;
            if (cost != null) {
                Stack s = GuiDraw.shown(cost.amount.ingredient);
                l = GuiDraw.tooltip(s);
                l.add(new TextComponent(GuiDraw.exactAmount(s, cost.amount.amount)).withStyle(ChatFormatting.AQUA));
                if (!cost.leftover && progress != null) {
                    l.add(new TranslatableComponent("jeitree.tooltip.covered", GuiDraw.exactAmount(s, cost.have), GuiDraw.exactAmount(s, cost.amount.amount))
                        .withStyle(cost.have >= cost.amount.amount ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE));
                }
                if (!cost.amount.ingredient.isSingle()) {
                    l.add(new TranslatableComponent("jeitree.tooltip.picked", GuiDraw.name(cost.amount.ingredient)).withStyle(ChatFormatting.GRAY));
                }
                if (cost.leftover && cost.amount.catalyst) {
                    l.add(new TranslatableComponent("jeitree.tooltip.leftover_catalyst").withStyle(ChatFormatting.GRAY));
                }
                if (!cost.leftover) {
                    l.add(new TranslatableComponent(cost.amount.ingredient.isSingle() ? "jeitree.tooltip.choose" : "jeitree.tooltip.choose_tag").withStyle(ChatFormatting.DARK_GRAY));
                    l.add(new TranslatableComponent("jeitree.tooltip.auto").withStyle(ChatFormatting.DARK_GRAY));
                }
                return l;
            }
            if (pickMarker) {
                l = new ArrayList<>();
                l.add(GuiDraw.name(view.pick.ingredient));
                l.add(new TranslatableComponent("jeitree.tooltip.choose_tag").withStyle(ChatFormatting.DARK_GRAY));
                l.add(new TranslatableComponent("jeitree.tooltip.auto").withStyle(ChatFormatting.DARK_GRAY));
                l.add(new TranslatableComponent("jeitree.tooltip.repick").withStyle(ChatFormatting.DARK_GRAY));
                return l;
            }
            TreeNode n = view.node;
            Stack s = GuiDraw.shown(n.ingredient);
            l = onRecipe && n.recipe instanceof JeiRecipe<?> ? new ArrayList<>() : GuiDraw.tooltip(s);
            l.add(new TextComponent(GuiDraw.exactAmount(s, n.needed)).withStyle(ChatFormatting.AQUA));
            if (n.recipe instanceof JeiRecipe<?> r) {
                l.add(new TranslatableComponent("jeitree.tooltip.recipe", GuiDraw.categoryTitle(r)).withStyle(ChatFormatting.GRAY));
                if (n.crafts > 0) {
                    l.add(new TranslatableComponent("jeitree.tooltip.crafts", n.crafts, GuiDraw.amountText(s, n.divisor)).withStyle(ChatFormatting.GRAY));
                }
                if (!tree.hasOwnResolution(n.ingredient) && n != tree.goal && TreeManager.defaults().isDefault(r)) {
                    l.add(new TranslatableComponent("jeitree.tooltip.default").withStyle(ChatFormatting.GOLD));
                }
            }
            if (progress != null && n.needed > 0) {
                if (n.have > 0) {
                    l.add(new TranslatableComponent("jeitree.tooltip.have", GuiDraw.exactAmount(s, n.have), GuiDraw.exactAmount(s, n.needed))
                        .withStyle(n.progress == Progress.DONE ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE));
                } else if (n.progress == Progress.DONE) {
                    l.add(new TranslatableComponent("jeitree.tooltip.done_above").withStyle(ChatFormatting.GREEN));
                }
            }
            if (n.fromLeftovers > 0) {
                l.add(new TextComponent(GuiDraw.exactAmount(s, n.fromLeftovers) + " ").append(new TranslatableComponent("jeitree.screen.leftovers").getString().toLowerCase()).withStyle(ChatFormatting.GREEN));
            }
            if (n.catalyst) l.add(new TranslatableComponent("jeitree.tooltip.catalyst").withStyle(ChatFormatting.GRAY));
            if (n.cycle) l.add(new TranslatableComponent("jeitree.tooltip.cycle").withStyle(ChatFormatting.RED));
            if (view.pick != null) {
                l.add(new TranslatableComponent("jeitree.tooltip.picked", GuiDraw.name(view.pick.ingredient)).withStyle(ChatFormatting.GRAY));
            }
            l.add(new TranslatableComponent(n.ingredient.isSingle() ? "jeitree.tooltip.choose" : "jeitree.tooltip.choose_tag").withStyle(ChatFormatting.DARK_GRAY));
            l.add(new TranslatableComponent("jeitree.tooltip.auto").withStyle(ChatFormatting.DARK_GRAY));
            if (n.recipe != null && !n.children.isEmpty()) {
                l.add(new TranslatableComponent("jeitree.tooltip.fold").withStyle(ChatFormatting.DARK_GRAY));
            }
            if (n.cycle) {
                l.add(new TranslatableComponent("jeitree.tooltip.break_loop", GuiDraw.name(loopBreaker(view).ingredient)).withStyle(ChatFormatting.DARK_GRAY));
            } else if (n.recipe != null && n != tree.goal) {
                l.add(new TranslatableComponent("jeitree.tooltip.unresolve").withStyle(ChatFormatting.DARK_GRAY));
            } else if (n.recipe == null && tree.hasOwnResolution(n.ingredient)) {
                l.add(new TranslatableComponent("jeitree.tooltip.reset").withStyle(ChatFormatting.DARK_GRAY));
            }
            return l;
        }
    }

    // ------------------------------------------------------------------ views

    private final class NodeView {
        final TreeNode node;
        TreeNode pick;       // the tag this concrete stack was picked for, if any
        NodeView parent;
        int x, y, width, mid;
        final String text;

        NodeView(TreeNode node, int y) {
            this.node = node;
            this.y = y;
            Stack s = GuiDraw.shown(node.ingredient);
            this.text = GuiDraw.amountText(s, node.needed);
            int overflow = GuiDraw.amountOverflow(text);
            this.width = (node.recipe instanceof JeiRecipe<?> ? 42 : 18) + overflow;
            this.mid = -overflow / 2;
        }

        boolean hasRecipeBox() { return node.recipe instanceof JeiRecipe<?>; }
        int itemX() { return (hasRecipeBox() ? x + 3 : x - 8) + mid; }
        int iconX() { return x - 18 + mid; }

        boolean covered() { return node.needed > 0 && node.fromLeftovers == node.needed; }

        /** Craft mode: the node's progress, or NONE outside craft mode or when nothing is needed. */
        Progress progress() { return progress == null || node.needed == 0 ? Progress.NONE : node.progress; }

        void renderLines(PoseStack ps) {
            if (parent == null) return;
            int off = 19;
            int color = node.needed == 0 ? LINE_DIM : LINE;
            if (pick != null) {
                // Small square marker: this stack was picked from a tag.
                GuiDraw.box(ps, x - 3, y - 19, x + 3, y - 13, 0xFFFFC21A);
                vline(ps, x, y - 12, y - 11, color);
                vline(ps, x, parent.y + off, y - 20, color);
            } else {
                vline(ps, x, parent.y + off, y - 11, color);
            }
            hline(ps, parent.x, x, parent.y + off, color);
        }

        void render(PoseStack ps, Hover hover) {
            boolean hovered = hover != null && hover.view == this && !hover.pickMarker;
            if (node.recipe != null && !(node.recipe instanceof PickRecipe && !tree.isCollapsed(node))) {
                int lx = x - width / 2, hx = x + width / 2, ly = y - 11, hy = y + 10;
                Progress p = progress();
                int color = hovered ? LINE_HOVER : node.needed == 0 ? LINE_DIM
                    : p == Progress.DONE ? DONE_LINE : p == Progress.PARTIAL ? PARTIAL_LINE : LINE;
                boolean collapsed = tree.isCollapsed(node) && !node.children.isEmpty();
                vline(ps, x, hy + 1, collapsed ? hy + 3 : hy + 8, color);
                if (hasRecipeBox()) {
                    GuiDraw.box(ps, lx, ly, hx, hy, color);
                    GuiDraw.categoryIcon(ps, (JeiRecipe<?>) node.recipe, iconX(), y - 8);
                }
            }
            int ix = itemX(), iy = y - 8;
            Progress p = progress();
            if (p != Progress.NONE) fill(ps, ix, iy, ix + 16, iy + 16, p == Progress.DONE ? DONE_FILL : PARTIAL_FILL);
            if (hovered) fill(ps, ix, iy, ix + 16, iy + 16, 0x60FFFFFF);
            GuiDraw.stack(ps, GuiDraw.shown(node.ingredient), ix, iy);
            if (node.cycle) GuiDraw.box(ps, ix - 1, iy - 1, ix + 16, iy + 16, 0xFFFF5050);
            if (node.needed == 0 || covered()) {
                // Covered by leftovers: dim it.
                ps.pushPose();
                ps.translate(0, 0, 260);
                fill(ps, ix, iy, ix + 16, iy + 16, 0x90000000);
                ps.popPose();
            }
            GuiDraw.amount(ps, text, ix, iy);
            if (node.catalyst) {
                ps.pushPose();
                ps.translate(0, 0, 250);
                font.drawShadow(ps, "C", ix, iy, 0x80C0FF);
                ps.popPose();
            }
            if (!node.ingredient.isSingle() && node.recipe == null) {
                ps.pushPose();
                ps.translate(0, 0, 250);
                font.drawShadow(ps, "#", ix, iy, 0xFFC21A);
                ps.popPose();
            }
        }

        Hover hover(int tx, int ty) {
            if (pick != null && tx >= x - 4 && tx < x + 4 && ty >= y - 20 && ty < y - 11) {
                return new Hover(this, true, false);
            }
            if (ty < y - 11 || ty > y + 10) return null;
            if (hasRecipeBox() && tx >= iconX() && tx < iconX() + 16 && ty >= y - 8 && ty < y + 8) {
                return new Hover(this, false, true);
            }
            int lx = Math.min(itemX(), x - width / 2), hx = Math.max(itemX() + 16, x + width / 2);
            if (tx >= lx && tx <= hx) return new Hover(this, false, false);
            return null;
        }
    }

    private final class CostView {
        final TreeCost.Amount amount;
        final boolean leftover;
        final String text;
        /** Craft mode: how much of it the inventory covers. */
        final long have;
        int x, y;

        CostView(TreeCost.Amount amount, boolean leftover) {
            this.amount = amount;
            this.leftover = leftover;
            Stack s = amount.ingredient.first();
            String total = GuiDraw.amountText(s, amount.amount);
            if (!leftover && progress != null) {
                have = Math.max(0, amount.amount - progress.costOf(amount.ingredient.key()));
                this.text = have < amount.amount ? GuiDraw.amountText(s, have) + "/" + total : total;
            } else {
                have = 0;
                this.text = total;
            }
        }

        boolean missing() { return !leftover && progress != null && have < amount.amount; }

        boolean contains(int tx, int ty) {
            return tx >= x && tx < x + 16 && ty >= y && ty < y + 16;
        }

        void render(PoseStack ps) {
            GuiDraw.stack(ps, GuiDraw.shown(amount.ingredient), x, y);
            GuiDraw.amount(ps, text, x, y, missing() ? 0xFF6060 : 0xFFFFFF);
            if (!amount.ingredient.isSingle()) {
                ps.pushPose();
                ps.translate(0, 0, 250);
                font.drawShadow(ps, "#", x, y, 0xFFC21A);
                ps.popPose();
            }
        }
    }

    private static void vline(PoseStack ps, int x, int y1, int y2, int color) {
        fill(ps, x, Math.min(y1, y2), x + 1, Math.max(y1, y2) + 1, color);
    }

    private static void hline(PoseStack ps, int x1, int x2, int y, int color) {
        fill(ps, Math.min(x1, x2), y, Math.max(x1, x2) + 1, y + 1, color);
    }

    /** Port of EMI's TreeVolume: a subtree's left/right extent per row, packed side by side. */
    private static final class Volume {
        final List<int[]> widths = new ArrayList<>();
        final List<NodeView> nodes = new ArrayList<>();

        Volume(NodeView head) {
            int l = head.width / 2;
            widths.add(new int[]{head.x - l, head.x + head.width - l});
            nodes.add(head);
        }

        void addHead(NodeView head) {
            int x = (left(0) + right(0)) / 2;
            head.x = x;
            for (NodeView n : nodes) if (n.parent == null) n.parent = head;
            int l = head.width / 2;
            widths.add(0, new int[]{x - l, x + head.width - l});
            nodes.add(0, head);
        }

        int depth() { return widths.size(); }
        int left(int d) { return widths.get(d)[0]; }
        int right(int d) { return widths.get(d)[1]; }

        int minLeft() {
            int m = left(0);
            for (int i = 1; i < depth(); i++) m = Math.min(m, left(i));
            return m;
        }

        int maxRight() {
            int m = right(0);
            for (int i = 1; i < depth(); i++) m = Math.max(m, right(i));
            return m;
        }

        void addToRight(Volume other) {
            int off = right(0) - other.left(0) + GAP;
            for (int i = 1; i < depth() && i < other.depth(); i++) {
                off = Math.max(off, right(i) - other.left(i) + GAP);
            }
            for (int i = 0; i < other.depth(); i++) {
                if (i < depth()) widths.get(i)[1] = other.right(i) + off;
                else widths.add(new int[]{other.left(i) + off, other.right(i) + off});
            }
            for (NodeView n : other.nodes) {
                n.x += off;
                nodes.add(n);
            }
        }
    }
}
