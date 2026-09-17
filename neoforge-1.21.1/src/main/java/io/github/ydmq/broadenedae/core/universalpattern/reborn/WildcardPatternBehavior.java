package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.item.component.IItemUIFactory;
import com.lowdragmc.lowdraglib.gui.factory.HeldItemUIFactory;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import io.github.ydmq.broadenedae.content.BroadenedAeItems;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.WildcardCombinedIOFancyConfigurator;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.WildcardPreparedSnapshotManager;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.WildcardRecipeBlacklistFancyConfigurator;
import java.util.Comparator;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class WildcardPatternBehavior implements IItemUIFactory, IFancyUIProvider {
    private static final int UI_WIDTH = 372;
    private static final int UI_HEIGHT = 206;

    private enum ActiveConfigPage {
        COMBINED,
        RECIPE_BLACKLIST
    }

    private InteractionHand hand = InteractionHand.MAIN_HAND;
    private Player player;
    private WildcardPatternLogic logic;
    private WildcardCombinedIOFancyConfigurator combinedPage;
    private WildcardRecipeBlacklistFancyConfigurator recipeBlacklistPage;
    private WildcardPreparedSnapshotManager preparedSnapshots;
    private HeldItemUIFactory.HeldItemHolder heldItemHolder;
    private ActiveConfigPage activeConfigPage = ActiveConfigPage.COMBINED;

    private final WildcardPatternMode fixedMode;

    public WildcardPatternBehavior(WildcardPatternMode fixedMode) {
        this.fixedMode = fixedMode == null ? WildcardPatternMode.PROCESSING : fixedMode;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(ItemStack itemStack, Level level, Player player,
            InteractionHand usedHand) {
        this.hand = usedHand;
        this.player = player;
        this.logic = WildcardPatternLogic.on(player.getItemInHand(usedHand).copy());
        this.combinedPage = null;
        this.recipeBlacklistPage = null;
        this.preparedSnapshots = null;
        this.heldItemHolder = null;
        this.activeConfigPage = ActiveConfigPage.COMBINED;
        return IItemUIFactory.super.use(itemStack, level, player, usedHand);
    }

    @Override
    public Component getTitle() {
        return Component.translatable("wildcard_pattern_reborn.ui.config");
    }

    @Override
    public IGuiTexture getTabIcon() {
        return new ItemStackTexture(this.fixedMode == WildcardPatternMode.CRAFTING
                ? BroadenedAeItems.UNIVERSAL_PATTERN_CRAFTING.get()
                : BroadenedAeItems.UNIVERSAL_PATTERN.get());
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget fancyWidget) {
        return activeCombinedPage().createMainPage(fancyWidget);
    }

    @Override
    public void attachSideTabs(TabsWidget tabsWidget) {
        tabsWidget.setMainTab(this);
        tabsWidget.attachSubTab(activeRecipeBlacklistPage());
    }

    @Override
    public ModularUI createUI(HeldItemUIFactory.HeldItemHolder heldItemHolder, Player player) {
        return new WildcardPatternBehavior(this.fixedMode).createSessionUI(heldItemHolder, player);
    }

    private ModularUI createSessionUI(HeldItemUIFactory.HeldItemHolder heldItemHolder, Player player) {
        this.player = player;
        this.hand = heldItemHolder.getHand();
        this.heldItemHolder = heldItemHolder;
        this.logic = WildcardPatternLogic.on(heldItemHolder.getHeld().copy());
        this.combinedPage = null;
        this.recipeBlacklistPage = null;
        this.activeConfigPage = ActiveConfigPage.COMBINED;
        if (player.level() != null) {
            this.preparedSnapshots = new WildcardPreparedSnapshotManager(player.level());
            this.preparedSnapshots.resetSession();
            this.preparedSnapshots.prepare(heldItemHolder.getHeld());
        }
        FancyMachineUIWidget fancyWidget = new FancyMachineUIWidget(this, UI_WIDTH, UI_HEIGHT);
        fancyWidget.getSideTabsWidget().setVisible(false);
        fancyWidget.getSideTabsWidget().setActive(false);

        ModularUI ui = new ModularUI(UI_WIDTH, UI_HEIGHT, heldItemHolder, player)
                .widget(fancyWidget);
        if (player.level() == null || !player.level().isClientSide()) {
            ui.registerCloseListener(this::flushActivePage);
        }

        ui.widget(new Widget(0, 0, 0, 0) {
            private boolean locked;

            @Override
            public void updateScreen() {
                super.updateScreen();
                if (!this.locked) {
                    this.locked = lockHeldInventorySlot(ui, heldItemHolder, player);
                }
            }
        });
        return ui;
    }

    private Player activePlayer() {
        return this.player;
    }

    private WildcardPatternLogic activeLogic() {
        if (this.logic == null) {
            this.logic = WildcardPatternLogic.on(activePlayer().getItemInHand(this.hand).copy());
        }
        return this.logic;
    }

    private WildcardCombinedIOFancyConfigurator activeCombinedPage() {
        if (this.combinedPage == null) {
            Consumer<ItemStack> onSave = this::saveHeldStack;
            this.combinedPage = new WildcardCombinedIOFancyConfigurator(this::activeLogic, onSave,
                    this::activeRecipeBlacklistPage, activePreparedSnapshots(), this::markCombinedPageActive);
        }
        return this.combinedPage;
    }

    private WildcardRecipeBlacklistFancyConfigurator activeRecipeBlacklistPage() {
        if (this.recipeBlacklistPage == null) {
            Consumer<ItemStack> onSave = this::saveHeldStack;
            this.recipeBlacklistPage = new WildcardRecipeBlacklistFancyConfigurator(this::activeLogic, () -> this,
                    onSave, activePreparedSnapshots(), this::markRecipeBlacklistPageActive);
        }
        return this.recipeBlacklistPage;
    }

    private void saveHeldStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        ItemStack saved = stack.copy();
        this.logic = WildcardPatternLogic.on(saved.copy());

        Player activePlayer = activePlayer();
        if (activePlayer == null || activePlayer.level().isClientSide()) {
            return;
        }

        ItemStack target = saved;
        HeldItemUIFactory.HeldItemHolder holder = this.heldItemHolder;
        if (holder != null && !holder.getHeld().isEmpty() && holder.getHeld().getItem() == saved.getItem()) {
            ItemStack held = holder.getHeld();
            ItemStackData.write(held, ItemStackData.readOrNull(saved));
            held.setCount(saved.getCount());
            target = held;
        }

        activePlayer.setItemInHand(this.hand, target);
        activePlayer.getInventory().setChanged();
    }

    private void markCombinedPageActive() {
        this.activeConfigPage = ActiveConfigPage.COMBINED;
    }

    private void markRecipeBlacklistPageActive() {
        this.activeConfigPage = ActiveConfigPage.RECIPE_BLACKLIST;
    }

    private void flushActivePage() {
        if (this.activeConfigPage == ActiveConfigPage.RECIPE_BLACKLIST) {
            if (this.recipeBlacklistPage != null) {
                this.recipeBlacklistPage.flushPendingChanges();
            }
            return;
        }
        if (this.combinedPage != null) {
            this.combinedPage.flushPendingChanges();
        }
    }

    private WildcardPreparedSnapshotManager activePreparedSnapshots() {
        if (this.preparedSnapshots == null) {
            this.preparedSnapshots = new WildcardPreparedSnapshotManager(activePlayer().level());
        }
        return this.preparedSnapshots;
    }

    private boolean lockHeldInventorySlot(ModularUI ui, HeldItemUIFactory.HeldItemHolder heldItemHolder, Player player) {
        if (heldItemHolder.getHand() == InteractionHand.MAIN_HAND) {
            int selected = player.getInventory().selected;
            var hotbarSlot = ui.getFlatVisibleWidgetCollection().stream()
                    .filter(SlotWidget.class::isInstance)
                    .map(SlotWidget.class::cast)
                    .filter(widget -> widget.isPlayerHotBar)
                    .filter(widget -> widget.getHandler() != null)
                    .filter(widget -> widget.getHandler().getSlotIndex() == selected)
                    .min(Comparator.comparingInt(SlotWidget::getSelfPositionX));
            if (hotbarSlot.isPresent()) {
                lockSlot(hotbarSlot.get());
                return true;
            }
        }

        ItemStack held = heldItemHolder.getHeld();
        for (var widget : ui.getFlatVisibleWidgetCollection()) {
            if (!(widget instanceof SlotWidget slotWidget) || slotWidget.getHandler() == null) {
                continue;
            }
            if (ItemStack.isSameItemSameComponents(slotWidget.getHandler().getItem(), held)) {
                lockSlot(slotWidget);
                return true;
            }
        }
        return false;
    }

    private void lockSlot(SlotWidget slotWidget) {
        slotWidget.setActive(false);
        slotWidget.setCanTakeItems(false);
        slotWidget.setCanPutItems(false);
        slotWidget.setDrawHoverOverlay(false);
        slotWidget.setDrawHoverTips(false);
        slotWidget.setHoverTooltips(Component.translatable("wildcard_pattern_reborn.ui.editing_self"));
    }
}
