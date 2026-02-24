package com.dove.fragilealliance;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.util.Vector;

public class SnowballListener implements Listener {

    private final FragileAlliance plugin;
    private final double damage;
    private final double knockback;

    public SnowballListener(FragileAlliance plugin) {
        this.plugin = plugin;
        this.damage = plugin.getConfig().getDouble("snowball-damage", 0.5);
        this.knockback = plugin.getConfig().getDouble("snowball-knockback", 1.0);
    }

    @EventHandler
    public void onSnowballHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball)) return;
        Snowball snowball = (Snowball) event.getEntity();
        if (!(snowball.getShooter() instanceof Player)) return;
        Player shooter = (Player) snowball.getShooter();
        if (!(event.getHitEntity() instanceof LivingEntity)) return;
        LivingEntity target = (LivingEntity) event.getHitEntity();

        if (target.equals(shooter)) return;

        target.damage(damage * 2, shooter);
        Vector direction = target.getLocation().toVector().subtract(shooter.getLocation().toVector()).normalize().multiply(knockback);
        direction.setY(0.2);
        target.setVelocity(direction);
    }
}
