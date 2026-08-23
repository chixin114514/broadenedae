package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.api.item.GTBucketItem;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public record WildcardPatternTag(Kind kind, @Nullable TagPrefix itemPrefix, @Nullable FluidStorageKey fluidKey,
        @Nullable ResourceLocation exactId) {
    private static final Field GT_BUCKET_MATERIAL_FIELD = findGtBucketMaterialField();

    public static final TagPrefix ITEM_NULL = new TagPrefix("null");
    public static final WildcardPatternTag EMPTY = new WildcardPatternTag(Kind.ITEM_PREFIX, ITEM_NULL, null, null);

    public static WildcardPatternTag item(@Nullable TagPrefix prefix) {
        return new WildcardPatternTag(Kind.ITEM_PREFIX, prefix == null ? ITEM_NULL : prefix, null, null);
    }

    public static WildcardPatternTag exactItem(@Nullable Item item) {
        return item == null ? EMPTY
                : new WildcardPatternTag(Kind.ITEM_EXACT, null, null, BuiltInRegistries.ITEM.getKey(item));
    }

    public static WildcardPatternTag itemTag(@Nullable Item item) {
        return item == null ? EMPTY
                : new WildcardPatternTag(Kind.ITEM_TAG, null, null, BuiltInRegistries.ITEM.getKey(item));
    }

    public static WildcardPatternTag fluid(@Nullable FluidStorageKey key) {
        return new WildcardPatternTag(Kind.FLUID_KEY, null, key == null ? FluidStorageKeys.LIQUID : key, null);
    }

    public static WildcardPatternTag exactFluid(@Nullable Fluid fluid) {
        return fluid == null ? fluid(FluidStorageKeys.LIQUID)
                : new WildcardPatternTag(Kind.FLUID_EXACT, null, null, BuiltInRegistries.FLUID.getKey(fluid));
    }

    public boolean dependsOnMaterial() {
        return this.kind == Kind.ITEM_PREFIX || this.kind == Kind.FLUID_KEY;
    }

    public boolean dependsOnRecipe() {
        return this.kind == Kind.ITEM_TAG;
    }

    public String displayName() {
        return switch (this.kind) {
            case ITEM_PREFIX -> this.itemPrefix == null || this.itemPrefix == ITEM_NULL
                    ? WildcardTexts.tr("wildcard_pattern_reborn.ui.tag_empty")
                    : this.itemPrefix.name;
            case ITEM_TAG, ITEM_EXACT -> resolveExactItem() == null
                    ? WildcardTexts.tr("wildcard_pattern_reborn.ui.tag_empty")
                    : resolveExactItem().getDefaultInstance().getHoverName().getString();
            case FLUID_KEY -> this.fluidKey == null || this.fluidKey == FluidStorageKeys.LIQUID
                    ? WildcardTexts.tr("wildcard_pattern_reborn.ui.fluid_default")
                    : this.fluidKey.getResourceLocation().getPath();
            case FLUID_EXACT -> resolveExactFluid() == null
                    ? WildcardTexts.tr("wildcard_pattern_reborn.ui.fluid_default")
                    : new FluidStack(resolveExactFluid(), 1).getDisplayName().getString();
        };
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", this.kind.id);
        if (this.kind == Kind.ITEM_PREFIX && this.itemPrefix != null) {
            tag.putString("item_prefix", this.itemPrefix.name);
        } else if (this.kind == Kind.FLUID_KEY && this.fluidKey != null) {
            tag.putString("fluid_key", this.fluidKey.getResourceLocation().toString());
        } else if (this.exactId != null) {
            tag.putString("exact_id", this.exactId.toString());
        }
        return tag;
    }

    public static WildcardPatternTag fromTag(CompoundTag tag) {
        Kind kind = Kind.fromId(tag.getString("kind"));
        return switch (kind) {
            case ITEM_PREFIX -> item(TagPrefix.get(tag.getString("item_prefix")));
            case ITEM_TAG -> {
                ResourceLocation id = ResourceLocation.tryParse(tag.getString("exact_id"));
                yield id == null ? EMPTY : new WildcardPatternTag(Kind.ITEM_TAG, null, null, id);
            }
            case ITEM_EXACT -> {
                ResourceLocation id = ResourceLocation.tryParse(tag.getString("exact_id"));
                yield id == null ? EMPTY : new WildcardPatternTag(Kind.ITEM_EXACT, null, null, id);
            }
            case FLUID_EXACT -> {
                ResourceLocation id = ResourceLocation.tryParse(tag.getString("exact_id"));
                yield id == null ? fluid(FluidStorageKeys.LIQUID)
                        : new WildcardPatternTag(Kind.FLUID_EXACT, null, null, id);
            }
            case FLUID_KEY -> {
                String fluidKeyId = tag.getString("fluid_key");
                if (fluidKeyId.isEmpty()) {
                    yield fluid(FluidStorageKeys.LIQUID);
                }
                yield fluid(FluidStorageKey.getByName(new ResourceLocation(fluidKeyId)));
            }
        };
    }

    public @Nullable GenericStack toGenericStack(Material material, long amount) {
        return switch (this.kind) {
            case ITEM_PREFIX -> {
                if (this.itemPrefix == null || this.itemPrefix == ITEM_NULL) {
                    yield null;
                }
                ItemStack itemStack = ChemicalHelper.get(this.itemPrefix, material, (int) amount);
                yield itemStack.isEmpty() ? null : GenericStack.fromItemStack(itemStack);
            }
            case ITEM_TAG, ITEM_EXACT -> {
                Item item = resolveExactItem();
                if (item == null) {
                    yield null;
                }
                ItemStack stack = new ItemStack(item, (int) Math.min(Integer.MAX_VALUE, amount));
                yield stack.isEmpty() ? null : GenericStack.fromItemStack(stack);
            }
            case FLUID_KEY -> {
                Fluid fluid = resolveFluid(material, this.fluidKey);
                yield fluid == null ? null
                        : GenericStack.fromFluidStack(new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, amount)));
            }
            case FLUID_EXACT -> {
                Fluid fluid = resolveExactFluid();
                yield fluid == null ? null
                        : GenericStack.fromFluidStack(new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, amount)));
            }
        };
    }

    public ItemStack createExample(Material material) {
        return switch (this.kind) {
            case ITEM_PREFIX -> {
                if (this.itemPrefix == null || this.itemPrefix == ITEM_NULL) {
                    yield ItemStack.EMPTY;
                }
                yield ChemicalHelper.get(this.itemPrefix, material);
            }
            case ITEM_TAG, ITEM_EXACT -> {
                Item item = resolveExactItem();
                yield item == null ? ItemStack.EMPTY : new ItemStack(item);
            }
            case FLUID_KEY -> {
                Fluid fluid = resolveFluid(material, this.fluidKey);
                yield fluid == null ? ItemStack.EMPTY : new ItemStack(fluid.getBucket());
            }
            case FLUID_EXACT -> {
                Fluid fluid = resolveExactFluid();
                yield fluid == null ? ItemStack.EMPTY : new ItemStack(fluid.getBucket());
            }
        };
    }

    public static WildcardPatternTag fromItem(Item item) {
        if (item instanceof BucketItem bucketItem) {
            if (bucketItem instanceof GTBucketItem gtBucketItem) {
                Material material = getGtBucketMaterial(gtBucketItem);
                if (material != null) {
                    for (FluidStorageKey key : FluidStorageKey.allKeys()) {
                        if (resolveFluid(material, key) == bucketItem.getFluid()) {
                            return fluid(key);
                        }
                    }
                }
            }
            return exactFluid(bucketItem.getFluid());
        }

        TagPrefix prefix = ChemicalHelper.getPrefix(item);
        return prefix == null ? itemTag(item) : item(prefix);
    }

    public boolean matchesRecipeItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        return switch (this.kind) {
            case ITEM_PREFIX -> {
                if (this.itemPrefix == null || this.itemPrefix == ITEM_NULL) {
                    yield false;
                }
                TagPrefix prefix = ChemicalHelper.getPrefix(stack.getItem());
                yield prefix != null && prefix == this.itemPrefix;
            }
            case ITEM_TAG -> {
                Item item = resolveExactItem();
                if (item == null) {
                    yield false;
                }
                if (stack.is(item)) {
                    yield true;
                }
                List<TagKey<Item>> sampleTags = item.getDefaultInstance().getTags().toList();
                if (sampleTags.isEmpty()) {
                    yield false;
                }
                yield stack.getTags().anyMatch(sampleTags::contains);
            }
            case ITEM_EXACT -> {
                Item item = resolveExactItem();
                yield item != null && stack.is(item);
            }
            case FLUID_KEY, FLUID_EXACT -> false;
        };
    }

    public ItemStack pickRecipeRepresentative(ItemStack[] candidates) {
        if (candidates == null || candidates.length == 0) {
            return ItemStack.EMPTY;
        }

        Item sampleItem = resolveExactItem();
        if (sampleItem != null) {
            for (ItemStack candidate : candidates) {
                if (!candidate.isEmpty() && candidate.is(sampleItem)) {
                    return candidate.copyWithCount(1);
                }
            }
        }

        int bestScore = -1;
        ItemStack best = ItemStack.EMPTY;
        List<TagKey<Item>> sampleTags = sampleItem == null ? List.of() : sampleItem.getDefaultInstance().getTags().toList();
        for (ItemStack candidate : candidates) {
            if (candidate == null || candidate.isEmpty() || !matchesRecipeItem(candidate)) {
                continue;
            }
            if (sampleTags.isEmpty()) {
                return candidate.copyWithCount(1);
            }
            int score = (int) candidate.getTags().filter(sampleTags::contains).count();
            if (score > bestScore) {
                bestScore = score;
                best = candidate.copyWithCount(1);
            }
        }
        return best;
    }

    public static @Nullable Fluid resolveFluid(Material material, @Nullable FluidStorageKey key) {
        try {
            return material.getProperty(PropertyKey.FLUID).getStorage().get(key == null ? FluidStorageKeys.LIQUID : key);
        } catch (Exception ignored) {
            return null;
        }
    }

    private @Nullable Item resolveExactItem() {
        if (this.exactId == null) {
            return null;
        }
        return BuiltInRegistries.ITEM.get(this.exactId);
    }

    private @Nullable Fluid resolveExactFluid() {
        if (this.exactId == null) {
            return null;
        }
        return BuiltInRegistries.FLUID.get(this.exactId);
    }

    private static @Nullable Material getGtBucketMaterial(GTBucketItem bucketItem) {
        if (GT_BUCKET_MATERIAL_FIELD == null) {
            return null;
        }
        try {
            Object raw = GT_BUCKET_MATERIAL_FIELD.get(bucketItem);
            return raw instanceof Material material ? material : null;
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }

    private static @Nullable Field findGtBucketMaterialField() {
        try {
            Field field = GTBucketItem.class.getDeclaredField("material");
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException ignored) {
            return null;
        }
    }

    public enum Kind {
        ITEM_PREFIX("item"),
        ITEM_TAG("item_tag"),
        ITEM_EXACT("item_exact"),
        FLUID_KEY("fluid"),
        FLUID_EXACT("fluid_exact");

        private final String id;

        Kind(String id) {
            this.id = id;
        }

        public static Kind fromId(String id) {
            if (ITEM_TAG.id.equals(id)) {
                return ITEM_TAG;
            }
            if (ITEM_EXACT.id.equals(id)) {
                return ITEM_EXACT;
            }
            if (FLUID_EXACT.id.equals(id)) {
                return FLUID_EXACT;
            }
            if (FLUID_KEY.id.equals(id)) {
                return FLUID_KEY;
            }
            return ITEM_PREFIX;
        }
    }
}
