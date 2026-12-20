package dev.pretzel.jeitree.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.jei.JeiCompat;
import dev.pretzel.jeitree.jei.JeiRecipe;
import dev.pretzel.jeitree.jei.LegacyJei;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI 10.2.x only: adds buttons beside each recipe in JEI's recipe screen, above the
 * "+" transfer button. JEI 10.2 has no API for this, so the buttons are drawn and
 * clicked through Forge screen events; no mixins. On newer JEI, {@link ModernButtons}
 * uses JEI's recipe button API instead and this class stays idle.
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

    private static boolean active(Screen screen) {
        return !JeiCompat.BUTTON_API && JeiCompat.isRecipesGui(screen);
    }

    private static List<Button> layout(Screen screen) {
        if (!TreeManager.ready()) return List.of();
        List<Button> out = new ArrayList<>();
        for (LegacyJei.Layout layout : LegacyJei.recipeLayouts(screen)) {
            try {
                add(layout, out);
            } catch (Throwable ignored) {
                // A category that fails to lay out just gets no buttons.
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static <T> void add(LegacyJei.Layout layout, List<Button> out) {
        IRecipeCategory<T> category = (IRecipeCategory<T>) layout.category();
        JeiRecipe<T> recipe = TreeManager.index().wrap(category, (T) layout.recipe());
        if (!recipe.usable()) return;

        int bgW = category.getBackground().getWidth();
        int bgH = category.getBackground().getHeight();
        AbstractWidget transfer = layout.transferButton();
        int ax = transfer != null ? transfer.x : layout.posX() + bgW + 6;
        int ay = transfer != null ? transfer.y : layout.posY() + bgH - SIZE;

        Kind first = RecipeActions.firstKindIsUse(recipe) ? Kind.USE : Kind.TREE;
        boolean stack = ay - 2 * (SIZE + GAP) >= layout.posY() - 4;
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
        if (!active(screen)) {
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
        if (buttons.isEmpty() || !active(event.getScreen())) return;
        for (Button b : buttons) {
            if (!b.contains(event.getMouseX(), event.getMouseY())) continue;
            List<Component> lines = switch (b.kind) {
                case TREE, USE -> RecipeActions.treeTooltip(b.recipe);
                case DEFAULT -> RecipeActions.defaultTooltip(b.recipe);
            };
            event.getScreen().renderComponentTooltip(event.getPoseStack(), lines, event.getMouseX(), event.getMouseY());
            return;
        }
    }

    private static void onClick(ScreenEvent.MouseClickedEvent.Pre event) {
        if (event.getButton() != 0 || buttons.isEmpty() || !active(event.getScreen())) return;
        for (Button b : buttons) {
            if (!b.contains(event.getMouseX(), event.getMouseY())) continue;
            event.setCanceled(true);
            Minecraft mc = Minecraft.getInstance();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            switch (b.kind) {
                case TREE, USE -> RecipeActions.treeButton(b.recipe, event.getScreen());
                case DEFAULT -> TreeManager.toggleDefault(b.recipe);
            }
            return;
        }
    }
}
