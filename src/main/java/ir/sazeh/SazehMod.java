package ir.sazeh;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Supplier;

@Mod(SazehMod.ID)
public class SazehMod {
    public static final String ID = "sazeh";
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final RegistryObject<Block> LIFT = BLOCKS.register("lift",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).lightLevel(s -> 14)));
    static final RegistryObject<Item> LIFT_ITEM = ITEMS.register("lift", () -> new BlockItem(LIFT.get(), new Item.Properties()));
    static final Set<UUID> SNEAKING = new HashSet<>();
    public static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** client -> server. type = -1 means a file from config/sazeh */
    public record Action(String op, int type, String name, int w, int d, int floors, int opt, BlockPos a, BlockPos b) {
        void write(FriendlyByteBuf f) {
            f.writeUtf(op); f.writeInt(type); f.writeUtf(name); f.writeInt(w); f.writeInt(d); f.writeInt(floors); f.writeInt(opt);
            f.writeBlockPos(a); f.writeBlockPos(b);
        }
        static Action read(FriendlyByteBuf f) {
            return new Action(f.readUtf(), f.readInt(), f.readUtf(), f.readInt(), f.readInt(), f.readInt(), f.readInt(), f.readBlockPos(), f.readBlockPos());
        }
    }
    /** server -> client. op = "open" (file list) or "file" (structure bytes) */
    public record Reply(String op, String text, byte[] data) {
        void write(FriendlyByteBuf f) { f.writeUtf(op); f.writeUtf(text); f.writeByteArray(data); }
        static Reply read(FriendlyByteBuf f) { return new Reply(f.readUtf(), f.readUtf(), f.readByteArray()); }
    }

    public static class Plan {
        public int w, h, d, base;
        public final Long2ObjectOpenHashMap<BlockState> map = new Long2ObjectOpenHashMap<>();
        public static long key(int x, int y, int z) { return x | (long) z << 20 | (long) y << 40; }
        public static int x(long k) { return (int) (k & 0xFFFFF); }
        public static int z(long k) { return (int) (k >> 20 & 0xFFFFF); }
        public static int y(long k) { return (int) (k >> 40); }
    }

    public static Plan generate(int type, int w, int d, int floors, int opt) {
        return generate(type, w, d, floors, opt, 0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    /** blocks of one window; w, d and h always describe the whole structure */
    public static Plan generate(int type, int w, int d, int floors, int opt, int x0, int z0, int x1, int z1) {
        Gen g = Gen.make(type, w, d, floors, opt, x0, z0, x1, z1);
        Plan p = new Plan();
        p.w = g.w; p.h = g.h; p.d = g.d; p.base = g.base;
        if (type / 10 == 15 || type / 10 == 16) p.h = g.base + 80;
        Map<String, BlockState> cache = new HashMap<>();
        g.map.forEach((k, v) -> p.map.put((long) k, cache.computeIfAbsent(v, SazehMod::parse)));
        return p;
    }

    static BlockState parse(String s) {
        int i = s.indexOf('[');
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation(i < 0 ? s : s.substring(0, i)));
        BlockState state = b.defaultBlockState();
        if (i < 0) return state;
        Direction dir = s.contains("south") ? Direction.SOUTH : s.contains("north") ? Direction.NORTH
                : s.contains("east") ? Direction.EAST : Direction.WEST;
        if (b instanceof DoorBlock) return state.setValue(DoorBlock.FACING, Direction.byName(s.substring(s.indexOf("facing=") + 7, s.indexOf(','))))
                .setValue(DoorBlock.HALF, s.contains("half=upper") ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
        if (b instanceof StairBlock) return state.setValue(StairBlock.FACING, dir);
        if (b instanceof LadderBlock) return state.setValue(LadderBlock.FACING, dir);
        if (b instanceof RedstoneLampBlock) return state.setValue(RedstoneLampBlock.LIT, true);
        return state;
    }

    /** vanilla structure block format */
    public static Plan load(byte[] bytes) throws IOException {
        CompoundTag t = NbtIo.readCompressed(new ByteArrayInputStream(bytes));
        ListTag size = t.getList("size", Tag.TAG_INT), pal = t.getList("palette", Tag.TAG_COMPOUND);
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < pal.size(); i++) states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), pal.getCompound(i)));
        Plan p = new Plan();
        p.w = size.getInt(0); p.h = size.getInt(1); p.d = size.getInt(2);
        ListTag blocks = t.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag b = blocks.getCompound(i);
            ListTag pos = b.getList("pos", Tag.TAG_INT);
            p.map.put(Plan.key(pos.getInt(0), pos.getInt(1), pos.getInt(2)), states.get(b.getInt("state")));
        }
        return p;
    }

    static final int TILE = 64, UNDO_LIMIT = 6_000_000;
    static final long BUDGET = 30_000_000L;   // nanoseconds of building per server tick

    /** one build or demolish; kept after finishing so that it can be deleted again */
    static class Job {
        int id, tx, tz, w, h, d, cursor, undoCursor;
        String name, state = "run";
        ServerLevel level; UUID owner; Plan plan; Action spec; BlockPos origin;
        boolean noUndo;
        long[] keys; // positions of the current tile
        final LongArrayList undoPos = new LongArrayList();
        final IntArrayList undoState = new IntArrayList();
        int percent() { return state.equals("done") ? 100 : (int) Math.min(99, 100L * (tz / TILE * ((w + TILE - 1) / TILE) + tx / TILE) / Math.max(1, ((w + TILE - 1) / TILE) * ((d + TILE - 1) / TILE))); }
    }
    static final List<Job> JOBS = new ArrayList<>();
    static int nextId = 1, ticks;
    /** chunks to send once more after the light engine has caught up */
    static final Map<LevelChunk, Integer> RESEND = new LinkedHashMap<>();

    public SazehMod() {
        NET.registerMessage(0, Action.class, Action::write, Action::read, SazehMod::onAction);
        NET.registerMessage(1, Reply.class, Reply::write, Reply::read, SazehMod::onReply);
        MinecraftForge.EVENT_BUS.addListener(SazehMod::commands);
        MinecraftForge.EVENT_BUS.addListener(SazehMod::tick);
        BLOCKS.register(FMLJavaModLoadingContext.get().getModEventBus());
        ITEMS.register(FMLJavaModLoadingContext.get().getModEventBus());
        MinecraftForge.EVENT_BUS.addListener(SazehMod::jump);
        MinecraftForge.EVENT_BUS.addListener(SazehMod::sneak);
        folder().mkdirs();
        Tanzimat.init();
    }

    static void jump(LivingEvent.LivingJumpEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) ride(p, 1);
    }

    static void sneak(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        if (!p.isShiftKeyDown()) SNEAKING.remove(p.getUUID());
        else if (SNEAKING.add(p.getUUID())) ride(p, -1);
    }

    /** standing on a lift pad: jump goes to the next pad above, sneak to the next below */
    static void ride(ServerPlayer p, int dir) {
        ServerLevel level = p.serverLevel();
        BlockPos pad = BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ());
        if (!level.getBlockState(pad).is(LIFT.get())) return;
        for (int i = 3; i <= 64; i++) {
            BlockPos to = pad.above(i * dir);
            if (level.getBlockState(to).is(LIFT.get()) && level.getBlockState(to.above()).isAir() && level.getBlockState(to.above(2)).isAir()) {
                p.teleportTo(p.getX(), to.getY() + 1, p.getZ());
                return;
            }
        }
    }

    static File folder() { return FMLPaths.CONFIGDIR.get().resolve("sazeh").toFile(); }

    static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("bild").requires(s -> s.hasPermission(2)).executes(c -> {
            sendList(c.getSource().getPlayerOrException());
            return 1;
        }).then(Commands.literal("stop").executes(c -> {
            JOBS.forEach(job -> { if (job.state.equals("run")) job.state = "paused"; });
            c.getSource().sendSuccess(() -> Component.literal("همه ساخت‌ها متوقف شدند"), true);
            return 1;
        })));
    }

    static void send(ServerPlayer p, Reply r) { NET.send(PacketDistributor.PLAYER.with(() -> p), r); }

    static void sendList(ServerPlayer p) {
        String[] names = folder().list((dir, n) -> n.endsWith(".nbt"));
        if (names != null) Arrays.sort(names);
        send(p, new Reply("open", names == null ? "" : String.join("\n", names), new byte[0]));
    }

    static void onReply(Reply r, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSide.reply(r)));
        ctx.get().setPacketHandled(true);
    }

    static void onAction(Action a, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer p = ctx.get().getSender();
            if (p == null || !p.hasPermissions(2)) return;
            try { handle(p, a); }
            catch (Exception ex) { say(p, "خطا: " + ex.getMessage()); }
        });
        ctx.get().setPacketHandled(true);
    }

    static void say(ServerPlayer p, String s) { p.sendSystemMessage(Component.literal(s)); }

    static File file(String name) throws IOException {
        File f = new File(folder(), name);
        if (!f.getCanonicalFile().getParentFile().equals(folder().getCanonicalFile()) || !f.isFile())
            throw new IOException("فایل پیدا نشد");
        return f;
    }

    static void handle(ServerPlayer p, Action a) throws IOException {
        if (a.op.equals("load")) {
            byte[] data = Files.readAllBytes(file(a.name).toPath());
            if (data.length > 1_000_000) { say(p, "این فایل برای پیش‌نمایش خیلی بزرگ است"); return; }
            send(p, new Reply("file", a.name, data));
            return;
        }
        if (a.op.equals("jobs")) { sendJobs(p); return; }
        if (a.op.equals("pause") || a.op.equals("delete")) {
            for (Job job : JOBS) if (job.id == a.type) {
                if (a.op.equals("delete")) {
                    if (job.noUndo) { say(p, "این سازه برای حذف خودکار خیلی بزرگ بود؛ از تخریب محدوده استفاده کن"); job.state = "paused"; }
                    else { job.state = "delete"; job.undoCursor = job.undoPos.size(); }
                } else if (!job.state.equals("done") && !job.state.equals("delete")) job.state = job.state.equals("paused") ? "run" : "paused";
            }
            sendJobs(p);
            return;
        }
        if (a.op.equals("undo")) {
            for (int i = JOBS.size() - 1; i >= 0; i--) {
                Job job = JOBS.get(i);
                if (job.owner.equals(p.getUUID()) && !job.noUndo && !job.state.equals("delete")) {
                    job.state = "delete"; job.undoCursor = job.undoPos.size(); say(p, "در حال برگشت..."); return;
                }
            }
            say(p, "چیزی برای برگشت نیست");
            return;
        }
        Job job = new Job();
        job.id = nextId++; job.level = p.serverLevel(); job.owner = p.getUUID();
        if (a.op.equals("build")) {
            if (a.type < 0) job.plan = load(Files.readAllBytes(file(a.name).toPath()));
            else job.spec = a;
            Plan size = a.type < 0 ? job.plan : generate(a.type, a.w, a.d, a.floors, a.opt, 0, 0, 0, 0);
            job.origin = a.a; job.w = size.w; job.h = size.h; job.d = size.d;
            job.name = a.type < 0 ? a.name : Gen.name(a.type) + " " + (a.type % 10 + 1);
            if (job.origin.getY() < job.level.getMinBuildHeight() || job.origin.getY() + job.h > job.level.getMaxBuildHeight())
                say(p, "بخشی از سازه بیرون از ارتفاع دنیاست و ساخته نمی‌شود (زیرزمین یا نوک برج)");
        } else {
            BlockPos min = new BlockPos(Math.min(a.a.getX(), a.b.getX()), Math.min(a.a.getY(), a.b.getY()), Math.min(a.a.getZ(), a.b.getZ()));
            job.origin = min;
            job.w = Math.abs(a.a.getX() - a.b.getX()) + 1;
            job.h = Math.abs(a.a.getY() - a.b.getY()) + 1;
            job.d = Math.abs(a.a.getZ() - a.b.getZ()) + 1;
            long volume = (long) job.w * job.h * job.d;
            if (a.op.equals("copy")) { copy(p, job, volume); return; }
            if (!a.op.equals("demolish") || volume > 100_000_000) { say(p, "محدوده خیلی بزرگ است"); return; }
            job.plan = new Plan();
            job.name = "تخریب";
        }
        JOBS.add(job);
        while (JOBS.size() > 8 && JOBS.get(0).state.equals("done")) JOBS.remove(0);
        say(p, "شروع شد: " + job.name);
    }

    static void sendJobs(ServerPlayer p) {
        StringBuilder b = new StringBuilder();
        for (Job j : JOBS) b.append(j.id).append('|').append(j.name.replace('|', ' ')).append('|').append(j.state).append('|').append(j.percent()).append('\n');
        send(p, new Reply("jobs", b.toString().trim(), new byte[0]));
    }

    static void copy(ServerPlayer p, Job j, long volume) throws IOException {
        if (volume > 1_000_000) { say(p, "برای کپی حداکثر یک میلیون بلاک"); return; }
        ListTag blocks = new ListTag(), pal = new ListTag();
        Map<BlockState, Integer> ids = new HashMap<>();
        for (int y = 0; y < j.h; y++) for (int z = 0; z < j.d; z++) for (int x = 0; x < j.w; x++) {
            BlockState s = j.level.getBlockState(j.origin.offset(x, y, z));
            if (s.isAir()) continue;
            int id = ids.computeIfAbsent(s, k -> { pal.add(NbtUtils.writeBlockState(k)); return pal.size() - 1; });
            CompoundTag b = new CompoundTag();
            b.put("pos", ints(x, y, z));
            b.putInt("state", id);
            blocks.add(b);
        }
        CompoundTag t = new CompoundTag();
        t.put("size", ints(j.w, j.h, j.d));
        t.put("palette", pal);
        t.put("blocks", blocks);
        String name = "copy-" + System.currentTimeMillis() + ".nbt";
        NbtIo.writeCompressed(t, new File(folder(), name));
        say(p, "کپی ذخیره شد: " + name);
        sendList(p);
    }

    static ListTag ints(int... v) {
        ListTag l = new ListTag();
        for (int i : v) l.add(IntTag.valueOf(i));
        return l;
    }

    static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ticks++;
        for (var it = RESEND.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            if (entry.getValue() <= ticks) { resend(entry.getKey()); it.remove(); }
        }
        List<Job> active = new ArrayList<>();
        for (Job j : JOBS) if (j.state.equals("run") || j.state.equals("delete")) active.add(j);
        if (active.isEmpty()) return;
        long end = System.nanoTime() + BUDGET;
        // all active builds advance together
        long share = BUDGET / active.size();
        for (Job j : active) {
            Set<LevelChunk> touched = new LinkedHashSet<>();
            long until = Math.min(end, System.nanoTime() + share);
            if (j.state.equals("delete")) restore(j, until, touched);
            else build(j, until, touched);
            for (LevelChunk c : touched) {
                Heightmap.primeHeightmaps(c, ChunkStatus.FULL.heightmapsAfter());
                c.setUnsaved(true);
                resend(c);
                RESEND.put(c, ticks + 40);
            }
        }
    }

    static void resend(LevelChunk c) {
        ServerLevel level = (ServerLevel) c.getLevel();
        var packet = new ClientboundLevelChunkWithLightPacket(c, level.getLightEngine(), null, null);
        for (ServerPlayer p : level.getChunkSource().chunkMap.getPlayers(c.getPos(), false)) p.connection.send(packet);
    }

    /** writes straight into the chunk section: no block updates, so it is many times faster than setBlock */
    static BlockState put(ServerLevel level, BlockPos pos, BlockState s, Set<LevelChunk> touched) {
        LevelChunk c = level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        int index = c.getSectionIndex(pos.getY());
        LevelChunkSection section = c.getSection(index);
        BlockState old = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        if (old == s) return old;
        if (old.hasBlockEntity()) c.removeBlockEntity(pos);
        if (s.hasBlockEntity()) { level.setBlock(pos, s, 2); return old; }
        boolean empty = section.hasOnlyAir();
        section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, s, false);
        if (empty != section.hasOnlyAir())
            level.getLightEngine().updateSectionStatus(SectionPos.of(c.getPos(), c.getSectionYFromSectionIndex(index)), section.hasOnlyAir());
        if (s.getLightEmission() > 0 || old.getLightEmission() > 0) level.getLightEngine().checkBlock(pos.immutable());
        touched.add(c);
        return old;
    }

    static void restore(Job j, long end, Set<LevelChunk> touched) {
        int count = 0;
        while (j.undoCursor > 0) {
            if ((++count & 1023) == 0 && System.nanoTime() > end) return;
            j.undoCursor--;
            put(j.level, BlockPos.of(j.undoPos.getLong(j.undoCursor)), Block.stateById(j.undoState.getInt(j.undoCursor)), touched);
        }
        JOBS.remove(j);
        tell(j, "حذف شد: " + j.name);
    }

    static void build(Job j, long end, Set<LevelChunk> touched) {
        while (System.nanoTime() < end) {
            int tw = Math.min(TILE, j.w - j.tx), td = Math.min(TILE, j.d - j.tz);
            if (j.keys == null) { prepare(j, tw, td); }
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int count = 0;
            while (j.cursor < j.keys.length) {
                if ((++count & 1023) == 0 && System.nanoTime() > end) return;
                long k = j.keys[j.cursor++];
                int x = Plan.x(k), y = Plan.y(k), z = Plan.z(k);
                pos.setWithOffset(j.origin, x, y, z);
                if (j.level.isOutsideBuildHeight(pos)) continue;
                BlockState s = j.plan.map.get(k);
                if (s == null) s = Blocks.AIR.defaultBlockState();
                if (s.getBlock() instanceof IronBarsBlock) s = Block.updateFromNeighbourShapes(s, j.level, pos);
                BlockState old = put(j.level, pos, s, touched);
                if (old != s && !j.noUndo) {
                    j.undoPos.add(pos.asLong());
                    j.undoState.add(Block.getId(old));
                    if (j.undoPos.size() > UNDO_LIMIT) { j.noUndo = true; j.undoPos.clear(); j.undoPos.trim(); j.undoState.clear(); j.undoState.trim(); }
                }
            }
            j.keys = null; j.cursor = 0;
            if (j.spec != null) j.plan = null;
            j.tx += TILE;
            if (j.tx >= j.w) { j.tx = 0; j.tz += TILE; }
            if (j.tz >= j.d) {
                j.state = "done";
                tell(j, "تمام شد: " + j.name);
                return;
            }
        }
    }

    /** generate one tile and list the positions that have to change, bottom to top */
    static void prepare(Job j, int tw, int td) {
        if (j.spec != null) {
            Action a = j.spec;
            j.plan = generate(a.type, a.w, a.d, a.floors, a.opt, j.tx, j.tz, j.tx + tw, j.tz + td);
        }
        int base = j.plan.base;
        LongArrayList keys = new LongArrayList();
        int[] top = new int[tw * td];
        for (int x = 0; x < tw; x++) for (int z = 0; z < td; z++) {
            int gx = j.origin.getX() + j.tx + x, gz = j.origin.getZ() + j.tz + z;
            top[z * tw + x] = j.level.getChunk(gx >> 4, gz >> 4).getHeight(Heightmap.Types.WORLD_SURFACE, gx, gz) + 1 - j.origin.getY();
        }
        for (long k : j.plan.map.keySet()) {
            int x = Plan.x(k) - j.tx, z = Plan.z(k) - j.tz;
            if (x >= 0 && z >= 0 && x < tw && z < td) keys.add(k);
        }
        // clear old terrain above the ground of the structure
        for (int x = 0; x < tw; x++) for (int z = 0; z < td; z++)
            for (int y = base; y < Math.min(top[z * tw + x], j.h); y++) {
                long k = Plan.key(j.tx + x, y, j.tz + z);
                if (!j.plan.map.containsKey(k)) keys.add(k);
            }
        j.keys = keys.toLongArray();
        Arrays.sort(j.keys);
    }

    static void tell(Job j, String text) {
        ServerPlayer p = j.level.getServer().getPlayerList().getPlayer(j.owner);
        if (p != null) say(p, text);
    }
}
