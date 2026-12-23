package dev.pretzel.jeitree.jei;

import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.Stack;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Turns JEI ingredients into tree {@link Stack}s and {@link Ingredient}s. */
public final class JeiStacks {
    private final IJeiRuntime runtime;
    private final IIngredientManager ingredients;
    private final Map<String, Stack> cache = new HashMap<>();

    public JeiStacks(IJeiRuntime runtime) {
        this.runtime = runtime;
        this.ingredients = runtime.getIngredientManager();
    }

    public static String typePrefix(IIngredientType<?> type) {
        if (type == VanillaTypes.ITEM_STACK) return "item";
        if (type == ForgeTypes.FLUID_STACK) return "fluid";
        return type.getIngredientClass().getName();
    }

    /**
     * Amount in a JEI ingredient: item count, fluid millibuckets, else whatever a public
     * no-argument {@code getAmount()} returns (Mekanism chemicals and most other
     * fluid-like types have one), else 1.
     */
    public static long amount(ITypedIngredient<?> typed) {
        Object o = typed.getIngredient();
        if (o instanceof ItemStack s) return Math.max(1, s.getCount());
        if (o instanceof FluidStack f) return Math.max(1, f.getAmount());
        Method m = AMOUNT_GETTERS.computeIfAbsent(o.getClass(), JeiStacks::amountGetter).orElse(null);
        if (m != null) {
            try {
                return Math.max(1, ((Number) m.invoke(o)).longValue());
            } catch (Throwable ignored) {
            }
        }
        return 1;
    }

    private static final Map<Class<?>, Optional<Method>> AMOUNT_GETTERS = new ConcurrentHashMap<>();

    private static Optional<Method> amountGetter(Class<?> type) {
        try {
            Method m = type.getMethod("getAmount");
            Class<?> r = m.getReturnType();
            if (r == long.class || r == int.class || r == Long.class || r == Integer.class) return Optional.of(m);
        } catch (Throwable ignored) {
        }
        return Optional.empty();
    }

    /** Uid of an item stack, the same as {@link #stack} would give it. */
    public String uid(ItemStack item) {
        return uid(runtime.createTypedIngredient(VanillaTypes.ITEM_STACK, item));
    }

    public <T> String uid(ITypedIngredient<T> typed) {
        IIngredientHelper<T> helper = ingredients.getIngredientHelper(typed.getType());
        return typePrefix(typed.getType()) + ":" + helper.getUniqueId(typed.getIngredient(), UidContext.Ingredient);
    }

    public Stack stack(ITypedIngredient<?> typed) {
        return stack(typed, 0);
    }

    private <T> Stack stack(ITypedIngredient<T> typed, int depth) {
        String uid = uid(typed);
        Stack cached = cache.get(uid);
        if (cached != null) return cached;

        IIngredientHelper<T> helper = ingredients.getIngredientHelper(typed.getType());
        T normal = helper.normalizeIngredient(typed.getIngredient());
        ITypedIngredient<T> handle = runtime.createTypedIngredient(typed.getType(), normal);

        Stack remainder = null;
        long remainderAmount = 0;
        if (depth == 0 && normal instanceof ItemStack item && item.hasContainerItem()) {
            ItemStack left = item.getContainerItem();
            if (!left.isEmpty()) {
                ITypedIngredient<ItemStack> leftTyped = runtime.createTypedIngredient(VanillaTypes.ITEM_STACK, left);
                remainder = uid(leftTyped).equals(uid) ? null : stack(leftTyped, depth + 1);
                remainderAmount = left.getCount();
                if (remainder == null) {
                    // Remainder is the same item (a tool that loses durability): mark self-remaining.
                    Stack self = new Stack(uid, handle, Stack.of(uid), 1);
                    cache.put(uid, self);
                    return self;
                }
            }
        }
        Stack s = new Stack(uid, handle, remainder, remainderAmount);
        cache.put(uid, s);
        return s;
    }

    /** A slot's alternatives as one ingredient, or empty for an empty slot. */
    public Optional<Ingredient> ingredient(List<ITypedIngredient<?>> alternatives) {
        Map<String, Stack> stacks = new LinkedHashMap<>();
        long amount = 0;
        for (ITypedIngredient<?> t : alternatives) {
            if (t == null) continue;
            Stack s = stack(t);
            if (stacks.putIfAbsent(s.uid(), s) == null && amount == 0) amount = amount(t);
        }
        if (stacks.isEmpty()) return Optional.empty();
        return Optional.of(new Ingredient(new ArrayList<>(stacks.values()), amount));
    }

    @SuppressWarnings("unchecked")
    public static <T> ITypedIngredient<T> typed(Stack stack) {
        return (ITypedIngredient<T>) stack.handle();
    }
}
