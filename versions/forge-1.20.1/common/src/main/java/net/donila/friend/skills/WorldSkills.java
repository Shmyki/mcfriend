package net.donila.friend.skills;

import net.donila.friend.McFriend;
import net.donila.friend.platform.Network;
import net.donila.friend.platform.Platform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

public final class WorldSkills extends SavedData {
    private static final String ИМЯ = "mcfriend_skills";
    private static final boolean СТЕНД = System.getProperty("fabric-api.gametest") != null;
    private static final List<String> ИНСТРУМЕНТЫ_НА_СТЕНДЕ = List.of("borya.и1", "borya.и2", "borya.и3", "borya.и4", "borya.и5");
    private static volatile WorldSkills сейчас = new WorldSkills();
    private static volatile ServerLevel СЕРВЕРНЫЙ_МИР;
    private static final ThreadLocal<UUID> ВЛАДЕЛЕЦ = new ThreadLocal<>();
    private static final ThreadLocal<UUID> КЛИЕНТ_ВЛАДЕЛЕЦ = new ThreadLocal<>();
    private static final Map<UUID, WorldSkills> КЛИЕНТСКИЕ = new ConcurrentHashMap<>();
    private UUID владелец;
    private ServerLevel мир;
    private UUID старыйВладелец;
    private boolean инициализирован;
    private long последняяСинхронизация = Long.MIN_VALUE;
    volatile List<String> открытые = List.of();
    volatile int очкиБоя;
    volatile int уровеньБоя;
    volatile int опытБоя;
    volatile List<Integer> стенкиПоказаны;
    volatile List<String> узлыПоказаны;
    volatile Integer ступеньБояПоказана;
    volatile boolean замокБояСломан;
    volatile long прожито = -1L;
    volatile long часыБыли = -1L;
    volatile int очкиБориВзято;
    volatile int очкиБориПоказано;
    volatile Integer ступеньБориПоказана;
    volatile int очкиШахты;
    volatile int уровеньШахты;
    volatile int опытШахты;
    volatile List<Integer> стенкиШахтыПоказаны;
    volatile List<String> узлыШахтыПоказаны;
    volatile Integer ступеньШахтыПоказана;
    volatile boolean киркаШахтыПоказана;
    volatile long вместеВШахте;
    volatile List<String> рудыУчёбы = List.of();
    volatile boolean первыйУголь;
    volatile boolean первоеЖелезо;
    volatile boolean первыйЛазурит;
    volatile List<String> первыеРуды = List.of();
    volatile boolean первоеКопаниеЖдёт;
    volatile long окноШахтыОткрылосьМс;
    volatile boolean вернулсяВИгру;
    volatile long первоеКопаниеЖдётСМс;

    private WorldSkills() {
    }

    private static WorldSkills новая() {
        WorldSkills п = new WorldSkills();
        if (СТЕНД) {
            п.открытые = ИНСТРУМЕНТЫ_НА_СТЕНДЕ;
        }

        return п;
    }

    public static WorldSkills get() {
        UUID owner = ВЛАДЕЛЕЦ.get();
        if (owner != null) {
            return для(owner);
        }

        UUID clientOwner = КЛИЕНТ_ВЛАДЕЛЕЦ.get();
        if (clientOwner != null) {
            return КЛИЕНТСКИЕ.computeIfAbsent(clientOwner, id -> {
                WorldSkills profile = new WorldSkills();
                profile.владелец = id;
                return profile;
            });
        }

        return сейчас;
    }

