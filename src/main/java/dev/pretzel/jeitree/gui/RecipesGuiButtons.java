package dev.pretzel.jeitree.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.jei.JeiInternals;
import dev.pretzel.jeitree.jei.JeiRecipe;
import dev.pretzel.jeitree.tree.Ingredient;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.common.gui.recipes.layout.RecipeLayout;
import mezz.jei.common.gui.recipes.layout.RecipeTransferButton;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds buttons beside each recipe in JEI's recipe screen, above the "+" transfer
 * button: view tree (or "use this recipe" while picking a recipe for a tree node)
 * and set as default. JEI 10 has no API for this, so the buttons are drawn and
 * clicked through Forge screen events; no mixins.
 */
public final class RecipesGuiButtons {
    private static final int SIZE = 13, GAP = 1;

    private enum Kind { TREE, USE, DEFAULT }

    private record Button(Kind kind, int x, int y, JeiRecipe<?> recipe) {
        boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + SIZE && my < y + SIZE;
        }
    }

    private static List<Button> buttons = List.of();

    private RecipesGuiButtons() {}

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, RecipesGuiButtons::onDraw);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, RecipesGuiButtons::onDrawTooltip);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, RecipesGuiButtons::onClick);
    }

    private static List<Button> layout(Screen screen) {
        if (!TreeManager.ready()) return List.of();
        List<Button> out = new ArrayList<>();
        for (RecipeLayout<?> layout : JeiInternals.recipeLayouts(screen)) {
            try {
                add(layout, out);
            } catch (Throwable ignored) {
                // A category that fails to lay out just gets no buttons.
            }
        }
        return out;
    }

    private static <T> void add(RecipeLayout<T> layout, List<Button> out) {
        IRecipeCategory<T> category = layout.getRecipeCategory();
        JeiRecipe<T> recipe = TreeManager.index().wrap(category, layout.getRecipe());
        if (!recipe.usable()) return;

        int bgW = category.getBackground().getWidth();
        int bgH = category.getBackground().getHeight();
        RecipeTransferButton transfer = layout.getRecipeTransferButton();
        int ax = transfer != null ? transfer.x : layout.getPosX() + bgW + 6;
        int ay = transfer != null ? transfer.y : layout.getPosY() + bgH - SIZE;

        Kind first = ResolveState.active() && ResolveState.matches(recipe.outputs()) ? Kind.USE : Kind.TREE;
        boolean stack = ay - 2 * (SIZE + GAP) >= layout.getPosY() - 4;
        if (stack) {
            out.add(new Button(first, ax, ay - (SIZE + GAP), recipe));
            out.add(new Button(Kind.DEFAULT, ax, ay - 2 * (SIZE + GAP), recipe));
        } else {
            // Short recipes: put them in a row to the right of the "+" button.
            out.add(new Button(first, ax + (SIZE + GAP), ay, recipe));
            out.add(new Button(Kind.DEFAULT, ax + 2 * (SIZE + GAP), ay, recipe));
        }
    }

    private static void onDraw(ScreenEvent.DrawScreenEvent.Post event) {
        Screen screen = event.getScreen();
        if (!JeiInternals.isRecipesGui(screen)) {
            buttons = List.of();
            return;
        }
        buttons = layout(screen);
        if (buttons.isEmpty()) return;
        PoseStack ps = event.getPoseStack();
        // Depth test on at z=0: JEI's slot tooltips (z=400, already drawn) stay on top of us.
        RenderSystem.enableDepthTest();
        for (Button b : buttons) {
            boolean hovered = b.contains(event.getMouseX(), event.getMouseY());
            switch (b.kind) {
                case TREE -> GuiDraw.smallButton(ps, b.x, b.y, hovered, GuiDraw.Icon.TREE, 0xFF2B2B2B);
                case USE -> GuiDraw.smallButton(ps, b.x, b.y, hovered, GuiDraw.Icon.CHECK, 0xFF1E7A1E);
                case DEFAULT -> GuiDraw.smallButton(ps, b.x, b.y, hovered, GuiDraw.Icon.STAR,
                    TreeManager.defaults().isDefault(b.recipe) ? 0xFFFFC21A : 0xFF555555);
            }
        }
    }

    private static void onDrawTooltip(ScreenEvent.DrawScreenEvent.Post event) {
        if (buttons.isEmpty() || !JeiInternals.isRecipesGui(event.getScreen())) return;
        for (Button b : buttons) {
            if (!b.contains(event.getMouseX(), event.getMouseY())) continue;
            List<Component> lines = new ArrayList<>();
            switch (b.kind) {
                case TREE -> lines.add(new TranslatableComponent("jeitree.button.tree"));
                case USE -> lines.add(new TranslatableComponent("jeitree.button.use", GuiDraw.name(ResolveState.target())));
                case DEFAULT -> {
                    boolean on = TreeManager.defaults().isDefault(b.recipe);
                    lines.add(new TranslatableComponent(on ? "jeitree.button.default.unset" : "jeitree.button.default.set"));
                    lines.add(new TranslatableComponent("jeitree.button.default.hint").withStyle(ChatFormatting.GRAY));
                }
            }
            event.getScreen().renderComponentTooltip(event.getPoseStack(), lines, event.getMouseX(), event.getMouseY());
            return;
        }
    }

    private static void onClick(ScreenEvent.MouseClickedEvent.Pre event) {
        if (event.getButton() != 0 || buttons.isEmpty() || !JeiInternals.isRecipesGui(event.getScreen())) return;
        for (Button b : buttons) {
            if (!b.contains(event.getMouseX(), event.getMouseY())) continue;
            event.setCanceled(true);
            Minecraft mc = Minecraft.getInstance();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            switch (b.kind) {
                case TREE -> {
                    ResolveState.clear();
                    TreeManager.setGoal(b.recipe, goalOf(b.recipe));
                    mc.setScreen(new RecipeTreeScreen(event.getScreen()));
                }
                case USE -> {
                    RecipeTreeScreen back = ResolveState.returnTo();
                    Ingredient target = ResolveState.target();
                    ResolveState.clear();
                    if (TreeManager.tree() != null && target != null) {
                        TreeManager.tree().resolve(target, b.recipe);
                        TreeManager.save();
                    }
                    mc.setScreen(back != null ? back.refreshed() : new RecipeTreeScreen(null));
                }
                case DEFAULT -> TreeManager.toggleDefault(b.recipe);
            }
            return;
        }
    }

    /** The output the tree should aim for: the one being resolved, else the first. */
    private static Ingredient goalOf(JeiRecipe<?> recipe) {
        return recipe.outputs().get(0);
    }
}
