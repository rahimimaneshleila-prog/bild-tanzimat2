package ir.sazeh;

import net.minecraft.commands.Commands;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.PacketDistributor;

import java.io.*;
import java.util.*;

/** server events: timed gifts, lucky wheel, prize rain, mining and hunting races */
public class Events {
    static final int GIFTS = 0, WHEEL = 1, RAIN = 2, MINE = 3, HUNT = 4, MAX_PRIZES = 9;
    /** minutes between gifts and between free spins */
    static final int GIFT_EVERY = 5, SPIN_EVERY = 10;

    /** server -> client */
    public record View(CompoundTag tag) {
        void write(FriendlyByteBuf f) { f.writeNbt(tag); }
        static View read(FriendlyByteBuf f) { return new View(f.readNbt()); }
    }
    /** any player -> server: open, claim, spin */
    public record Ask(String op, int n) {
        void write(FriendlyByteBuf f) { f.writeUtf(op, 16); f.writeInt(n); }
        static Ask read(FriendlyByteBuf f) { return new Ask(f.readUtf(16), f.readInt()); }
    }

    /** prizes, active event, per player progress; saved as one NBT file */
    static CompoundTag data = new CompoundTag();

    static void init() {
        Tanzimat.NET.registerMessage(4, View.class, View::write, View::read,
                (m, c) -> Tanzimat.client(c, () -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> EventClient.view(m.tag()))));
        Tanzimat.NET.registerMessage(5, Ask.class, Ask::write, Ask::read, (m, c) -> {
            c.get().enqueueWork(() -> {
                ServerPlayer p = c.get().getSender();
                if (p != null) ask(p, m);
            });
            c.get().setPacketHandled(true);
        });
        MinecraftForge.EVENT_BUS.addListener(Events::commands);
        MinecraftForge.EVENT_BUS.addListener(Events::tick);
        MinecraftForge.EVENT_BUS.addListener(Events::mined);
        MinecraftForge.EVENT_BUS.addListener(Events::killed);
        MinecraftForge.EVENT_BUS.addListener(Events::login);
        MinecraftForge.EVENT_BUS.addListener(Events::started);
    }

    static File file() { return FMLPaths.CONFIGDIR.get().resolve("sazeh").resolve("events.nbt").toFile(); }

    static void started(ServerStartedEvent e) {
        try { data = file().isFile() ? NbtIo.readCompressed(file()) : new CompoundTag(); }
        catch (IOException ex) { data = new CompoundTag(); }
    }

    static void save() {
        try { NbtIo.writeCompressed(data, file()); } catch (IOException e) { e.printStackTrace(); }
    }

    static boolean active() { return data.getLong("end") > System.currentTimeMillis(); }
    static ListTag prizes() {
        if (!data.contains("prizes")) data.put("prizes", new ListTag());
        return data.getList("prizes", Tag.TAG_COMPOUND);
    }
    static CompoundTag progress(ServerPlayer p) {
        if (!data.contains("players")) data.put("players", new CompoundTag());
        CompoundTag all = data.getCompound("players");
        String id = p.getStringUUID();
        if (!all.contains(id)) all.put(id, new CompoundTag());
        CompoundTag mine = all.getCompound(id);
        mine.putString("name", p.getGameProfile().getName());
        return mine;
    }

    static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("event").executes(c -> {
            send(c.getSource().getPlayerOrException(), "menu", -1);
            return 1;
        }));
    }

    static void send(ServerPlayer p, String screen, int won) {
        CompoundTag t = new CompoundTag();
        t.putString("screen", screen);
        t.putBoolean("active", active());
        t.putInt("type", data.getInt("type"));
        t.putString("title", data.getString("title"));
        long now = System.currentTimeMillis();
        t.putInt("left", (int) Math.max(0, (data.getLong("end") - now) / 1000));
        t.putInt("elapsed", (int) Math.max(0, (now - data.getLong("start")) / 1000));
        t.put("prizes", prizes().copy());
        CompoundTag mine = progress(p);
        t.putInt("claimed", mine.getInt("claimed"));
        t.putInt("spins", spins(mine));
        t.putString("scores", scores(5));
        t.putInt("won", won);
        Tanzimat.NET.send(PacketDistributor.PLAYER.with(() -> p), new View(t));
    }

    static void sendAll(MinecraftServer server, String screen) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) send(p, screen, -1);
    }

    static int spins(CompoundTag mine) {
        int earned = 1 + (int) ((System.currentTimeMillis() - data.getLong("start")) / (SPIN_EVERY * 60_000L));
        return active() && data.getInt("type") == WHEEL ? Math.max(0, earned - mine.getInt("used")) : 0;
    }

    static List<CompoundTag> ranking() {
        CompoundTag all = data.getCompound("players");
        List<CompoundTag> list = new ArrayList<>();
        for (String id : all.getAllKeys()) {
            CompoundTag t = all.getCompound(id);
            if (t.getInt("score") > 0) { t.putString("uuid", id); list.add(t); }
        }
        list.sort(Comparator.comparingInt((CompoundTag t) -> t.getInt("score")).reversed());
        return list;
    }

    static String scores(int count) {
        StringBuilder b = new StringBuilder();
        List<CompoundTag> list = ranking();
        for (int i = 0; i < Math.min(count, list.size()); i++)
            b.append(i + 1).append(". ").append(list.get(i).getString("name")).append("  ").append(list.get(i).getInt("score")).append('\n');
        return b.toString();
    }

    static void give(ServerPlayer p, ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemStack copy = stack.copy();
        if (!p.getInventory().add(copy)) p.drop(copy, false);
    }

    static ItemStack prize(int i) { return ItemStack.of(prizes().getCompound(i)); }

    static void ask(ServerPlayer p, Ask a) {
        CompoundTag mine = progress(p);
        int won = -1;
        if (a.op().equals("claim") && active() && data.getInt("type") == GIFTS && a.n() >= 0 && a.n() < prizes().size()) {
            long ready = data.getLong("start") + a.n() * GIFT_EVERY * 60_000L;
            if (System.currentTimeMillis() >= ready && (mine.getInt("claimed") & 1 << a.n()) == 0) {
                mine.putInt("claimed", mine.getInt("claimed") | 1 << a.n());
                give(p, prize(a.n()));
                save();
            }
        }
        if (a.op().equals("spin") && spins(mine) > 0 && !prizes().isEmpty()) {
            won = p.getRandom().nextInt(prizes().size());
            mine.putInt("used", mine.getInt("used") + 1);
            give(p, prize(won));
            save();
        }
        send(p, "menu", won);
    }

    /** operator actions coming from the /tanzimat screen */
    static void admin(ServerPlayer p, Tanzimat.Cmd c) {
        MinecraftServer server = p.getServer();
        switch (c.op()) {
            case "ev_open" -> { }
            case "ev_prize" -> {
                if (p.getMainHandItem().isEmpty()) p.sendSystemMessage(Component.literal("اول آیتم جایزه را در دست بگیر"));
                else if (prizes().size() < MAX_PRIZES) prizes().add(p.getMainHandItem().save(new CompoundTag()));
            }
            case "ev_clear" -> data.put("prizes", new ListTag());
            case "ev_start" -> {
                if (prizes().isEmpty()) { p.sendSystemMessage(Component.literal("اول حداقل یک جایزه اضافه کن")); break; }
                int minutes = 30;
                try { minutes = Math.max(1, Math.min(10_000, Integer.parseInt(c.name().trim()))); } catch (NumberFormatException ignored) { }
                data.putInt("type", c.n());
                data.putString("title", c.title().isEmpty() ? "ایونت" : c.title());
                data.putLong("start", System.currentTimeMillis());
                data.putLong("end", System.currentTimeMillis() + minutes * 60_000L);
                data.put("players", new CompoundTag());
                data.putBoolean("running", true);
                sendAll(server, "hud");
                server.getPlayerList().broadcastSystemMessage(Component.literal("ایونت «" + data.getString("title") + "» شروع شد! بزن /event"), false);
            }
            case "ev_stop" -> finish(server);
            default -> { }
        }
        save();
        send(p, "admin", -1);
    }

    static void finish(MinecraftServer server) {
        if (!data.getBoolean("running")) return;
        data.putBoolean("running", false);
        data.putLong("end", 0);
        if (data.getInt("type") == MINE || data.getInt("type") == HUNT) {
            // prize 1 goes to first place, prize 2 to second, prize 3 to third
            List<CompoundTag> list = ranking();
            for (int i = 0; i < Math.min(3, Math.min(list.size(), prizes().size())); i++) {
                ServerPlayer winner = server.getPlayerList().getPlayer(UUID.fromString(list.get(i).getString("uuid")));
                if (winner != null) give(winner, prize(i));
                else {
                    if (!data.contains("pending")) data.put("pending", new CompoundTag());
                    data.getCompound("pending").put(list.get(i).getString("uuid"), prizes().getCompound(i).copy());
                }
            }
            server.getPlayerList().broadcastSystemMessage(Component.literal("برندگان:\n" + scores(3)), false);
        }
        server.getPlayerList().broadcastSystemMessage(Component.literal("ایونت تمام شد"), false);
        save();
        sendAll(server, "hud");
    }

    static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !data.getBoolean("running")) return;
        MinecraftServer server = e.getServer();
        if (!active()) { finish(server); return; }
        int tick = server.getTickCount();
        if (tick % 100 == 0) sendAll(server, "hud");
        if (data.getInt("type") == RAIN && tick % 60 == 0 && !prizes().isEmpty()) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                var r = p.getRandom();
                ItemStack stack = prize(r.nextInt(prizes().size()));
                ItemEntity item = new ItemEntity(p.serverLevel(), p.getX() + r.nextInt(17) - 8, p.getY() + 12, p.getZ() + r.nextInt(17) - 8, stack);
                p.serverLevel().addFreshEntity(item);
            }
        }
    }

    static void score(ServerPlayer p, int type) {
        if (!active() || data.getInt("type") != type || p.isCreative()) return;
        CompoundTag mine = progress(p);
        mine.putInt("score", mine.getInt("score") + 1);
    }

    static void mined(BlockEvent.BreakEvent e) {
        if (e.getPlayer() instanceof ServerPlayer p) score(p, MINE);
    }

    static void killed(LivingDeathEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p) score(p, HUNT);
    }

    static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag pending = data.getCompound("pending");
        if (pending.contains(p.getStringUUID())) {
            give(p, ItemStack.of(pending.getCompound(p.getStringUUID())));
            pending.remove(p.getStringUUID());
            save();
        }
        if (active()) send(p, "hud", -1);
    }
}
