package ir.sazeh;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;

/** /tanzimat: time, weather, seasons, music and cutscenes (server side) */
public class Tanzimat {
    static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SazehMod.ID, "tanzimat"), () -> "1", "1"::equals, "1"::equals);
    static final int CHUNK = 30_000, MAX = 250_000_000, PER_TICK = 8;

    public record Cmd(String op, String name, String target, String title, int n) {
        void write(FriendlyByteBuf f) { f.writeUtf(op); f.writeUtf(name); f.writeUtf(target); f.writeUtf(title); f.writeInt(n); }
        static Cmd read(FriendlyByteBuf f) { return new Cmd(f.readUtf(), f.readUtf(), f.readUtf(), f.readUtf(), f.readInt()); }
    }
    /** a piece of a media file, used in both directions */
    public record Part(String name, int total, int offset, byte[] data) {
        void write(FriendlyByteBuf f) { f.writeUtf(name); f.writeInt(total); f.writeInt(offset); f.writeByteArray(data); }
        static Part read(FriendlyByteBuf f) { return new Part(f.readUtf(), f.readInt(), f.readInt(), f.readByteArray(CHUNK)); }
    }
    public record State(int time, int weather, int season, String files) {
        void write(FriendlyByteBuf f) { f.writeInt(time); f.writeInt(weather); f.writeInt(season); f.writeUtf(files); }
        static State read(FriendlyByteBuf f) { return new State(f.readInt(), f.readInt(), f.readInt(), f.readUtf()); }
    }
    public record Play(String kind, String name, String title, boolean skippable) {
        void write(FriendlyByteBuf f) { f.writeUtf(kind); f.writeUtf(name); f.writeUtf(title); f.writeBoolean(skippable); }
        static Play read(FriendlyByteBuf f) { return new Play(f.readUtf(), f.readUtf(), f.readUtf(), f.readBoolean()); }
    }

    static int time, weather, season;
    static String music = "";
    static final Map<UUID, Deque<Object>> OUT = new HashMap<>();
    /** what each player already received since joining, so big videos are sent only once */
    static final Map<UUID, Set<String>> SENT = new HashMap<>();

    /** a file waiting to be sent, read piece by piece */
    static class Transfer {
        final File file; final long total; long offset;
        Transfer(File file) { this.file = file; total = file.length(); }
        Part next() throws IOException {
            try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
                in.seek(offset);
                byte[] data = new byte[(int) Math.min(CHUNK, total - offset)];
                in.readFully(data);
                Part part = new Part(file.getName(), (int) total, (int) offset, data);
                offset += data.length;
                return part;
            }
        }
    }
    static final Random RANDOM = new Random();

    static void init() {
        NET.registerMessage(0, Cmd.class, Cmd::write, Cmd::read, (m, c) -> server(c, p -> command(p, m)));
        NET.registerMessage(1, Part.class, Part::write, Part::read, (m, c) -> {
            if (c.get().getDirection().getReceptionSide().isServer()) server(c, p -> upload(p, m));
            else client(c, () -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TanzimatClient.part(m)));
        });
        NET.registerMessage(2, State.class, State::write, State::read,
                (m, c) -> client(c, () -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TanzimatClient.state(m))));
        NET.registerMessage(3, Play.class, Play::write, Play::read,
                (m, c) -> client(c, () -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TanzimatClient.play(m))));
        MinecraftForge.EVENT_BUS.addListener(Tanzimat::commands);
        MinecraftForge.EVENT_BUS.addListener(Tanzimat::login);
        MinecraftForge.EVENT_BUS.addListener(Tanzimat::tick);
        media().mkdirs();
        Events.init();
        loadSettings();
    }

    interface Action { void run(ServerPlayer p) throws Exception; }

    static void server(Supplier<NetworkEvent.Context> c, Action action) {
        c.get().enqueueWork(() -> {
            ServerPlayer p = c.get().getSender();
            if (p == null || !p.hasPermissions(2)) return;
            try { action.run(p); }
            catch (Exception e) { p.sendSystemMessage(Component.literal("خطا: " + e.getMessage())); }
        });
        c.get().setPacketHandled(true);
    }

    static void client(Supplier<NetworkEvent.Context> c, Runnable r) {
        c.get().enqueueWork(r);
        c.get().setPacketHandled(true);
    }

    static File media() { return FMLPaths.CONFIGDIR.get().resolve("sazeh").resolve("media").toFile(); }
    static File settings() { return FMLPaths.CONFIGDIR.get().resolve("sazeh").resolve("tanzimat.properties").toFile(); }

    static void loadSettings() {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(settings())) { p.load(in); } catch (IOException ignored) { }
        time = Integer.parseInt(p.getProperty("time", "0"));
        weather = Integer.parseInt(p.getProperty("weather", "0"));
        season = Integer.parseInt(p.getProperty("season", "0"));
        music = p.getProperty("music", "");
    }

    static void saveSettings() {
        Properties p = new Properties();
        p.setProperty("time", "" + time); p.setProperty("weather", "" + weather);
        p.setProperty("season", "" + season); p.setProperty("music", music);
        try (OutputStream out = new FileOutputStream(settings())) { p.store(out, "sazeh"); } catch (IOException ignored) { }
    }

    static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("tanzimat").requires(s -> s.hasPermission(2)).executes(c -> {
            menu(c.getSource().getPlayerOrException());
            return 1;
        }));
    }

    static void menu(ServerPlayer p) {
        String[] files = media().list((dir, n) -> n.endsWith(".mp3") || n.endsWith(".cut") || n.endsWith(".scene"));
        if (files != null) Arrays.sort(files);
        NET.send(PacketDistributor.PLAYER.with(() -> p), new State(time, weather, season, files == null ? "" : String.join("\n", files)));
    }

    static void applyWorld(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(time == 0, server);
        if (time == 1) level.setDayTime(6000);
        if (time == 2) level.setDayTime(18000);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(weather == 0, server);
        // our snow is drawn by the mod, so the vanilla sky stays dry while it snows
        if (weather == 1 || weather == 4) level.setWeatherParameters(1_000_000, 0, false, false);
        if (weather == 2) level.setWeatherParameters(0, 1_000_000, true, false);
        if (weather == 3) level.setWeatherParameters(0, 1_000_000, true, true);
    }

    static void command(ServerPlayer p, Cmd c) throws Exception {
        MinecraftServer server = p.getServer();
        if (c.op.startsWith("ev_")) { Events.admin(p, c); return; }
        switch (c.op) {
            case "time" -> time = c.n;
            case "weather" -> { weather = c.n; season = 0; }
            case "season" -> { season = c.n; weather = new int[]{0, 2, 1, 2, 4}[c.n]; }
            case "music" -> {
                music = c.name;
                for (ServerPlayer t : server.getPlayerList().getPlayers()) sendMusic(t);
            }
            case "stopmusic" -> {
                music = "";
                for (ServerPlayer t : server.getPlayerList().getPlayers()) queue(t, new Play("stopmusic", "", "", true));
            }
            case "cut" -> {
                int count = 0;
                for (ServerPlayer t : server.getPlayerList().getPlayers()) {
                    if (!c.target.isEmpty() && !t.getGameProfile().getName().equals(c.target)) continue;
                    if (!c.name.startsWith("*")) sendFile(t, c.name);
                    queue(t, new Play("cut", c.name, c.title, c.n == 1));
                    count++;
                }
                p.sendSystemMessage(Component.literal("کات‌سین برای " + count + " نفر فرستاده شد"));
                return;
            }
            default -> { return; }
        }
        if (c.op.equals("time") || c.op.equals("weather") || c.op.equals("season")) {
            applyWorld(server);
            for (ServerPlayer t : server.getPlayerList().getPlayers()) queue(t, new Play("snow", "" + (weather == 4 ? 1 : 0), "", true));
        }
        saveSettings();
        menu(p);
    }

    static File file(String name) throws IOException {
        File f = new File(media(), name);
        if (!f.getCanonicalFile().getParentFile().equals(media().getCanonicalFile())) throw new IOException("اسم فایل نادرست است");
        return f;
    }

    static void upload(ServerPlayer p, Part m) throws IOException {
        if (m.total <= 0 || m.total > MAX || !(m.name.endsWith(".mp3") || m.name.endsWith(".cut") || m.name.endsWith(".scene")))
            throw new IOException("فقط mp3 یا cut یا scene تا ۲۵۰ مگابایت");
        File target = file(m.name), part = new File(media(), p.getStringUUID() + ".part");
        if (m.offset == 0) Files.deleteIfExists(part.toPath());
        if (part.length() != m.offset || m.offset + (long) m.data.length > m.total) throw new IOException("آپلود ناقص شد");
        try (FileOutputStream out = new FileOutputStream(part, true)) { out.write(m.data); }
        if (part.length() == m.total) {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            p.sendSystemMessage(Component.literal("آپلود شد: " + m.name));
            if (!m.name.endsWith(".scene")) menu(p);
        }
    }

    static void queue(ServerPlayer p, Object packet) { OUT.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>()).add(packet); }

    static void sendFile(ServerPlayer p, String name) throws IOException {
        File f = file(name);
        if (!f.isFile()) throw new IOException("فایل پیدا نشد");
        String key = name + ":" + f.length() + ":" + f.lastModified();
        if (SENT.computeIfAbsent(p.getUUID(), k -> new HashSet<>()).add(key)) queue(p, new Transfer(f));
    }

    static void sendMusic(ServerPlayer p) {
        try {
            sendFile(p, music);
            queue(p, new Play("music", music, "", true));
        } catch (IOException e) { music = ""; }
    }

    static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        SENT.remove(p.getUUID());
        OUT.remove(p.getUUID());
        queue(p, new Play("snow", weather == 4 ? "1" : "0", "", true));
        if (!music.isEmpty()) sendMusic(p);
    }

    static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = e.getServer();
        // at most four file pieces per player per tick, so joining does not flood the connection
        for (var it = OUT.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p == null) { it.remove(); continue; }
            for (int i = 0; i < PER_TICK && !entry.getValue().isEmpty(); i++) {
                Object packet = entry.getValue().peek();
                if (packet instanceof Transfer t) {
                    try {
                        Part piece = t.next();
                        NET.send(PacketDistributor.PLAYER.with(() -> p), piece);
                    } catch (IOException ex) { t.offset = t.total; }
                    if (t.offset >= t.total) entry.getValue().poll();
                } else {
                    entry.getValue().poll();
                    NET.send(PacketDistributor.PLAYER.with(() -> p), packet);
                }
            }
            if (entry.getValue().isEmpty()) it.remove();
        }
        if (server.getTickCount() % 4 != 0) return;
        // winter: snow settles around players; other seasons: it melts again in warm biomes
        ServerLevel level = server.overworld();
        boolean snowing = weather == 4;
        if (!snowing && season == 0) return;
        for (ServerPlayer p : level.players()) for (int i = 0; i < (snowing ? 24 : 60); i++) {
            int x = p.getBlockX() + RANDOM.nextInt(129) - 64, z = p.getBlockZ() + RANDOM.nextInt(129) - 64;
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
            if (snowing) {
                if (level.isEmptyBlock(pos) && Blocks.SNOW.defaultBlockState().canSurvive(level, pos))
                    level.setBlockAndUpdate(pos, Blocks.SNOW.defaultBlockState());
            } else if (!level.getBiome(pos).value().coldEnoughToSnow(pos)) {
                for (BlockPos at : new BlockPos[]{pos, pos.below()})
                    if (level.getBlockState(at).is(Blocks.SNOW)) level.removeBlock(at, false);
            }
        }
    }
}
