package com.stormarena;

/** Server-side state of one player. All times are in ticks (20 = 1 second). */
final class Fighter {
    final int[] cooldown = new int[4];
    int dashCooldown, m1Cooldown, combo, comboTimer, stun, invulnerable;
    int meter, awaken, blockAge, flurry;
    boolean blocking;

    void tick() {
        for (int i = 0; i < cooldown.length; i++) if (cooldown[i] > 0) cooldown[i]--;
        if (dashCooldown > 0) dashCooldown--;
        if (m1Cooldown > 0) m1Cooldown--;
        if (stun > 0) stun--;
        if (invulnerable > 0) invulnerable--;
        if (awaken > 0) awaken--;
        if (comboTimer > 0 && --comboTimer == 0) combo = 0;
        if (blocking) blockAge++;
    }
}
