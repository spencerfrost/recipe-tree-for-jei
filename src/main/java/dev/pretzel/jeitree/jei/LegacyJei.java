package dev.pretzel.jeitree.jei;

import com.mojang.logging.LogUtils;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * JEI 10.2.x internals, reached by name only (nothing here links against JEI's
 * internal classes, so it loads fine on any JEI). Used only when {@link JeiCompat}
 * finds the public API missing. Every failure logs once and returns empty.
 *
 * <ul>
 *   <li>{@code mezz.jei.common.gui.recipes.RecipesGui#recipeLayouts}: the layouts on the current page.</li>
 *   <li>{@code mezz.jei.common.deprecated.gui.recipes.layout.RecipeLayoutLegacyAdapter#recipeLayout}:
 *   the real layout behind {@code createRecipeLayoutDrawable}, whose {@code getRecipeSlots().getSlots()}
 *   are {@code IRecipeSlotView}s with roles.</li>
 * </ul>
 */
public final class LegacyJei {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String RECIPES_GUI = "mezz.jei.common.gui.recipes.RecipesGui";
    private static final String LEGACY_ADAPTER = "mezz.jei.common.deprecated.gui.recipes.layout.RecipeLayoutLegacyAdapter";

    private static Field recipeLayoutsField, adapterLayoutField;
    private static boolean layoutsBroken, slotsBroken;

    private LegacyJei() {}

    /** One recipe on the recipe screen's current page. */
    public record Layout(IRecipeCategory<?> category, Object recipe, int posX, int posY, AbstractWidget transferButton) {}

    public static List<Layout> recipeLayouts(Screen screen) {
        if (layoutsBroken || screen == null || !screen.getClass().getName().equals(RECIPES_GUI)) return List.of();
        try {
            if (recipeLayoutsField == null) {
                recipeLayoutsField = screen.getClass().getDeclaredField("recipeLayouts");
                recipeLayoutsField.setAccessible(true);
            }
            List<?> raw = (List<?>) recipeLayoutsField.get(screen);
            List<Layout> out = new ArrayList<>(raw.size());
            for (Object l : raw) {
                Object button = call(l, "getRecipeTransferButton");
                out.add(new Layout(
                    (IRecipeCategory<?>) call(l, "getRecipeCategory"),
                    call(l, "getRecipe"),
                    (Integer) call(l, "getPosX"),
                    (Integer) call(l, "getPosY"),
                    button instanceof AbstractWidget w ? w : null));
            }
            return out;
        } catch (Throwable t) {
            layoutsBroken = true;
            LOG.error("Recipe Tree for JEI: can't read JEI 10.2's recipe layouts, so recipe screen buttons are off", t);
            return List.of();
        }
    }

    static Optional<List<IRecipeSlotView>> slots(Object drawable) {
        if (slotsBroken || !drawable.getClass().getName().equals(LEGACY_ADAPTER)) return Optional.empty();
        try {
            if (adapterLayoutField == null) {
                adapterLayoutField = drawable.getClass().getDeclaredField("recipeLayout");
                adapterLayoutField.setAccessible(true);
            }
            Object layout = adapterLayoutField.get(drawable);
            List<?> slots = (List<?>) call(call(layout, "getRecipeSlots"), "getSlots");
            List<IRecipeSlotView> out = new ArrayList<>(slots.size());
            for (Object s : slots) out.add((IRecipeSlotView) s);
            return Optional.of(out);
        } catch (Throwable t) {
            slotsBroken = true;
            LOG.error("Recipe Tree for JEI: can't read recipe slots from JEI 10.2 internals", t);
            return Optional.empty();
        }
    }

    private static final Map<String, Method> METHODS = new HashMap<>();

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        String key = target.getClass().getName() + "#" + method;
        Method m = METHODS.get(key);
        if (m == null) {
            m = findMethod(target.getClass(), method);
            m.setAccessible(true);
            METHODS.put(key, m);
        }
        return m.invoke(target);
    }

    private static Method findMethod(Class<?> type, String name) throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 0) return m;
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }
}
