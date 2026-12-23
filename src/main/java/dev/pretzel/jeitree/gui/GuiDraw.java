package dev.pretzel.jeitree.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.jei.JeiRecipe;
import dev.pretzel.jeitree.jei.JeiStacks;
import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.Stack;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Small drawing helpers shared by the tree screen and the recipe screen buttons. */
public final class GuiDraw {
    private GuiDraw() {}

    private static IIngredientManager ingredients() {
        return TreeManager.index().runtime().getIngredientManager();
    }

    /** The stack to show for an ingredient: cycles through alternatives once a second. */
    public static Stack shown(Ingredient ingredient) {
        List<Stack> s = ingredient.stacks();
        if (s.size() == 1) return s.get(0);
        return s.get((int) ((System.currentTimeMillis() / 1000) % s.size()));
    }

    public static void stack(PoseStack poseStack, Stack stack, int x, int y) {
        ITypedIngredient<?> t = JeiStacks.typed(stack);
        if (t != null) render(poseStack, t, x, y);
    }

    private static <T> void render(PoseStack poseStack, ITypedIngredient<T> t, int x, int y) {
        IIngredientRenderer<T> renderer = ingredients().getIngredientRenderer(t.getType());
        poseStack.pushPose();
        poseStack.translate(x, y, 0);
        try {
            renderer.render(poseStack, t.getIngredient());
        } catch (Throwable ignored) {
            // A broken modded renderer must not crash the tree.
        }
        poseStack.popPose();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    public static List<Component> tooltip(Stack stack) {
        ITypedIngredient<?> t = JeiStacks.typed(stack);
        if (t == null) return new ArrayList<>(List.of(new TextComponent(stack.uid())));
        return tooltip(t);
    }

    private static <T> List<Component> tooltip(ITypedIngredient<T> t) {
        Minecraft mc = Minecraft.getInstance();
        TooltipFlag flag = mc.options.advancedItemTooltips ? TooltipFlag.Default.ADVANCED : TooltipFlag.Default.NORMAL;
        try {
            return new ArrayList<>(ingredients().getIngredientRenderer(t.getType()).getTooltip(t.getIngredient(), flag));
        } catch (Throwable e) {
            return new ArrayList<>(List.of(name(t)));
        }
    }

    public static Component name(Stack stack) {
        ITypedIngredient<?> t = JeiStacks.typed(stack);
        return t == null ? new TextComponent(stack.uid()) : name(t);
    }

    private static <T> Component name(ITypedIngredient<T> t) {
        return new TextComponent(ingredients().getIngredientHelper(t.getType()).getDisplayName(t.getIngredient()));
    }

    /** "#forge:ingots/iron" when JEI knows a tag for the alternatives, else the first one's name. */
    public static Component name(Ingredient ingredient) {
        if (ingredient.isSingle()) return name(ingredient.first());
        Optional<String> tag = tagName(ingredient);
        return tag.<Component>map(TextComponent::new).orElseGet(() ->
            new TextComponent("").append(name(ingredient.first())).append(" (+" + (ingredient.stacks().size() - 1) + ")"));
    }

    @SuppressWarnings("unchecked")
    private static <T> Optional<String> tagName(Ingredient ingredient) {
        ITypedIngredient<T> first = JeiStacks.typed(ingredient.first());
        if (first == null) return Optional.empty();
        List<T> all = new ArrayList<>();
        for (Stack s : ingredient.stacks()) {
            ITypedIngredient<?> t = JeiStacks.typed(s);
            if (t == null || t.getType() != first.getType()) return Optional.empty();
            all.add((T) t.getIngredient());
        }
        try {
            return ingredients().getIngredientHelper(first.getType()).getTagEquivalent(all).map(rl -> "#" + rl);
        } catch (Throwable e) {
            return Optional.empty();
        }
    }

    public static String compact(long n) {
        if (n < 1000) return Long.toString(n);
        if (n < 10_000) return String.format("%.1fk", n / 1000.0).replace(".0k", "k");
        if (n < 1_000_000) return (n / 1000) + "k";
        if (n < 10_000_000) return String.format("%.1fM", n / 1_000_000.0).replace(".0M", "M");
        return (n / 1_000_000) + "M";
    }

    /** Fluids and Mekanism chemicals are measured in millibuckets. */
    private static boolean millibuckets(Stack stack) {
        return stack.uid().startsWith("fluid:") || stack.uid().startsWith("mekanism.api.chemical.");
    }

    public static String amountText(Stack stack, long amount) {
        if (millibuckets(stack)) {
            if (amount >= 1000 && amount % 1000 == 0) return compact(amount / 1000) + "B";
            return compact(amount) + "mB";
        }
        return compact(amount);
    }

    public static String exactAmount(Stack stack, long amount) {
        return millibuckets(stack) ? String.format("%,d mB", amount) : String.format("%,d", amount);
    }

    /** Amount in the bottom-right corner of a 16x16 slot at (x, y), drawn over the item. */
    public static void amount(PoseStack poseStack, String text, int x, int y) {
        amount(poseStack, text, x, y, 0xFFFFFF);
    }

    public static void amount(PoseStack poseStack, String text, int x, int y, int color) {
        Font font = Minecraft.getInstance().font;
        poseStack.pushPose();
        poseStack.translate(0, 0, 250);
        font.drawShadow(poseStack, text, x + 17 - font.width(text), y + 9, color);
        poseStack.popPose();
    }

    public static int amountOverflow(String text) {
        return Math.max(0, Minecraft.getInstance().font.width(text) - 14);
    }

    /** Draws a recipe category's icon (or its first catalyst) at 16x16. */
    public static void categoryIcon(PoseStack poseStack, JeiRecipe<?> recipe, int x, int y) {
        IRecipeCategory<?> category = recipe.category();
        IDrawable icon = null;
        try {
            icon = category.getIcon();
        } catch (Throwable ignored) {
        }
        if (icon != null) {
            int ox = (16 - icon.getWidth()) / 2, oy = (16 - icon.getHeight()) / 2;
            RenderSystem.enableBlend();
            icon.draw(poseStack, x + ox, y + oy);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            return;
        }
        TreeManager.index().runtime().getRecipeManager().createRecipeCatalystLookup(category.getRecipeType())
            .get().findFirst()
            .ifPresent(t -> render(poseStack, t, x, y));
    }

    public static Component categoryTitle(JeiRecipe<?> recipe) {
        try {
            return recipe.category().getTitle();
        } catch (Throwable e) {
            return new TextComponent(recipe.type().getUid().toString());
        }
    }

    /** Outline of a rectangle, 1px. */
    public static void box(PoseStack poseStack, int x1, int y1, int x2, int y2, int color) {
        GuiComponent.fill(poseStack, x1, y1, x2 + 1, y1 + 1, color);
        GuiComponent.fill(poseStack, x1, y2, x2 + 1, y2 + 1, color);
        GuiComponent.fill(poseStack, x1, y1, x1 + 1, y2 + 1, color);
        GuiComponent.fill(poseStack, x2, y1, x2 + 1, y2 + 1, color);
    }

    /** A JEI-style small square button (13x13) with a pixel icon. */
    public static void smallButton(PoseStack poseStack, int x, int y, boolean hovered, Icon icon, int iconColor) {
        int s = 13;
        GuiComponent.fill(poseStack, x, y, x + s, y + s, 0xFF000000);
        GuiComponent.fill(poseStack, x + 1, y + 1, x + s - 1, y + s - 1, hovered ? 0xFF8C9BD4 : 0xFF8B8B8B);
        GuiComponent.fill(poseStack, x + 1, y + 1, x + s - 1, y + 2, hovered ? 0xFFBDC8F0 : 0xFFC6C6C6);
        GuiComponent.fill(poseStack, x + 1, y + 1, x + 2, y + s - 1, hovered ? 0xFFBDC8F0 : 0xFFC6C6C6);
        GuiComponent.fill(poseStack, x + 1, y + s - 2, x + s - 1, y + s - 1, 0xFF555555);
        GuiComponent.fill(poseStack, x + s - 2, y + 1, x + s - 1, y + s - 1, 0xFF555555);
        icon.draw(poseStack, x + 2, y + 2, iconColor);
    }

    /** 9x9 pixel icons drawn with fills, so the mod needs no textures. */
    public enum Icon {
        TREE(new String[]{
            "...XXX...",
            "...XXX...",
            "....X....",
            "....X....",
            ".XXXXXXX.",
            ".X.....X.",
            "XXX...XXX",
            "XXX...XXX",
            "........."}),
        STAR(new String[]{
            "....X....",
            "....X....",
            "...XXX...",
            "XXXXXXXXX",
            ".XXXXXXX.",
            "..XXXXX..",
            "..XX.XX..",
            ".XX...XX.",
            ".X.....X."}),
        CHECK(new String[]{
            ".........",
            "........X",
            ".......XX",
            "......XX.",
            "X....XX..",
            "XX..XX...",
            ".XXXX....",
            "..XX.....",
            "........."}),
        PICKAXE(new String[]{
            "..XXXXX..",
            ".X..X..X.",
            "X...X...X",
            "....X....",
            "....X....",
            "....X....",
            "....X....",
            "....X....",
            "........."}),
        BOOKMARK(new String[]{
            ".XXXXXXX.",
            ".XXXXXXX.",
            ".XXXXXXX.",
            ".XXXXXXX.",
            ".XXXXXXX.",
            ".XXX.XXX.",
            ".XX...XX.",
            ".X.....X.",
            "........."});

        private final String[] rows;

        Icon(String[] rows) {
            this.rows = rows;
        }

        public void draw(PoseStack poseStack, int x, int y, int color) {
            for (int r = 0; r < rows.length; r++) {
                String row = rows[r];
                int start = -1;
                for (int c = 0; c <= row.length(); c++) {
                    boolean on = c < row.length() && row.charAt(c) == 'X';
                    if (on && start < 0) start = c;
                    if (!on && start >= 0) {
                        GuiComponent.fill(poseStack, x + start, y + r, x + c, y + r + 1, color);
                        start = -1;
                    }
                }
            }
        }
    }
}
