package com.stormarena;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** All damage, hit detection, cooldowns and blocking are decided here, on the server. */
final class Combat {
    static void handle(ServerPlayerEntity p, int action) {
        if (!p.isAlive() || p.isSpectator()) return;
        Fighter f = StormArena.of(p);
        if (action == Net.BLOCK_OFF) { f.blocking = false; return; }
        if (f.stun > 0) return;
        if (action == Net.BLOCK_ON) {
            if (!f.blocking) { f.blocking = true; f.blockAge = 0; }
            return;
        }
        if (f.blocking) return;

        switch (action) {
            case Net.M1, Net.M1_UP -> punch(p, f, action == Net.M1_UP);
            case Net.DASH_F, Net.DASH_B, Net.DASH_L, Net.DASH_R -> dash(p, f, action);
            case Net.SKILL1, Net.SKILL2, Net.SKILL3, Net.SKILL4 -> skill(p, f, action - Net.SKILL1);
            case Net.AWAKEN -> {
                if (f.meter >= 100 && f.awaken == 0) {
                    f.meter = 0;
                    f.awaken = 400;
                    effect(p.getServerWorld(), p, ParticleTypes.ELECTRIC_SPARK, 80);
                    sound(p.getServerWorld(), p, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER);
                }
            }
            default -> { }
        }
    }

    private static void punch(ServerPlayerEntity p, Fighter f, boolean jumpHeld) {
        if (f.m1Cooldown > 0 || f.flurry > 0) return;
        f.combo = f.combo % 4 + 1;
        f.comboTimer = 24;
        f.m1Cooldown = f.combo == 4 ? 20 : 6;
        p.swingHand(Hand.MAIN_HAND, true);

        boolean last = f.combo == 4;
        double forward = last ? 1.3 : 0.15;
        double up = 0.05;
        if (last && jumpHeld) { forward = 0.1; up = 0.95; }          // uppercut
        else if (last && !p.isOnGround()) { forward = 0.2; up = -1.2; } // downslam
        strike(p, f, 3.2, 1.2, last ? 5f : 2.5f, forward, up, last ? 16 : 9, false);
    }

    private static void dash(ServerPlayerEntity p, Fighter f, int action) {
        if (f.dashCooldown > 0) return;
        f.dashCooldown = 30;
        f.invulnerable = 6;
        f.flurry = 0; // dash cancel
        Vec3d look = flatLook(p);
        Vec3d right = new Vec3d(-look.z, 0, look.x);
        Vec3d dir = switch (action) {
            case Net.DASH_B -> look.multiply(-1);
            case Net.DASH_L -> right.multiply(-1);
            case Net.DASH_R -> right;
            default -> look;
        };
        push(p, dir.x * 1.5, 0.15, dir.z * 1.5);
        effect(p.getServerWorld(), p, ParticleTypes.CLOUD, 16);
        sound(p.getServerWorld(), p, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP);
    }

    private static void skill(ServerPlayerEntity p, Fighter f, int slot) {
        if (f.cooldown[slot] > 0 || f.flurry > 0) return;
        int[] cooldowns = {120, 160, 180, 240};
        f.cooldown[slot] = cooldowns[slot];
        p.swingHand(Hand.MAIN_HAND, true);
        switch (slot) {
            case 0 -> { // Lightning lunge
                Vec3d look = flatLook(p);
                push(p, look.x * 1.6, 0.1, look.z * 1.6);
                strike(p, f, 5.0, 1.4, 6f, 1.1, 0.25, 14, false);
            }
            case 1 -> f.flurry = 30; // Flurry: a hit every 5 ticks
            case 2 -> strike(p, f, 3.5, 1.5, 7f, 0.1, 1.1, 18, false); // Skyward fist
            case 3 -> { // Thunder slam: area attack that breaks guard
                ServerWorld world = p.getServerWorld();
                effect(world, p, ParticleTypes.EXPLOSION, 6);
                sound(world, p, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT);
                Box area = p.getBoundingBox().expand(4.5, 1.5, 4.5);
                for (var e : world.getOtherEntities(p, area, e -> e instanceof LivingEntity && e.isAlive())) {
                    Vec3d away = e.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
                    hit(p, f, (LivingEntity) e, 9f, away.multiply(1.2), 0.7, 20, true);
                }
            }
            default -> { }
        }
    }

