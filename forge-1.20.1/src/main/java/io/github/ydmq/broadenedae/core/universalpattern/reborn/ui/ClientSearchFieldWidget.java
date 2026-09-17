package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import org.lwjgl.glfw.GLFW;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

final class ClientSearchFieldWidget extends Widget {
    private final Consumer<String> responder;
    private EditBox editBox;
    private String currentValue;
    private int maxLength;

    ClientSearchFieldWidget(int x, int y, int width, int height, String initialValue, Consumer<String> responder) {
        super(x, y, width, height);
        this.currentValue = initialValue == null ? "" : initialValue;
        this.responder = responder;
        this.maxLength = Integer.MAX_VALUE;
        setClientSideWidget();
    }

    ClientSearchFieldWidget setCurrentValue(String value) {
        String next = value == null ? "" : value;
        this.currentValue = next;
        if (this.editBox != null && !Objects.equals(this.editBox.getValue(), next)) {
            this.editBox.setValue(next);
        }
        return this;
    }

    ClientSearchFieldWidget setMaxLength(int maxLength) {
        this.maxLength = Math.max(1, maxLength);
        if (this.editBox != null) {
            this.editBox.setMaxLength(this.maxLength);
        }
        return this;
    }

    @Override
    public Widget setBackground(IGuiTexture... backgroundTexture) {
        super.setBackground(backgroundTexture);
        return this;
    }

    @Override
    protected void onPositionUpdate() {
        super.onPositionUpdate();
        if (this.editBox != null) {
            this.editBox.setX(getPosition().x);
            this.editBox.setY(getPosition().y);
        }
    }

    @Override
    protected void onSizeUpdate() {
        super.onSizeUpdate();
        if (this.editBox != null) {
            this.editBox.setWidth(getSize().width);
            this.editBox.setHeight(getSize().height);
        }
    }

    @Override
    public void onFocusChanged(Widget lastFocus, Widget focus) {
        ensureEditBox();
        if (this.editBox != null) {
            this.editBox.setFocused(isFocus());
        }
    }

    @Override
    public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
        ensureEditBox();
        if (this.editBox != null) {
            this.editBox.render(graphics, mouseX, mouseY, partialTicks);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        ensureEditBox();
        if (this.editBox == null) {
            return false;
        }
        boolean hovered = isMouseOverElement(mouseX, mouseY);
        setFocus(hovered);
        this.editBox.setFocused(hovered);
        if (hovered && button == 1) {
            setCurrentValue("");
            this.editBox.setValue("");
            return true;
        }
        return this.editBox.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        ensureEditBox();
        if (this.editBox == null) {
            return false;
        }
        boolean handled = this.editBox.keyPressed(keyCode, scanCode, modifiers);
        if (handled) {
            return true;
        }
        return this.editBox.isFocused() && keyCode != GLFW.GLFW_KEY_ESCAPE;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        ensureEditBox();
        return this.editBox != null && this.editBox.charTyped(codePoint, modifiers);
    }

    private void ensureEditBox() {
        if (this.editBox != null || !isRemote()) {
            return;
        }
        var font = Minecraft.getInstance().font;
        var position = getPosition();
        var size = getSize();
        this.editBox = new EditBox(font, position.x, position.y, size.width, size.height, Component.literal("search"));
        this.editBox.setBordered(true);
        this.editBox.setMaxLength(this.maxLength);
        this.editBox.setResponder(this::handleValueChanged);
        this.editBox.setValue(this.currentValue);
    }

    private void handleValueChanged(String value) {
        String next = value == null ? "" : value;
        if (Objects.equals(this.currentValue, next)) {
            return;
        }
        this.currentValue = next;
        this.responder.accept(next);
    }
}
