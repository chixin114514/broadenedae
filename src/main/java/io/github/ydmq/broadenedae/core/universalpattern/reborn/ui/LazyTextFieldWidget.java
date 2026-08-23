package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class LazyTextFieldWidget extends TextFieldWidget {
    private static final int INVALID_TEXT_COLOR = -2162688;

    private boolean syncingTextField;

    public LazyTextFieldWidget(int x, int y, int width, int height, Supplier<String> textSupplier,
            Consumer<String> textResponder) {
        super(x, y, width, height, textSupplier, textResponder);
    }

    @Override
    public TextFieldWidget setCurrentString(Object value) {
        applyCurrentString(value == null ? "" : value.toString());
        applyTextColor(this.textColor);
        return this;
    }

    @Override
    public TextFieldWidget setBordered(boolean bordered) {
        this.isBordered = bordered;
        ensureTextField();
        if (this.textField != null) {
            this.textField.setBordered(bordered);
            onPositionUpdate();
            onSizeUpdate();
        }
        return this;
    }

    @Override
    public TextFieldWidget setTextColor(int textColor) {
        this.textColor = textColor;
        applyTextColor(textColor);
        return this;
    }

    @Override
    public TextFieldWidget setMaxStringLength(int maxStringLength) {
        this.maxStringLength = maxStringLength;
        ensureTextField();
        if (this.textField != null) {
            this.textField.setMaxLength(maxStringLength);
        }
        return this;
    }

    @Override
    public String getRawCurrentString() {
        ensureTextField();
        return this.textField == null ? getCurrentString() : super.getRawCurrentString();
    }

    @Override
    public void onFocusChanged(Widget lastFocus, Widget focus) {
        ensureTextField();
        if (this.textField != null) {
            super.onFocusChanged(lastFocus, focus);
        }
    }

    @Override
    protected void onPositionUpdate() {
        ensureTextField();
        super.onPositionUpdate();
    }

    @Override
    protected void onSizeUpdate() {
        ensureTextField();
        super.onSizeUpdate();
    }

    @Override
    public void updateScreen() {
        ensureTextField();
        super.updateScreen();
    }

    @Override
    public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        drawBackgroundTexture(graphics, mouseX, mouseY);
        ensureTextField();
        if (this.textField != null) {
            this.textField.render(graphics, mouseX, mouseY, partialTicks);
        }
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        drawOverlay(graphics, mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        ensureTextField();
        return this.textField != null && super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        ensureTextField();
        return this.textField != null && super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        ensureTextField();
        return this.textField != null && super.charTyped(codePoint, modifiers);
    }

    @Override
    protected void onTextChanged(String value) {
        String raw = value == null ? "" : value;
        if (this.syncingTextField) {
            this.currentString = raw;
            return;
        }

        String previous = getCurrentString();
        String validated = this.textValidator == null ? raw : this.textValidator.apply(raw);
        String next = validated == null ? "" : validated;

        if (!Objects.equals(next, previous)) {
            applyTextColor(this.textColor);
            applyCurrentString(next);
            if (this.isClientSideWidget && this.textResponder != null) {
                this.textResponder.accept(next);
            }
            writeClientAction(1, buffer -> buffer.writeUtf(next));
        } else if (!Objects.equals(raw, next)) {
            applyTextColor(INVALID_TEXT_COLOR);
        } else {
            applyTextColor(this.textColor);
        }
    }

    private void ensureTextField() {
        if (this.textField != null || !isRemote()) {
            return;
        }

        var font = Minecraft.getInstance().font;
        var position = getPosition();
        var size = getSize();
        this.textField = new EditBox(font, position.x, position.y, size.width, size.height,
                Component.literal("text field"));
        this.textField.setBordered(this.isBordered);
        this.textField.setMaxLength(this.maxStringLength);
        this.textField.setResponder(this::onTextChanged);
        this.syncingTextField = true;
        this.textField.setValue(getCurrentString());
        this.syncingTextField = false;
        this.textField.setFocused(isFocus());
        this.textField.setTextColor(this.textColor);
        super.onPositionUpdate();
        super.onSizeUpdate();
    }

    private void applyCurrentString(String value) {
        String next = value == null ? "" : value;
        this.currentString = next;
        ensureTextField();
        if (this.textField != null && !Objects.equals(this.textField.getValue(), next)) {
            this.syncingTextField = true;
            try {
                this.textField.setValue(next);
            } finally {
                this.syncingTextField = false;
            }
        }
    }

    private void applyTextColor(int color) {
        ensureTextField();
        if (this.textField != null) {
            this.textField.setTextColor(color);
        }
    }
}
