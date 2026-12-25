package ir.sazeh;

import java.util.*;

/** Pure structure generator (no Minecraft classes). id = category * 10 + variant. */
public class Gen {
    public static final int VARIANTS = 10;
    /** name, width, depth, floors */
    static final Object[][] CAT = {
        {"آپارتمان", 72, 52, 10}, {"برج اداری", 70, 56, 20}, {"هتل", 90, 54, 16}, {"برج مسکونی", 56, 52, 28},
        {"آسمان‌خراش", 76, 72, 42}, {"برج‌های دوقلو", 130, 60, 30}, {"ویلای مدرن", 80, 68, 2}, {"خانه‌های ردیفی", 120, 46, 3},
        {"بیمارستان", 120, 90, 7}, {"مدرسه", 110, 80, 3}, {"هایپرمارکت", 180, 130, 1}, {"مرکز خرید", 140, 110, 4},
        {"پارکینگ طبقاتی", 90, 66, 6}, {"کارخانه", 150, 90, 2}, {"کلانتری و آتش‌نشانی", 72, 54, 3}, {"فرودگاه", 2400, 1600, 2},
        {"پایگاه جنگی", 1600, 1300, 3}, {"پناهگاه زیرزمینی", 260, 260, 1}, {"آشیانه و سوله", 90, 110, 1}, {"سایت پدافند", 140, 140, 1},
        {"پادگان تانک", 200, 140, 1}, {"هلی‌پورت", 120, 120, 1}, {"استادیوم", 200, 170, 1}, {"برج مراقبت", 64, 64, 8},
        {"بناهای معروف ۱", 160, 160, 1}, {"بناهای معروف ۲", 160, 160, 1}, {"بندر کانتینری", 260, 180, 1},
        {"ایستگاه قطار", 220, 110, 1}, {"نیروگاه", 220, 180, 1}, {"پایگاه فضایی", 240, 240, 1}};
    static final String[] LANDMARKS = {
        "برج آزادی - ایران", "برج میلاد - ایران", "برج ایفل - فرانسه", "برج ساعت لندن - انگلیس", "اهرام جیزه - مصر",
        "تاج محل - هند", "برج خلیفه - امارات", "کولوسئوم - ایتالیا", "برج کج پیزا - ایتالیا", "دیوار چین - چین",
        "معبد آسمان - چین", "پارتنون - یونان", "دروازه براندنبورگ - آلمان", "امپایر استیت - آمریکا", "اپرای سیدنی - استرالیا",
        "برج‌های پتروناس - مالزی", "برج توکیو - ژاپن", "هرم چیچن ایتزا - مکزیک", "برج گالاتا - ترکیه", "برج سی‌ان - کانادا"};
    public static final int CATS = CAT.length;
    static final String[] SHAPES = {"مکعبی", "گوشه‌گرد", "هشت‌ضلعی", "بالدار", "پله‌ای"};
    /** wall, glass, trim, accent */
    static final String[][] PAL = {
        {"white_concrete", "light_blue_stained_glass", "smooth_quartz", "stripped_dark_oak_wood"},
        {"light_gray_concrete", "blue_stained_glass", "smooth_quartz", "black_concrete"},
        {"gray_concrete", "black_stained_glass", "white_concrete", "iron_block"},
        {"smooth_quartz", "gray_stained_glass", "polished_andesite", "stripped_spruce_wood"},
        {"black_concrete", "cyan_stained_glass", "light_gray_concrete", "gold_block"},
        {"terracotta", "glass", "smooth_sandstone", "bricks"},
        {"white_concrete", "cyan_stained_glass", "cyan_terracotta", "prismarine_bricks"},
        {"bricks", "light_gray_stained_glass", "smooth_stone", "polished_deepslate"},
        {"smooth_sandstone", "brown_stained_glass", "cut_sandstone", "stripped_oak_wood"},
        {"deepslate_tiles", "light_blue_stained_glass", "calcite", "waxed_copper_block"}};

    public static String name(int id) { return (String) CAT[id / 10][0]; }
    public static String variant(int id) {
        return id / 10 == 24 || id / 10 == 25 ? LANDMARKS[id - 240] : (id % 10 + 1) + " - " + SHAPES[id % 5];
    }
    public static int[] defaults(int id) {
        Object[] c = CAT[id / 10];
        int cat = id / 10, v = id % 10, w = (int) c[1], d = (int) c[2], f = (int) c[3];
        double s = 1 + (v % 3) * 0.12 + (v / 5) * 0.08;
        if (cat >= 15) s = 1 + (v % 4) * 0.06;
        if (cat == 15 || cat == 16) s = 1 + (v % 4) * 0.1;
        if (cat == 24 || cat == 25) s = 1;
        if (f > 3) f += v % 4 * 2 - 2;
        return new int[]{(int) (w * s), (int) (d * s), f};
    }

    /** key = x | z<<20 | y<<40, y counted from the lowest underground layer */
    public final Map<Long, String> map = new HashMap<>();
    public int w, h, d, base;
    String wall, glass, trim, accent;
    int v, fh = 5, interior, runways, light = 1;
    boolean fence = true;
    int ac = 64;
    /** palette | floor height<<4 | interior<<8 | runways<<10 | fence<<12 | light<<13 */
    public static final int DEFAULT_OPT = 5 << 4 | 1 << 12 | 1 << 13 | 1 << 18;

    /** only this window of columns is generated, so huge sites can be built tile by tile */
    int wx0 = 0, wz0 = 0, wx1 = Integer.MAX_VALUE, wz1 = Integer.MAX_VALUE;
    boolean sees(int x1, int z1, int x2, int z2) { return x2 >= wx0 && x1 < wx1 && z2 >= wz0 && z1 < wz1; }

    /** draw with x and z exchanged, used for the north-south runways and sideways hangars */
    boolean swap;

