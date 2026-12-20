package dev.pretzel.jeitree.plugin;

import dev.pretzel.jeitree.JeiTreeMod;
import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.gui.ModernButtons;
import dev.pretzel.jeitree.gui.RecipeTreeScreen;
import dev.pretzel.jeitree.jei.JeiCompat;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public class JeiTreePlugin implements IModPlugin {
    private static final ResourceLocation UID = new ResourceLocation(JeiTreeMod.MOD_ID, "plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // Shows JEI's ingredient list and bookmarks beside the tree.
        registration.addGuiScreenHandler(RecipeTreeScreen.class, RecipeTreeScreen::guiProperties);
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        // JEI 10.61+: buttons through JEI's API. Older JEI: RecipesGuiButtons draws them.
        if (JeiCompat.BUTTON_API) ModernButtons.register(registration);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        JeiCompat.logOnce();
        TreeManager.onRuntime(runtime);
    }
}
