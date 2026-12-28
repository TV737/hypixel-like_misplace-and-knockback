package TV737.hypixelkb;

import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class HypixelKB extends JavaPlugin implements Listener, CommandExecutor {

    private static final double KNOCKBACK_HORIZONTAL = 0.4D;
    private static final double KNOCKBACK_VERTICAL = 0.4D;
    private static final double KNOCKBACK_EXTRA_HORIZONTAL = 0.5D;
    private static final double KNOCKBACK_EXTRA_VERTICAL = 0.07D;
    private static final double Y_LIMIT_MAX_HEIGHT = 0.47D;

    private static HypixelKB instance;

    private int tickCounter = 0;
    private MisplaceHandler misplaceHandler;

    private final Map<UUID, PlayerData> playerDataMap = new ConcurrentHashMap<>();
    private final Map<Integer, UUID> entityIdToUuid = new ConcurrentHashMap<>();
    private final KBProfile kbProfile = new KBProfile();

    private final HashMap<Player, Vector> playerKnockbackHashMap = new HashMap<>();

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        loadConfig();

        getLogger().info("HypixelKB 已加载");

        misplaceHandler = new MisplaceHandler(this);
        misplaceHandler.enable();

        getServer().getPluginManager().registerEvents(this, this);
        getCommand("hypixelkb").setExecutor(this);

        for (Player p : getServer().getOnlinePlayers()) {
            entityIdToUuid.put(p.getEntityId(), p.getUniqueId());
            PlayerData pd = getData(p.getUniqueId());
            setDelay(pd, kbProfile.DEFAULT_DELAY);
        }

        applyHurtDelayToAll();

        getServer().getScheduler().runTaskTimer(this, () -> {
            tickCounter++;
            misplaceHandler.tick(tickCounter);
            updateCooldowns(tickCounter);
        }, 0, 1);

        Bukkit.getScheduler().runTaskTimer(this, playerKnockbackHashMap::clear, 1, 1);
    }

    @Override
    public void onDisable() {
        if (misplaceHandler != null) misplaceHandler.disable();
        playerDataMap.clear();
        entityIdToUuid.clear();
        playerKnockbackHashMap.clear();
    }

    public void loadConfig() {
        reloadConfig();
        kbProfile.ENABLED        = getConfig().getBoolean("ENABLED", true);
        kbProfile.DEFAULT_DELAY  = Math.max(0, getConfig().getInt("DEFAULT_DELAY", 2));
        kbProfile.ATTACK_DELAY   = Math.max(0, getConfig().getInt("ATTACK_DELAY", 2));
        kbProfile.COOLDOWN_TICKS = Math.max(0, getConfig().getInt("COOLDOWN_TICKS", 20));
        kbProfile.COMBO_REQUIRED = Math.max(1, getConfig().getInt("COMBO_REQUIRED", 2));
        kbProfile.DEBUG          = getConfig().getBoolean("DEBUG", true);
        kbProfile.HURT_DELAY_TICKS = Math.max(0, getConfig().getInt("HURT_DELAY_TICKS", 18));
    }

    private void applyHurtDelayToAll() {
        for (Player p : getServer().getOnlinePlayers()) {
            p.setMaximumNoDamageTicks(kbProfile.HURT_DELAY_TICKS);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!cmd.getName().equalsIgnoreCase("hypixelkb")) return false;
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            loadConfig();
            applyHurtDelayToAll();
            sender.sendMessage("§aHypixelKB 配置重载完成！");
            getLogger().info("HypixelKB 配置已通过 /hypixelkb reload 重载");
            return true;
        }
        sender.sendMessage("§c用法: /hypixelkb reload");
        return true;
    }

    public int getTick() { return tickCounter; }
    public ProtocolManager getProtocolManager() { return ProtocolLibrary.getProtocolManager(); }
    public KBProfile getKBProfile() { return kbProfile; }
    public static HypixelKB getInstance() { return instance; }

    public PlayerData getData(UUID uuid) {
        return playerDataMap.computeIfAbsent(uuid, PlayerData::new);
    }

    public PlayerData getDataByEntityId(int entityId) {
        UUID uuid = entityIdToUuid.get(entityId);
        if (uuid == null) return null;
        return playerDataMap.get(uuid);
    }

    private void setDelay(PlayerData pd, int newDelay) {
        if (pd.getCurrentDelay() == newDelay) return;
        pd.setCurrentDelay(newDelay);
    }

    private void updateCooldowns(int tick) {
        for (PlayerData pd : playerDataMap.values()) {
            if (pd.isInZeroState() && tick >= pd.getCooldownEndTick()) {
                pd.setInZeroState(false);
                setDelay(pd, kbProfile.DEFAULT_DELAY);
            }

            if (!pd.isInZeroState() && pd.getCurrentDelay() == kbProfile.ATTACK_DELAY) {
                if (tick >= pd.getAttackDelayEndTick()) {
                    setDelay(pd, kbProfile.DEFAULT_DELAY);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerVelocityEvent(PlayerVelocityEvent event) {
        Vector velocity = playerKnockbackHashMap.remove(event.getPlayer());
        if (velocity == null) return;
        event.setVelocity(velocity);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamageEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player)) return;
        if (!(event.getEntity() instanceof Player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;

        Player attacker = (Player) event.getDamager();
        Player victim = (Player) event.getEntity();
        if (attacker.equals(victim)) return;

        if (kbProfile.ENABLED) {
            handleDelay(attacker, victim);
        }

        handleKnockback(attacker, victim);

        victim.setMaximumNoDamageTicks(kbProfile.HURT_DELAY_TICKS);
    }

    private void handleDelay(Player attacker, Player victim) {
        int tick = tickCounter;
        PlayerData ad = getData(attacker.getUniqueId());
        PlayerData vd = getData(victim.getUniqueId());

        if (ad.getComboTargetId() != victim.getEntityId()) {
            ad.setComboTargetId(victim.getEntityId());
            ad.setComboCount(1);
        } else {
            ad.setComboCount(ad.getComboCount() + 1);
        }
        ad.setLastAttackTick(tick);

        if (ad.isInZeroState()) {
            if (ad.getComboCount() >= kbProfile.COMBO_REQUIRED) {
                ad.setInZeroState(false);
                ad.setCooldownEndTick(-999);
                ad.setAttackDelayEndTick(tick + kbProfile.COOLDOWN_TICKS);
                setDelay(ad, kbProfile.ATTACK_DELAY);
            }
        } else {
            ad.setAttackDelayEndTick(tick + kbProfile.COOLDOWN_TICKS);
            setDelay(ad, kbProfile.ATTACK_DELAY);
        }

        vd.setInZeroState(true);
        vd.setCooldownEndTick(tick + kbProfile.COOLDOWN_TICKS);
        vd.setComboCount(0);
        vd.setComboTargetId(-1);
        vd.setLastAttackedByTick(tick);
        setDelay(vd, 0);
    }

    private void handleKnockback(Player attacker, Player victim) {
        double d0 = attacker.getLocation().getX() - victim.getLocation().getX();
        double d1;
        for (d1 = attacker.getLocation().getZ() - victim.getLocation().getZ();
             d0 * d0 + d1 * d1 < 1.0E-4D; d1 = (Math.random() - Math.random()) * 0.01D) {
            d0 = (Math.random() - Math.random()) * 0.01D;
        }
        double magnitude = Math.sqrt(d0 * d0 + d1 * d1);

        Vector playerVelocity = victim.getVelocity();
        double newy = 0;
        if (playerVelocity.getY() * 0.5 + KNOCKBACK_VERTICAL > 0.4) {
            newy = 0.4;
            playerVelocity.setY(newy);
            playerVelocity.setX(playerVelocity.getX()/2.5 - (d0 / magnitude * KNOCKBACK_HORIZONTAL));
            playerVelocity.setZ(playerVelocity.getZ()/2.5 - (d1 / magnitude * KNOCKBACK_HORIZONTAL));
        } else {
            playerVelocity.setX(playerVelocity.getX()/2.5 - (d0 / magnitude * KNOCKBACK_HORIZONTAL));
            playerVelocity.setY((playerVelocity.getY() * 0.5) + KNOCKBACK_VERTICAL);
            playerVelocity.setZ(playerVelocity.getZ()/2.5 - (d1 / magnitude * KNOCKBACK_HORIZONTAL));
        }

        int i = attacker.getItemInHand().getEnchantmentLevel(Enchantment.KNOCKBACK);
        if (attacker.isSprinting()) ++i;

        if (i > 0) {
            playerVelocity.add(new Vector(
                    -Math.sin(attacker.getLocation().getYaw() * 3.1415927F / 180.0F) * (float) i * KNOCKBACK_EXTRA_HORIZONTAL,
                    KNOCKBACK_EXTRA_VERTICAL,
                    Math.cos(attacker.getLocation().getYaw() * 3.1415927F / 180.0F) * (float) i * KNOCKBACK_EXTRA_HORIZONTAL));
        }

        playerKnockbackHashMap.put(victim, playerVelocity);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        entityIdToUuid.put(p.getEntityId(), p.getUniqueId());
        p.setMaximumNoDamageTicks(kbProfile.HURT_DELAY_TICKS);

        PlayerData pd = getData(p.getUniqueId());
        if (!pd.isInZeroState()) {
            setDelay(pd, kbProfile.DEFAULT_DELAY);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        entityIdToUuid.remove(p.getEntityId());
        if (misplaceHandler != null) misplaceHandler.onQuit(p);
        playerDataMap.remove(p.getUniqueId());
        playerKnockbackHashMap.remove(p);
    }
}