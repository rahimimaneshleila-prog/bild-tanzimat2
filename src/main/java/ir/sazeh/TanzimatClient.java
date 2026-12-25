package ir.sazeh;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import org.lwjgl.glfw.GLFW;
import javazoom.jl.decoder.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;

@Mod.EventBusSubscriber(modid = SazehMod.ID, value = Dist.CLIENT)
public class TanzimatClient {
    static final Map<String, Path> FILES = new HashMap<>();
    static final Map<String, OutputStream> PARTS = new HashMap<>();
    static Thread musicThread;
    static volatile boolean musicOn;
    static volatile float volume = 1;
    static boolean snow;
    static final Deque<Tanzimat.Transfer> upload = new ArrayDeque<>();
    static final Random RANDOM = new Random();

    static Path cache() { return Minecraft.getInstance().gameDirectory.toPath().resolve("sazeh-temp"); }

    static void part(Tanzimat.Part m) {
        try {
            String safe = new File(m.name()).getName();
            Path path = cache().resolve(safe);
            if (m.offset() == 0) {
                Files.createDirectories(cache());
                OutputStream old = PARTS.put(safe, Files.newOutputStream(path));
                if (old != null) old.close();
                FILES.remove(safe);
            }
            OutputStream out = PARTS.get(safe);
            if (out == null) return;
            out.write(m.data());
            long got = m.offset() + (long) m.data().length;
            if (got >= m.total()) {
                out.close();
                PARTS.remove(safe);
                FILES.put(safe, path);
            } else if (m.offset() / 3_000_000 != got / 3_000_000 && Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.displayClientMessage(Component.literal("دریافت فایل: " + got * 100 / m.total() + "%"), true);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static void play(Tanzimat.Play m) {
        Minecraft mc = Minecraft.getInstance();
        switch (m.kind()) {
            case "snow" -> snow = m.name().equals("1");
            case "stopmusic" -> stopMusic();
            case "music" -> {
                try { if (FILES.containsKey(m.name())) startMusic(Files.readAllBytes(FILES.get(m.name()))); }
                catch (IOException e) { e.printStackTrace(); }
            }
            case "cut" -> {
                if (mc.screen instanceof Cutscene old) old.finish();
                Cutscene cut = new Cutscene(m.name(), m.title(), m.skippable());
                if (cut.ready()) mc.setScreen(cut);
            }
            default -> { }
        }
    }

    /* ---------- music ---------- */

    static void stopMusic() {
        musicOn = false;
        if (musicThread != null) musicThread.interrupt();
        musicThread = null;
    }

    static void startMusic(byte[] mp3) {
        stopMusic();
        if (mp3 == null) return;
        Minecraft.getInstance().getMusicManager().stopPlaying();
        musicOn = true;
        musicThread = new Thread(() -> {
            Thread me = Thread.currentThread();
            SourceDataLine line = null;
            try {
                while (musicOn && musicThread == me) {   // loop the song
                    Bitstream stream = new Bitstream(new ByteArrayInputStream(mp3));
                    Decoder decoder = new Decoder();
                    Header header;
                    while (musicOn && musicThread == me && (header = stream.readFrame()) != null) {
                        SampleBuffer out = (SampleBuffer) decoder.decodeFrame(header, stream);
                        if (line == null) {
                            AudioFormat format = new AudioFormat(out.getSampleFrequency(), 16, out.getChannelCount(), true, false);
                            line = AudioSystem.getSourceDataLine(format);
                            line.open(format);
                            line.start();
                        }
                        short[] samples = out.getBuffer();
                        byte[] bytes = new byte[out.getBufferLength() * 2];
                        for (int i = 0; i < out.getBufferLength(); i++) {
                            int s = (int) (samples[i] * volume);
                            bytes[i * 2] = (byte) s;
                            bytes[i * 2 + 1] = (byte) (s >> 8);
                        }
                        line.write(bytes, 0, bytes.length);
                        stream.closeFrame();
                    }
                    if (line == null) break;   // not a readable mp3
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                if (line != null) line.close();
            }
        }, "sazeh-music");
        musicThread.setDaemon(true);
        musicThread.start();
    }

    @SubscribeEvent
    public static void sound(PlaySoundEvent e) {
        if (musicOn && e.getSound() != null && e.getSound().getSource() == SoundSource.MUSIC) e.setSound(null);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        stopMusic();
        snow = false;
        for (OutputStream out : PARTS.values()) try { out.close(); } catch (IOException ignored) { }
        for (Path path : FILES.values()) try { Files.deleteIfExists(path); } catch (IOException ignored) { }
        FILES.clear(); PARTS.clear(); upload.clear();
        Editor.on = false; Editor.shots.clear();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        volume = mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        for (int i = 0; i < Tanzimat.PER_TICK && !upload.isEmpty(); i++) {
            Tanzimat.Transfer t = upload.peek();
            try { Tanzimat.NET.sendToServer(t.next()); }
            catch (IOException ex) { t.offset = t.total; }
            if (t.offset >= t.total) upload.poll();
        }
        Editor.tick(mc);
        if (mc.screen instanceof Cutscene cut) cut.step();
        if (!snow || mc.isPaused()) return;
        Vec3 at = mc.gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < 90; i++) {
            double x = at.x + RANDOM.nextDouble() * 40 - 20, y = at.y + RANDOM.nextDouble() * 14 - 2, z = at.z + RANDOM.nextDouble() * 40 - 20;
            if (mc.level.canSeeSky(BlockPos.containing(x, y, z))) mc.level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, 0.02, -0.12, 0.01);
        }
    }

    /* ---------- cutscenes ---------- */

    static class Cutscene extends Screen {
        final String name, title2;
        final boolean skippable;
        final long start = System.currentTimeMillis();
        // video
        List<long[]> frames;
        RandomAccessFile video;
        List<double[]> path;
        List<String> captions = new ArrayList<>();
        int fps, vw, vh, shown = -1;
        DynamicTexture texture;
        ResourceLocation textureId;
        Clip clip;
        // camera flight
        Entity camera;
        Vec3 centre;
        float yaw;
        boolean hidGui, done;

        Cutscene(String name, String title, boolean skippable) {
            super(Component.literal("cutscene"));
            this.name = name; this.title2 = title; this.skippable = skippable;
        }

        boolean ready() {
            Minecraft mc = Minecraft.getInstance();
            if (name.startsWith("*")) {
                centre = mc.player.position();
                yaw = mc.player.getYRot();
                camera = new ArmorStand(mc.level, centre.x, centre.y, centre.z);
                step();
                step();
                mc.setCameraEntity(camera);
            } else if (name.endsWith(".scene")) {
                Path file = FILES.get(name);
                if (file == null) return false;
                try {
                    path = new ArrayList<>();
                    for (String line : Files.readAllLines(file)) {
                        String[] f = line.split(";", 7);
                        if (f.length < 7) continue;
                        double[] k = new double[6];
                        for (int i = 0; i < 6; i++) k[i] = Double.parseDouble(f[i]);
                        k[5] = Math.max(0.1, k[5]);
                        path.add(k);
                        captions.add(f[6]);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    return false;
                }
                if (path.isEmpty()) return false;
                camera = new ArmorStand(mc.level, path.get(0)[0], path.get(0)[1], path.get(0)[2]);
                step();
                step();
                mc.setCameraEntity(camera);
            } else {
                Path file = FILES.get(name);
                if (file == null) return false;
                try {
                    video = new RandomAccessFile(file.toFile(), "r");
                    if (video.readInt() != 0x535A4331) return false;
                    fps = video.readInt();
                    int count = video.readInt();
                    vw = video.readInt(); vh = video.readInt();
                    int rate = video.readInt(), audioLength = video.readInt();
                    if (fps < 1 || count < 1 || count > 20000 || vw > 1280 || vh > 720 || audioLength < 0) return false;
                    byte[] audio = new byte[audioLength];
                    video.readFully(audio);
                    frames = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        int length = video.readInt();
                        frames.add(new long[]{video.getFilePointer(), length});
                        video.seek(video.getFilePointer() + length);
                    }
                    if (audio.length > 0) {
                        clip = AudioSystem.getClip();
                        clip.open(new AudioFormat(rate, 16, 1, true, false), audio, 0, audio.length);
                        clip.start();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    if (frames == null || frames.isEmpty()) return false;
                }
                texture = new DynamicTexture(vw, vh, false);
                textureId = mc.getTextureManager().register("sazeh_cut", texture);
            }
            hidGui = mc.options.hideGui;
            mc.options.hideGui = true;
            return true;
        }

        double seconds() { return (System.currentTimeMillis() - start) / 1000.0; }

        /** move the camera, once per game tick */
        void step() {
            if (camera == null) return;
            if (path != null) { follow(); return; }
            double t = seconds(), angle, dist, height;
            switch (name) {
                case "*orbit" -> { angle = Math.toRadians(yaw) + t * 0.5; dist = 12; height = 5; }
                case "*sky" -> { angle = Math.toRadians(yaw); dist = 30 - Math.min(26, t * 3.2); height = 60 - Math.min(57, t * 7); }
                default -> { angle = Math.toRadians(yaw) + t * 0.18; dist = 45; height = 28; }
            }
            double x = centre.x + Math.sin(angle) * dist, y = centre.y + height, z = centre.z - Math.cos(angle) * dist;
            double dx = centre.x - x, dy = centre.y + 1 - (y + camera.getEyeHeight()), dz = centre.z - z;
            float ry = (float) Math.toDegrees(Math.atan2(-dx, dz)), rx = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            move(x, y, z, ry, rx);
        }

        void move(double x, double y, double z, float ry, float rx) {
            camera.xo = camera.xOld = camera.getX(); camera.yo = camera.yOld = camera.getY(); camera.zo = camera.zOld = camera.getZ();
            camera.yRotO = camera.getYRot(); camera.xRotO = camera.getXRot();
            ((ArmorStand) camera).yHeadRotO = camera.getYHeadRot();
            while (ry - camera.yRotO > 180) camera.yRotO += 360;
            while (ry - camera.yRotO < -180) camera.yRotO -= 360;
            ((ArmorStand) camera).yHeadRotO = camera.yRotO;
            camera.setPos(x, y, z);
            camera.setYRot(ry); camera.setXRot(rx); camera.setYHeadRot(ry);
        }

        /** smooth flight through the recorded views */
        void follow() {
            double t = seconds();
            int i = 0;
            while (i + 1 < path.size() && t > path.get(i + 1)[5]) { t -= path.get(i + 1)[5]; i++; }
            double[] a = path.get(i), b = path.get(Math.min(i + 1, path.size() - 1));
            double u = i + 1 < path.size() ? Math.min(1, t / b[5]) : 0;
            u = u * u * (3 - 2 * u);
            float turn = (float) (((b[3] - a[3]) % 360 + 540) % 360 - 180);
            move(a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u - camera.getEyeHeight(), a[2] + (b[2] - a[2]) * u,
                    (float) (a[3] + turn * u), (float) (a[4] + (b[4] - a[4]) * u));
        }

        double length() {
            if (frames != null) return frames.size() / (double) fps;
            if (path != null) {
                double total = 2;
                for (int i = 1; i < path.size(); i++) total += path.get(i)[5];
                return total;
            }
            return name.equals("*tour") ? 20 : 10;
        }

        String caption() {
            if (path == null) return title2;
            double t = seconds();
            int i = 0;
            while (i + 1 < path.size() && t > path.get(i + 1)[5]) { t -= path.get(i + 1)[5]; i++; }
            String c = captions.get(Math.min(i + 1, captions.size() - 1));
            return c.isEmpty() ? title2 : c;
        }

        void frame() {
            int index = Math.min(frames.size() - 1, (int) (seconds() * fps));
            if (index == shown) return;
            shown = index;
            try {
                byte[] jpg = new byte[(int) frames.get(index)[1]];
                video.seek(frames.get(index)[0]);
                video.readFully(jpg);
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpg));
                NativeImage pixels = texture.getPixels();
                for (int y = 0; y < vh; y++) for (int x = 0; x < vw; x++) {
                    int c = image.getRGB(x, y);
                    pixels.setPixelRGBA(x, y, 0xFF000000 | (c & 0xFF) << 16 | c & 0xFF00 | c >> 16 & 0xFF);
                }
                texture.upload();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            if (seconds() > length()) { finish(); return; }
            if (frames != null) {
                g.fill(0, 0, width, height, 0xFF000000);
                frame();
                int w = width, h = width * vh / vw;
                if (h > height) { h = height; w = height * vw / vh; }
                g.blit(textureId, (width - w) / 2, (height - h) / 2, w, h, 0, 0, vw, vh, vw, vh);
            } else {
                g.fill(0, 0, width, height / 9, 0xFF000000);
                g.fill(0, height - height / 9, width, height, 0xFF000000);
            }
            String text = caption();
            if (!text.isEmpty()) g.drawCenteredString(font, Component.literal(text), width / 2, height - height / 9 - 16, 0xFFFFFF);
            if (skippable) g.drawString(font, Component.literal("ESC رد کردن"), 8, height - 14, 0x999999);
        }

        void finish() {
            if (done) return;
            done = true;
            Minecraft mc = Minecraft.getInstance();
            if (clip != null) clip.close();
            if (video != null) try { video.close(); } catch (IOException ignored) { }
            if (textureId != null) mc.getTextureManager().release(textureId);
            if (camera != null && mc.player != null) mc.setCameraEntity(mc.player);
            mc.options.hideGui = hidGui;
            if (mc.screen == this) mc.setScreen(null);
        }

        @Override public boolean shouldCloseOnEsc() { return skippable; }
        @Override public void onClose() { finish(); }
        @Override public void removed() { finish(); }
        @Override public boolean isPauseScreen() { return false; }
    }

    /* ---------- in-game cutscene editor ---------- */

    static class Editor {
        static boolean on;
        static final List<String> shots = new ArrayList<>();
        static final boolean[] held = new boolean[4];

        static void tick(Minecraft mc) {
            if (!on || mc.screen != null) return;
            int[] keys = {GLFW.GLFW_KEY_K, GLFW.GLFW_KEY_L, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_Z};
            for (int i = 0; i < 4; i++) {
                boolean down = InputConstants.isKeyDown(mc.getWindow().getWindow(), keys[i]);
                boolean pressed = down && !held[i];
                held[i] = down;
                if (!pressed) continue;
                if (i == 0) mc.setScreen(new Shot(mc.player.getEyePosition(), mc.player.getYRot(), mc.player.getXRot()));
                if (i == 1 && !shots.isEmpty()) { shots.remove(shots.size() - 1); say(mc, "حذف شد. تعداد نما: " + shots.size()); }
                if (i == 2 && !shots.isEmpty()) mc.setScreen(new Save());
                if (i == 3) { on = false; shots.clear(); say(mc, "خروج از حالت ساخت"); }
                return;
            }
        }

        static void say(Minecraft mc, String text) { mc.player.displayClientMessage(Component.literal(text), true); }
    }

    /** records one camera view */
    static class Shot extends Screen {
        final Vec3 at;
        final float yaw, pitch;
        EditBox seconds, text;

        Shot(Vec3 at, float yaw, float pitch) {
            super(Component.literal("ثبت نما"));
            this.at = at; this.yaw = yaw; this.pitch = pitch;
        }

        @Override
        protected void init() {
            seconds = new EditBox(font, width / 2 - 100, 60, 200, 16, Component.empty());
            seconds.setValue("4");
            text = new EditBox(font, width / 2 - 100, 100, 200, 16, Component.empty());
            text.setMaxLength(100);
            addRenderableWidget(seconds);
            addRenderableWidget(text);
            addRenderableWidget(Button.builder(Component.literal("ثبت"), b -> {
                double s = 4;
                try { s = Double.parseDouble(seconds.getValue().trim()); } catch (NumberFormatException ignored) { }
                Editor.shots.add(at.x + ";" + at.y + ";" + at.z + ";" + yaw + ";" + pitch + ";" + s + ";" + text.getValue());
                onClose();
                Editor.say(minecraft, "تعداد نما: " + Editor.shots.size());
            }).bounds(width / 2 - 60, 130, 120, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            g.drawCenteredString(font, Component.literal("چند ثانیه طول بکشد تا دوربین به این نما برسد"), width / 2, 46, 0xFFFFFF);
            g.drawCenteredString(font, Component.literal("زیرنویس (اختیاری)"), width / 2, 86, 0xFFFFFF);
            super.render(g, mx, my, pt);
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    static class Save extends Screen {
        EditBox name;
        Save() { super(Component.literal("ذخیره کات‌سین")); }

        @Override
        protected void init() {
            name = new EditBox(font, width / 2 - 100, 70, 200, 16, Component.empty());
            name.setValue("scene1");
            addRenderableWidget(name);
            addRenderableWidget(Button.builder(Component.literal("ذخیره در سرور"), b -> {
                String file = name.getValue().replaceAll("[^\\p{L}\\p{N}_-]", "_") + ".scene";
                try {
                    Path temp = Files.createTempFile("sazeh", ".scene");
                    Files.write(temp, Editor.shots);
                    upload.add(new Tanzimat.Transfer(temp.toFile()) {
                        @Override Tanzimat.Part next() throws IOException {
                            Tanzimat.Part p = super.next();
                            return new Tanzimat.Part(file, p.total(), p.offset(), p.data());
                        }
                    });
                    Editor.on = false;
                    Editor.shots.clear();
                } catch (IOException e) {
                    e.printStackTrace();
                }
                onClose();
            }).bounds(width / 2 - 60, 100, 120, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            g.drawCenteredString(font, title, width / 2, 46, 0xFFFFFF);
            super.render(g, mx, my, pt);
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    /* ---------- the /tanzimat menu ---------- */

    static void state(Tanzimat.State s) { Minecraft.getInstance().setScreen(new Menu(s)); }

    static int fileIndex, targetIndex, cutIndex;
    static boolean skippable = true;
    static String caption = "";

    static class Menu extends Screen {
        final Tanzimat.State s;
        final List<String> songs = new ArrayList<>(), cuts = new ArrayList<>(List.of("*orbit", "*sky", "*tour"));
        EditBox text;

        Menu(Tanzimat.State s) {
            super(Component.literal("تنظیمات سرور"));
            this.s = s;
            for (String f : s.files().split("\n")) {
                if (f.endsWith(".mp3")) songs.add(f);
                if (f.endsWith(".cut") || f.endsWith(".scene")) cuts.add(f);
            }
        }

        void send(String op, String name, String target, int n) {
            Tanzimat.NET.sendToServer(new Tanzimat.Cmd(op, name, target, text == null ? "" : text.getValue(), n));
        }

        void button(String label, int x, int y, int w, Runnable action) {
            addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 18).build());
        }

        void choices(String op, int y, int current, String... labels) {
            int w = 300 / labels.length;
            for (int i = 0; i < labels.length; i++) {
                int n = i;
                button((i == current ? "✔ " : "") + labels[i], width / 2 - 150 + i * w, y, w - 2, () -> send(op, "", "", n));
            }
        }

        static String label(String cut) {
            return switch (cut) { case "*orbit" -> "چرخش دور بازیکن"; case "*sky" -> "فرود از آسمان"; case "*tour" -> "نمای هوایی"; default -> cut; };
        }

        @Override
        protected void init() {
            int left = width / 2 - 150;
            choices("time", 30, s.time(), "عادی", "همیشه روز", "همیشه شب");
            choices("weather", 62, s.weather(), "عادی", "صاف", "بارانی", "طوفانی", "برفی");
            choices("season", 94, s.season(), "بی‌فصل", "بهار", "تابستان", "پاییز", "زمستان");

            String song = songs.isEmpty() ? "آهنگی نیست" : songs.get(fileIndex % songs.size());
            button(song, left, 126, 150, () -> { fileIndex++; rebuildWidgets(); });
            button("پخش برای همه", left + 152, 126, 80, () -> { if (!songs.isEmpty()) send("music", song, "", 0); });
            button("آهنگ اصلی", left + 234, 126, 66, () -> send("stopmusic", "", "", 0));

            List<String> players = new ArrayList<>(List.of("همه بازیکنان"));
            if (minecraft.getConnection() != null)
                minecraft.getConnection().getOnlinePlayers().forEach(p -> players.add(p.getProfile().getName()));
            int target = targetIndex % players.size();
            String cut = cuts.get(cutIndex % cuts.size());
            button(label(cut), left, 158, 150, () -> { cutIndex++; rebuildWidgets(); });
            button(players.get(target), left + 152, 158, 148, () -> { targetIndex++; rebuildWidgets(); });
            text = new EditBox(font, left + 1, 179, 148, 16, Component.literal("متن"));
            text.setMaxLength(100);
            text.setValue(caption);
            text.setResponder(v -> caption = v);
            text.setHint(Component.literal("متن زیرنویس"));
            addRenderableWidget(text);
            button(skippable ? "قابل رد کردن" : "غیرقابل رد کردن", left + 152, 178, 80, () -> { skippable = !skippable; rebuildWidgets(); });
            button("پخش", left + 234, 178, 66, () -> {
                send("cut", cut, target == 0 ? "" : players.get(target), skippable ? 1 : 0);
                onClose();
            });
            button("ایونت", left, 214, 148, () -> send("ev_open", "", "", 0));
            button("ساخت کات‌سین", left + 152, 214, 148, () -> {
                Editor.on = true;
                onClose();
                minecraft.player.displayClientMessage(Component.literal("حالت ساخت: K ثبت نما | L حذف آخرین | J ذخیره | Z خروج"), false);
            });
        }

        /** drag an mp3 or cut file from the computer onto the game window to upload it */
        @Override
        public void onFilesDrop(List<Path> paths) {
            for (Path path : paths) {
                String name = path.getFileName().toString().replaceAll("[^\\p{L}\\p{N}._-]", "_").toLowerCase(Locale.ROOT);
                if (!(name.endsWith(".mp3") || name.endsWith(".cut")) || name.length() > 80) continue;
                if (path.toFile().length() > Tanzimat.MAX) continue;
                File source = path.toFile();
                String upName = name;
                upload.add(new Tanzimat.Transfer(source) {
                    @Override Tanzimat.Part next() throws IOException {
                        Tanzimat.Part p = super.next();
                        return new Tanzimat.Part(upName, p.total(), p.offset(), p.data());
                    }
                });
                break;   // one file at a time
            }
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            g.drawCenteredString(font, title, width / 2, 6, 0xFFFFFF);
            String[] heads = {"زمان", "آب و هوا", "فصل", "آهنگ", "کات‌سین"};
            for (int i = 0; i < 5; i++) g.drawCenteredString(font, Component.literal(heads[i]), width / 2, 20 + i * 32, 0xFFFF88);
            g.drawCenteredString(font, Component.literal(upload.isEmpty() ? "برای آپلود، فایل mp3 یا cut را روی همین پنجره بکشید"
                    : "در حال آپلود... " + upload.peek().offset * 100 / Math.max(1, upload.peek().total) + "%"), width / 2, 202, 0xAAAAAA);
            super.render(g, mx, my, pt);
        }

        @Override public boolean isPauseScreen() { return false; }
    }
}
