package ir.sazeh;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid = SazehMod.ID, value = Dist.CLIENT)
public class ClientSide {
    record Cell(int x, int y, int z, int color) {}

    static final String[] SIZES = {"پیش‌فرض", "۵۰۰×۵۰۰", "۱۰۰۰×۱۰۰۰", "۲۰۰۰×۱۰۰۰", "۳۰۰۰×۱۵۰۰", "۵۰۰۰×۲۰۰۰", "۶۰۰۰×۳۰۰۰"};
    static final int[][] SIZE_VALUES = {{0, 0}, {500, 500}, {1000, 1000}, {2000, 1000}, {3000, 1500}, {5000, 2000}, {6000, 3000}};
    static int preset = 0;
    static List<String> files = new ArrayList<>();
    static int type = 0, file = -1, turn = 0, opt = Gen.DEFAULT_OPT;
    static int w = Gen.defaults(0)[0], d = Gen.defaults(0)[1], floors = Gen.defaults(0)[2];
    static SazehMod.Plan plan;
    static List<Cell> surface = new ArrayList<>(), near = new ArrayList<>(), mini = new ArrayList<>();
    static int step = 1;
    static BlockPos ghost, p1, p2, lastScan;
    static boolean follow;
    static BlockPos offset = BlockPos.ZERO;

