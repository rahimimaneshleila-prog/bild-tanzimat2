package ir.sazeh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = SazehMod.ID, value = Dist.CLIENT)
public class EventClient {
    static final String[] TYPES = {"جایزه‌های زمانی", "گردونه شانس", "باران جایزه", "مسابقه ماین", "مسابقه شکار"};
    static CompoundTag last = new CompoundTag();
    static long received;
    static String title = "", minutes = "30";
    static int type;

    static void view(CompoundTag t) {
        last = t;
        received = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        switch (t.getString("screen")) {
            case "admin" -> mc.setScreen(new Admin());
            case "menu" -> {
                if (mc.screen instanceof Rewards r) r.update(t.getInt("won"));
                else { Rewards r = new Rewards(); mc.setScreen(r); r.update(t.getInt("won")); }
            }
            default -> { }
        }
    }

    static List<ItemStack> prizes() {
        ListTag list = last.getList("prizes", Tag.TAG_COMPOUND);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) out.add(ItemStack.of(list.getCompound(i)));
        return out;
    }

    static int passed() { return (int) ((System.currentTimeMillis() - received) / 1000); }
    static String clock(int s) { return String.format("%d:%02d", s / 60, s % 60); }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        int left = last.getInt("left") - passed();
        if (!last.getBoolean("active") || left <= 0 || mc.options.hideGui || mc.screen != null) return;
        GuiGraphics g = e.getGuiGraphics();
        int cx = mc.getWindow().getGuiScaledWidth() / 2;
        g.fill(cx - 90, 4, cx + 90, 30, 0xAA101826);
        g.fill(cx - 90, 30, cx + 90, 32, 0xFFFFC83C);
        g.drawCenteredString(mc.font, Component.literal(last.getString("title") + "  " + clock(left)), cx, 8, 0xFFFFD75A);
        g.drawCenteredString(mc.font, Component.literal(TYPES[last.getInt("type")] + " - /event"), cx, 19, 0xFFFFFF);
    }

    /** what every player sees with /event */
    static class Rewards extends Screen {
        int won = -1;
        long spinStart;

        Rewards() { super(Component.literal("جایزه‌ها")); }

        void update(int result) {
            if (result >= 0) { won = result; spinStart = System.currentTimeMillis(); }
            rebuildWidgets();
        }

        int slotX(int i, int n) { return width / 2 - n * 36 / 2 + i * 36 + 2; }

        @Override
        protected void init() {
            if (!last.getBoolean("active")) return;
            List<ItemStack> prizes = prizes();
            if (last.getInt("type") == Events.GIFTS) {
                for (int i = 0; i < prizes.size(); i++) {
                    int n = i, wait = i * Events.GIFT_EVERY * 60 - last.getInt("elapsed") - passed();
                    boolean claimed = (last.getInt("claimed") & 1 << i) != 0;
                    Button b = Button.builder(Component.literal(claimed ? "✔" : wait > 0 ? clock(wait) : "بگیر"),
                                    x -> Tanzimat.NET.sendToServer(new Events.Ask("claim", n)))
                            .bounds(slotX(i, prizes.size()), height / 2 + 8, 32, 18).build();
                    b.active = !claimed && wait <= 0;
                    addRenderableWidget(b);
                }
            }
            if (last.getInt("type") == Events.WHEEL) {
                Button b = Button.builder(Component.literal("بچرخان (" + last.getInt("spins") + ")"),
                        x -> Tanzimat.NET.sendToServer(new Events.Ask("spin", 0))).bounds(width / 2 - 60, height / 2 + 20, 120, 20).build();
                b.active = last.getInt("spins") > 0;
                addRenderableWidget(b);
            }
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            if (!last.getBoolean("active")) {
                g.drawCenteredString(font, Component.literal("الان ایونتی فعال نیست"), width / 2, height / 2, 0xFFFFFF);
                return;
            }
            g.fill(width / 2 - 170, height / 2 - 80, width / 2 + 170, height / 2 + 70, 0xEE1B2340);
            g.fill(width / 2 - 170, height / 2 - 80, width / 2 + 170, height / 2 - 56, 0xFF6A3FD0);
            g.drawCenteredString(font, Component.literal("★ " + last.getString("title") + " ★"), width / 2, height / 2 - 72, 0xFFFFE066);
            g.drawCenteredString(font, Component.literal(TYPES[last.getInt("type")] + " - زمان باقی‌مانده " + clock(Math.max(0, last.getInt("left") - passed()))),
                    width / 2, height / 2 - 48, 0xFFFFFF);
            List<ItemStack> prizes = prizes();
            int n = prizes.size();
            double spun = (System.currentTimeMillis() - spinStart) / 3000.0;
            int highlight = -1;
            if (won >= 0 && n > 0) {   // the highlight slows down and stops on the won prize
                int steps = 4 * n + won;
                highlight = spun >= 1 ? won : (int) (steps * (1 - Math.pow(1 - spun, 3))) % n;
            }
            ItemStack hover = ItemStack.EMPTY;
            for (int i = 0; i < n; i++) {
                int x = slotX(i, n), y = height / 2 - 28;
                g.fill(x, y, x + 32, y + 32, i == highlight ? 0xFFFFC83C : 0xFF39466E);
                g.fill(x + 2, y + 2, x + 30, y + 30, 0xFF222B4A);
                g.renderItem(prizes.get(i), x + 8, y + 8);
                g.renderItemDecorations(font, prizes.get(i), x + 8, y + 8);
                if (mx >= x && mx < x + 32 && my >= y && my < y + 32) hover = prizes.get(i);
            }
            if (won >= 0 && spun >= 1) g.drawCenteredString(font, Component.literal("بردی: " + prizes.get(won).getHoverName().getString()), width / 2, height / 2 + 48, 0x7CFF7C);
            int kind = last.getInt("type");
            if (kind == Events.RAIN) g.drawCenteredString(font, Component.literal("جایزه‌ها از آسمان دور و برت می‌ریزند!"), width / 2, height / 2 + 20, 0xFFFFFF);
            if (kind == Events.MINE || kind == Events.HUNT) {
                int y = height / 2 + 12;
                for (String line : last.getString("scores").split("\n")) { g.drawCenteredString(font, Component.literal(line), width / 2, y, 0xFFFFFF); y += 11; }
            }
            super.render(g, mx, my, pt);
            if (!hover.isEmpty()) g.renderTooltip(font, hover, mx, my);
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    /** operator screen, opened from /tanzimat */
    static class Admin extends Screen {
        EditBox name, time;

        Admin() { super(Component.literal("ساخت ایونت")); }

        void send(String op) {
            Tanzimat.NET.sendToServer(new Tanzimat.Cmd(op, minutes, "", title, type));
        }

        EditBox box(int x, int y, int w, String value, java.util.function.Consumer<String> store) {
            EditBox e = new EditBox(font, x, y, w, 16, Component.empty());
            e.setValue(value);
            e.setResponder(store);
            addRenderableWidget(e);
            return e;
        }

        void button(String label, int x, int y, int w, Runnable r) {
            addRenderableWidget(Button.builder(Component.literal(label), b -> r.run()).bounds(x, y, w, 18).build());
        }

        @Override
        protected void init() {
            int x = width / 2 - 120;
            name = box(x, 40, 240, title, v -> title = v);
            time = box(x, 72, 60, minutes, v -> minutes = v);
            button(TYPES[type], x + 66, 71, 174, () -> { type = (type + 1) % TYPES.length; rebuildWidgets(); });
            button("+ آیتم داخل دستم", x, 128, 118, () -> send("ev_prize"));
            button("پاک کردن جایزه‌ها", x + 122, 128, 118, () -> send("ev_clear"));
            button("شروع ایونت", x, 152, 118, () -> send("ev_start"));
            button("پایان ایونت", x + 122, 152, 118, () -> send("ev_stop"));
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            int x = width / 2 - 120;
            g.drawCenteredString(font, title_(), width / 2, 10, 0xFFFFFF);
            g.drawCenteredString(font, Component.literal("اسم ایونت"), width / 2, 28, 0xAAAAAA);
            g.drawCenteredString(font, Component.literal("دقیقه  |  نوع ایونت"), width / 2, 60, 0xAAAAAA);
            g.drawCenteredString(font, Component.literal(last.getBoolean("active") ? "ایونت فعال است" : "جایزه‌ها (در مسابقه: اول، دوم، سوم)"), width / 2, 94, 0xFFFF88);
            List<ItemStack> prizes = prizes();
            for (int i = 0; i < prizes.size(); i++) {
                g.renderItem(prizes.get(i), x + 4 + i * 26, 106);
                g.renderItemDecorations(font, prizes.get(i), x + 4 + i * 26, 106);
            }
            super.render(g, mx, my, pt);
        }

        Component title_() { return getTitle(); }

        @Override public boolean isPauseScreen() { return false; }
    }
}
