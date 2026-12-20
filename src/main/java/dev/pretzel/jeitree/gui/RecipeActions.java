package dev.pretzel.jeitree.gui;

import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.jei.JeiRecipe;
import dev.pretzel.jeitree.tree.Ingredient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;

import java.util.ArrayList;
import java.util.List;

/** What the recipe screen buttons do, shared by both button implementations. */
public final class RecipeActions {
    private RecipeActions() {}

    /** While picking a recipe for a tree node, the tree button becomes "use this recipe". */
    public static boolean firstKindIsUse(JeiRecipe<?> recipe) {
        return ResolveState.active() && ResolveState.matches(recipe.outputs());
    }

    /** Tree button (or "use this recipe" while resolving). */
    public static void treeButton(JeiRecipe<?> recipe, Screen current) {
        Minecraft mc = Minecraft.getInstance();
        if (firstKindIsUse(recipe)) {
            RecipeTreeScreen back = ResolveState.returnTo();
            Ingredient target = ResolveState.target();
            ResolveState.clear();
            if (TreeManager.tree() != null && target != null) {
                TreeManager.tree().resolve(target, recipe);
                TreeManager.save();
            }
            mc.setScreen(back != null ? back.refreshed() : new RecipeTreeScreen(null));
        } else {
            ResolveState.clear();
            TreeManager.setGoal(recipe, recipe.outputs().get(0));
            mc.setScreen(new RecipeTreeScreen(current));
        }
    }

    public static List<Component> treeTooltip(JeiRecipe<?> recipe) {
        List<Component> lines = new ArrayList<>();
        if (firstKindIsUse(recipe)) lines.add(new TranslatableComponent("jeitree.button.use", GuiDraw.name(ResolveState.target())));
        else lines.add(new TranslatableComponent("jeitree.button.tree"));
        return lines;
    }

    public static List<Component> defaultTooltip(JeiRecipe<?> recipe) {
        boolean on = TreeManager.defaults().isDefault(recipe);
        List<Component> lines = new ArrayList<>();
        lines.add(new TranslatableComponent(on ? "jeitree.button.default.unset" : "jeitree.button.default.set"));
        lines.add(new TranslatableComponent("jeitree.button.default.hint").withStyle(ChatFormatting.GRAY));
        return lines;
    }
}