    void set(int x, int y, int z, String s) {
        if (swap) { swap = false; set(z, y, x, s); swap = true; return; }
        y += base;
        if (s != null) h = Math.max(h, y + 1);
        if (x < wx0 || x >= wx1 || z < wz0 || z >= wz1) return;
        if (light == 0 && "sea_lantern".equals(s) && Math.floorMod(x + z, 2) != 0) s = trim;
        if (x < 0 || y < 0 || z < 0 || x >= w || z >= d) return;
        long k = x | (long) z << 20 | (long) y << 40;
        if (s == null && y >= base) map.remove(k);
        else map.put(k, s == null ? "air" : s);
    }
    void fill(int x1, int y1, int z1, int x2, int y2, int z2, String s) {
        if (swap) { swap = false; fill(z1, y1, x1, z2, y2, x2, s); swap = true; return; }
        if (s != null && y1 <= y2) h = Math.max(h, y2 + base + 1);
        x1 = Math.max(x1, wx0); z1 = Math.max(z1, wz0); x2 = Math.min(x2, wx1 - 1); z2 = Math.min(z2, wz1 - 1);
        for (int y = y1; y <= y2; y++) for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) set(x, y, z, s);
    }
    void walls(int x1, int y1, int z1, int x2, int y2, int z2, String s) {
        fill(x1, y1, z1, x2, y2, z1, s); fill(x1, y1, z2, x2, y2, z2, s);
        fill(x1, y1, z1, x1, y2, z2, s); fill(x2, y1, z1, x2, y2, z2, s);
    }
    void lamp(int x, int z, int height) {
        fill(x, 1, z, x, height, z, "polished_andesite");
        set(x, height + 1, z, "sea_lantern");
    }

    public static Gen make(int id, int w, int d, int floors, int opt) {
        return make(id, w, d, floors, opt, 0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    public static Gen make(int id, int w, int d, int floors, int opt, int wx0, int wz0, int wx1, int wz1) {
        id = Math.max(0, Math.min(CATS * 10 - 1, id));
        Gen g = new Gen();
        g.wx0 = wx0; g.wz0 = wz0; g.wx1 = wx1; g.wz1 = wz1;
        int cat = id / 10, v = id % 10;
        int[] min = cat == 16 ? new int[]{1300, 1000} : cat == 15 ? new int[]{900, 800}
                : cat == 24 || cat == 25 ? new int[]{160, 160} : cat >= 26 ? new int[]{180, 110} : cat == 17 ? new int[]{120, 100}
                : cat == 5 ? new int[]{80, 36} : new int[]{34, 30};
        int max = cat == 15 || cat == 16 ? 6000 : 960;
        g.w = w = Math.max(min[0], Math.min(max, w));
        g.d = d = Math.max(min[1], Math.min(max, d));
        floors = Math.max(1, Math.min(58, floors));
        g.v = v;
        String[] p = PAL[(v + cat) % PAL.length];
        if ((opt & 15) > 0) p = PAL[(opt & 15) - 1];
        g.fh = Math.max(4, Math.min(7, opt >> 4 & 15));
        g.interior = opt >> 8 & 3; g.runways = Math.min(6, opt >> 15 & 7);
        g.ac = new int[]{40, 64, 96, 96}[opt >> 18 & 3];
        g.fence = (opt >> 12 & 1) == 1; g.light = opt >> 13 & 3;
        floors = Math.min(floors, 290 / g.fh);
        g.wall = p[0]; g.glass = p[1]; g.trim = p[2]; g.accent = p[3];
        if (cat == 16 || cat == 17) g.base = 24;
        switch (cat) {
            case 0, 1, 2, 3, 8, 11, 14 -> g.plaza(floors, cat);
            case 4 -> g.skyscraper(floors);
            case 5 -> g.twins(floors);
            case 6 -> g.villa(Math.min(3, Math.max(2, floors + v % 2)));
            case 7 -> g.townhouses(Math.min(4, floors));
            case 9 -> g.plaza(Math.min(6, floors), cat);
            case 10 -> g.market();
            case 12 -> g.parking(floors);
            case 13 -> g.factory();
            case 15 -> g.airport(Math.min(4, floors));
            case 16 -> g.army(Math.min(4, floors));
            case 17 -> g.bunkers();
            case 18 -> g.hangarSite();
            case 19 -> g.airDefense();
            case 20 -> g.tankBase();
            case 21 -> g.heliport();
            case 22 -> g.stadium();
            case 23 -> g.controlSite(floors);
            case 24, 25 -> g.landmark(id - 240);
            case 26 -> g.port();
            case 27 -> g.station();
            case 28 -> g.powerPlant();
            default -> g.spaceport();
        }
        return g;
    }

    /* ---------- generic modern building ---------- */

    /** is (x,z) of a bw x bd footprint part of the shape */
    static boolean mask(int shape, int x, int z, int bw, int bd) {
        if (x < 0 || z < 0 || x >= bw || z >= bd) return false;
        int cx = Math.min(x, bw - 1 - x), cz = Math.min(z, bd - 1 - z), r = Math.min(bw, bd) / 4;
        return switch (shape) {
            case 1 -> cx >= r || cz >= r || (r - cx) * (r - cx) + (r - cz) * (r - cz) <= r * r;
            case 2 -> cx + cz >= r;
            case 3 -> z >= bd / 2 || x < bw / 4 || x >= bw - bw / 4;
            default -> true;
        };
    }

    static final int HOME = 1, OFFICE = 2, EMPTY = 3;

    void block(int ox, int oz, int bw, int bd, int floors, int shape) { block(ox, oz, bw, bd, floors, shape, HOME); }

    void block(int ox, int oz, int bw, int bd, int floors, int shape, int use) {
        int top = floors * fh;
        h = Math.max(h, base + top + 32);
        if (!sees(ox - 4, oz - 4, ox + bw + 4, oz + bd + 4)) return;
        if (interior != 0) use = interior;
        int kx = ox + bw / 2 - 6, kz = oz + (shape == 3 ? bd * 3 / 4 - 1 : bd / 2 - 1);
        for (int f = 0; f <= floors; f++) {
            int y = f * fh, in = shape == 4 ? Math.max(0, Math.min(f * 3 / (floors + 1) * 3, (Math.min(bw, bd) - 28) / 2)) : 0;
            int lw = bw - 2 * in, ld = bd - 2 * in, ax = ox + in, az = oz + in;
            for (int x = Math.max(0, wx0 - ax); x < Math.min(lw, wx1 - ax); x++) for (int z = Math.max(0, wz0 - az); z < Math.min(ld, wz1 - az); z++) {
                if (!mask(shape, x, z, lw, ld)) continue;
                boolean edge = !mask(shape, x - 1, z, lw, ld) || !mask(shape, x + 1, z, lw, ld)
                        || !mask(shape, x, z - 1, lw, ld) || !mask(shape, x, z + 1, lw, ld);
                set(ax + x, y, az + z, edge ? trim : "smooth_stone");
                if (f == floors) {
                    if (edge) { set(ax + x, y + 1, az + z, "glass"); if ((x + z) % 4 == 0) set(ax + x, y + 2, az + z, "sea_lantern"); }
                } else if (edge) {
                    boolean post = (x + z) % (v % 2 == 0 ? 6 : 4) == 0;
                    for (int i = 1; i < fh; i++) set(ax + x, y + i, az + z,
                            post ? (v % 3 == 0 ? accent : wall) : (i == 1 && v % 4 != 1 ? wall : glass));
                } else {
                    int step = light == 2 ? 3 : 4;
                    if (x % step == 2 && z % step == 2) set(ax + x, y + fh, az + z, "sea_lantern");
                }
            }
            if (f < floors && use != EMPTY) rooms(ax, az, lw, ld, shape, y, kx, kz, use);
        }
        core(kx, kz, floors);
        int fz = oz + (shape == 3 ? bd / 2 : 0), cx = ox + bw / 2;
        fill(cx - 3, 1, fz, cx + 3, 3, fz + 1, null);
        fill(cx - 6, 4, fz - 3, cx + 6, 4, fz - 1, trim);
        for (int x = cx - 5; x <= cx + 5; x += 5) set(x, 4, fz - 2, "sea_lantern");
        fill(ox + bw / 2 + 5, top + 1, kz, ox + bw / 2 + 9, top + 3, kz + 3, accent);
    }

    /** partition wall cell, only inside the footprint and away from the lift and stairs */
    private void part(int ax, int az, int lw, int ld, int shape, int y, int x, int z, int kx, int kz, String s) {
        int lx = x - ax, lz = z - az;
        if (!mask(shape, lx - 1, lz, lw, ld) || !mask(shape, lx + 1, lz, lw, ld)
                || !mask(shape, lx, lz - 1, lw, ld) || !mask(shape, lx, lz + 1, lw, ld)) return;
        if (x >= kx - 2 && x <= kx + 11 && z >= kz - 3 && z <= kz + 2) return;
        fill(x, y + 1, z, x, y + fh - 1, z, s);
    }

    void door(int x, int y, int z, String facing) {
        set(x, y + 1, z, "oak_door[facing=" + facing + ",half=lower]");
        set(x, y + 2, z, "oak_door[facing=" + facing + ",half=upper]");
    }

    /** central lit corridor with flats (living room, bedroom, bathroom) or offices on both sides */
    void rooms(int ax, int az, int lw, int ld, int shape, int y, int kx, int kz, int use) {
        int c1 = kz + 2, c2 = kz + 7, unit = use == HOME ? 16 : 10;
        String inner = use == HOME ? "white_concrete" : "light_gray_stained_glass";
        for (int x = ax + 1; x < ax + lw - 1; x++) {
            part(ax, az, lw, ld, shape, y, x, c1, kx, kz, "smooth_quartz");
            part(ax, az, lw, ld, shape, y, x, c2, kx, kz, "smooth_quartz");
        }
        for (int x = ax + unit; x < ax + lw - 4; x += unit) {
            for (int z = az + 1; z < c1; z++) part(ax, az, lw, ld, shape, y, x, z, kx, kz, "smooth_quartz");
            for (int z = c2 + 1; z < az + ld - 1; z++) part(ax, az, lw, ld, shape, y, x, z, kx, kz, "smooth_quartz");
        }
        for (int x0 = ax; x0 + unit <= ax + lw; x0 += unit) {
            int mx = x0 + unit / 2;
            for (int side = 0; side < 2; side++) {
                int cz = side == 0 ? c1 : c2, far = side == 0 ? az + 1 : az + ld - 2;
                String face = side == 0 ? "north" : "south";
                if (Math.abs(far - cz) < 4 || (mx >= kx - 2 && mx <= kx + 11 && side == 0)) continue;
                if (mask(shape, mx - ax, cz - az, lw, ld)) door(mx, y, cz, face);
                if (use != HOME || Math.abs(far - cz) < 9) continue;
                int split = (cz + far) / 2, dir = side == 0 ? 1 : -1;
                for (int x = x0 + 1; x < x0 + unit; x++) part(ax, az, lw, ld, shape, y, x, split, kx, kz, inner);
                if (mask(shape, x0 + 3 - ax, split - az, lw, ld)) door(x0 + 3, y, split, face);
                // bathroom next to the corridor
                for (int i = 1; i <= 5; i++) part(ax, az, lw, ld, shape, y, x0 + unit - 6, cz + (side == 0 ? -i : i), kx, kz, "light_blue_concrete");
                for (int x = x0 + unit - 6; x < x0 + unit; x++) part(ax, az, lw, ld, shape, y, x, cz - dir * 5, kx, kz, "light_blue_concrete");
                if (mask(shape, x0 + unit - 6 - ax, cz - dir * 2 - az, lw, ld)) door(x0 + unit - 6, y, cz - dir * 2, "west");
            }
        }
    }

    /** 2x2 elevator (sazeh:lift pads) plus a switchback stair */
    void core(int x, int z, int floors) {
        for (int f = 0; f <= floors; f++) {
            int y = f * fh;
            fill(x, y, z, x + 1, y, z + 1, "sazeh:lift");
            fill(x, y + 1, z, x + 1, y + fh - 1, z + 1, null);
            walls(x - 1, y + 1, z - 1, x + 2, y + fh - 1, z + 2, "gray_concrete");
            fill(x, y + 1, z + 2, x + 1, y + 3, z + 2, null);
            set(x - 1, y + 3, z + 2, "sea_lantern"); set(x + 2, y + 3, z + 2, "sea_lantern");
        }
        for (int f = 0; f < floors; f++) {
            boolean even = f % 2 == 0;
            for (int i = 0; i < fh; i++) for (int dx = 0; dx < 2; dx++) {
                int sx = x + (even ? 5 : 8) + dx, sz = even ? z - 2 + i : z - 3 + fh - i, y = f * fh;
                fill(sx, y + i + 2, sz, sx, y + i + 4, sz, null);
                set(sx, y + i + 1, sz, "quartz_stairs[facing=" + (even ? "south" : "north") + "]");
            }
        }
    }

    void garden() {
        fill(0, 0, 0, w - 1, 0, d - 1, "smooth_stone");
        fill(0, 0, 0, w - 1, 0, 2, "gray_concrete");
        for (int x = 4; x < w; x += 10) lamp(x, 3, 4);
    }

    void plaza(int floors, int cat) {
        garden();
        int shape = cat == 8 || cat == 9 ? (v % 2 == 0 ? 3 : v % 5) : v % 5;
        block(2, 8, w - 4, d - 10, floors, shape, cat == 0 || cat == 2 || cat == 3 ? HOME : OFFICE);
        int top = floors * fh;
        if (cat == 8) { // hospital: red cross and helipad on roof
            int cx = w / 2, cz = d - 14;
            fill(cx - 1, top, cz - 5, cx + 1, top, cz + 5, "red_concrete");
            fill(cx - 5, top, cz - 1, cx + 5, top, cz + 1, "red_concrete");
        }
        if (cat == 14) for (int x = 6; x < w - 14; x += 12) {
            fill(x, 1, 8, x + 6, 4, 8, "red_concrete");
            set(x + 3, 6, 7, "redstone_lamp[lit=true]");
        }
    }

    void skyscraper(int floors) {
        garden();
        block(3, 8, w - 6, d - 11, floors, v % 2 == 0 ? 4 : 1 + v % 2 * (v / 4), v < 5 ? OFFICE : HOME);
        int top = floors * fh, cx = w / 2, cz = (d + 5) / 2;
        walls(cx - 5, top + 1, cz - 8, cx + 5, top + 7, cz - 3, glass);
        fill(cx - 6, top + 8, cz - 9, cx + 6, top + 8, cz - 2, trim);
        fill(cx, top + 9, cz - 6, cx, top + 24, cz - 6, "iron_block");
        set(cx, top + 25, cz - 6, "redstone_lamp[lit=true]");
    }

    void twins(int floors) {
        garden();
        int bw = (w - 16) / 2;
        block(2, 8, bw, d - 10, floors, v % 5 == 3 ? 2 : v % 5);
        block(w - 2 - bw, 8, bw, d - 10, floors, v % 5 == 3 ? 2 : v % 5);
        int y = floors * 2 / 3 * fh, z = 8 + (d - 10) / 2;
        fill(2 + bw - 6, y, z - 3, w - 3 - bw + 6, y, z + 3, trim);
        walls(2 + bw - 4, y + 1, z - 3, w - 3 - bw + 4, y + 3, z + 3, glass);
        fill(2 + bw - 4, y + 1, z - 2, w - 3 - bw + 4, y + 3, z + 2, null);
        fill(2 + bw - 6, y + 4, z - 3, w - 3 - bw + 6, y + 4, z + 3, trim);
        for (int x = bw; x < w - bw; x += 4) set(x, y + 4, z, "sea_lantern");
    }

    void villa(int floors) {
        fill(0, 0, 0, w - 1, 0, d - 1, "grass_block");
        int x1 = 6, x2 = w - 16, z1 = 16, z2 = d - 7;
        for (int f = 0; f < floors; f++) {
            int y = f * fh, sx = f % 2 == 0 ? 0 : 4 + v % 5, sz = f % 2 == 0 ? 0 : -4;
            int a = x1 + sx, b = x2 + sx, c = z1 + sz, e = z2 + sz;
            fill(a, y, c, b, y, e, trim);
            walls(a, y + 1, c, b, y + fh - 1, e, wall);
            fill(a + 2, y + 1, c, b - 8, y + fh - 1, c, glass);
            fill(b, y + 1, c + 2, b, y + fh - 1, e - 2, glass);
            fill(b - 6, y + 1, c, b - 1, y + fh - 1, c, accent);
            fill(a, y + fh, c - 2, b + 1, y + fh, e, wall);
            for (int x = a + 3; x < b; x += 4) {
                set(x, y + fh, c - 1, "sea_lantern");
                for (int z = c + 3; z < e; z += 5) set(x, y + fh, z, "sea_lantern");
            }
        }
        core(x1 + 14, z1 + 5, floors - 1);
        for (int f = 0; f < floors; f++) {
            int y = f * fh, sx = f % 2 == 0 ? 0 : 4 + v % 5, sz = f % 2 == 0 ? 0 : -4;
            int mid = z1 + sz + (z2 - z1) * 2 / 3, mx = x1 + sx + (x2 - x1) * 2 / 3;
            fill(x1 + sx + 1, y + 1, mid, x2 + sx - 1, y + fh - 1, mid, "white_concrete");
            fill(mx, y + 1, mid + 1, mx, y + fh - 1, z2 + sz - 1, "white_concrete");
            door(x1 + sx + 6, y, mid, "south"); door(mx + 5, y, mid, "south"); door(mx, y, mid + 4, "east");
        }
        fill((x1 + x2) / 2 - 1, 1, z1, (x1 + x2) / 2 + 1, 3, z1, null);
        walls(8, 0, 3, w - 9, 0, 10, trim);
        fill(9, 0, 4, w - 10, 0, 9, "water");
        for (int x = 10; x < w - 10; x += 4) { set(x, 0, 3, "sea_lantern"); set(x, 0, 10, "sea_lantern"); }
        for (int z = 6; z < d - 3; z += 8) { lamp(2, z, 3); lamp(w - 3, z, 3); }
    }

    void townhouses(int floors) {
        garden();
        int n = 3 + v % 3, uw = (w - 4) / n;
        for (int i = 0; i < n; i++) {
            int x = 2 + i * uw, z = 8 + (i % 2) * (v % 4), z2 = d - 6;
            String[] p = PAL[(v + i * 2) % PAL.length];
            for (int f = 0; f < floors; f++) {
                int y = f * fh;
                fill(x, y, z, x + uw - 2, y, z2, p[2]);
                walls(x, y + 1, z, x + uw - 2, y + fh - 1, z2, p[0]);
                fill(x + 2, y + 1, z, x + uw - 4, y + fh - 1, z, p[1]);
                for (int lx = x + 3; lx < x + uw - 2; lx += 4) for (int lz = z + 3; lz < z2; lz += 5) set(lx, y + fh - 1, lz, "sea_lantern");
                if (f < floors - 1) for (int s = 0; s < fh; s++) {
                    int sz = z + 3 + s, sx = x + 2 + f % 2 * 2;
                    fill(sx, y + s + 2, sz, sx, y + s + 4, sz, null);
                    set(sx, y + s + 1, sz, "quartz_stairs[facing=south]");
                }
            }
            for (int f = 0; f < floors; f++) {
                int y = f * fh, mid = (z + z2) / 2 + 2;
                fill(x + 1, y + 1, mid, x + uw - 3, y + fh - 1, mid, "white_concrete");
                door(x + uw / 2, y, mid, "south");
            }
            fill(x, floors * fh, z - 1, x + uw - 2, floors * fh, z2, p[3]);
            fill(x + uw / 2 - 1, 1, z, x + uw / 2, 3, z, null);
            set(x + uw / 2 - 2, 3, z - 1, "sea_lantern");
        }
    }

    void market() {
        fill(0, 0, 0, w - 1, 0, d - 1, "gray_concrete");
        int park = d / 3, x1 = 3, x2 = w - 4, z1 = park, z2 = d - 4, th = 9 + v % 4;
        for (int x = 8; x < w - 8; x += 5) fill(x, 0, 4, x, 0, park - 10, "white_concrete");
        for (int x = 12; x < w - 8; x += 20) lamp(x, park / 2, 8);
        fill(x1, 0, z1, x2, 0, z2, "smooth_quartz");
        walls(x1, 1, z1, x2, th, z2, wall);
        walls(x1, th - 1, z1, x2, th - 1, z2, accent);
        for (int x = x1 + 1; x < x2; x++) if ((x - x1) % 8 != 0) fill(x, 1, z1, x, 5, z1, "glass");
        fill(x1, th + 1, z1, x2, th + 1, z2, trim);
        for (int x = x1 + 5; x < x2 - 2; x += 6) for (int z = z1 + 5; z < z2 - 2; z += 6) set(x, th + 1, z, "sea_lantern");
        for (int x = x1 + 16; x < x2 - 4; x += 18) for (int z = z1 + 14; z < z2 - 4; z += 16) { fill(x, 1, z, x, th, z, "smooth_stone"); set(x, 4, z, "sea_lantern"); }
        fill(w / 2 - 4, 1, z1, w / 2 + 4, 4, z1, null);
        fill(w / 2 - 10, 6, z1 - 5, w / 2 + 10, 6, z1 - 1, accent);
        for (int x = w / 2 - 8; x <= w / 2 + 8; x += 4) set(x, 6, z1 - 3, "sea_lantern");
    }

    void parking(int floors) {
        garden();
        for (int f = 0; f <= floors; f++) {
            int y = f * fh;
            fill(2, y, 8, w - 3, y, d - 3, "gray_concrete");
            for (int x = 6; x < w - 14; x += 4) { fill(x, y, 10, x, y, 16, "white_concrete"); fill(x, y, d - 11, x, y, d - 5, "white_concrete"); }
            walls(2, y + 1, 8, w - 3, y + 1, d - 3, f % 2 == 0 ? wall : accent);
            if (f < floors) {
                for (int x = 2; x < w - 2; x += 8) for (int z : new int[]{8, d / 2 + 6, d - 3}) fill(x, y + 1, z, x, y + fh - 1, z, trim);
                for (int x = 6; x < w - 4; x += 6) for (int z = 12; z < d - 4; z += 7) set(x, y + fh, z, "sea_lantern");
            }
        }
        fill(w / 2 - 4, 1, 8, w / 2 + 4, 1, 8, null);
        core(w - 14, d / 2, floors);
    }

    void factory() {
        garden();
        fill(2, 0, 8, w - 3, 0, d - 3, "smooth_stone");
        walls(2, 1, 8, w - 3, 14, d - 3, wall);
        walls(2, 9, 8, w - 3, 11, d - 3, glass);
        for (int x = 2; x < w - 2; x++) {
            int y = 15 + (x % 12) / 3;
            fill(x, y, 8, x, y, d - 3, trim);
            fill(x, 15, 8, x, y, 8, wall); fill(x, 15, d - 3, x, y, d - 3, wall);
            if (x % 12 == 0 && x > 2) fill(x, 15, 9, x, 18, d - 4, "glass");
        }
        for (int x = 10; x < w - 6; x += 8) for (int z = 14; z < d - 6; z += 8) set(x, 14, z, "sea_lantern");
        for (int x = 10; x < w - 14; x += 18) fill(x, 1, 8, x + 8, 7, 8, null);
        for (int i = 0; i < 2 + v % 3; i++) { walls(w - 14 - i * 9, 15, d - 12, w - 11 - i * 9, 34, d - 9, "bricks"); set(w - 13 - i * 9, 34, d - 11, "redstone_lamp[lit=true]"); }
    }

    /* ---------- aviation and military ---------- */

    int taxi() { return Math.max(32, ac * 3 / 4); }
    int runwayWidth() { return Math.max(48, ac * 9 / 10); }
    /** depth of one runway strip: taxiway + runway + grass */
    int gap() { return taxi() + runwayWidth() + 48; }

    /** large open-front hangar; openSouth: the door faces +z */
    void hangar(int x, int z, int span, int depth, boolean openSouth) {
        int height = ac / 3 + 8, x2 = x + span, z2 = z + depth, back = openSouth ? z : z2;
        fill(x, 0, z, x2, 0, z2, "smooth_stone");
        fill(x, 1, z, x + 1, height, z2, "light_gray_concrete");
        fill(x2 - 1, 1, z, x2, height, z2, "light_gray_concrete");
        fill(x, 1, back, x2, height, back, "gray_concrete");
        for (int i = 0; i < 4; i++) fill(x + i * span / 10, height + i, z, x2 - i * span / 10, height + i, z2, i == 3 ? trim : "light_gray_concrete");
        fill(x, height, openSouth ? z2 : z, x2, height, openSouth ? z2 : z, accent);
        for (int lx = x + 6; lx < x2 - 4; lx += 10) for (int lz = z + 6; lz < z2 - 4; lz += 10) set(lx, height - 1, lz, "sea_lantern");
        for (int lz = z; lz <= z2; lz += 8) { set(x + 1, 6, lz, "sea_lantern"); set(x2 - 1, 6, lz, "sea_lantern"); }
        fill(x + span / 2, 0, z, x + span / 2, 0, z2, "yellow_concrete");
    }

    /** big twin tail fighter, about 30 wide and 40 long, nose towards -z */
    void fighter(int cx, int z) {
        for (int i = 0; i < 40; i++) {
            int r = i < 4 ? 0 : i < 10 ? 1 : 2;
            fill(cx - r, 4, z + i, cx + r, 4 + Math.min(r, 1), z + i, "light_gray_concrete");
        }
        fill(cx - 1, 6, z + 9, cx + 1, 6, z + 14, "black_stained_glass");
        for (int i = 3; i <= 14; i++) for (int x : new int[]{cx - i, cx + i}) fill(x, 4, z + 17 + i, x, 4, z + 31, "gray_concrete");
        for (int i = 3; i <= 8; i++) for (int x : new int[]{cx - i, cx + i}) fill(x, 4, z + 32 + i / 2, x, 4, z + 38, "gray_concrete");
        for (int i = 0; i < 6; i++) for (int x : new int[]{cx - 3, cx + 3}) fill(x, 6 + i, z + 30 + i, x, 6 + i, z + 37, "gray_concrete");
        for (int x : new int[]{cx - 1, cx + 1}) set(x, 4, z + 40, "redstone_lamp[lit=true]");
        for (int x : new int[]{cx - 3, cx + 3}) fill(x, 1, z + 25, x, 3, z + 26, "black_concrete");
        fill(cx, 1, z + 7, cx, 3, z + 7, "black_concrete");
        set(cx - 14, 5, z + 31, "sea_lantern"); set(cx + 14, 5, z + 31, "sea_lantern");
    }

    /** large helicopter with a 32 block rotor */
    void helicopter(int cx, int z) {
        for (int i = 0; i < 18; i++) {
            int r = i < 2 || i > 15 ? 1 : 3;
            fill(cx - r, 3, z + i, cx + r, 3 + r + 1, z + i, "green_terracotta");
            if (i < 5) fill(cx - r + 1, 5, z + i, cx + r - 1, 3 + r + 1, z + i, "black_stained_glass");
        }
        fill(cx - 1, 5, z + 18, cx + 1, 6, z + 30, "green_terracotta");
        fill(cx, 6, z + 28, cx, 12, z + 31, "green_concrete");
        fill(cx + 1, 6, z + 30, cx + 1, 13, z + 30, "black_concrete");
        fill(cx, 8, z + 9, cx, 10, z + 9, "iron_block");
        fill(cx - 16, 11, z + 9, cx + 16, 11, z + 9, "black_concrete");
        fill(cx, 11, z - 7, cx, 11, z + 25, "black_concrete");
        for (int x : new int[]{cx - 4, cx + 4}) {
            fill(x, 1, z + 2, x, 1, z + 15, "gray_concrete");
            fill(x, 2, z + 4, x, 3, z + 4, "gray_concrete"); fill(x, 2, z + 13, x, 3, z + 13, "gray_concrete");
        }
        set(cx, 13, z + 31, "redstone_lamp[lit=true]");
    }

    void fuel(int cx, int cz) {
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
            int q = x * x + z * z;
            if (q > 100) continue;
            if (q > 81) fill(cx + x, 1, cz + z, cx + x, 14, cz + z, "white_concrete");
            set(cx + x, 15, cz + z, q < 4 ? "sea_lantern" : "light_gray_concrete");
        }
        fill(cx - 10, 12, cz, cx - 10, 12, cz, "red_concrete");
    }

    void apron(int x, int z, int bw, int bd) {
        fill(x, 0, z, x + bw, 0, z + bd, "gray_concrete");
        for (int lx : new int[]{x, x + bw}) for (int lz : new int[]{z, z + bd}) lamp(lx, lz, 12);
    }

    /** passenger terminal: check-in, security, departure lounge, shops, offices upstairs, baggage */
    void terminal(int x1, int z1, int x2, int z2, boolean gates) {
        if (!sees(x1 - 8, z1 - 8, x2 + 8, z2 + 90)) return;
        int th = 18, cx = (x1 + x2) / 2;
        fill(x1, 0, z1, x2, 0, z2, "smooth_quartz");
        walls(x1, 1, z1, x2, th, z2, glass);
        for (int x = x1; x <= x2; x += 8) for (int z : new int[]{z1, z2}) fill(x, 1, z, x, th, z, wall);
        for (int x = x1 - 4; x <= x2 + 4; x++) {
            int y = th + 2 + (int) Math.round(4 * Math.sin((x - x1) * Math.PI / 32.0));
            fill(x, y, z1 - 4, x, y, z2 + 4, trim);
            if (Math.floorMod(x, 6) == 3) for (int z = z1 + 3; z < z2; z += 6) set(x, y, z, "sea_lantern");
            if (Math.floorMod(x, 32) < 4) fill(x, y, z1 + 8, x, y, z2 - 8, "glass");
        }
        int dp = z2 - z1;
        // entrances
        for (int x = x1 + 12; x < x2 - 12; x += 40) fill(x, 1, z1, x + 6, 4, z1, null);
        // check-in islands with queue rails
        for (int x = x1 + 30; x < x2 - 40; x += 28) {
            int z = z1 + dp / 6;
            fill(x, 1, z, x + 14, 1, z, accent); fill(x, 1, z + 4, x + 14, 1, z + 4, accent);
            fill(x, 2, z + 2, x + 14, 4, z + 2, wall);
            set(x + 7, 5, z + 2, "sea_lantern");
        }
        // security wall with lanes
        int sz = z1 + dp * 2 / 5;
        fill(x1 + 1, 1, sz, x2 - 1, 5, sz, "light_gray_stained_glass");
        for (int x = x1 + 24; x < x2 - 24; x += 12) { fill(x, 1, sz, x + 3, 4, sz, null); walls(x - 1, 1, sz - 2, x - 1, 3, sz + 2, "iron_block"); set(x + 1, 5, sz, "sea_lantern"); }
        // departure lounge seating
        for (int x = x1 + 24; x < x2 - 30; x += 20) for (int z = z1 + dp * 3 / 5; z < z2 - 8; z += 5)
            fill(x, 1, z, x + 10, 1, z, "quartz_stairs[facing=north]");
        // shops and restaurants on both side walls
        for (int z = sz + 4; z + 12 < z2; z += 14) for (int side = 0; side < 2; side++) {
            int a = side == 0 ? x1 + 1 : x2 - 17, b = a + 16;
            walls(a, 1, z, b, 6, z + 12, "white_concrete");
            fill(a, 7, z, b, 7, z + 12, accent);
            int fx = side == 0 ? b : a;
            fill(fx, 2, z + 1, fx, 5, z + 11, "glass");
            door(fx, 0, z + 6, side == 0 ? "east" : "west");
            for (int x = a + 3; x < b; x += 5) set(x, 7, z + 6, "sea_lantern");
        }
        // upper floor offices along the front, reached by lifts and stairs
        fill(x1 + 1, 9, z1 + 1, x2 - 1, 9, z1 + 16, "smooth_stone");
        fill(x1 + 1, 10, z1 + 16, x2 - 1, 10, z1 + 16, "glass");
        for (int x = x1 + 12; x < x2 - 12; x += 12) {
            fill(x, 10, z1 + 1, x, 13, z1 + 10, "white_concrete");
            fill(x, 10, z1 + 10, x + 12 > x2 - 12 ? x : x + 11, 13, z1 + 10, "white_concrete");
            door(x + 5, 9, z1 + 10, "south");
            set(x + 6, 9, z1 + 5, "sea_lantern");
        }
        for (int x : new int[]{x1 + 3, cx - 1, x2 - 5}) for (int y : new int[]{0, 9}) {
            fill(x, y, z1 + 13, x + 1, y, z1 + 14, "sazeh:lift");
            fill(x, y + 1, z1 + 13, x + 1, y + 3, z1 + 14, null);
        }
        for (int i = 1; i <= 9; i++) for (int x : new int[]{cx - 20, cx + 18}) fill(x, i, z1 + 26 - i, x + 2, i, z1 + 26 - i, "quartz_stairs[facing=north]");
        // information desk and atrium columns
        walls(cx - 4, 1, sz - 14, cx + 4, 1, sz - 8, accent); set(cx, 1, sz - 11, "sea_lantern");
        for (int x = x1 + 40; x < x2 - 20; x += 40) for (int z = z1 + 24; z < z2 - 6; z += 24) { fill(x, 1, z, x + 1, th, z + 1, "quartz_pillar"); fill(x, 5, z, x + 1, 5, z + 1, "sea_lantern"); }
        // baggage claim loops
        for (int x = x1 + 60; x < x2 - 70; x += 60) { walls(x, 1, sz - 16, x + 20, 1, sz - 8, "black_concrete"); walls(x + 1, 1, sz - 15, x + 19, 1, sz - 9, "iron_block"); }
        // boarding gates, jet bridges and airliners
        if (!gates) return;
        for (int x = x1 + 30; x + 30 < x2; x += 60) {
            fill(x, 1, z2, x + 3, 4, z2, null);
            fill(x, 0, z2 + 1, x + 3, 0, z2 + 22, "smooth_stone");
            walls(x, 1, z2 + 1, x + 3, 4, z2 + 22, "gray_stained_glass");
            fill(x + 1, 1, z2, x + 2, 3, z2 + 22, null);
            fill(x, 5, z2 + 1, x + 3, 5, z2 + 22, trim);
            set(x + 1, 5, z2 + 11, "sea_lantern");
            plane(x + 22, z2 + 24, 56, 40, "white_concrete");
        }
    }

    /* ---------- American style airfield, air force base and airport ---------- */

    static final String[][] GLYPHS = {
        {"01110","10001","10011","10101","11001","10001","01110"}, {"00100","01100","00100","00100","00100","00100","01110"},
        {"01110","10001","00001","00010","00100","01000","11111"}, {"11110","00001","00001","01110","00001","00001","11110"},
        {"00010","00110","01010","10010","11111","00010","00010"}, {"11111","10000","11110","00001","00001","10001","01110"},
        {"00110","01000","10000","11110","10001","10001","01110"}, {"11111","00001","00010","00100","01000","01000","01000"},
        {"01110","10001","10001","01110","10001","10001","01110"}, {"01110","10001","10001","01111","00001","00010","01100"},
        {"10000","10000","10000","10000","10000","10000","11111"}, {"11110","10001","10001","11110","10100","10010","10001"}};

    /** runway designator painted flat; dir +1 is read by a pilot heading east, -1 heading west */
    void paint(int glyph, int x, int zc, int dir, int s) {
        for (int row = 0; row < 7; row++) for (int col = 0; col < 5; col++) if (GLYPHS[glyph][row].charAt(col) == '1') {
            int px = x + dir * (6 - row) * s, pz = zc + (swap ? -dir : dir) * (col - 2) * s;
            fill(Math.min(px, px + dir * (s - 1)), 0, pz - s / 2, Math.max(px, px + dir * (s - 1)), 0, pz - s / 2 + s - 1, "white_concrete");
        }
    }

    /** runway with FAA style markings from z to z + runwayWidth(); side: 0 none, 10 left, 11 right */
    void usRunway(int x1, int x2, int z, int side) {
        int rw = runwayWidth(), zc = z + rw / 2;
        fill(x1 - 40, 0, z - 8, x2 + 40, 0, z + rw + 8, "gray_concrete");
        fill(x1, 0, z, x2, 0, z + rw, "black_concrete");
        fill(x1, 0, z + 1, x2, 0, z + 2, "white_concrete"); fill(x1, 0, z + rw - 2, x2, 0, z + rw - 1, "white_concrete");
        for (int end = 0; end < 2; end++) {
            int dir = end == 0 ? 1 : -1, x = end == 0 ? x1 : x2;
            for (int s = z + 5; s < z + rw - 5; s += 5) if (Math.abs(s + 1 - zc) > 3) fill(Math.min(x + dir * 6, x + dir * 36), 0, s, Math.max(x + dir * 6, x + dir * 36), 0, s + 2, "white_concrete");
            paint(swap ? (end == 0 ? 1 : 3) : (end == 0 ? 0 : 2), x + dir * 46, zc - (swap ? 10 : 0), dir, 3);       // 0 9 heading east, 2 7 heading west
            paint(swap ? (end == 0 ? 8 : 6) : (end == 0 ? 9 : 7), x + dir * 46, zc - (swap ? 10 : 0) + (swap ? -dir : dir) * 20, dir, 3);
            if (side > 0) paint(end == 0 ? side : 21 - side, x + dir * 72, zc + dir * 10, dir, 3);
            for (int[] m : new int[][]{{150, 45, 9}, {100, 22, 3}, {210, 22, 3}, {260, 22, 3}}) for (int k : new int[]{-1, 1})
                fill(Math.min(x + dir * m[0], x + dir * (m[0] + m[1])), 0, zc + k * rw / 5 - m[2] / 2, Math.max(x + dir * m[0], x + dir * (m[0] + m[1])), 0, zc + k * rw / 5 + m[2] / 2, "white_concrete");
            for (int i = 1; i <= 6; i++) fill(x - dir * i * 6, 0, zc - 6, x - dir * i * 6, 0, zc + 6, "sea_lantern"); // approach lights
        }
        for (int x = x1 + 100; x < x2 - 100; x += 40) fill(x, 0, zc - 1, x + 22, 0, zc, "white_concrete");
        for (int x = x1; x <= x2; x += 8) { set(x, 0, z - 1, "sea_lantern"); set(x, 0, z + rw + 1, "sea_lantern"); }
    }

    void taxiway(int x1, int z1, int x2, int z2) {
        fill(x1, 0, z1, x2, 0, z2, "gray_concrete");
        if (x2 - x1 >= z2 - z1) { int m = (z1 + z2) / 2; fill(x1, 0, m, x2, 0, m, "yellow_concrete");
            for (int x = x1; x <= x2; x += 8) { set(x, 0, z1, "blue_concrete"); set(x, 0, z2, "blue_concrete"); if (x % 40 == 0) set(x, 0, m, "ochre_froglight"); } }
        else { int m = (x1 + x2) / 2; fill(m, 0, z1, m, 0, z2, "yellow_concrete"); for (int z = z1; z <= z2; z += 16) set(m, 0, z, "ochre_froglight"); }
    }

    /** street with sidewalks and a double yellow line */
    void street(int x1, int z1, int x2, int z2) {
        boolean ew = x2 - x1 >= z2 - z1;
        fill(x1, 0, z1, x2, 0, z2, "black_concrete");
        if (ew) { int m = (z1 + z2) / 2; fill(x1, 0, m, x2, 0, m, "yellow_concrete"); fill(x1, 0, z1 - 2, x2, 0, z1 - 1, "light_gray_concrete"); fill(x1, 0, z2 + 1, x2, 0, z2 + 2, "light_gray_concrete");
            for (int x = x1 + 6; x < x2; x += 32) lamp(x, z1 - 2, 7); }
        else { int m = (x1 + x2) / 2; fill(m, 0, z1, m, 0, z2, "yellow_concrete"); fill(x1 - 2, 0, z1, x1 - 1, 0, z2, "light_gray_concrete"); fill(x2 + 1, 0, z1, x2 + 2, 0, z2, "light_gray_concrete");
            for (int z = z1 + 6; z < z2; z += 32) lamp(x1 - 2, z, 7); }
    }

    void usFlag(int x, int z) {
        fill(x, 1, z, x, 32, z, "iron_block"); set(x, 33, z, "gold_block");
        for (int i = 0; i < 13; i++) fill(x + 1, 31 - i, z, x + 24, 31 - i, z, i % 2 == 0 ? "red_concrete" : "white_concrete");
        fill(x + 1, 25, z, x + 10, 31, z, "blue_concrete");
        for (int i = 2; i <= 9; i += 2) for (int y = 26; y <= 30; y += 2) set(x + i, y, z, "white_concrete");
        set(x, 0, z - 2, "sea_lantern"); set(x + 12, 0, z - 2, "sea_lantern");
    }

    /** building with a gable roof, doors and windows; roof ridge runs along x */
    void house(int x1, int z1, int bw, int bd, int floors, String body, String roof, boolean garage) {
        int x2 = x1 + bw, z2 = z1 + bd, top = floors * 5;
        if (!sees(x1 - 2, z1 - 8, x2 + 7, z2 + 2)) { h = Math.max(h, base + top + bd / 2 + 4); return; }
        for (int f = 0; f < floors; f++) {
            int y = f * 5;
            fill(x1, y, z1, x2, y, z2, "smooth_stone");
            walls(x1, y + 1, z1, x2, y + 4, z2, body);
            for (int x = x1 + 2; x + 2 < x2; x += 5) { fill(x, y + 2, z1, x + 1, y + 3, z1, "glass"); fill(x, y + 2, z2, x + 1, y + 3, z2, "glass"); }
            for (int x = x1 + 5; x < x2; x += 7) for (int z = z1 + 4; z < z2; z += 7) set(x, y + 5, z, "sea_lantern");
            if (bw > 16) { int m = (z1 + z2) / 2; fill(x1 + 1, y + 1, m - 2, x2 - 1, y + 4, m - 2, "white_concrete"); fill(x1 + 1, y + 1, m + 2, x2 - 1, y + 4, m + 2, "white_concrete");
                for (int x = x1 + 10; x + 4 < x2; x += 10) { fill(x, y + 1, z1 + 1, x, y + 4, m - 3, "white_concrete"); fill(x, y + 1, m + 3, x, y + 4, z2 - 1, "white_concrete"); door(x - 4, y, m - 2, "north"); door(x - 4, y, m + 2, "south"); } }
        }
        for (int i = 0; i <= bd / 2 + 1; i++) {
            fill(x1 - 1, top + i, z1 - 1 + i, x2 + 1, top + i, z1 - 1 + i, roof); fill(x1 - 1, top + i, z2 + 1 - i, x2 + 1, top + i, z2 + 1 - i, roof);
            if (z1 + i < z2 - i) for (int x : new int[]{x1, x2}) fill(x, top + i, z1 + i, x, top + i, z2 - i, body);
        }
        int cx = x1 + bw / 2;
        fill(cx, 1, z1, cx + 1, 3, z1, null); door(cx, 0, z1, "south"); door(cx + 1, 0, z1, "south");
        set(cx - 1, 4, z1 - 1, "sea_lantern"); set(cx + 2, 4, z1 - 1, "sea_lantern");
        if (floors > 1) for (int f = 0; f < floors - 1; f++) for (int i = 0; i < 5; i++) {
            int sx = x1 + 2 + i, sz = (z1 + z2) / 2 + (f % 2);
            fill(sx, f * 5 + i + 2, sz, sx, f * 5 + i + 4, sz, null); set(sx, f * 5 + i + 1, sz, "quartz_stairs[facing=east]");
        }
        if (garage) { fill(x2 + 1, 0, z1 - 6, x2 + 5, 0, z2 - 4, "light_gray_concrete"); }
    }

    void parkingLot(int x1, int z1, int x2, int z2) {
        fill(x1, 0, z1, x2, 0, z2, "gray_concrete");
        String[] car = {"red_concrete", "blue_concrete", "white_concrete", "black_concrete", "light_gray_concrete"};
        for (int z = z1 + 2; z + 7 < z2; z += 16) for (int x = x1 + 2; x + 4 < x2; x += 5) {
            fill(x, 0, z, x, 0, z + 6, "white_concrete");
            int k = Math.floorMod(x * 7 + z * 3, 11);
            if (k < 5) { fill(x + 1, 1, z + 1, x + 3, 1, z + 5, car[k]); fill(x + 1, 2, z + 2, x + 3, 2, z + 4, "gray_stained_glass"); }
        }
        for (int x = x1; x <= x2; x += 36) lamp(x, z1, 9);
    }

    void waterTower(int cx, int cz) {
        for (int sx : new int[]{-6, 6}) for (int sz : new int[]{-6, 6}) fill(cx + sx, 1, cz + sz, cx + sx, 28, cz + sz, "iron_block");
        for (int y = 29; y <= 40; y++) { int r = y < 32 ? 7 + (y - 29) : y > 37 ? 10 - (y - 37) * 2 : 10; disc(cx, y, cz, r, y == 34 || y == 35 ? "red_concrete" : "white_concrete"); }
        set(cx, 41, cz, "redstone_lamp[lit=true]");
    }

    /** air traffic control: slim concrete shaft with a wider glass cab */
    void atc(int cx, int cz, int height) {
        for (int y = 1; y <= height; y++) { walls(cx - 4, y, cz - 4, cx + 4, y, cz + 4, "white_terracotta"); if (y % 6 == 3) set(cx, y, cz - 4, "sea_lantern"); }
        for (int i = 0; i < 4; i++) fill(cx - 5 - i, height + 1 + i, cz - 5 - i, cx + 5 + i, height + 1 + i, cz + 5 + i, "light_gray_concrete");
        walls(cx - 8, height + 5, cz - 8, cx + 8, height + 9, cz + 8, "green_stained_glass");
        fill(cx - 9, height + 10, cz - 9, cx + 9, height + 11, cz + 9, "gray_concrete");
        set(cx, height + 9, cz, "sea_lantern");
        fill(cx, height + 12, cz, cx, height + 20, cz, "iron_block"); set(cx, height + 21, cz, "redstone_lamp[lit=true]");
        for (int y : new int[]{0, height + 4}) fill(cx, y, cz, cx + 1, y, cz + 1, "sazeh:lift");
        fill(cx, height + 5, cz, cx + 1, height + 7, cz + 1, null);
        fill(cx - 1, 1, cz - 4, cx + 1, 3, cz - 4, null);
    }

    /** hardened aircraft shelter: thick concrete arch, open towards -z */
    void shelter(int x, int z) {
        int span = ac + 12, depth = ac + 20;
        if (!sees(x, z - 40, x + span, z + depth)) { h = Math.max(h, base + ac / 3 + 16); return; }
        int mid = x + span / 2, top = ac / 3 + 12;
        fill(x, 0, z, x + span, 0, z + depth, "light_gray_concrete");
        for (int px = x; px <= x + span; px++) {
            double n = (px - mid) / (span / 2.0);
            int y = 5 + (int) Math.round((top - 5) * Math.sqrt(Math.max(0, 1 - n * n)));
            fill(px, Math.abs(n) > 0.93 ? 1 : y - 2, z, px, y, z + depth, "smooth_stone");
            fill(px, 1, z + depth, px, y, z + depth, "stone");
            if ((px - x) % 10 == 5) for (int pz = z + 6; pz < z + depth; pz += 12) set(px, y - 3, pz, "sea_lantern");
        }
        fill(mid, 0, z - 40, mid, 0, z + depth - 6, "yellow_concrete");
    }

    /** earth covered munitions igloo */
    void igloo(int x, int z) {
        for (int i = -12; i <= 12; i++) {
            int y = (int) Math.round(8 * Math.sqrt(1 - i * i / 170.0));
            fill(x + i, 1, z, x + i, y, z + 24, "grass_block");
            if (Math.abs(i) < 7) fill(x + i, 1, z, x + i, 5, z + 22, "air");
            if (Math.abs(i) < 9) fill(x + i, 1, z, x + i, Math.abs(i) < 4 ? 5 : 7, z, Math.abs(i) < 4 ? "iron_block" : "smooth_stone");
        }
        set(x, 6, z, "redstone_lamp[lit=true]"); set(x, 4, z + 11, "sea_lantern");
    }

    void patriot(int x, int z) {
        fill(x, 0, z, x + 100, 0, z + 80, "gray_concrete");
        walls(x, 1, z, x + 100, 4, z + 80, "coarse_dirt"); fill(x + 42, 1, z, x + 58, 4, z, null);
        for (int i = 0; i < 4; i++) {
            int lx = x + 12 + i * 22, lz = z + 45;
            fill(lx, 1, lz, lx + 8, 2, lz + 16, "green_terracotta");
            for (int k = 0; k < 10; k++) fill(lx + 1, 3 + k / 2, lz + 3 + k, lx + 7, 6 + k / 2, lz + 3 + k, "green_concrete");
            set(lx + 4, 1, lz - 2, "sea_lantern");
        }
        fill(x + 40, 1, z + 12, x + 60, 3, z + 22, "green_terracotta"); fill(x + 44, 4, z + 16, x + 56, 14, z + 17, "green_concrete"); set(x + 50, 15, z + 16, "redstone_lamp[lit=true]");
    }

    void radome(int cx, int cz) {
        walls(cx - 8, 1, cz - 8, cx + 8, 12, cz + 8, "white_terracotta"); fill(cx - 8, 13, cz - 8, cx + 8, 13, cz + 8, "light_gray_concrete");
        for (int i = -8; i <= 12; i++) disc(cx, 22 + i, cz, (int) Math.round(Math.sqrt(144 - i * i)), "white_concrete");
        set(cx, 35, cz, "redstone_lamp[lit=true]");
    }

    void usFence() {
        if (!fence) return;
        walls(0, 1, 0, w - 1, 5, d - 1, "iron_bars");
        for (int x = 0; x < w; x += 10) { fill(x, 1, 0, x, 6, 0, "light_gray_concrete"); fill(x, 1, d - 1, x, 6, d - 1, "light_gray_concrete"); }
        for (int z = 0; z < d; z += 10) { fill(0, 1, z, 0, 6, z, "light_gray_concrete"); fill(w - 1, 1, z, w - 1, 6, z, "light_gray_concrete"); }
    }

    /** main gate: canopy over inspection lanes, guard booths, zigzag barriers, visitor centre */
    void usGate(int cx) {
        fill(cx - 24, 1, 0, cx + 24, 6, 0, null);
        fill(cx - 30, 10, 14, cx + 30, 11, 34, "white_terracotta");
        fill(cx - 30, 12, 14, cx + 30, 12, 34, "brown_terracotta");
        for (int x = cx - 28; x <= cx + 28; x += 8) for (int z = 18; z <= 30; z += 6) set(x, 10, z, "sea_lantern");
        for (int x : new int[]{cx - 29, cx - 14, cx + 14, cx + 29}) fill(x, 1, 16, x, 9, 16, "iron_block");
        for (int x : new int[]{cx - 14, cx + 12}) { walls(x, 1, 22, x + 3, 4, 28, "white_terracotta"); walls(x, 2, 22, x + 3, 3, 28, "glass"); fill(x, 5, 22, x + 3, 5, 28, "brown_terracotta"); door(x + 1, 0, 28, "north"); }
        for (int i = 0; i < 4; i++) for (int side = -1; side <= 1; side += 2) { int x = cx + side * (i % 2 == 0 ? 6 : 14); fill(x - 3, 1, 48 + i * 12, x + 3, 2, 49 + i * 12, "smooth_stone"); set(x, 3, 48 + i * 12, "redstone_lamp[lit=true]"); }
        house(cx - 90, 24, 36, 18, 1, "white_terracotta", "brown_terracotta", false);
        parkingLot(cx - 96, 52, cx - 44, 84);
        for (int x : new int[]{cx + 42, cx + 46}) fill(x, 1, 20, x, 5, 40, "stone_bricks");
    }

    void helipadRow(int x, int z, int count) {
        int r = ac / 2 + 8;
        for (int i = 0; i < count; i++) helipad(x + i * (2 * r + 16) + r, z + r, r);
    }

    /** covered, lit walkway that ties the buildings into one complex */
    void walkway(int x1, int z1, int x2, int z2) {
        boolean ew = x2 - x1 >= z2 - z1;
        fill(x1, 0, z1, x2, 0, z2, "smooth_stone");
        if (ew) { fill(x1, 1, z1, x2, 3, z1, "glass"); fill(x1, 1, z2, x2, 3, z2, "glass"); }
        else { fill(x1, 1, z1, x1, 3, z2, "glass"); fill(x2, 1, z1, x2, 3, z2, "glass"); }
        fill(x1, 4, z1, x2, 4, z2, "brown_terracotta");
        for (int x = x1 + 2; x < x2; x += ew ? 7 : 99) set(x, 4, (z1 + z2) / 2, "sea_lantern");
        if (!ew) for (int z = z1 + 2; z < z2; z += 6) set((x1 + x2) / 2, 4, z, "sea_lantern");
    }

    /** hangar whose door faces east (+x) or west */
    void sideHangar(int x, int z, int span, int depth, boolean openEast) {
        if (!sees(x, z, x + depth, z + span)) { h = Math.max(h, base + ac / 3 + 16); return; }
        swap = true; hangar(z, x, span, depth, openEast); swap = false;
    }

    /**
     * Runways run north-south through the middle. Both sides have missile silos and fighter positions.
     * South-west corner: command centre, army chief, armoury, control tower, underground entrance.
     * South-east corner: helipads.
     */
    void army(int floors) {
        int tw = taxi(), rw = runwayWidth(), n = runways > 0 ? runways : 3, strip = rw + tw + 24;
        int band = n * strip + 2 * tw, side = 420;
        w = Math.max(w, band + 2 * side);
        int bx0 = (w - band) / 2, bx1 = bx0 + band, hd = ac + 30, span = ac + 40, south = d - 460, f = Math.min(3, floors);
        fill(0, 0, 0, w - 1, 0, d - 1, "light_gray_concrete");
        fill(bx0, 0, 20, bx1, 0, d - 21, "grass_block");
        usFence();
        // runways in the middle
        swap = true;
        for (int i = 0; i < n; i++) {
            int x = bx0 + tw + i * strip;
            usRunway(100, d - 101, x + tw + 12, 0);
            fill(40, 0, x, d - 41, 0, x + tw, "gray_concrete");
            fill(40, 0, x + tw / 2, d - 41, 0, x + tw / 2, "yellow_concrete");
        }
        swap = false;
        for (int z : new int[]{40, d / 3, 2 * d / 3, d - 40 - tw}) taxiway(bx0 - 8, z, bx1 + 8, z + tw);
        // both sides: silos in the north, then fighter positions facing the runways
        for (int s = 0; s < 2; s++) {
            boolean west = s == 0;
            int outer = west ? 24 : w - 24 - hd, court = west ? 40 : w - 330;
            walls(court, 1, 40, court + 290, 3, 240, "smooth_stone");
            fill(court + 130, 1, 240, court + 160, 3, 240, null);
            for (int i = 0; i < 4; i++) for (int j = 0; j < 2; j++) silo(court + 45 + i * 66, 95 + j * 90);
            street(16, 262, bx0 - 16, 272);
            for (int z = 290; z + span <= south - 10; z += span + 16) {
                sideHangar(outer, z, span, hd, west);
                int a0 = west ? outer + hd + 16 : bx1 + tw, a1 = west ? bx0 - tw : outer - 16, mz = z + span / 2;
                if (!west) { a0 = bx1 + 12; a1 = outer - 16; } else { a0 = outer + hd + 16; a1 = bx0 - 12; }
                if (a1 - a0 > ac + 4) {   // open parking spot in front of the hangar
                    int px = (a0 + a1 - ac) / 2;
                    walls(px, 0, mz - ac / 2, px + ac, 0, mz + ac / 2, "yellow_concrete");
                    set(px, 0, mz - ac / 2, "sea_lantern"); set(px + ac, 0, mz + ac / 2, "sea_lantern");
                }
                if (west) fill(outer + hd, 0, mz, bx0, 0, mz, "yellow_concrete");
                else fill(bx1, 0, mz, outer, 0, mz, "yellow_concrete");
            }
            street(16, south, bx0 - 16, south + 10);
        }
        street(16, south, bx0 - 16, south + 10);
        street(bx1 + 16, south, w - 17, south + 10);
        // south-west: command centre (buildings stay east of the underground ramp and lifts)
        int c = 60;
        house(c, south + 40, 120, 40, f, "white_terracotta", "brown_terracotta", false);        // command centre
        usFlag(c + 48, south + 22);
        house(c + 150, south + 40, 60, 30, 2, "smooth_quartz", "gray_concrete", false);        // army chief
        house(c + 236, south + 40, 90, 34, 1, "stone_bricks", "deepslate_tiles", false);        // armoury
        for (int i = 0; i < 9; i++) { fill(c + 242 + i * 9, 1, south + 52, c + 242 + i * 9, 3, south + 70, "iron_bars"); set(c + 246 + i * 9, 1, south + 66, "barrel"); }
        walls(c + 232, 1, south + 34, c + 330, 4, south + 80, "iron_bars"); fill(c + 272, 1, south + 34, c + 290, 4, south + 34, null);
        for (int i = 0; i < 3; i++) house(c + i * 112, south + 130, 90, 26, f, "white_terracotta", "brown_terracotta", false);
        for (int i = 0; i < 3; i++) house(c + i * 112, south + 200, 90, 26, f, "white_terracotta", "brown_terracotta", false);
        walkway(c, south + 108, c + 320, south + 114);
        parkingLot(c, south + 260, c + 200, south + 340);
        for (int i = 0; i < 5; i++) tank(c + 230 + i * 16, south + 280);
        atc(bx0 - 44, south + 120, 50);
        underground(40, south + 90, 40, 32);
        // south-east: helipads with their hangars
        int r = ac / 2 + 8, gap = 2 * r + 18;
        for (int x = bx1 + 24; x + 2 * r < w - 20; x += gap) for (int z = south + 30; z + 2 * r < d - 110; z += gap) helipad(x + r, z + r, r);
        for (int x = bx1 + 24; x + ac + 16 < w - 20; x += ac + 28) hangar(x, d - 96, ac + 16, 70, false);
        // main gate in the south wall, next to the command centre
        int gx = Math.max(80, bx0 - 120);
        fill(gx - 16, 1, d - 1, gx + 16, 8, d - 1, null);
        for (int x : new int[]{gx - 19, gx + 17}) { fill(x, 1, d - 4, x + 2, 12, d - 1, "smooth_stone"); set(x + 1, 13, d - 2, "sea_lantern"); }
        fill(gx - 16, 10, d - 3, gx + 16, 11, d - 2, "brown_terracotta");
        street(gx - 7, south + 12, gx + 7, d - 1);
    }

    /** long airliner or jet parked along any horizontal direction (ux, uz points from nose to tail) */
    void liner(int nx, int nz, int ux, int uz, String stripe) {
        if (!sees(nx - 66, nz - 66, nx + 66, nz + 66)) return;
        for (int i = 0; i < 56; i++) {
            int r = i < 2 ? 1 : i < 6 ? 2 : i > 48 ? 2 : 3;
            for (int s = -r; s <= r; s++) for (int y = 0; y <= r + 1; y++) {
                if (Math.abs(s) == r && (y == 0 || y == r + 1)) continue;
                set(nx + ux * i - uz * s, 3 + y, nz + uz * i + ux * s, y == 2 && i > 6 && i < 50 ? stripe : i < 4 && y >= r ? "black_stained_glass" : "white_concrete");
            }
        }
        for (int s = 4; s <= 24; s++) for (int side = -1; side <= 1; side += 2) for (int i = 20 + s / 2; i <= 36 + s / 6; i++)
            set(nx + ux * i - uz * s * side, 4, nz + uz * i + ux * s * side, "light_gray_concrete");
        for (int s = -10; s <= 10; s++) for (int i = 50; i <= 54; i++) set(nx + ux * i - uz * s, 6, nz + uz * i + ux * s, "light_gray_concrete");
        for (int k = 0; k < 10; k++) for (int i = 46 + k / 2; i <= 54; i++) set(nx + ux * i, 7 + k, nz + uz * i, k > 4 ? stripe : "white_concrete");
        for (int s : new int[]{-10, 10}) for (int i = 20; i <= 27; i++) for (int y = 1; y <= 3; y++) set(nx + ux * i - uz * s, y, nz + uz * i + ux * s, "gray_concrete");
        for (int s : new int[]{-3, 3}) for (int y = 1; y <= 2; y++) set(nx + ux * 30 - uz * s, y, nz + uz * 30 + ux * s, "black_concrete");
        set(nx + ux * 6, 1, nz + uz * 6, "black_concrete"); set(nx + ux * 6, 2, nz + uz * 6, "black_concrete");
    }

    /** midfield concourse running north-south with gates and airliners on both sides */
    void concourse(int x, int z1, int z2, int letter) {
        int cw = 34;
        if (!sees(x - 90, z1 - 10, x + cw + 90, z2 + 10)) { h = Math.max(h, base + 20); return; }
        fill(x, 0, z1, x + cw, 0, z2, "smooth_quartz");
        walls(x, 1, z1, x + cw, 11, z2, "light_blue_stained_glass");
        for (int z = z1; z <= z2; z += 8) for (int px : new int[]{x, x + cw}) fill(px, 1, z, px, 11, z, "white_concrete");
        fill(x - 2, 12, z1 - 2, x + cw + 2, 12, z2 + 2, "white_concrete");
        fill(x + 8, 13, z1 + 8, x + cw - 8, 13, z2 - 8, "light_gray_concrete");
        for (int z = z1 + 4; z < z2; z += 6) for (int px = x + 5; px < x + cw; px += 8) set(px, 12, z, "sea_lantern");
        for (int z = z1 + 10; z < z2 - 10; z += 6) { fill(x + 3, 1, z, x + 9, 1, z, "quartz_stairs[facing=north]"); fill(x + cw - 9, 1, z, x + cw - 3, 1, z, "quartz_stairs[facing=north]"); }
        for (int z = z1 + 40; z + 14 < z2 - 20; z += 70) { walls(x + 12, 1, z, x + cw - 12, 5, z + 14, "white_concrete"); fill(x + 12, 6, z, x + cw - 12, 6, z + 14, "blue_concrete"); door(x + 12, 0, z + 7, "east"); door(x + cw - 12, 0, z + 7, "west"); set(x + cw / 2, 6, z + 7, "sea_lantern"); }
        int gate = 0;
        for (int z = z1 + 40; z < z2 - 30; z += 68, gate++) for (int side = -1; side <= 1; side += 2) {
            int wx = side < 0 ? x : x + cw, ex = wx + side * 18;
            fill(wx, 1, z, wx, 4, z + 2, null);
            fill(Math.min(wx, ex), 0, z, Math.max(wx, ex), 0, z + 2, "smooth_stone");
            walls(Math.min(wx + side, ex), 1, z - 1, Math.max(wx + side, ex), 4, z + 3, "gray_stained_glass");
            fill(Math.min(wx, ex), 1, z, Math.max(wx, ex), 3, z + 2, null);
            fill(Math.min(wx, ex), 5, z - 1, Math.max(wx, ex), 5, z + 3, "light_gray_concrete");
            liner(wx + side * 20, z + 8, side, 0, new String[]{"blue_concrete", "red_concrete", "cyan_concrete", "orange_concrete"}[(gate + letter) % 4]);
            fill(wx + side * 2, 0, z + 8, wx + side * 82, 0, z + 8, "yellow_concrete");
        }
    }

    void garage(int x, int z, int bw, int bd) {
        if (!sees(x, z, x + bw, z + bd)) { h = Math.max(h, base + 36); return; }
        for (int f = 0; f <= 5; f++) {
            fill(x, f * 5, z, x + bw, f * 5, z + bd, "light_gray_concrete");
            walls(x, f * 5 + 1, z, x + bw, f * 5 + 1, z + bd, "white_concrete");
            if (f < 5) { for (int px = x; px <= x + bw; px += 12) for (int pz = z; pz <= z + bd; pz += 14) fill(px, f * 5 + 1, pz, px, f * 5 + 4, pz, "smooth_stone");
                for (int px = x + 6; px < x + bw; px += 12) for (int pz = z + 7; pz < z + bd; pz += 14) set(px, f * 5 + 5, pz, "sea_lantern"); }
        }
        core(x + 4, z + 6, 5);
    }

    /** American hub airport: parallel runways north and south, terminal and midfield concourses between them */
    void airport(int floors) {
        int tw = taxi(), rw = runwayWidth(), strip = rw + tw + 60, n = runways > 0 ? runways : 4;
        int top = (n + 1) / 2, bottom = n - top;
        d = Math.max(d, n * strip + 520);
        fill(0, 0, 0, w - 1, 0, d - 1, "grass_block");
        for (int i = 0; i < top; i++) { int z = 20 + i * strip; usRunway(100, w - 101, z, top > 1 ? 10 + i : 0); taxiway(60, z + rw + 20, w - 61, z + rw + 20 + tw); }
        for (int i = 0; i < bottom; i++) { int z = d - 20 - rw - i * strip; usRunway(100, w - 101, z, bottom > 1 ? 11 - i : 0); taxiway(60, z - 20 - tw, w - 61, z - 20); }
        int m1 = 20 + top * strip, m2 = d - 20 - bottom * strip;
        for (int x : new int[]{100, w / 3, 2 * w / 3, w - 101 - tw}) { taxiway(x, 20 + rw, x + tw, m1); taxiway(x, m2, x + tw, d - 20); }
        // landside: access road loop, curbside, parking garages
        int lw = Math.min(520, w / 4), zc = (m1 + m2) / 2, tz1 = m1 + 30, tz2 = m2 - 30;
        fill(10, 0, m1, lw, 0, m2, "light_gray_concrete");
        street(0, zc - 8, 150, zc + 8);
        street(150, tz1, 164, tz2);
        fill(166, 0, tz1, 180, 0, tz2, "smooth_stone");
        garage(30, tz1, 100, Math.max(40, zc - 24 - tz1));
        garage(30, zc + 24, 100, Math.max(40, tz2 - zc - 24));
        int tx2 = lw - 30;
        terminal(182, tz1, tx2, tz2, false);
        for (int z = tz1 + 20; z < tz2; z += 40) { fill(164, 9, z, 182, 9, z + 10, "white_concrete"); set(173, 9, z + 5, "sea_lantern"); fill(165, 1, z, 165, 8, z, "iron_block"); }
        usFlag(132, zc - 40);
        atc(lw + 40, zc - 10, 70);
        // midfield apron and concourses, linked to the terminal by a lit underground-style walkway on the surface
        fill(lw, 0, m1, w - 120, 0, m2, "light_gray_concrete");
        int gap = 2 * 82 + tw, letter = 0;
        for (int x = lw + 150; x + 120 < w - 120; x += 34 + gap, letter++) concourse(x, m1 + 36, m2 - 36, letter);
        int end = lw + 150 + Math.max(0, letter - 1) * (34 + gap);
        walls(tx2, 1, zc - 4, end, 5, zc + 4, "white_concrete"); fill(tx2, 1, zc - 3, end, 4, zc + 3, "air"); fill(tx2, 6, zc - 4, end, 6, zc + 4, "light_gray_concrete");
        fill(tx2, 0, zc - 3, end, 0, zc + 3, "smooth_quartz");
        for (int x = tx2 + 3; x < end; x += 6) set(x, 6, zc, "sea_lantern");
        // cargo and maintenance at the far end
        for (int z = m1 + 20; z + 100 < m2; z += 120) arch(w - 112, 0, z, 90, 90, 18, false);
        usFence();
        fill(0, 1, zc - 9, 0, 6, zc + 9, null);
    }

    void arch(int x1, int y0, int z1, int hw, int hd, int rise, boolean openFront) {
        int x2 = x1 + hw, z2 = z1 + hd, mid = (x1 + x2) / 2;
        fill(x1, y0, z1, x2, y0, z2, "smooth_stone");
        for (int x = x1; x <= x2; x++) {
            double n = (x - mid) / (hw / 2.0);
            int y = y0 + 4 + (int) Math.round(rise * Math.sqrt(Math.max(0, 1 - n * n)));
            fill(x, y0 + 1, z1, x, y - 1, z2, "air");
            fill(x, y - (int) Math.min(2, Math.abs(n) * 3), z1, x, y, z2, x % 8 == 0 ? accent : "light_gray_concrete");
            fill(x, y0 + 1, z2, x, y, z2, "gray_concrete");
            if (!openFront) fill(x, y0 + 1, z1, x, y, z1, "gray_concrete");
            if (x % 8 == 4) for (int z = z1 + 4; z < z2; z += 8) set(x, y - 2, z, "sea_lantern");
        }
        fill(x1, y0 + 1, z1, x1, y0 + 5, z2, "light_gray_concrete");
        fill(x2, y0 + 1, z1, x2, y0 + 5, z2, "light_gray_concrete");
    }

    void helipad(int cx, int cz, int r) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            int q = x * x + z * z;
            if (q <= r * r) set(cx + x, 0, cz + z, q > (r - 2) * (r - 2) ? "yellow_concrete" : "black_concrete");
            if (q <= r * r && q > (r - 1) * (r - 1) && (x + z) % 3 == 0) set(cx + x, 0, cz + z, "sea_lantern");
        }
        int s = r / 2;
        fill(cx - s, 0, cz - s, cx - s + 1, 0, cz + s, "white_concrete");
        fill(cx + s - 1, 0, cz - s, cx + s, 0, cz + s, "white_concrete");
        fill(cx - s, 0, cz - 1, cx + s, 0, cz, "white_concrete");
    }

    void tank(int x, int z) {
        for (int tx : new int[]{x, x + 5}) { fill(tx, 1, z, tx + 1, 2, z + 10, "black_concrete"); }
        fill(x + 1, 2, z + 1, x + 5, 3, z + 9, "green_terracotta");
        fill(x + 2, 4, z + 3, x + 4, 5, z + 7, "green_concrete");
        fill(x + 3, 4, z - 3, x + 3, 4, z + 2, "gray_concrete");
        set(x + 1, 3, z + 1, "sea_lantern"); set(x + 5, 3, z + 1, "sea_lantern");
    }

    void sam(int cx, int cz) {
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            int q = x * x + z * z;
            if (q <= 81) set(cx + x, 0, cz + z, "gray_concrete");
            if (q <= 100 && q > 72 && Math.abs(x) > 2) fill(cx + x, 1, cz + z, cx + x, 2, cz + z, "smooth_sandstone");
        }
        fill(cx - 2, 1, cz - 2, cx + 2, 2, cz + 2, "green_terracotta");
        for (int i = 0; i < 6; i++) for (int x : new int[]{-2, 0, 2}) set(cx + x, 3 + i, cz - 2 + i, i == 5 ? "red_concrete" : "white_concrete");
        for (int x : new int[]{-8, 8}) set(cx + x, 3, cz, "sea_lantern");
    }

    void radar(int cx, int cz) {
        walls(cx - 3, 1, cz - 3, cx + 3, 10, cz + 3, "light_gray_concrete");
        for (int x = -7; x <= 7; x++) for (int y = -7; y <= 7; y++) if (x * x + y * y <= 49)
            set(cx + x, 18 + y, cz + (x * x + y * y) / 20, x * x + y * y > 36 ? "gray_concrete" : "white_concrete");
        fill(cx, 11, cz + 1, cx, 18, cz + 1, "iron_block");
        set(cx, 26, cz + 2, "redstone_lamp[lit=true]");
    }

    void tower(int cx, int cz, int height) {
        walls(cx - 3, 1, cz - 3, cx + 3, height, cz + 3, wall);
        for (int y = 4; y < height; y += 5) set(cx, y, cz - 3, "sea_lantern");
        fill(cx - 6, height + 1, cz - 6, cx + 6, height + 1, cz + 6, trim);
        walls(cx - 6, height + 2, cz - 6, cx + 6, height + 5, cz + 6, glass);
        fill(cx - 7, height + 6, cz - 7, cx + 7, height + 6, cz + 7, "gray_concrete");
        set(cx, height + 5, cz, "sea_lantern");
        fill(cx, height + 7, cz, cx, height + 13, cz, "iron_block");
        set(cx, height + 14, cz, "redstone_lamp[lit=true]");
        for (int y = 0; y <= height + 1; y += height + 1) fill(cx, y, cz, cx + 1, y, cz + 1, "sazeh:lift");
        fill(cx, height + 2, cz, cx + 1, height + 3, cz + 1, null);
        fill(cx - 1, 1, cz - 3, cx + 1, 3, cz - 3, null);
    }

    void perimeter() {
        if (!fence) return;
        walls(0, 1, 0, w - 1, 7, d - 1, "stone_bricks");
        walls(0, 8, 0, w - 1, 9, d - 1, "iron_bars");
        for (int x = 0; x < w; x += 8) { set(x, 10, 0, "sea_lantern"); set(x, 10, d - 1, "sea_lantern"); }
        for (int z = 0; z < d; z += 8) { set(0, 10, z, "sea_lantern"); set(w - 1, 10, z, "sea_lantern"); }
        gate(w / 2);
        for (int x : new int[]{1, w - 10}) for (int z : new int[]{1, d - 10}) {
            for (int px : new int[]{x, x + 8}) for (int pz : new int[]{z, z + 8}) fill(px, 1, pz, px, 18, pz, "deepslate_bricks");
            fill(x, 14, z, x + 8, 14, z + 8, "polished_andesite");
            walls(x, 15, z, x + 8, 15, z + 8, "iron_bars");
            fill(x - 1, 19, z - 1, x + 9, 19, z + 9, "green_concrete");
            set(x + 4, 18, z + 4, "sea_lantern");
        }
    }

    /** main entrance: two pylons, lit arch, guard houses with doors, raised barrier */
    void gate(int cx) {
        fill(cx - 9, 1, 0, cx + 9, 9, 0, null);
        fill(cx - 8, 0, 0, cx + 8, 0, 24, "gray_concrete");
        for (int x : new int[]{cx - 11, cx + 9}) { fill(x, 1, 0, x + 2, 14, 3, "deepslate_bricks"); set(x + 1, 15, 1, "sea_lantern"); }
        fill(cx - 8, 11, 1, cx + 8, 13, 2, "gray_concrete");
        for (int x = cx - 7; x <= cx + 7; x += 2) set(x, 12, 0, "sea_lantern");
        for (int x : new int[]{cx - 20, cx + 13}) {
            walls(x, 1, 5, x + 7, 4, 11, wall);
            walls(x, 2, 5, x + 7, 3, 11, glass);
            fill(x, 5, 5, x + 7, 5, 11, "gray_concrete");
            set(x + 3, 5, 8, "sea_lantern");
            door(x + 4, 0, 11, "north");
        }
        for (int i = 0; i < 7; i++) set(cx - 8, 3 + i, 9, i % 2 == 0 ? "red_concrete" : "white_concrete");
        fill(cx - 8, 1, 9, cx - 8, 2, 9, "black_concrete");
    }

    /** parked fighter jet (about 25 x 28) or airliner (about 45 x 44), nose towards -z */
    void plane(int cx, int z, int len, int span, String body) {
        for (int i = 0; i < len; i++) {
            int r = i < 3 || i > len - 4 ? 0 : len > 35 ? 2 : 1;
            for (int x = -r; x <= r; x++) for (int y = 0; y <= r; y++) set(cx + x, 3 + y, z + i, i < 6 && y == r ? "black_stained_glass" : body);
        }
        for (int i = 0; i < span / 2; i++) fill(cx - i, 3, z + len / 3 + i / 2, cx - i, 3, z + len / 3 + i / 2 + 5 - i * 4 / span, "light_gray_concrete");
        for (int i = 0; i < span / 2; i++) fill(cx + i, 3, z + len / 3 + i / 2, cx + i, 3, z + len / 3 + i / 2 + 5 - i * 4 / span, "light_gray_concrete");
        fill(cx - span / 5, 3, z + len - 5, cx + span / 5, 3, z + len - 3, "light_gray_concrete");
        for (int i = 0; i < 6; i++) fill(cx, 4 + i, z + len - 7 + i / 2, cx, 4 + i, z + len - 2, i > 3 ? "red_concrete" : body);
        for (int x : new int[]{-2, 2}) fill(cx + x, 1, z + len / 2, cx + x, 2, z + len / 2, "black_concrete");
        fill(cx, 1, z + 5, cx, 2, z + 5, "black_concrete");
        set(cx - span / 2 + 1, 4, z + len / 3 + span / 4, "sea_lantern"); set(cx + span / 2 - 1, 4, z + len / 3 + span / 4, "sea_lantern");
    }

    /** 20 underground halls (5 x 4) joined by lit corridors, with elevators and a vehicle ramp */
    void underground(int ox, int oz, int sw, int sd) {
        int y = -15;
        for (int j = 0; j < 4; j++) {
            int z = oz + j * (sd + 12);
            fill(ox - 10, y - 1, z + sd + 1, ox + 5 * (sw + 4), y + 8, z + sd + 11, "deepslate_bricks");
            fill(ox - 9, y + 1, z + sd + 2, ox + 5 * (sw + 4) - 1, y + 7, z + sd + 10, "air");
            for (int x = ox - 6; x < ox + 5 * (sw + 4); x += 5) { set(x, y, z + sd + 6, "sea_lantern"); set(x, y + 8, z + sd + 6, "sea_lantern"); }
            for (int i = 0; i < 5; i++) {
                int x = ox + i * (sw + 4);
                arch(x, y, z, sw, sd, 4, false);
                fill(x + sw / 2 - 4, y + 1, z + sd, x + sw / 2 + 4, y + 5, z + sd + 1, "air");
                for (int k = x + 4; k < x + sw; k += 8) fill(k, y, z + 4, k, y, z + sd - 4, "yellow_concrete");
            }
        }
        // spine corridor linking the four rows
        fill(ox - 20, y - 1, oz, ox - 10, y + 8, oz + 4 * (sd + 12), "deepslate_bricks");
        fill(ox - 19, y + 1, oz + 1, ox - 9, y + 7, oz + 4 * (sd + 12) - 2, "air");
        for (int z = oz + 3; z < oz + 4 * (sd + 12); z += 5) set(ox - 15, y, z, "sea_lantern");
        for (int j = 0; j < 4; j++) {
            int z = oz + j * (sd + 12) + sd + 4;
            for (int yy : new int[]{y, 0}) fill(ox - 8, yy, z, ox - 7, yy, z + 1, "sazeh:lift");
            walls(ox - 9, 1, z - 1, ox - 6, 4, z + 2, "gray_concrete");
            fill(ox - 8, 1, z + 2, ox - 7, 3, z + 2, null);
            fill(ox - 9, 5, z - 1, ox - 6, 5, z + 2, "sea_lantern");
        }
        // ramp: from the surface down to the spine
        for (int i = 0; i <= 30; i++) {
            int level = -(i / 2), z = oz - 30 + i;
            fill(ox - 19, level + 1, z, ox - 11, level + 6, z, "air");
            fill(ox - 19, level - (i % 2), z, ox - 11, level - (i % 2), z, i % 2 == 1 ? "smooth_stone" : "gray_concrete");
            if (i % 2 == 1) fill(ox - 19, level, z, ox - 11, level, z, "smooth_stone_slab");
            if (i % 5 == 0) { set(ox - 20, level + 1, z, "sea_lantern"); set(ox - 10, level + 1, z, "sea_lantern"); }
        }
    }

    void silo(int cx, int cz) {
        for (int y = -22; y <= 0; y++) for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            int q = x * x + z * z;
            if (q <= 49) set(cx + x, y, cz + z, y == -22 ? "polished_deepslate" : "air");
            else if (q <= 81) set(cx + x, y, cz + z, y == 0 ? "yellow_concrete" : y % 6 == 0 && q <= 64 ? "sea_lantern" : "deepslate_tiles");
        }
        for (int y = -21; y <= -3; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
            if (Math.abs(x) + Math.abs(z) <= 3) set(cx + x, y, cz + z, y % 7 == 0 ? "red_concrete" : "white_concrete");
        fill(cx - 1, -2, cz - 1, cx + 1, -1, cz + 1, "red_concrete");
        set(cx, 0, cz, "red_concrete");
    }

    void bunkers() {
        fill(0, 0, 0, w - 1, 0, d - 1, "coarse_dirt");
        underground(24, 32, (w - 30) / 5 - 4, (d - 36) / 4 - 12);
        helipad(w / 2, 14, 10);
    }

    void hangarSite() {
        fill(0, 0, 0, w - 1, 0, d - 1, "light_gray_concrete");
        arch(3, 0, 16, w - 7, d - 20, 12 + v, true);
        for (int x = 8; x < w - 4; x += 12) lamp(x, 4, 8);
        fill(w / 2, 0, 0, w / 2, 0, d - 8, "yellow_concrete");
    }

    void airDefense() {
        fill(0, 0, 0, w - 1, 0, d - 1, "coarse_dirt");
        perimeter();
        int n = 3 + v % 4;
        for (int i = 0; i < n; i++) sam(w / 2 + (int) (w * 0.3 * Math.cos(i * 2 * Math.PI / n)), d / 2 + (int) (d * 0.3 * Math.sin(i * 2 * Math.PI / n)));
        radar(w / 2, d / 2);
    }

    void tankBase() {
        fill(0, 0, 0, w - 1, 0, d - 1, "coarse_dirt");
        perimeter();
        for (int i = 0; i < (w - 30) / 16; i++) {
            int x = 16 + i * 16;
            tank(x + 3, 22);
            arch(x, 0, d - 36, 13, 22, 6, true);
            tank(x + 3, d - 30);
            fill(x, 0, 44, x + 13, 0, 60, "gray_concrete");
            tank(x + 3, 46);
            lamp(x, 40, 6);
        }
    }

    void heliport() {
        fill(0, 0, 0, w - 1, 0, d - 1, "gray_concrete");
        for (int i = 0; i < 4; i++) helipad(w / 4 + i % 2 * w / 2, d / 4 + i / 2 * d / 2, 12 + v % 4);
        tower(w / 2, d / 2, 14 + v);
        perimeter();
    }

    void stadium() {
        fill(0, 0, 0, w - 1, 0, d - 1, "smooth_stone");
        double rx = w / 2.0 - 3, rz = d / 2.0 - 3;
        for (int x = wx0; x < Math.min(w, wx1); x++) for (int z = wz0; z < Math.min(d, wz1); z++) {
            double e = Math.hypot((x - w / 2.0) / rx, (z - d / 2.0) / rz);
            if (e > 1) continue;
            if (e < 0.55) set(x, 0, z, (x / 8) % 2 == 0 ? "lime_concrete" : "green_concrete");
            else {
                int y = (int) ((e - 0.55) * 50);
                if (y > 0) fill(x, 1, z, x, y, z, e > 0.96 ? wall : (y % 6 < 3 ? accent : trim));
                if (e > 0.96) { fill(x, y + 1, z, x, 24, z, (x + z) % 5 == 0 ? trim : glass); set(x, 25, z, "sea_lantern"); }
                else if (e > 0.82) set(x, 25, z, "white_concrete");
            }
        }
        for (int x : new int[]{w / 5, w - w / 5}) for (int z : new int[]{d / 5, d - d / 5}) { lamp(x, z, 32); fill(x - 2, 33, z, x + 2, 35, z, "sea_lantern"); }
        fill(w / 2 - 3, 1, 0, w / 2 + 3, 5, d / 4, null);
    }

    void controlSite(int floors) {
        garden();
        block(2, 12, w - 4, d - 14, 2, v % 3);
        tower(w / 2 + 8, d / 2 + 4, Math.max(18, floors * fh));
    }

    /* ---------- landmarks and new groups ---------- */

    void disc(int cx, int y, int cz, int r, String s) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (x * x + z * z <= r * r + r) set(cx + x, y, cz + z, s);
    }
    void ring(int cx, int y, int cz, int r, String s) {
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            int q = x * x + z * z;
            if (q <= r * r + r && q > (r - 1) * (r - 1) + (r - 1)) set(cx + x, y, cz + z, s);
        }
    }
    void square(int cx, int y, int cz, int r, String s) { walls(cx - r, y, cz - r, cx + r, y, cz + r, s); }
    void dome(int cx, int y, int cz, int r, String s) {
        for (int i = 0; i <= r; i++) {
            int a = (int) Math.round(Math.sqrt(r * r - i * i));
            int b = i == r ? 0 : (int) Math.round(Math.sqrt(r * r - (i + 1) * (i + 1)));
            for (int k = a; k >= Math.max(1, b); k--) ring(cx, y + i, cz, k, s);
        }
        set(cx, y + r, cz, s);
    }
    /** four legs that curve inwards, the shape of lattice towers */
    void lattice(int cx, int cz, int half, int height, String s) {
        for (int y = 1; y <= height; y++) {
            int o = Math.max(1, (int) Math.round(half * Math.pow(1 - y / (double) (height + 8), 2.2)));
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) fill(cx + sx * o - 1, y, cz + sz * o - 1, cx + sx * o, y, cz + sz * o, s);
            if (y % 12 == 0) square(cx, y, cz, o, s);
            if (y % 8 == 0) for (int sx = -1; sx <= 1; sx += 2) set(cx + sx * o, y, cz - o - 1, "sea_lantern");
        }
    }

    void landmark(int i) {
        int cx = w / 2, cz = d / 2;
        fill(0, 0, 0, w - 1, 0, d - 1, i == 4 || i == 17 ? "sandstone" : "smooth_stone");
        for (int x = 6; x < w - 4; x += 16) { lamp(x, 4, 4); lamp(x, d - 5, 4); }
        switch (i) {
            case 0 -> { // Azadi: flaring base with a pointed arch, then a tapered top
                for (int y = 1; y <= 52; y++) {
                    int half = y < 34 ? 14 + (int) (26 * Math.pow(1 - y / 34.0, 2)) : 14 - (y - 34) / 6;
                    int open = y < 30 ? (int) (20 * Math.sqrt(1 - Math.pow(y / 30.0, 2))) : 0;
                    for (int x = -half; x <= half; x++) if (Math.abs(x) >= open) fill(cx + x, y, cz - 8, cx + x, y, cz + 8, Math.abs(x) % 6 == 0 ? "smooth_stone" : "white_concrete");
                    if (y % 6 == 0) { set(cx - half, y, cz - 9, "sea_lantern"); set(cx + half, y, cz - 9, "sea_lantern"); }
                }
                fill(cx - 8, 53, cz - 5, cx + 8, 58, cz + 5, "smooth_quartz");
                fill(cx - 3, 59, cz - 3, cx + 3, 61, cz + 3, "cyan_terracotta");
            }
            case 1 -> { // Milad
                for (int y = 1; y <= 150; y++) ring(cx, y, cz, y < 30 ? 9 - y / 8 : 6, "light_gray_concrete");
                for (int y = 112; y <= 134; y++) disc(cx, y, cz, 8 + (int) (10 * Math.sin((y - 112) * Math.PI / 22)), y % 4 == 0 ? "sea_lantern" : "blue_stained_glass");
                fill(cx, 151, cz, cx, 200, cz, "iron_block"); set(cx, 201, cz, "redstone_lamp[lit=true]");
            }
            case 2 -> { // Eiffel
                lattice(cx, cz, 52, 160, "brown_terracotta");
                for (int[] p : new int[][]{{36, 30}, {72, 17}, {132, 6}}) fill(cx - p[1], p[0], cz - p[1], cx + p[1], p[0] + 1, cz + p[1], "brown_terracotta");
                fill(cx, 160, cz, cx, 190, cz, "iron_block"); set(cx, 191, cz, "sea_lantern");
            }
            case 3 -> { // Elizabeth Tower
                for (int y = 1; y <= 72; y++) { square(cx, y, cz, 8, y % 8 == 0 ? "smooth_sandstone" : "cut_sandstone"); if (y % 8 > 2) { set(cx, y, cz - 8, "glass"); set(cx, y, cz + 8, "glass"); } }
                for (int x = -6; x <= 6; x++) for (int y = -6; y <= 6; y++) if (x * x + y * y <= 40) {
                    String s = x == 0 && y >= 0 || y == 0 && x >= 0 ? "black_concrete" : "sea_lantern";
                    set(cx + x, 80 + y, cz - 9, s); set(cx + x, 80 + y, cz + 9, s); set(cx - 9, 80 + y, cz + x, s); set(cx + 9, 80 + y, cz + x, s);
                }
                for (int y = 73; y <= 88; y++) square(cx, y, cz, 8, "cut_sandstone");
                for (int k = 0; k <= 20; k++) square(cx, 89 + k, cz, Math.max(0, 9 - k * 9 / 20), k % 5 == 0 ? "gold_block" : "deepslate_tiles");
                fill(8, 1, cz - 4, cx - 10, 24, cz + 10, "cut_sandstone");
                for (int x = 11; x < cx - 12; x += 4) fill(x, 4, cz - 4, x + 1, 20, cz - 4, "glass");
            }
            case 4 -> { // Giza
                for (int[] p : new int[][]{{cx - 28, cz + 10, 48}, {cx + 36, cz - 24, 36}, {cx + 46, cz + 48, 22}})
                    for (int k = 0; k <= p[2]; k++) { square(p[0], 1 + k, p[1], p[2] - k, k > p[2] - 5 ? "smooth_quartz" : "sandstone"); if (p[2] - k > 0) square(p[0], 1 + k, p[1], p[2] - k - 1, "sandstone"); }
            }
            case 5 -> { // Taj Mahal
                fill(cx - 40, 1, cz - 30, cx + 40, 4, cz + 30, "smooth_quartz");
                walls(cx - 20, 5, cz - 18, cx + 20, 28, cz + 18, "white_concrete");
                fill(cx - 20, 29, cz - 18, cx + 20, 29, cz + 18, "smooth_quartz");
                for (int y = 5; y <= 22; y++) { int o = y < 16 ? 7 : 22 - y; fill(cx - o, y, cz - 18, cx + o, y, cz - 18, null); set(cx - o - 1, y, cz - 18, "sea_lantern"); set(cx + o + 1, y, cz - 18, "sea_lantern"); }
                for (int y = 30; y <= 36; y++) ring(cx, y, cz, 11, "white_concrete");
                dome(cx, 37, cz, 13, "smooth_quartz"); fill(cx, 51, cz, cx, 57, cz, "gold_block");
                for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
                    dome(cx + sx * 13, 30, cz + sz * 11, 5, "smooth_quartz");
                    for (int y = 5; y <= 38; y++) ring(cx + sx * 36, y, cz + sz * 27, y % 11 == 0 ? 4 : 3, "white_concrete");
                    dome(cx + sx * 36, 39, cz + sz * 27, 3, "smooth_quartz");
                }
                fill(cx - 4, 0, 6, cx + 4, 0, cz - 32, "water");
            }
            case 6 -> { // Burj Khalifa: three wings stepping back in a spiral
                for (int y = 1; y <= 250; y++) for (int k = 0; k < 3; k++) {
                    int len = Math.max(0, 34 - (y + k * 14) / 8);
                    double a = k * 2 * Math.PI / 3;
                    for (int t = 0; t <= len; t += 3) disc(cx + (int) Math.round(Math.cos(a) * t), y, cz + (int) Math.round(Math.sin(a) * t), 4, y % 5 == 0 ? "iron_block" : "light_blue_stained_glass");
                    if (y % 10 == 0) set(cx + (int) Math.round(Math.cos(a) * (len + 5)), y, cz + (int) Math.round(Math.sin(a) * (len + 5)), "sea_lantern");
                }
                fill(cx, 251, cz, cx, 300, cz, "iron_block"); set(cx, 301, cz, "redstone_lamp[lit=true]");
            }
            case 7 -> { // Colosseum, oval with rows of arches
                for (int x = -70; x <= 70; x++) for (int z = -56; z <= 56; z++) {
                    double e = Math.hypot(x / 70.0, z / 56.0);
                    if (e > 1) continue;
                    if (e > 0.93) for (int y = 1; y <= (x < 25 ? 40 : 26); y++) {
                        boolean hole = y % 10 >= 2 && y % 10 <= 7 && Math.floorMod((int) (Math.atan2(z, x) * 30), 3) != 0;
                        if (!hole) set(cx + x, y, cz + z, "smooth_sandstone"); else if (y % 10 == 7 && e < 0.95) set(cx + x, y, cz + z, "sea_lantern");
                    } else if (e > 0.5) fill(cx + x, 1, cz + z, cx + x, (int) ((e - 0.5) * 50), cz + z, "sandstone");
                    else set(cx + x, 0, cz + z, "coarse_dirt");
                }
            }
            case 8 -> { // Pisa
                for (int y = 1; y <= 58; y++) {
                    int lean = y / 7;
                    ring(cx + lean, y, cz, 9, y % 7 == 0 ? "smooth_quartz" : "calcite");
                    if (y % 7 == 0) { disc(cx + lean, y, cz, 10, "smooth_quartz"); ring(cx + lean, y + 1, cz, 10, "sea_lantern"); }
                    else for (int k = 0; k < 16; k++) set(cx + lean + (int) Math.round(10 * Math.cos(k * Math.PI / 8)), y, cz + (int) Math.round(10 * Math.sin(k * Math.PI / 8)), "quartz_pillar");
                }
            }
            case 9 -> { // Great Wall
                for (int x = 0; x < w; x++) {
                    int z = cz + (int) (30 * Math.sin(x / 28.0)), top = 10 + (int) (5 * Math.sin(x / 40.0));
                    fill(x, 1, z - 5, x, top, z + 5, "stone_bricks");
                    if (x % 3 != 0) { set(x, top + 1, z - 5, "stone_bricks"); set(x, top + 1, z + 5, "stone_bricks"); }
                    if (x % 8 == 0) set(x, top, z, "sea_lantern");
                    if (x % 52 == 20) { walls(x - 7, top + 1, z - 8, x + 7, top + 9, z + 8, "stone_bricks"); fill(x - 7, top + 1, z - 2, x + 7, top + 4, z + 2, null); fill(x - 8, top + 10, z - 9, x + 8, top + 10, z + 9, "deepslate_tiles"); set(x, top + 9, z, "sea_lantern"); }
                }
            }
            case 10 -> { // Temple of Heaven
                for (int k = 0; k < 3; k++) { disc(cx, 1 + k * 2, cz, 44 - k * 8, "smooth_quartz"); disc(cx, 2 + k * 2, cz, 44 - k * 8, "smooth_quartz"); }
                int y = 7;
                for (int k = 0; k < 3; k++) {
                    int r = 18 - k * 4;
                    for (int i2 = 0; i2 < 9; i2++) ring(cx, y + i2, cz, r, i2 == 4 ? "sea_lantern" : "red_concrete");
                    for (int j = 0; j < 6; j++) disc(cx, y + 9 + j, cz, r + 6 - j * 2, "blue_terracotta");
                    y += 13;
                }
                fill(cx, y, cz, cx, y + 6, cz, "gold_block");
            }
            case 11 -> { // Parthenon
                for (int k = 0; k < 3; k++) fill(cx - 44 + k * 2, 1 + k, cz - 24 + k * 2, cx + 44 - k * 2, 1 + k, cz + 24 - k * 2, "smooth_sandstone");
                for (int x = -38; x <= 38; x += 8) for (int z : new int[]{-18, 18}) fill(cx + x - 1, 4, cz + z - 1, cx + x + 1, 22, cz + z + 1, "quartz_pillar");
                for (int z = -9; z <= 9; z += 9) for (int x : new int[]{-38, 34}) fill(cx + x - 1, 4, cz + z - 1, cx + x + 1, 22, cz + z + 1, "quartz_pillar");
                fill(cx - 41, 23, cz - 21, cx + 41, 26, cz + 21, "smooth_sandstone");
                for (int k = 0; k <= 10; k++) fill(cx - 41, 27 + k, cz - 21 + k * 2, cx + 41, 27 + k, cz + 21 - k * 2, "terracotta");
                for (int x = -36; x <= 36; x += 8) set(cx + x, 22, cz, "sea_lantern");
            }
            case 12 -> { // Brandenburg Gate
                for (int x = -30; x <= 30; x += 12) fill(cx + x - 1, 1, cz - 6, cx + x + 1, 26, cz + 6, "smooth_sandstone");
                fill(cx - 34, 27, cz - 8, cx + 34, 33, cz + 8, "smooth_sandstone");
                fill(cx - 12, 34, cz - 5, cx + 12, 37, cz + 5, "cut_sandstone");
                fill(cx - 5, 38, cz - 2, cx + 5, 42, cz + 2, "oxidized_copper");
                for (int x = -24; x <= 24; x += 12) set(cx + x, 26, cz, "sea_lantern");
            }
            case 13 -> { // Empire State
                int y = 1;
                for (int[] p : new int[][]{{28, 24}, {20, 40}, {15, 90}, {11, 36}, {6, 18}}) {
                    for (int k = 0; k < p[1]; k++, y++) for (int o = -p[0]; o <= p[0]; o++) {
                        String s = o % 3 == 0 ? "smooth_sandstone" : y % 4 == 0 ? "light_gray_concrete" : "gray_stained_glass";
                        set(cx + o, y, cz - p[0], s); set(cx + o, y, cz + p[0], s); set(cx - p[0], y, cz + o, s); set(cx + p[0], y, cz + o, s);
                    }
                    fill(cx - p[0], y, cz - p[0], cx + p[0], y, cz + p[0], "smooth_stone"); square(cx, y, cz, p[0], "sea_lantern");
                }
                fill(cx, y, cz, cx, y + 40, cz, "iron_block");
            }
            case 14 -> { // Sydney Opera House: rows of shells on a podium
                fill(cx - 50, 1, cz - 36, cx + 50, 6, cz + 36, "smooth_sandstone");
                for (int[] p : new int[][]{{-22, -22, 30}, {-22, -2, 24}, {-22, 16, 18}, {20, -18, 24}, {20, 0, 19}, {20, 16, 14}})
                    for (int k = 0; k <= p[2]; k++) {
                        int half = (int) (p[2] * 0.6 * (1 - k / (double) p[2])), z = cz + p[1] + (int) (p[2] * 0.6 * Math.pow(k / (double) p[2], 2));
                        fill(cx + p[0] - half, 7 + k, z, cx + p[0] + half, 7 + k, z + 2, "white_concrete");
                        set(cx + p[0] - half, 7 + k, z - 1, "sea_lantern"); set(cx + p[0] + half, 7 + k, z - 1, "sea_lantern");
                    }
            }
            case 15 -> { // Petronas
                for (int sx : new int[]{-24, 24}) {
                    for (int y = 1; y <= 210; y++) {
                        int r = y < 130 ? 14 : y < 165 ? 12 : y < 190 ? 9 : 5;
                        ring(cx + sx, y, cz, r, y % 5 == 0 ? "sea_lantern" : y % 5 == 1 ? "iron_block" : "cyan_stained_glass");
                        if (y % 5 == 0) disc(cx + sx, y - 1, cz, r - 1, "light_gray_concrete");
                    }
                    fill(cx + sx, 211, cz, cx + sx, 240, cz, "iron_block");
                }
                walls(cx - 11, 100, cz - 3, cx + 11, 105, cz + 3, "light_blue_stained_glass"); fill(cx - 11, 99, cz - 3, cx + 11, 99, cz + 3, "iron_block");
            }
            case 16 -> { // Tokyo Tower
                lattice(cx, cz, 44, 150, "orange_concrete");
                for (int y : new int[]{60, 112}) { fill(cx - 14 + y / 14, y, cz - 14 + y / 14, cx + 14 - y / 14, y + 5, cz + 14 - y / 14, "white_concrete"); square(cx, y + 3, cz, 15 - y / 14, "sea_lantern"); }
                for (int y = 150; y <= 190; y++) set(cx, y, cz, y / 8 % 2 == 0 ? "orange_concrete" : "white_concrete");
            }
            case 17 -> { // Chichen Itza
                for (int k = 0; k < 9; k++) fill(cx - 40 + k * 3, 1 + k * 4, cz - 40 + k * 3, cx + 40 - k * 3, 4 + k * 4, cz + 40 - k * 3, "smooth_sandstone");
                for (int y = 1; y <= 36; y++) { fill(cx - 5, y, cz - 56 + y, cx + 5, y, cz - 16, "cut_sandstone"); set(cx - 6, y, cz - 56 + y, "sea_lantern"); set(cx + 6, y, cz - 56 + y, "sea_lantern"); }
                walls(cx - 10, 37, cz - 10, cx + 10, 46, cz + 10, "cut_sandstone"); fill(cx - 12, 47, cz - 12, cx + 12, 48, cz + 12, "smooth_sandstone"); fill(cx - 2, 37, cz - 10, cx + 2, 42, cz - 10, null);
            }
            case 18 -> { // Galata
                for (int y = 1; y <= 50; y++) { ring(cx, y, cz, 12, "stone_bricks"); if (y % 9 > 5) for (int k = 0; k < 8; k++) set(cx + (int) Math.round(12 * Math.cos(k * Math.PI / 4)), y, cz + (int) Math.round(12 * Math.sin(k * Math.PI / 4)), "glass"); }
                disc(cx, 51, cz, 15, "stone_bricks"); ring(cx, 52, cz, 15, "iron_bars");
                for (int y = 52; y <= 58; y++) ring(cx, y, cz, 10, y == 55 ? "sea_lantern" : "stone_bricks");
                for (int k = 0; k <= 22; k++) disc(cx, 59 + k, cz, Math.max(0, 12 - k * 12 / 22), "deepslate_tiles");
            }
            default -> { // CN Tower
                for (int y = 1; y <= 200; y++) {
                    ring(cx, y, cz, 5, "light_gray_concrete");
                    for (int k = 0; k < 3; k++) for (int t = 5; t < 18 - y / 10; t++) set(cx + (int) Math.round(t * Math.cos(k * 2.094)), y, cz + (int) Math.round(t * Math.sin(k * 2.094)), "light_gray_concrete");
                }
                for (int y = 140; y <= 154; y++) disc(cx, y, cz, y < 147 ? 9 + (y - 140) : 24 - (y - 140) / 1, y % 4 == 0 ? "sea_lantern" : "white_concrete");
                fill(cx, 201, cz, cx, 260, cz, "iron_block");
            }
        }
    }

    void port() {
        fill(0, 0, 0, w - 1, 0, d - 1, "gray_concrete");
        fill(0, 0, d - 50, w - 1, 0, d - 1, "water");
        fill(0, 0, d - 52, w - 1, 0, d - 51, "smooth_stone");
        String[] box = {"red_concrete", "blue_concrete", "orange_concrete", "green_concrete", "white_concrete"};
        for (int x = 14; x + 14 < w; x += 20) for (int z = 16; z + 8 < d - 110; z += 14)
            for (int k = 0; k < 1 + (x / 20 + z / 14 + v) % 4; k++) fill(x, 1 + k * 4, z, x + 13, 4 + k * 4, z + 5, box[(x + z + k) % 5]);
        for (int x = 30; x + 30 < w; x += 60) {
            for (int px : new int[]{x, x + 16}) for (int pz : new int[]{d - 80, d - 56}) fill(px, 1, pz, px + 2, 34, pz + 2, "yellow_concrete");
            fill(x, 35, d - 80, x + 18, 36, d - 54, "yellow_concrete"); fill(x + 8, 37, d - 90, x + 10, 38, d - 20, "yellow_concrete");
            set(x + 9, 39, d - 20, "redstone_lamp[lit=true]"); set(x + 9, 34, d - 68, "sea_lantern");
        }
        for (int x = 8; x < w; x += 40) lamp(x, d - 100, 14);
    }

    void station() {
        fill(0, 0, 0, w - 1, 0, d - 1, "smooth_stone");
        block(20, 8, w - 40, 36, 2, 2, OFFICE);
        for (int z = 56; z + 20 < d; z += 20) {
            fill(0, 0, z, w - 1, 0, z + 9, "coarse_dirt");
            for (int x = 0; x < w; x += 2) fill(x, 0, z + 2, x, 0, z + 7, "stripped_spruce_wood");
            fill(0, 1, z + 3, w - 1, 1, z + 3, "iron_bars"); fill(0, 1, z + 6, w - 1, 1, z + 6, "iron_bars");
            fill(12, 1, z + 12, w - 13, 1, z + 18, "smooth_quartz");
            fill(12, 9, z + 11, w - 13, 9, z + 19, trim);
            for (int x = 18; x < w - 14; x += 12) { fill(x, 2, z + 15, x, 8, z + 15, "iron_block"); set(x + 6, 9, z + 15, "sea_lantern"); }
        }
    }

    void powerPlant() {
        fill(0, 0, 0, w - 1, 0, d - 1, "light_gray_concrete");
        for (int cx : new int[]{45, 115}) for (int y = 1; y <= 64; y++) {
            int r = 22 + (int) (10 * Math.pow((y - 46) / 46.0, 2)) - 2;
            ring(cx, y, 45, r, y > 60 ? "red_concrete" : "white_concrete");
            if (y == 64) for (int k = 0; k < 8; k++) set(cx + (int) Math.round(r * Math.cos(k * Math.PI / 4)), 65, 45 + (int) Math.round(r * Math.sin(k * Math.PI / 4)), "sea_lantern");
        }
        for (int x = 170; x < w - 10; x += 40) { dome(x + 8, 9, 40, 16, "smooth_quartz"); for (int y = 1; y <= 8; y++) ring(x + 8, y, 40, 16, "gray_concrete"); }
        block(20, 90, 100, 36, 2, 0, OFFICE);
        for (int x = 135; x + 8 < w; x += 12) for (int z = 90; z + 4 < d - 8; z += 9) { fill(x, 2, z, x + 8, 2, z + 4, "blue_concrete"); fill(x + 4, 1, z + 2, x + 4, 1, z + 2, "iron_block"); }
        perimeter();
    }

    void spaceport() {
        fill(0, 0, 0, w - 1, 0, d - 1, "gray_concrete");
        int cx = w / 2, cz = d / 2 + 20;
        disc(cx, 0, cz, 40, "black_concrete"); ring(cx, 0, cz, 40, "yellow_concrete"); ring(cx, 0, cz, 28, "sea_lantern");
        for (int y = 3; y <= 90; y++) { disc(cx, y, cz, y > 78 ? Math.max(0, (90 - y) / 2) : 6, y % 20 < 3 ? "black_concrete" : "white_concrete"); }
        for (int k = 0; k < 4; k++) { int dx = k < 2 ? (k * 2 - 1) * 9 : 0, dz = k >= 2 ? (k * 2 - 5) * 9 : 0; for (int y = 3; y <= 36; y++) disc(cx + dx, y, cz + dz, y > 32 ? 36 - y : 3, "white_concrete"); disc(cx + dx, 1, cz + dz, 2, "shroomlight"); }
        walls(cx + 18, 1, cz - 5, cx + 28, 96, cz + 5, "iron_bars");
        for (int y = 6; y <= 96; y += 6) { fill(cx + 18, y, cz - 5, cx + 28, y, cz + 5, "iron_block"); set(cx + 18, y, cz - 6, "sea_lantern"); fill(cx + 7, y, cz, cx + 17, y, cz, "iron_block"); }
        block(16, 14, 70, 44, 3, 1, OFFICE);
        hangar(w - ac - 50, 14, ac + 24, 70, true);
        perimeter();
    }
}
