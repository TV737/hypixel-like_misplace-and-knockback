package TV737.TV737kb;

import org.bukkit.Bukkit;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.HashMap;

public class TV737kb extends JavaPlugin implements Listener {

    // 基础击退
    private static final double KNOCKBACK_HORIZONTAL = 0.4D;
    private static final double KNOCKBACK_VERTICAL = 0.4D;

    // 额外击退（附魔/疾跑）
    private static final double KNOCKBACK_EXTRA_HORIZONTAL = 0.5D;
    private static final double KNOCKBACK_EXTRA_VERTICAL = 0.07D;

    // 参考 kbm：垂直速度最大限制，防止被打飞得太高（比如跳起来被打）
    private static final double Y_LIMIT_MAX_HEIGHT = 0.47D;

    private final HashMap<Player, Vector> playerKnockbackHashMap = new HashMap<>();

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerVelocityEvent(PlayerVelocityEvent event) {
        Vector velocity = playerKnockbackHashMap.remove(event.getPlayer());
        if (velocity == null) return;
        // 用我们计算好的最终速度覆盖 NMS 底层发出去的包
        event.setVelocity(velocity);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamageEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player)) return;
        if (!(event.getEntity() instanceof Player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;

        Player attacker = (Player) event.getDamager();
        Player victim = (Player) event.getEntity();

        // 1. 获取方向
        double d0 = attacker.getLocation().getX() - victim.getLocation().getX();
        double d1;
        for (d1 = attacker.getLocation().getZ() - victim.getLocation().getZ();
             d0 * d0 + d1 * d1 < 1.0E-4D; d1 = (Math.random() - Math.random()) * 0.01D) {
            d0 = (Math.random() - Math.random()) * 0.01D;
        }
        double magnitude = Math.sqrt(d0 * d0 + d1 * d1);

        Vector playerVelocity = victim.getVelocity();
        double newy = 0;
        if (playerVelocity.getY() * 0.5 + KNOCKBACK_VERTICAL>0.4){
            newy = 0.4;
            playerVelocity.setY(newy);
            playerVelocity.setX(playerVelocity.getX() - (d0 / magnitude * KNOCKBACK_HORIZONTAL));
            playerVelocity.setZ(playerVelocity.getZ() - (d1 / magnitude * KNOCKBACK_HORIZONTAL));
        }else{
            playerVelocity.setX(playerVelocity.getX() - (d0 / magnitude * KNOCKBACK_HORIZONTAL));
            playerVelocity.setY((playerVelocity.getY()*0.5) + KNOCKBACK_VERTICAL);
            playerVelocity.setZ(playerVelocity.getZ() - (d1 / magnitude * KNOCKBACK_HORIZONTAL));
        }

        // 4. 获取击退等级（附魔 + 疾跑）
        int i = attacker.getItemInHand().getEnchantmentLevel(Enchantment.KNOCKBACK);
        if (attacker.isSprinting()) ++i;

//        // 5. KBM 特性：垂直速度上限限制，防止“上马路”
//        if (playerVelocity.getY() > Y_LIMIT_MAX_HEIGHT) {
//            playerVelocity.setY(Y_LIMIT_MAX_HEIGHT);
//        }

        // 6. 追加额外击退
        if (i > 0) {
            playerVelocity.add(new Vector(
                    -Math.sin(attacker.getLocation().getYaw() * 3.1415927F / 180.0F) * (float) i * KNOCKBACK_EXTRA_HORIZONTAL,
                    KNOCKBACK_EXTRA_VERTICAL,
                    Math.cos(attacker.getLocation().getYaw() * 3.1415927F / 180.0F) * (float) i * KNOCKBACK_EXTRA_HORIZONTAL));
        }

        // 7. 存入 Map
        playerKnockbackHashMap.put(victim, playerVelocity);
    }

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, playerKnockbackHashMap::clear, 1, 1);
    }
}