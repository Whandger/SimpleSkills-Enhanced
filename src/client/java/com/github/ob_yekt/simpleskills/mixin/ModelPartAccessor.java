package com.github.ob_yekt.simpleskills.mixin;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes a ModelPart's cubes and child map so Crimson Blight crystals root directly onto entity surfaces. */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {
    @Accessor("cubes")
    List<ModelPart.Cube> simpleskills$getCubes();

    @Accessor("children")
    Map<String, ModelPart> simpleskills$getChildren();
}