    public static WorldSkills для(UUID owner) {
        if (owner == null) {
            return сейчас;
        }

        ServerLevel level = СЕРВЕРНЫЙ_МИР;
        if (level == null) {
            return КЛИЕНТСКИЕ.computeIfAbsent(owner, id -> {
                WorldSkills profile = new WorldSkills();
                profile.владелец = id;
                return profile;
            });
        }

        String имя = "mcfriend_skills_" + owner;
        WorldSkills profile = (WorldSkills)level.getDataStorage().computeIfAbsent(WorldSkills::load, WorldSkills::new, имя);
        profile.владелец = owner;
        profile.мир = level;
        if (!profile.инициализирован) {
            if (сейчас.старыйВладелец == null) {
                profile.скопировать(сейчас);
                сейчас.старыйВладелец = owner;
                сейчас.setDirty();
            }
            profile.инициализирован = true;
            profile.setDirty();
        }
        return profile;
    }

    public static Scope использовать(UUID owner) {
        UUID previous = ВЛАДЕЛЕЦ.get();
        if (owner == null) {
            ВЛАДЕЛЕЦ.remove();
        } else {
            ВЛАДЕЛЕЦ.set(owner);
        }
        return new Scope(previous);
    }

    public static void владелецКлиента(UUID owner) {
        if (owner == null) {
            КЛИЕНТ_ВЛАДЕЛЕЦ.remove();
        } else {
            КЛИЕНТ_ВЛАДЕЛЕЦ.set(owner);
            КЛИЕНТСКИЕ.computeIfAbsent(owner, id -> {
                WorldSkills profile = new WorldSkills();
                profile.владелец = id;
                return profile;
            });
        }
    }

    public static void очиститьКлиента() {
        КЛИЕНТ_ВЛАДЕЛЕЦ.remove();
        КЛИЕНТСКИЕ.clear();
    }

    public static boolean клиентскийПоток() {
        return КЛИЕНТ_ВЛАДЕЛЕЦ.get() != null;
    }

    public static boolean запроситьПотратить(String action, String branch, String id) {
        UUID owner = КЛИЕНТ_ВЛАДЕЛЕЦ.get();
        if (owner == null || !Platform.get().canSendToServer(Spend.ID)) {
            return false;
        }
        Platform.get().sendToServer(new Spend(action, branch, id));
        return true;
    }


    public static boolean запроситьПотратить(String action, String branch, String id) {
        UUID owner = КЛИЕНТ_ВЛАДЕЛЕЦ.get();
        if (owner == null || !Platform.get().canSendToServer(Spend.ID)) {
            return false;
        }
        Platform.get().sendToServer(new Spend(action, branch, id));
        return true;
    }

    public static void принятьСнимок(UUID owner, CompoundTag data) {
        if (owner != null && data != null) {
            WorldSkills profile = load(data);
            profile.владелец = owner;
            КЛИЕНТСКИЕ.put(owner, profile);
        }
    }

    public static void синхронизировать(ServerPlayer player) {
        if (player != null) {
            отправитьСнимок(player, для(player.getUUID()));
        }
    }

    private static void отправитьСнимок(ServerPlayer player, WorldSkills profile) {
        if (player != null && profile != null && Platform.get().canSend(player, Sync.ID)) {
            Platform.get().sendToPlayer(player, new Sync(player.getUUID(), profile.save(new CompoundTag())));
        }
    }

    public static void register() {
        Platform.get().network().s2c(new Network.Type<>(Sync.class, Sync.ID, Sync::read));
        Platform.get().network().c2s(new Network.Type<>(Spend.class, Spend.ID, Spend::read));
        Platform.get().network().onServer(Spend.class, (request, context) ->
            context.server().execute(() -> обработать(context.player(), request))
        );
        Platform.get().events().worldLoad((сервер, мир) -> {
            if (мир.dimension() == Level.OVERWORLD) {
                открыть(мир);
            }
        });
        Platform.get().events().playerJoin((игрок, сервер) -> синхронизировать(игрок));
        Platform.get().events().serverTickEnd(сервер -> {
            for (ServerPlayer игрок : сервер.getPlayerList().getPlayers()) {
                try (Scope ignored = использовать(игрок.getUUID())) {
                    BoryaProgress.тик(сервер.overworld());
                }
            }
        });
        Platform.get().events().serverStopped(сервер -> {
            СЕРВЕРНЫЙ_МИР = null;
            сейчас = new WorldSkills();
            КЛИЕНТСКИЕ.clear();
        });
    }

