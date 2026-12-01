package ru.example.chunkahead;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * ChunkAhead: заранее подгружает чанки в направлении движения игрока,
 * чтобы при беге не было фризов от генерации/загрузки "в последний момент".
 *
 * Как работает:
 *  1. Раз в CHECK_INTERVAL тиков считаем, куда и как быстро движется игрок.
 *  2. Если он движется достаточно быстро, ставим временные "тикеты" на чанки
 *     чуть дальше его дальности прорисовки, по ходу движения.
 *  3. Игра сама грузит/генерирует эти чанки в фоне. Тикеты живут TICKET_LIFETIME
 *     тиков и пропадают сами, так что память не раздувается.
 *
 * Написано под Minecraft 1.21.1 + Yarn mappings. В других версиях названия
 * классов и методов (особенно ChunkTicketType) могут отличаться.
 */
public class ChunkAheadMod implements ModInitializer {

    /** Как часто проверяем движение (в тиках). 5 тиков = 0.25 сек. */
    private static final int CHECK_INTERVAL = 5;

    /** Минимальная скорость (блоков/тик), с которой включаем предзагрузку. Ходьба ~0.2, спринт ~0.28. */
    private static final double MIN_SPEED = 0.15;

    /** Сколько "рядов" чанков грузим вперёд сверх дальности прорисовки. */
    private static final int EXTRA_CHUNKS_AHEAD = 4;

    /** Шаг между точками предзагрузки в чанках. Тикет с радиусом 1 покрывает 3x3, поэтому шаг 2. */
    private static final int STEP = 2;

    /** Сколько тиков живёт тикет. Должен быть больше CHECK_INTERVAL, чтобы не было дыр. */
    private static final int TICKET_LIFETIME = 60;

    /** Резкий прыжок больше этого (в блоках за проверку) считаем телепортом и пропускаем. */
    private static final double TELEPORT_THRESHOLD = 20.0;

    private static final ChunkTicketType<ChunkPos> AHEAD_TICKET = ChunkTicketType.create(
            "chunkahead",
            Comparator.comparingLong(ChunkPos::toLong),
            TICKET_LIFETIME
    );

    private final Map<UUID, Vec3d> lastPositions = new HashMap<>();
    private int tickCounter = 0;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++tickCounter % CHECK_INTERVAL != 0) {
                return;
            }
            int viewDistance = server.getPlayerManager().getViewDistance();
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                handlePlayer(player, viewDistance);
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> lastPositions.remove(handler.getPlayer().getUuid())
        );
    }

    private void handlePlayer(ServerPlayerEntity player, int viewDistance) {
        Vec3d now = player.getPos();
        Vec3d before = lastPositions.put(player.getUuid(), now);
        if (before == null) {
            return;
        }

        double dx = now.x - before.x;
        double dz = now.z - before.z;
        double distance = Math.sqrt(dx * dx + dz * dz);

        // Телепорт или смена измерения: пропускаем.
        if (distance > TELEPORT_THRESHOLD) {
            return;
        }

        double speed = distance / CHECK_INTERVAL; // блоков за тик
        if (speed < MIN_SPEED) {
            return;
        }

        double dirX = dx / distance;
        double dirZ = dz / distance;

        ServerWorld world = player.getServerWorld();

        // Чем быстрее движемся (например, на элитрах), тем дальше смотрим вперёд.
        int extra = EXTRA_CHUNKS_AHEAD + (int) Math.min(6, speed * 10);

        for (int i = 0; i <= extra; i += STEP) {
            int chunksAhead = viewDistance + 1 + i;
            double targetX = now.x + dirX * chunksAhead * 16.0;
            double targetZ = now.z + dirZ * chunksAhead * 16.0;

            ChunkPos chunkPos = new ChunkPos(BlockPos.ofFloored(targetX, 0, targetZ));

            // Радиус 1: центральный чанк и соседи будут загружены полностью.
            world.getChunkManager().addTicket(AHEAD_TICKET, chunkPos, 1, chunkPos);
        }
    }
}
