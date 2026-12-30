package com.elitesquad.client;

import com.elitesquad.net.Packets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

public class SummonScreen extends Screen {
    private static final String[] NAMES = {"Рыцарь", "Лучник", "Шахтёр"};
    private static final String[][] INFO = {
            {"Телохранитель", "меч и щит", "ближний бой"},
            {"Разведчик", "лук, дистанция", "криперы, скелеты"},
            {"Добытчик", "кирка", "руда в 10 блоках"}};
    private static final Item[] ICONS = {Items.IRON_SWORD, Items.BOW, Items.IRON_PICKAXE};
    private static final int[] COLORS = {0xFFE05555, 0xFF55C46A, 0xFF4FB6E8};
    private static final int CARD_H = 112;

    private final int count;

    public SummonScreen(int count) {
        super(Text.literal("Элитный отряд"));
        this.count = count;
    }

    private int cardW() {
        return Math.min(110, (width - 32) / 3);
    }

    private int cardX(int i) {
        return width / 2 - (cardW() * 3 + 12) / 2 + i * (cardW() + 6);
    }

    @Override
    protected void init() {
        for (int i = 0; i < 3; i++) {
            final int role = i;
            ButtonWidget button = ButtonWidget.builder(Text.literal("Призвать"), b -> {
                ClientPlayNetworking.send(new Packets.Summon(role));
                close();
            }).dimensions(cardX(i) + 6, height / 2 + CARD_H / 2 - 26, cardW() - 12, 20).build();
            button.active = count < 3;
            addDrawableChild(button);
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xB0000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int top = height / 2 - CARD_H / 2;
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top - 28, 0xFFFFD56A);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("Бойцов: " + count + " / 3"),
                width / 2, top - 15, 0xFFBBBBBB);
        for (int i = 0; i < 3; i++) {
            int x = cardX(i), w = cardW();
            context.fill(x - 1, top - 1, x + w + 1, top + CARD_H + 1, COLORS[i]);
            context.fill(x, top, x + w, top + CARD_H, 0xF0181820);
            context.drawItem(new ItemStack(ICONS[i]), x + w / 2 - 8, top + 8);
            context.drawCenteredTextWithShadow(textRenderer, Text.literal(NAMES[i]), x + w / 2, top + 30, COLORS[i]);
            for (int line = 0; line < 3; line++) {
                context.drawCenteredTextWithShadow(textRenderer, Text.literal(INFO[i][line]),
                        x + w / 2, top + 45 + line * 11, 0xFFCCCCCC);
            }
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