    private static void открыть(ServerLevel мир) {
        СЕРВЕРНЫЙ_МИР = мир;
        сейчас = (WorldSkills)мир.getDataStorage().computeIfAbsent(WorldSkills::load, WorldSkills::new, ИМЯ);
    }

    private static void обработать(ServerPlayer player, Spend request) {
        if (player == null) {
            return;
        }

        try (Scope ignored = использовать(player.getUUID())) {
            switch (request.action()) {
                case "take" -> {
                    switch (request.branch()) {
                        case "borya" -> BoryaProgress.взять(request.id());
                        case "fight" -> FightProgress.взять(request.id());
                        case "mine" -> MineProgress.взять(request.id());
                        default -> {
                        }
                    }
                }
                case "mine_open" -> MineProgress.окноШахтыОткрылось();
                case "mine_resume" -> MineProgress.вИгре();
                default -> {
                }
            }
        }

        синхронизировать(player);
    }

    void изменено() {
        this.инициализирован = true;
        this.setDirty();
        if (this.владелец != null && this.мир != null) {
            long now = this.мир.getGameTime();
            if (this.последняяСинхронизация == Long.MIN_VALUE || now - this.последняяСинхронизация >= 20L) {
                this.последняяСинхронизация = now;
                ServerPlayer player = this.мир.getServer().getPlayerList().getPlayer(this.владелец);
                отправитьСнимок(player, this);
            }
        }
    }

    private void скопировать(WorldSkills source) {
        this.открытые = source.открытые;
        this.очкиБоя = source.очкиБоя;
        this.уровеньБоя = source.уровеньБоя;
        this.опытБоя = source.опытБоя;
        this.стенкиПоказаны = source.стенкиПоказаны;
        this.узлыПоказаны = source.узлыПоказаны;
        this.ступеньБояПоказана = source.ступеньБояПоказана;
        this.замокБояСломан = source.замокБояСломан;
        this.прожито = source.прожито;
        this.часыБыли = source.часыБыли;
        this.очкиБориВзято = source.очкиБориВзято;
        this.очкиБориПоказано = source.очкиБориПоказано;
        this.ступеньБориПоказана = source.ступеньБориПоказана;
        this.очкиШахты = source.очкиШахты;
        this.уровеньШахты = source.уровеньШахты;
        this.опытШахты = source.опытШахты;
        this.стенкиШахтыПоказаны = source.стенкиШахтыПоказаны;
        this.узлыШахтыПоказаны = source.узлыШахтыПоказаны;
        this.ступеньШахтыПоказана = source.ступеньШахтыПоказана;
        this.киркаШахтыПоказана = source.киркаШахтыПоказана;
        this.вместеВШахте = source.вместеВШахте;
        this.рудыУчёбы = source.рудыУчёбы;
        this.первыйУголь = source.первыйУголь;
        this.первоеЖелезо = source.первоеЖелезо;
        this.первыйЛазурит = source.первыйЛазурит;
        this.первыеРуды = source.первыеРуды;
        this.первоеКопаниеЖдёт = source.первоеКопаниеЖдёт;
        this.окноШахтыОткрылосьМс = source.окноШахтыОткрылосьМс;
        this.вернулсяВИгру = source.вернулсяВИгру;
        this.первоеКопаниеЖдётСМс = source.первоеКопаниеЖдётСМс;
    }

    public static final class Scope implements AutoCloseable {
        private final UUID previous;

        private Scope(UUID previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (this.previous == null) {
                ВЛАДЕЛЕЦ.remove();
            } else {
                ВЛАДЕЛЕЦ.set(this.previous);
            }
        }
    }

    public record Sync(UUID owner, CompoundTag data) implements Network.Payload {
        public static final ResourceLocation ID = McFriend.id("player_skills_sync");

