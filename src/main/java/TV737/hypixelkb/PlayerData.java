package TV737.hypixelkb;

import java.util.UUID;

public final class PlayerData {
    private final UUID uuid;
    private int currentDelay;
    private int cooldownEndTick = -999;
    private boolean inZeroState = false;
    private int comboTargetId = -1;
    private int comboCount = 0;
    private int lastAttackTick = -999;
    private int lastAttackedByTick = -999;

    private int attackDelayEndTick = -999;

    public PlayerData(UUID uuid) { this.uuid = uuid; }

    public UUID getUuid() { return uuid; }
    public int getCurrentDelay() { return currentDelay; }
    public void setCurrentDelay(int currentDelay) { this.currentDelay = currentDelay; }

    public int getCooldownEndTick() { return cooldownEndTick; }
    public void setCooldownEndTick(int cooldownEndTick) { this.cooldownEndTick = cooldownEndTick; }

    public boolean isInZeroState() { return inZeroState; }
    public void setInZeroState(boolean inZeroState) { this.inZeroState = inZeroState; }

    public int getComboTargetId() { return comboTargetId; }
    public void setComboTargetId(int comboTargetId) { this.comboTargetId = comboTargetId; }

    public int getComboCount() { return comboCount; }
    public void setComboCount(int comboCount) { this.comboCount = comboCount; }

    public int getLastAttackTick() { return lastAttackTick; }
    public void setLastAttackTick(int lastAttackTick) { this.lastAttackTick = lastAttackTick; }

    public int getLastAttackedByTick() { return lastAttackedByTick; }
    public void setLastAttackedByTick(int lastAttackedByTick) { this.lastAttackedByTick = lastAttackedByTick; }

    public int getAttackDelayEndTick() { return attackDelayEndTick; }
    public void setAttackDelayEndTick(int attackDelayEndTick) { this.attackDelayEndTick = attackDelayEndTick; }
}