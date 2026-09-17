package io.github.ydmq.broadenedae.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;
import io.github.ydmq.broadenedae.core.primaryoutput.PrimaryOutputMode;
import io.github.ydmq.broadenedae.core.terminalpin.TerminalPinScope;

public final class BroadenedAeConfigScreen extends Screen {
    private final Screen parent;
    private PrimaryOutputMode mode;
    private boolean ae2AllPrimaryEnabled;
    private boolean ae2StableChanceEnabled;
    private boolean universalPatternEnabled;
    private boolean unlimitedCraftOrdersEnabled;
    private boolean terminalPinEnabled;
    private TerminalPinScope pinScope;
    private Button modeButton;
    private Button pinScopeButton;

    public BroadenedAeConfigScreen(Screen parent) {
        super(tr("config.title"));
        this.parent = parent;
        this.mode = BroadenedAeConfig.mode();
        this.ae2AllPrimaryEnabled = BroadenedAeConfig.ae2AllPrimaryEnabled();
        this.ae2StableChanceEnabled = BroadenedAeConfig.ae2StableChanceEnabled();
        this.universalPatternEnabled = BroadenedAeConfig.universalPatternEnabled();
        this.unlimitedCraftOrdersEnabled = BroadenedAeConfig.unlimitedCraftOrdersEnabled();
        this.terminalPinEnabled = BroadenedAeConfig.terminalPinEnabled();
        this.pinScope = BroadenedAeConfig.terminalPinScope();
    }