        @Override
        public ResourceLocation id() {
            return ID;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeUUID(this.owner);
            buf.writeNbt(this.data);
        }

        public static Sync read(FriendlyByteBuf buf) {
            return new Sync(buf.readUUID(), buf.readNbt());
        }
    }

    public record Spend(String action, String branch, String id) implements Network.Payload {
        public static final ResourceLocation ID = McFriend.id("player_skills_spend");

        @Override
        public ResourceLocation id() {
            return ID;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(this.action, 32);
            buf.writeUtf(this.branch, 32);
            buf.writeUtf(this.id, 64);
        }

        public static Spend read(FriendlyByteBuf buf) {
            return new Spend(buf.readUtf(32), buf.readUtf(32), buf.readUtf(64));
        }
    }

    private static WorldSkills load(CompoundTag тег) {
        WorldSkills п = new WorldSkills();
        п.открытые = строки(тег, "открытые");
        п.очкиБоя = тег.getInt("очкиБоя");
        п.уровеньБоя = тег.getInt("уровеньБоя");
        п.опытБоя = тег.getInt("опытБоя");
        п.стенкиПоказаны = тег.contains("стенкиПоказаны") ? числа(тег, "стенкиПоказаны") : null;
        п.узлыПоказаны = тег.contains("узлыПоказаны") ? строки(тег, "узлыПоказаны") : null;
        п.ступеньБояПоказана = тег.contains("ступеньБояПоказана") ? тег.getInt("ступеньБояПоказана") : null;
        п.замокБояСломан = тег.getBoolean("замокБояСломан");
        п.прожито = тег.contains("прожито") ? тег.getLong("прожито") : -1L;
        п.часыБыли = тег.contains("часыБыли") ? тег.getLong("часыБыли") : -1L;
        п.очкиБориВзято = тег.getInt("очкиБориВзято");
        п.очкиБориПоказано = тег.getInt("очкиБориПоказано");
        п.ступеньБориПоказана = тег.contains("ступеньБориПоказана") ? тег.getInt("ступеньБориПоказана") : null;
        п.очкиШахты = тег.getInt("очкиШахты");
        п.уровеньШахты = тег.getInt("уровеньШахты");
        п.опытШахты = тег.getInt("опытШахты");
        п.стенкиШахтыПоказаны = тег.contains("стенкиШахтыПоказаны") ? числа(тег, "стенкиШахтыПоказаны") : null;
        п.узлыШахтыПоказаны = тег.contains("узлыШахтыПоказаны") ? строки(тег, "узлыШахтыПоказаны") : null;
        п.ступеньШахтыПоказана = тег.contains("ступеньШахтыПоказана") ? тег.getInt("ступеньШахтыПоказана") : null;
        п.киркаШахтыПоказана = тег.getBoolean("киркаШахтыПоказана");
        п.вместеВШахте = тег.getLong("вместеВШахте");
        п.рудыУчёбы = тег.contains("рудыУчёбы") ? строки(тег, "рудыУчёбы") : List.of();
        п.первыйУголь = тег.getBoolean("первыйУголь");
        п.первоеЖелезо = тег.getBoolean("первоеЖелезо");
        п.первыйЛазурит = тег.getBoolean("первыйЛазурит");
        п.первыеРуды = тег.contains("первыеРуды") ? строки(тег, "первыеРуды") : List.of();
        п.первоеКопаниеЖдёт = тег.getBoolean("первоеКопаниеЖдёт");
        п.инициализирован = тег.getBoolean("инициализирован");
        п.старыйВладелец = тег.hasUUID("старыйВладелец") ? тег.getUUID("старыйВладелец") : null;
        return п;
    }