    static void reply(SazehMod.Reply r) {
        Minecraft mc = Minecraft.getInstance();
        if (r.op().equals("jobs")) { mc.setScreen(new Jobs(r.text())); return; }
        if (r.op().equals("open")) {
            files = r.text().isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(r.text().split("\n")));
            if (file >= files.size()) file = -1;
            if (plan == null) refresh();
            mc.setScreen(new Panel());
        } else {
            try { setPlan(SazehMod.load(r.data())); }
            catch (Exception e) { plan = null; surface.clear(); mini.clear(); }
        }
    }

    static boolean generated;
    static int nextTile, tiles;
    static final Map<Long, Cell> small = new HashMap<>();

    static void refresh() {
        if (file >= 0) { send("load", BlockPos.ZERO, BlockPos.ZERO); return; }
        SazehMod.Plan size = SazehMod.generate(type, w, d, floors, opt, 0, 0, 0, 0);
        start(size);
        generated = true;
        w = size.w; d = size.d;
        tiles = ((size.w + 127) / 128) * ((size.d + 127) / 128);
    }

    static void start(SazehMod.Plan p) {
        plan = p; ghost = null; near = new ArrayList<>(); surface = new ArrayList<>(); lastScan = null;
        small.clear(); mini = new ArrayList<>(); nextTile = 0; tiles = 0;
        step = Math.max(1, (int) Math.ceil(Math.max(p.w, p.d) / 90.0));
    }

    /** add blocks to the coarse model shown in the panel */
    static void addMini(SazehMod.Plan p) {
        int ys = Math.max(1, step / 3);
        p.map.long2ObjectEntrySet().fastForEach(e -> {
            long k = e.getLongKey();
            int y = SazehMod.Plan.y(k);
            if (y < p.base || e.getValue().isAir()) return;
            int x = SazehMod.Plan.x(k) / step, z = SazehMod.Plan.z(k) / step, my = (y - p.base) / ys;
            small.put(SazehMod.Plan.key(x, my, z), new Cell(x, my, z, color(e.getValue())));
        });
    }

    static int color(net.minecraft.world.level.block.state.BlockState s) {
        int c = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
        return c == 0 ? 0x9CD3F0 : c;
    }

    /** called every frame by the panel: generate a few more tiles without freezing the game */
    static void work() {
        if (!generated || nextTile >= tiles) return;
        long end = System.nanoTime() + 20_000_000L;
        int across = (plan.w + 127) / 128;
        end -= 12_000_000L;
        while (nextTile < tiles && System.nanoTime() < end) {
            int x = nextTile % across * 128, z = nextTile / across * 128;
            nextTile++;
            addMini(SazehMod.generate(type, w, d, floors, opt, x, z, x + 128, z + 128));
        }
        if (nextTile >= tiles || System.currentTimeMillis() - sorted > 700) {
            sorted = System.currentTimeMillis();
            mini = new ArrayList<>(small.values());
            sortMini();
        }
    }
    static long sorted;

    /** blocks with a visible face */
    static List<Cell> visible(SazehMod.Plan p) {
        List<Cell> out = new ArrayList<>();
        p.map.long2ObjectEntrySet().fastForEach(e -> {
            long k = e.getLongKey();
            if (e.getValue().isAir()) return;
            int x = SazehMod.Plan.x(k), y = SazehMod.Plan.y(k), z = SazehMod.Plan.z(k);
            boolean hidden = x > 0 && y > 0 && z > 0
                    && solid(p, x - 1, y, z) && solid(p, x + 1, y, z) && solid(p, x, y - 1, z)
                    && solid(p, x, y + 1, z) && solid(p, x, y, z - 1) && solid(p, x, y, z + 1);
            if (!hidden) out.add(new Cell(x, y, z, color(e.getValue())));
        });
        return out;
    }

    static void send(String op, BlockPos a, BlockPos b) {
        String name = file >= 0 ? files.get(file) : "";
        SazehMod.NET.sendToServer(new SazehMod.Action(op, file >= 0 ? -1 : type, name, w, d, floors, opt, a, b));
    }

    /** a structure loaded from the folder */
    static void setPlan(SazehMod.Plan p) {
        start(p);
        generated = false;
        surface = visible(p);
        addMini(p);
        mini = new ArrayList<>(small.values());
        sortMini();
    }

    static boolean solid(SazehMod.Plan p, int x, int y, int z) {
        var s = p.map.get(SazehMod.Plan.key(x, y, z));
        return s != null && !s.isAir();
    }

    static int rx(Cell c) { return turn == 0 ? c.x : turn == 1 ? c.z : turn == 2 ? -c.x : -c.z; }
    // screen: x = rz - rx, y = -(rx + rz) - 2y
    static int rz(Cell c) { return turn == 0 ? c.z : turn == 1 ? -c.x : turn == 2 ? -c.z : c.x; }
    static void sortMini() { mini.sort(Comparator.comparingInt(c -> c.y - rx(c) - rz(c))); }

    static int shade(int c, double f) {
        int r = (int) ((c >> 16 & 255) * f), g = (int) ((c >> 8 & 255) * f), b = (int) ((c & 255) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static class Panel extends Screen {
        EditBox ew, ed, ef;
        boolean confirm;
        Panel() { super(Component.literal("سازه‌ساز")); }

        void button(String label, int x, int y, int bw, Runnable action) {
            addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, bw, 16).build());
        }

        EditBox box(int x, int value) {
            EditBox e = new EditBox(font, x, 136, 34, 16, Component.empty());
            e.setValue(String.valueOf(value));
            addRenderableWidget(e);
            return e;
        }

        int read(EditBox e, int fallback) {
            try { return Integer.parseInt(e.getValue().trim()); } catch (NumberFormatException x) { return fallback; }
        }

        void apply() {
            w = read(ew, w); d = read(ed, d); floors = read(ef, floors);
            refresh();
        }

        void pick(int id) {
            type = id; file = -1;
            int[] def = Gen.defaults(id);
            w = def[0]; d = def[1]; floors = def[2];
            refresh(); rebuildWidgets();
        }

        @Override
        protected void init() {
            int right = width - 116, left = 6;
            // category and model selectors
            button("<", right, 18, 18, () -> pick((type / 10 + Gen.CATS - 1) % Gen.CATS * 10));
            button(Gen.name(type), right + 20, 18, 70, () -> pick((type / 10 + 1) % Gen.CATS * 10));
            button(">", right + 92, 18, 18, () -> pick((type / 10 + 1) % Gen.CATS * 10));
            button("<", right, 40, 18, () -> pick(type / 10 * 10 + (type % 10 + 9) % 10));
            button(Gen.variant(type), right + 20, 40, 70, () -> pick(type / 10 * 10 + (type % 10 + 1) % 10));
            button(">", right + 92, 40, 18, () -> pick(type / 10 * 10 + (type % 10 + 1) % 10));
            button(file < 0 ? "پوشه: انتخاب فایل" : files.get(file), right, 118, 110, () -> {
                if (!files.isEmpty()) { file = (file + 1) % files.size(); refresh(); rebuildWidgets(); }
            });
            ew = box(right, w); ed = box(right + 38, d); ef = box(right + 76, floors);
            button("اعمال ابعاد", right, 165, 110, () -> { file = -1; apply(); });
            button("جابجایی (جلوی من)", right, 182, 110, () -> {
                if (plan == null) return;
                var at = minecraft.player.blockPosition();
                int x = -plan.w / 2, z = -plan.d / 2;
                switch (minecraft.player.getDirection()) {
                    case NORTH -> z = -plan.d - 4;
                    case SOUTH -> z = 4;
                    case WEST -> x = -plan.w - 4;
                    default -> x = 4;
                }
                offset = new BlockPos(x, -1 - plan.base, z);
                ghost = at.offset(offset);
                follow = true; lastScan = null;
                onClose();
                minecraft.player.displayClientMessage(Component.literal("راه برو تا جابجا شود | G ثابت | V ساخت | X لغو | جهت‌ها و PageUp/Down تنظیم"), false);
            });
            button("ساخت", right, 199, 110, () -> {
                if (ghost == null) {
                    minecraft.player.displayClientMessage(Component.literal("اول «نمایش در دنیا» را بزن"), false);
                    onClose();
                    return;
                }
                send("build", ghost, ghost);
                ghost = null; follow = false;
                onClose();
            });
            button("اندازه: " + SIZES[preset], left, 152, 100, () -> {
                preset = (preset + 1) % SIZES.length;
                int[] s = preset == 0 ? Gen.defaults(type) : SIZE_VALUES[preset];
                file = -1; w = s[0]; d = s[1];
                refresh(); rebuildWidgets();
            });
            button("شخصی‌سازی", left, 135, 100, () -> minecraft.setScreen(new Options(this)));
            button("نقطه ۱", left, 16, 100, () -> p1 = target());
            button("نقطه ۲", left, 33, 100, () -> p2 = target());
            button("کپی محدوده", left, 50, 100, () -> { if (p1 != null && p2 != null) send("copy", p1, p2); });
            addRenderableWidget(Button.builder(Component.literal("تخریب محدوده"), b -> {
                if (p1 == null || p2 == null) return;
                if (!confirm) { confirm = true; b.setMessage(Component.literal("مطمئنی؟ دوباره بزن")); return; }
                send("demolish", p1, p2);
                onClose();
            }).bounds(left, 67, 100, 16).build());
            button("برگشت آخرین کار", left, 84, 100, () -> send("undo", BlockPos.ZERO, BlockPos.ZERO));
            button("حذف پیش‌نمایش", left, 101, 100, () -> { ghost = null; follow = false; p1 = null; p2 = null; });
            button("مدیریت ساخت‌ها", left, 169, 100, () -> send("jobs", BlockPos.ZERO, BlockPos.ZERO));
            button("چرخش دید", left, 118, 100, () -> { turn = (turn + 1) % 4; sortMini(); });
        }

        BlockPos target() {
            if (minecraft.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK) return h.getBlockPos();
            return minecraft.player.blockPosition();
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            work();
            renderBackground(g);
            g.drawCenteredString(font, title, width / 2, 6, 0xFFFFFF);
            drawMini(g, 112, 18, width - 122, height - 8);
            g.drawString(font, Component.literal("طبقه   طول   عرض"), width - 112, 154, 0xAAAAAA);
            if (plan != null)
                g.drawCenteredString(font, Component.literal(plan.w + " × " + plan.d + " × " + plan.h), width / 2, height - 18, 0xFFFF88);
            super.render(g, mx, my, pt);
        }

        void drawMini(GuiGraphics g, int x1, int y1, int x2, int y2) {
            g.fill(x1, y1, x2, y2, 0xCC10182A);
            if (mini.isEmpty()) return;
            int minX = 1 << 20, maxX = -(1 << 20), minY = minX, maxY = maxX;
            for (Cell c : mini) {
                int sx = (rz(c) - rx(c)) * 2, sy = -(rx(c) + rz(c)) - c.y * 2;
                minX = Math.min(minX, sx); maxX = Math.max(maxX, sx);
                minY = Math.min(minY, sy); maxY = Math.max(maxY, sy);
            }
            float scale = Math.min((x2 - x1 - 12f) / (maxX - minX + 4), (y2 - y1 - 30f) / (maxY - minY + 4));
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate((x1 + x2) / 2f, (y1 + y2) / 2f - 6, 0);
            pose.scale(scale, scale, 1);
            pose.translate(-(minX + maxX) / 2f, -(minY + maxY) / 2f, 0);
            g.drawManaged(() -> {
                for (Cell c : mini) {
                    int sx = (rz(c) - rx(c)) * 2, sy = -(rx(c) + rz(c)) - c.y * 2;
                    g.fill(sx - 2, sy - 1, sx + 2, sy + 1, shade(c.color, 1));
                    g.fill(sx - 2, sy + 1, sx + 2, sy + 3, shade(c.color, 0.65));
                }
            });
            pose.popPose();
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    static class Options extends Screen {
        final Screen back;
        Options(Screen back) { super(Component.literal("شخصی‌سازی")); this.back = back; }

        /** one button per setting; each click moves to the next value of that bit field */
        void row(int i, String label, int shift, int mask, int min, String... names) {
            int value = opt >> shift & mask;
            addRenderableWidget(Button.builder(Component.literal(label + ": " + names[value - min]), b -> {
                int next = min + (value - min + 1) % names.length;
                opt = opt & ~(mask << shift) | next << shift;
                rebuildWidgets();
            }).bounds(width / 2 - 100, 28 + i * 20, 200, 18).build());
        }

        @Override
        protected void init() {
            row(0, "رنگ‌بندی", 0, 15, 0, "خودکار", "سفید و آبی", "خاکستری و آبی", "خاکستری تیره", "کوارتز", "مشکی و طلایی",
                    "خاکی", "فیروزه‌ای", "آجری", "ماسه‌سنگ", "دیپ‌اسلیت و مس");
            row(1, "ارتفاع طبقه", 4, 15, 4, "۴", "۵", "۶", "۷");
            row(2, "داخل ساختمان", 8, 3, 0, "خودکار", "خانه", "اداره", "خالی");
            row(3, "تعداد باند", 15, 7, 0, "خودکار", "۱", "۲", "۳", "۴", "۵", "۶");
            row(4, "حصار و در ورودی", 12, 1, 0, "خاموش", "روشن");
            row(5, "نورپردازی", 13, 3, 0, "کم", "معمولی", "زیاد");
            row(6, "اندازه هواگرد", 18, 3, 0, "متوسط (۴۰)", "بزرگ (۶۴)", "خیلی بزرگ (۹۶)");
            addRenderableWidget(Button.builder(Component.literal("اعمال و برگشت"), b -> onClose())
                    .bounds(width / 2 - 100, 172, 200, 18).build());
        }

        @Override
        public void onClose() {
            file = -1;
            refresh();
            minecraft.setScreen(back);
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
            super.render(g, mx, my, pt);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    static final KeyMapping LOCK = key("lock", GLFW.GLFW_KEY_G), BUILD = key("build", GLFW.GLFW_KEY_V), CANCEL = key("cancel", GLFW.GLFW_KEY_X),
            UP = key("up", GLFW.GLFW_KEY_PAGE_UP), DOWN = key("down", GLFW.GLFW_KEY_PAGE_DOWN),
            NORTH = key("north", GLFW.GLFW_KEY_UP), SOUTH = key("south", GLFW.GLFW_KEY_DOWN),
            WEST = key("west", GLFW.GLFW_KEY_LEFT), EAST = key("east", GLFW.GLFW_KEY_RIGHT);

    static KeyMapping key(String name, int code) { return new KeyMapping("key.sazeh." + name, code, "key.categories.sazeh"); }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END || mc.player == null || mc.screen != null || ghost == null) return;
        int dx = 0, dy = 0, dz = 0;
        while (UP.consumeClick()) dy++;
        while (DOWN.consumeClick()) dy--;
        while (NORTH.consumeClick()) dz--;
        while (SOUTH.consumeClick()) dz++;
        while (WEST.consumeClick()) dx--;
        while (EAST.consumeClick()) dx++;
        offset = offset.offset(dx, dy, dz);
        if (!follow) ghost = ghost.offset(dx, dy, dz);
        while (LOCK.consumeClick()) {
            follow = !follow;
            if (follow) offset = ghost.subtract(mc.player.blockPosition());
            mc.player.displayClientMessage(Component.literal(follow ? "بیلد با شما حرکت می‌کند" : "جای بیلد ثابت شد"), true);
        }
        if (follow) {   // horizontal movement only; height changes with PageUp / PageDown
            BlockPos p = mc.player.blockPosition();
            ghost = new BlockPos(p.getX() + offset.getX(), ghost.getY() + dy, p.getZ() + offset.getZ());
        }
        while (BUILD.consumeClick()) { send("build", ghost, ghost); ghost = null; follow = false; return; }
        while (CANCEL.consumeClick()) { ghost = null; follow = false; return; }
    }

    @Mod.EventBusSubscriber(modid = SazehMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Keys {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) {
            for (KeyMapping k : new KeyMapping[]{LOCK, BUILD, CANCEL, UP, DOWN, NORTH, SOUTH, WEST, EAST}) e.register(k);
        }
    }

    /** running and finished builds: pause, resume, delete */
    static class Jobs extends Screen {
        final String[] rows;
        Jobs(String text) { super(Component.literal("مدیریت ساخت‌ها")); rows = text.isEmpty() ? new String[0] : text.split("\n"); }

        void op(String op, int id) { SazehMod.NET.sendToServer(new SazehMod.Action(op, id, "", 0, 0, 0, 0, BlockPos.ZERO, BlockPos.ZERO)); }

        @Override
        protected void init() {
            for (int i = 0; i < Math.min(rows.length, 8); i++) {
                String[] r = rows[i].split("\\|");
                int id = Integer.parseInt(r[0]), y = 30 + i * 21;
                addRenderableWidget(Button.builder(Component.literal(r[2].equals("paused") ? "ادامه" : "استوپ"), b -> op("pause", id)).bounds(width / 2 - 150, y, 50, 18).build());
                addRenderableWidget(Button.builder(Component.literal("دیلیت"), b -> op("delete", id)).bounds(width / 2 - 96, y, 50, 18).build());
            }
            addRenderableWidget(Button.builder(Component.literal("تازه‌سازی"), b -> op("jobs", 0)).bounds(width / 2 - 60, 204, 120, 18).build());
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
            for (int i = 0; i < Math.min(rows.length, 8); i++) {
                String[] r = rows[i].split("\\|");
                String state = switch (r[2]) { case "paused" -> "متوقف"; case "done" -> "تمام"; case "delete" -> "در حال حذف"; default -> "در حال ساخت"; };
                g.drawString(font, Component.literal(r[1] + " - " + state + " " + r[3] + "%"), width / 2 - 40, 35 + i * 21, 0xFFFFFF);
            }
            super.render(g, mx, my, pt);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        ghost = p1 = p2 = null; plan = null; file = -1; follow = false;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (ghost == null && p1 == null && p2 == null) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        if (ghost != null) {
            BlockPos at = BlockPos.containing(cam).subtract(ghost);   // camera in structure coordinates
            if (lastScan == null || lastScan.distSqr(at) > 1600) {
                lastScan = at;
                if (generated) {
                    near = visible(SazehMod.generate(type, w, d, floors, opt, Math.max(0, at.getX() - 80), Math.max(0, at.getZ() - 80),
                            Math.max(0, at.getX() + 80), Math.max(0, at.getZ() + 80)));
                } else near = new ArrayList<>(surface);
                near.removeIf(c -> at.distSqr(new BlockPos(c.x, c.y, c.z)) > 100 * 100);
                if (near.size() > 6000) {   // keep every n-th block so the whole shape stays visible
                    int n = near.size() / 6000 + 1;
                    List<Cell> thin = new ArrayList<>();
                    for (int i = 0; i < near.size(); i += n) thin.add(near.get(i));
                    near = thin;
                }
            }
            VertexConsumer fill = buffers.getBuffer(RenderType.debugFilledBox());
            for (Cell c : near) {
                double x = ghost.getX() + c.x, y = ghost.getY() + c.y, z = ghost.getZ() + c.z;
                LevelRenderer.addChainedFilledBoxVertices(pose, fill, x + 0.08, y + 0.08, z + 0.08, x + 0.92, y + 0.92, z + 0.92,
                        (c.color >> 16 & 255) / 255f, (c.color >> 8 & 255) / 255f, (c.color & 255) / 255f, 0.28f);
            }
            buffers.endBatch(RenderType.debugFilledBox());
        }
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (ghost != null && plan != null)
            LevelRenderer.renderLineBox(pose, lines, new AABB(ghost.getX(), ghost.getY(), ghost.getZ(),
                    ghost.getX() + plan.w, ghost.getY() + plan.h, ghost.getZ() + plan.d), 0.3f, 1f, 1f, 1f);
        if (p1 != null || p2 != null) {
            BlockPos a = p1 != null ? p1 : p2, b = p2 != null ? p2 : p1;
            LevelRenderer.renderLineBox(pose, lines, new AABB(a).minmax(new AABB(b)), 1f, 0.3f, 0.3f, 1f);
        }
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }
}
