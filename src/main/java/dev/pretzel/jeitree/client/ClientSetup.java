package dev.pretzel.jeitree.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.gui.RecipeTreeScreen;
import dev.pretzel.jeitree.gui.RecipesGuiButtons;
import dev.pretzel.jeitree.gui.ResolveState;
import dev.pretzel.jeitree.jei.JeiInternals;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.ClientRegistry;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ScreenOpenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class ClientSetup {
    /** Reopens the current tree. Unbound by default: B and T are taken in the pack. */
    public static final KeyMapping OPEN_TREE = new KeyMapping("key.jeitree.open", KeyConflictContext.UNIVERSAL,
        InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.jeitree");

    private ClientSetup() {}

    public static void init() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(ClientSetup::clientSetup);
        RecipesGuiButtons.register();
        RecipeTreeScreen.registerEvents();
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::onTick);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, ClientSetup::onScreenKey);
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::onScreenOpen);
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ClientRegistry.registerKeyBinding(OPEN_TREE));
    }

    private static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        while (OPEN_TREE.consumeClick()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null && TreeManager.ready()) mc.setScreen(new RecipeTreeScreen(null));
        }
    }

    private static void onScreenKey(ScreenEvent.KeyboardKeyPressedEvent.Pre event) {
        Screen screen = event.getScreen();
        if (screen instanceof RecipeTreeScreen || !TreeManager.ready()) return;
        if (!OPEN_TREE.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) return;
        if (screen.getFocused() instanceof EditBox box && box.isFocused()) return;
        if (TreeManager.index().runtime().getIngredientListOverlay().hasKeyboardFocus()) return;
        Minecraft.getInstance().setScreen(new RecipeTreeScreen(screen));
        event.setCanceled(true);
    }

    private static void onScreenOpen(ScreenOpenEvent event) {
        Screen next = event.getScreen();
        if (next == null || !(next instanceof RecipeTreeScreen || JeiInternals.isRecipesGui(next))) {
            ResolveState.clear();
        }
    }
}