    public CompoundTag save(CompoundTag nbt) {
        ListTag открытые = new ListTag();
        this.открытые.forEach(s -> открытые.add(StringTag.valueOf(s)));
        nbt.put("открытые", открытые);
        nbt.putInt("очкиБоя", this.очкиБоя);
        nbt.putInt("уровеньБоя", this.уровеньБоя);
        nbt.putInt("опытБоя", this.опытБоя);
        if (this.стенкиПоказаны != null) {
            ListTag стенки = new ListTag();
            this.стенкиПоказаны.forEach(i -> стенки.add(IntTag.valueOf(i)));
            nbt.put("стенкиПоказаны", стенки);
        }

        if (this.узлыПоказаны != null) {
            ListTag узлы = new ListTag();
            this.узлыПоказаны.forEach(s -> узлы.add(StringTag.valueOf(s)));
            nbt.put("узлыПоказаны", узлы);
        }

        if (this.ступеньБояПоказана != null) {
            nbt.putInt("ступеньБояПоказана", this.ступеньБояПоказана);
        }

        nbt.putBoolean("замокБояСломан", this.замокБояСломан);
        nbt.putLong("прожито", this.прожито);
        nbt.putLong("часыБыли", this.часыБыли);
        nbt.putInt("очкиБориВзято", this.очкиБориВзято);
        nbt.putInt("очкиБориПоказано", this.очкиБориПоказано);
        if (this.ступеньБориПоказана != null) {
            nbt.putInt("ступеньБориПоказана", this.ступеньБориПоказана);
        }

        nbt.putInt("очкиШахты", this.очкиШахты);
        nbt.putInt("уровеньШахты", this.уровеньШахты);
        nbt.putInt("опытШахты", this.опытШахты);
        if (this.стенкиШахтыПоказаны != null) {
            ListTag стенки = new ListTag();
            this.стенкиШахтыПоказаны.forEach(i -> стенки.add(IntTag.valueOf(i)));
            nbt.put("стенкиШахтыПоказаны", стенки);
        }

        if (this.узлыШахтыПоказаны != null) {
            ListTag узлы = new ListTag();
            this.узлыШахтыПоказаны.forEach(s -> узлы.add(StringTag.valueOf(s)));
            nbt.put("узлыШахтыПоказаны", узлы);
        }

        if (this.ступеньШахтыПоказана != null) {
            nbt.putInt("ступеньШахтыПоказана", this.ступеньШахтыПоказана);
        }

        nbt.putBoolean("киркаШахтыПоказана", this.киркаШахтыПоказана);
        nbt.putLong("вместеВШахте", this.вместеВШахте);
        ListTag руды = new ListTag();
        this.рудыУчёбы.forEach(s -> руды.add(StringTag.valueOf(s)));
        nbt.put("рудыУчёбы", руды);
        nbt.putBoolean("первыйУголь", this.первыйУголь);
        nbt.putBoolean("первоеЖелезо", this.первоеЖелезо);
        nbt.putBoolean("первыйЛазурит", this.первыйЛазурит);
        ListTag первые = new ListTag();
        this.первыеРуды.forEach(s -> первые.add(StringTag.valueOf(s)));
        nbt.put("первыеРуды", первые);
        nbt.putBoolean("первоеКопаниеЖдёт", this.первоеКопаниеЖдёт);
        nbt.putBoolean("инициализирован", true);
        if (this.старыйВладелец != null) {
            nbt.putUUID("старыйВладелец", this.старыйВладелец);
        }
        return nbt;
    }

    private static List<String> строки(CompoundTag тег, String ключ) {
        List<String> с = new ArrayList<>();
        ListTag список = тег.getList(ключ, 8);

        for (int i = 0; i < список.size(); i++) {
            с.add(список.getString(i));
        }

        return List.copyOf(с);
    }

    private static List<Integer> числа(CompoundTag тег, String ключ) {
        List<Integer> с = new ArrayList<>();
        ListTag список = тег.getList(ключ, 3);

        for (int i = 0; i < список.size(); i++) {
            с.add(список.getInt(i));
        }

        return List.copyOf(с);
    }
}
