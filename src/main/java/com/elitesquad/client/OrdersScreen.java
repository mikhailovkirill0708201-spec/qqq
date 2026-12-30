package com.elitesquad.client;

import com.elitesquad.net.Packets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public class OrdersScreen extends Screen {
    private static final String[] NAMES = {"Рыцарь-телохранитель", "Лучник-разведчик", "Шахтёр-добытчик"};
    private static final String[] LABELS = {"Следовать за мной", "Охранять точку", "Забрать добычу", "Распустить бойца"};
    private final Packets.OrdersMenu data;

    public OrdersScreen(Packets.OrdersMenu data) {
        super(Text.literal("Приказы"));
        this.data = data;
    }

    @Override
    protected void init() {
        for (int i = 0; i < LABELS.length; i++) {
            final int action = i;
            addDrawableChild(ButtonWidget.builder(Text.literal(LABELS[i]), b -> {
                ClientPlayNetworking.send(new Packets.Order(data.entityId(), action));
                close();
            }).dimensions(width / 2 - 75, height / 2 - 34 + i * 23, 150, 20).build());
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0x70000000);
        context.fill(width / 2 - 86, height / 2 - 72, width / 2 + 86, height / 2 + 64, 0xFFC9A04A);
        context.fill(width / 2 - 85, height / 2 - 71, width / 2 + 85, height / 2 + 63, 0xF0181820);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(NAMES[data.role()]),
                width / 2, height / 2 - 64, 0xFFFFD56A);
        String stats = "Ур. " + data.level() + " · " + (data.role() == 2 ? "руда: " : "враги: ")
                + data.progress() + " · груз: " + data.items();
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(stats),
                width / 2, height / 2 - 50, 0xFFBBBBBB);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