    @Override
    protected void init() {
        super.init();
        int centerX = this.width / 2;
        int startY = this.height / 2 - 56;

        this.addRenderableWidget(Button.builder(ae2AllPrimaryButtonText(), button -> {
            this.ae2AllPrimaryEnabled = !this.ae2AllPrimaryEnabled;
            button.setMessage(ae2AllPrimaryButtonText());
            this.updateModeButtonState();
        }).bounds(centerX - 90, startY, 180, 20).build());

        this.addRenderableWidget(Button.builder(ae2StableChanceButtonText(), button -> {
            this.ae2StableChanceEnabled = !this.ae2StableChanceEnabled;
            button.setMessage(ae2StableChanceButtonText());
        }).bounds(centerX - 90, startY + 22, 180, 20).build());

        this.addRenderableWidget(Button.builder(universalPatternButtonText(), button -> {
            this.universalPatternEnabled = !this.universalPatternEnabled;
            button.setMessage(universalPatternButtonText());
        }).bounds(centerX - 90, startY + 44, 180, 20).build());

        this.addRenderableWidget(Button.builder(unlimitedCraftOrdersButtonText(), button -> {
            this.unlimitedCraftOrdersEnabled = !this.unlimitedCraftOrdersEnabled;
            button.setMessage(unlimitedCraftOrdersButtonText());
        }).bounds(centerX - 90, startY + 66, 180, 20).build());

        this.addRenderableWidget(Button.builder(terminalPinButtonText(), button -> {
            this.terminalPinEnabled = !this.terminalPinEnabled;
            button.setMessage(terminalPinButtonText());
            this.updatePinScopeButtonState();
        }).bounds(centerX - 90, startY + 88, 180, 20).build());

        this.modeButton = this.addRenderableWidget(Button.builder(modeButtonText(), button -> {
            this.mode = this.mode == PrimaryOutputMode.ALL_OUTPUTS_PRIMARY
                    ? PrimaryOutputMode.SELECTABLE_OUTPUTS_PRIMARY
                    : PrimaryOutputMode.ALL_OUTPUTS_PRIMARY;
            button.setMessage(modeButtonText());
        }).bounds(centerX - 90, startY + 122, 180, 20).build());
        this.updateModeButtonState();

        this.pinScopeButton = this.addRenderableWidget(Button.builder(pinScopeButtonText(), button -> {
            this.pinScope = this.pinScope == TerminalPinScope.GLOBAL
                    ? TerminalPinScope.PER_WORLD
                    : TerminalPinScope.GLOBAL;
            button.setMessage(pinScopeButtonText());
        }).bounds(centerX - 90, startY + 146, 180, 20).build());
        this.updatePinScopeButtonState();

        this.addRenderableWidget(Button.builder(tr("config.save"), button -> {
            BroadenedAeConfig.setAe2AllPrimaryEnabled(this.ae2AllPrimaryEnabled);
            BroadenedAeConfig.setAe2StableChanceEnabled(this.ae2StableChanceEnabled);
            BroadenedAeConfig.setUniversalPatternEnabled(this.universalPatternEnabled);
            BroadenedAeConfig.setUnlimitedCraftOrdersEnabled(this.unlimitedCraftOrdersEnabled);
            BroadenedAeConfig.setTerminalPinEnabled(this.terminalPinEnabled);
            BroadenedAeConfig.setTerminalPinScope(this.pinScope);
            BroadenedAeConfig.setMode(this.mode);
            BroadenedAeConfig.save();
            this.onClose();
        }).bounds(centerX - 102, startY + 170, 96, 20).build());

        this.addRenderableWidget(Button.builder(tr("config.cancel"), button -> this.onClose())
                .bounds(centerX + 6, startY + 170, 96, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        int centerX = this.width / 2;
        int startY = this.height / 2 - 56;
        guiGraphics.drawCenteredString(this.font, this.title, centerX, 28, 0xFFFFFF);
        guiGraphics.drawCenteredString(this.font, tr("config.summary.main"), centerX, 44, 0xE6E6E6);
        guiGraphics.drawCenteredString(this.font, tr("config.summary.primary"), centerX, 56, 0xBFC7D2);
        guiGraphics.drawCenteredString(this.font, tr("config.summary.stable"), centerX, 68, 0xBFC7D2);
        guiGraphics.drawCenteredString(this.font, tr("config.summary.universal"), centerX, 80, 0xBFC7D2);
        guiGraphics.drawCenteredString(this.font, tr("config.summary.unlimited"), centerX, 92, 0xBFC7D2);
        guiGraphics.drawCenteredString(this.font, tr("config.summary.pin"), centerX, 104, 0xBFC7D2);
        guiGraphics.drawCenteredString(this.font, tr("config.section.features"), centerX, startY - 12, 0xE0E0E0);
        guiGraphics.drawCenteredString(this.font, tr("config.section.mode"), centerX, startY + 112,
                this.ae2AllPrimaryEnabled ? 0xE0E0E0 : 0x808080);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private void updateModeButtonState() {
        if (this.modeButton != null) {
            this.modeButton.active = this.ae2AllPrimaryEnabled;
            this.modeButton.setMessage(modeButtonText());
        }
    }

    private void updatePinScopeButtonState() {
        if (this.pinScopeButton != null) {
            this.pinScopeButton.active = this.terminalPinEnabled;
            this.pinScopeButton.setMessage(pinScopeButtonText());
        }
    }

    private Component ae2AllPrimaryButtonText() {
        return toggleText(tr("config.feature.primary"), this.ae2AllPrimaryEnabled);
    }

    private Component ae2StableChanceButtonText() {
        return toggleText(tr("config.feature.stable"), this.ae2StableChanceEnabled);
    }

    private Component universalPatternButtonText() {
        return toggleText(tr("config.feature.universal"), this.universalPatternEnabled);
    }

    private Component unlimitedCraftOrdersButtonText() {
        return toggleText(tr("config.feature.unlimited"), this.unlimitedCraftOrdersEnabled);
    }

    private Component terminalPinButtonText() {
        return toggleText(tr("config.feature.pin"), this.terminalPinEnabled);
    }

    private Component pinScopeButtonText() {
        return Component.empty().append(tr("config.pin_scope.label")).append("：")
                .append(tr(this.pinScope == TerminalPinScope.GLOBAL
                        ? "config.pin_scope.global"
                        : "config.pin_scope.perworld"));
    }

    private Component modeButtonText() {
        if (!this.ae2AllPrimaryEnabled) {
            return tr("config.mode.label");
        }
        return Component.literal(this.mode.displayName());
    }

    private static Component toggleText(Component label, boolean enabled) {
        return Component.empty().append(label).append("：").append(enabled ? tr("config.on") : tr("config.off"));
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("broadenedae." + key, args);
    }
}
