package dev.pretzel.jeitree.jei;

import com.mojang.logging.LogUtils;
import dev.pretzel.jeitree.tree.Stack;
import dev.pretzel.jeitree.tree.TreeRecipe;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Finds JEI recipes by output and by saved key, and caches their wrappers. */
public final class RecipeIndex {
    private static final Logger LOG = LogUtils.getLogger();

    private final IJeiRuntime runtime;
    private final IRecipeManager recipes;
    private final JeiStacks stacks;
    private final Map<Object, JeiRecipe<?>> wrappers = new IdentityHashMap<>();
    private final Map<String, Map<String, JeiRecipe<?>>> byTypeKey = new HashMap<>();
    private final Set<String> hashIndexed = new HashSet<>();

    public RecipeIndex(IJeiRuntime runtime) {
        this.runtime = runtime;
        this.recipes = runtime.getRecipeManager();
        this.stacks = new JeiStacks(runtime);
    }

    public IJeiRuntime runtime() { return runtime; }
    public JeiStacks stacks() { return stacks; }

    @SuppressWarnings("unchecked")
    public <T> JeiRecipe<T> wrap(IRecipeCategory<T> category, T recipe) {
        return (JeiRecipe<T>) wrappers.computeIfAbsent(recipe, r -> new JeiRecipe<>(this, category, recipe));
    }

    <T> List<IRecipeSlotView> slots(IRecipeCategory<T> category, T recipe) {
        try {
            return JeiCompat.slots(recipes, category, recipe).orElse(List.of());
        } catch (Throwable t) {
            LOG.warn("Recipe Tree for JEI: recipe in {} failed to lay out", category.getRecipeType().getUid(), t);
            return List.of();
        }
    }

    public <V> IFocus<V> focus(RecipeIngredientRole role, ITypedIngredient<V> typed) {
        return runtime.getJeiHelpers().getFocusFactory().createFocus(role, typed.getType(), typed.getIngredient());
    }

    /** Every recipe that makes the stack and has readable outputs. */
    public List<JeiRecipe<?>> producing(Stack stack) {
        ITypedIngredient<?> typed = JeiStacks.typed(stack);
        if (typed == null) return List.of();
        IFocus<?> focus = focus(RecipeIngredientRole.OUTPUT, typed);
        List<JeiRecipe<?>> out = new ArrayList<>();
        recipes.createRecipeCategoryLookup().limitFocus(List.of(focus)).get()
            .forEach(cat -> collect(cat, focus, out));
        out.removeIf(r -> r.outputs().stream().noneMatch(i -> i.accepts(stack)));
        return out;
    }

    private <T> void collect(IRecipeCategory<T> category, IFocus<?> focus, List<JeiRecipe<?>> out) {
        recipes.createRecipeLookup(category.getRecipeType()).limitFocus(List.of(focus)).get()
            .forEach(r -> out.add(wrap(category, r)));
    }

    public Optional<IRecipeCategory<?>> category(RecipeType<?> type) {
        return recipes.createRecipeCategoryLookup().limitTypes(List.of(type)).get().findFirst();
    }

    /** Finds a recipe from a saved key ("typeUid|recipeId" or "typeUid|#hash"). */
    public TreeRecipe byKey(String key) {
        int bar = key.indexOf('|');
        if (bar <= 0) return null;
        String typeUid = key.substring(0, bar);
        Map<String, JeiRecipe<?>> map = byTypeKey.computeIfAbsent(typeUid, this::indexType);
        JeiRecipe<?> r = map.get(key);
        if (r == null && key.length() > bar + 1 && key.charAt(bar + 1) == '#' && hashIndexed.add(typeUid)) {
            // Hash keys need every recipe of the type laid out: only done once, when asked for.
            for (JeiRecipe<?> each : allOfType(typeUid)) map.putIfAbsent(each.key(), each);
            r = map.get(key);
        }
        return r;
    }

    private Map<String, JeiRecipe<?>> indexType(String typeUid) {
        Map<String, JeiRecipe<?>> map = new HashMap<>();
        for (JeiRecipe<?> r : allOfType(typeUid)) {
            if (r.id() != null) map.put(JeiRecipe.idKey(r.type(), r.id()), r);
        }
        return map;
    }

    private List<JeiRecipe<?>> allOfType(String typeUid) {
        ResourceLocation uid = ResourceLocation.tryParse(typeUid);
        if (uid == null) return List.of();
        Optional<RecipeType<?>> type = runtime.getJeiHelpers().getRecipeType(uid);
        if (type.isEmpty()) return List.of();
        Optional<IRecipeCategory<?>> category = category(type.get());
        if (category.isEmpty()) return List.of();
        List<JeiRecipe<?>> out = new ArrayList<>();
        addAll(category.get(), out);
        return out;
    }

    private <T> void addAll(IRecipeCategory<T> category, List<JeiRecipe<?>> out) {
        recipes.createRecipeLookup(category.getRecipeType()).get().forEach(r -> out.add(wrap(category, r)));
    }
}