    static void tickFlurry(ServerPlayerEntity p, Fighter f) {
        if (f.flurry <= 0) return;
        if (f.stun > 0) { f.flurry = 0; return; } // interrupted
        f.flurry--;
        if (f.flurry % 5 == 0) {
            p.swingHand(Hand.MAIN_HAND, true);
            strike(p, f, 3.2, 1.3, 2f, f.flurry == 0 ? 1.0 : 0.05, 0.05, 8, false);
        }
    }

    /** Hits everything in a box in front of the player that is not hidden behind a wall. */
    private static void strike(ServerPlayerEntity p, Fighter f, double range, double width, float damage,
                               double forward, double up, int stun, boolean guardBreak) {
        Vec3d look = flatLook(p);
        ServerWorld world = p.getServerWorld();
        Box area = p.getBoundingBox().stretch(look.multiply(range)).expand(width / 2, 0.5, width / 2);
        for (var e : world.getOtherEntities(p, area, e -> e instanceof LivingEntity && e.isAlive())) {
            LivingEntity target = (LivingEntity) e;
            Vec3d to = target.getPos().subtract(p.getPos()).multiply(1, 0, 1);
            if (to.dotProduct(look) < 0 || to.length() > range + 1 || !p.canSee(target)) continue;
            hit(p, f, target, damage, look.multiply(forward), up, stun, guardBreak);
        }
    }

    private static void hit(ServerPlayerEntity p, Fighter f, LivingEntity target, float damage,
                            Vec3d knock, double up, int stun, boolean guardBreak) {
        ServerWorld world = p.getServerWorld();
        if (target instanceof ServerPlayerEntity other) {
            if (other.isSpectator() || other.isCreative() || !p.shouldDamagePlayer(other)) return;
            Fighter o = StormArena.of(other);
            if (o.invulnerable > 0) return; // dodged
            boolean facing = flatLook(other).dotProduct(p.getPos().subtract(other.getPos()).normalize()) > 0.2;
            if (o.blocking && facing) {
                sound(world, other, SoundEvents.ITEM_SHIELD_BLOCK);
                effect(world, other, ParticleTypes.ENCHANTED_HIT, 12);
                if (guardBreak) { o.blocking = false; o.stun = 30; slow(other, 30); }
                else if (o.blockAge <= 5) { f.stun = 20; slow(p, 20); } // perfect block
                return;
            }
        }
        float total = f.awaken > 0 ? damage * 1.5f : damage;
        target.timeUntilRegen = 0;
        if (!target.damage(p.getDamageSources().playerAttack(p), total)) return;

        // Replace vanilla knockback with our own.
        target.setVelocity(knock.x, up, knock.z);
        target.velocityModified = true;
        slow(target, stun);
        if (target instanceof ServerPlayerEntity other) {
            Fighter o = StormArena.of(other);
            o.stun = stun;
            o.blocking = false;
        }
        if (f.awaken == 0) f.meter = Math.min(100, f.meter + Math.round(damage * 2));
        effect(world, target, f.awaken > 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CRIT, 14);
        sound(world, target, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG);
    }

    private static Vec3d flatLook(ServerPlayerEntity p) {
        return Vec3d.fromPolar(0, p.getYaw());
    }

    private static void push(ServerPlayerEntity p, double x, double y, double z) {
        p.addVelocity(x, y, z);
        p.velocityModified = true;
    }

    private static void slow(LivingEntity e, int ticks) {
        e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, 3, false, false));
    }

    private static void effect(ServerWorld w, LivingEntity at, net.minecraft.particle.ParticleEffect type, int count) {
        w.spawnParticles(type, at.getX(), at.getBodyY(0.6), at.getZ(), count, 0.4, 0.5, 0.4, 0.1);
    }

    private static void sound(ServerWorld w, LivingEntity at, net.minecraft.sound.SoundEvent s) {
        w.playSound(null, at.getX(), at.getY(), at.getZ(), s, SoundCategory.PLAYERS, 1f, 1f);
    }
}
