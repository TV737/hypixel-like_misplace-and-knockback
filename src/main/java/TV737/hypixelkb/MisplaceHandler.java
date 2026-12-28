package TV737.hypixelkb;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

public final class MisplaceHandler extends PacketAdapter {

    private static final Set<PacketType> PACKETS = new HashSet<>(Arrays.asList(
            PacketType.Play.Server.ENTITY_TELEPORT,
            PacketType.Play.Server.REL_ENTITY_MOVE,
            PacketType.Play.Server.REL_ENTITY_MOVE_LOOK
    ));

    private final HypixelKB plugin;

    private final Map<UUID, Deque<QueuedPacket>> packetQueues = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> expectedPackets = new ConcurrentHashMap<>();

    public MisplaceHandler(HypixelKB plugin) {
        super(plugin, ListenerPriority.LOWEST, PACKETS);
        this.plugin = plugin;
    }

    public void enable()  { plugin.getProtocolManager().addPacketListener(this); }

    public void disable() {
        packetQueues.clear();
        expectedPackets.clear();
        plugin.getProtocolManager().removePacketListener(this);
    }

    public void onQuit(Player player) {
        UUID uuid = player.getUniqueId();
        packetQueues.remove(uuid);
        expectedPackets.remove(uuid);
    }

    @Override
    public void onPacketSending(PacketEvent event) {
        if (!plugin.getKBProfile().ENABLED) return;
        if (!PACKETS.contains(event.getPacketType())) return;

        Player viewer = event.getPlayer();
        UUID viewerUUID = viewer.getUniqueId();

        PacketContainer packet = event.getPacket();
        int entityId = packet.getIntegers().read(0);
        if (entityId == viewer.getEntityId()) return;

        PlayerData targetData = plugin.getDataByEntityId(entityId);
        if (targetData == null) return;

        int delay = targetData.getCurrentDelay();
        if (delay <= 0) return;

        int tick = plugin.getTick();

        Set<String> set = expectedPackets.get(viewerUUID);
        if (set != null) {
            String key = buildKey(event.getPacketType(), entityId, tick);
            if (set.remove(key)) return;
        }

        PacketContainer cloned = packet.deepClone();
        event.setCancelled(true);

        packetQueues
                .computeIfAbsent(viewerUUID, k -> new ConcurrentLinkedDeque<>())
                .addLast(new QueuedPacket(viewer, cloned, tick + delay));
    }

    public void tick(int currentTick) {
        if (packetQueues.isEmpty()) return;

        for (Iterator<Map.Entry<UUID, Deque<QueuedPacket>>> it = packetQueues.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Deque<QueuedPacket>> entry = it.next();
            UUID uuid = entry.getKey();

            Set<String> set = expectedPackets.get(uuid);
            if (set != null && set.size() > 256) set.clear();

            Deque<QueuedPacket> queue = entry.getValue();

            while (true) {
                QueuedPacket queued = queue.peekFirst();
                if (queued == null || currentTick < queued.sendTick) break;

                String key = buildKey(
                        queued.packet.getType(),
                        queued.packet.getIntegers().read(0),
                        queued.sendTick
                );
                expectedPackets
                        .computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet())
                        .add(key);

                try {
                    plugin.getProtocolManager().sendServerPacket(queued.player, queued.packet);
                } catch (Exception ignored) {}

                queue.pollFirst();
            }

            if (queue.isEmpty()) it.remove();

            Set<String> after = expectedPackets.get(uuid);
            if (after != null && after.isEmpty()) expectedPackets.remove(uuid);
        }
    }

    private String buildKey(PacketType type, int entityId, int tick) {
        return type.name() + ":" + entityId + ":" + tick;
    }

    private static final class QueuedPacket {
        private final Player player;
        private final PacketContainer packet;
        private final int sendTick;

        private QueuedPacket(Player player, PacketContainer packet, int sendTick) {
            this.player = player;
            this.packet = packet;
            this.sendTick = sendTick;
        }
    }
}