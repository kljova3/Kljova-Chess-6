package kljova;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.*;

/** Intro effects, different for every mob. */
public class Effects {
    private static void play(SoundEvent s) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, 1f)); }

    public static void sound(Entity e) {
        if (e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) { play(SoundEvents.ENDER_DRAGON_GROWL); play(SoundEvents.LIGHTNING_BOLT_THUNDER); return; }
        if (e instanceof Creeper) play(SoundEvents.CREEPER_PRIMED);
        else if (e instanceof AbstractSkeleton) play(SoundEvents.SKELETON_AMBIENT);
        else if (e instanceof Zombie) play(SoundEvents.ZOMBIE_AMBIENT);
        else if (e instanceof Spider) play(SoundEvents.SPIDER_AMBIENT);
        else if (e instanceof EnderMan) play(SoundEvents.ENDERMAN_SCREAM);
        else if (e instanceof Blaze) play(SoundEvents.BLAZE_AMBIENT);
        else if (e instanceof Witch) play(SoundEvents.WITCH_CELEBRATE);
        else play(SoundEvents.EVOKER_PREPARE_ATTACK);
    }
    public static void particles(Entity e, boolean dragon, int tick) {
        if (dragon) {
            ring(e, ParticleTypes.DRAGON_BREATH, tick, 7, 8);
            ring(e, ParticleTypes.END_ROD, -tick, 10, 4);
            ring(e, ParticleTypes.REVERSE_PORTAL, tick * 2, 4, 8);
            if (tick == 56) { // the dive
                for (int i = 0; i < 6; i++) Minecraft.getInstance().level.addParticle(ParticleTypes.EXPLOSION,
                    e.getX() + Math.cos(i) * 5, e.getY() + 2, e.getZ() + Math.sin(i) * 5, 0, 0, 0);
                play(SoundEvents.ENDER_DRAGON_GROWL); play(SoundEvents.LIGHTNING_BOLT_THUNDER);
            }
            return;
        }
        if (tick > 40) return;
        SimpleParticleType p = e instanceof Creeper ? ParticleTypes.LARGE_SMOKE
            : e instanceof AbstractSkeleton ? ParticleTypes.SOUL_FIRE_FLAME
            : e instanceof Zombie ? ParticleTypes.SOUL
            : e instanceof Spider ? ParticleTypes.CRIT
            : e instanceof EnderMan ? ParticleTypes.PORTAL
            : e instanceof Blaze ? ParticleTypes.FLAME
            : e instanceof Slime ? ParticleTypes.ITEM_SLIME
            : e instanceof Witch ? ParticleTypes.WITCH : ParticleTypes.ENCHANT;
        ring(e, p, tick, e.getBbWidth() * 0.9, 3);
    }
    private static void ring(Entity e, SimpleParticleType p, int tick, double r, int count) {
        for (int i = 0; i < count; i++) {
            double a = tick * 0.25 + i * Math.PI * 2 / count;
            double h = (tick % 20) / 20.0 * e.getBbHeight();
            Minecraft.getInstance().level.addParticle(p, e.getX() + Math.cos(a) * r, e.getY() + h, e.getZ() + Math.sin(a) * r, 0, 0.03, 0);
        }
    }
    /** Cinema bars, plus a purple pulse and shaking title for the dragon. */
    public static void overlay(GuiGraphics g, int w, int h, boolean dragon, long ms) {
        int bar = (int) Math.min(h / 10, ms / 20);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        if (!dragon) return;
        int alpha = (int) (30 + 25 * Math.sin(ms / 250.0));
        g.fill(0, bar, w, h - bar, alpha << 24 | 0x7A10C0);
        if (ms > 2800 && ms < 3000) g.fill(0, 0, w, h, 0x66FFFFFF);
        if (ms > 2800) {
            int dx = ms < 4300 ? (int) (Math.sin(ms * 0.07) * 4) : 0;
            g.pose().pushPose();
            g.pose().translate(w / 2f + dx, h / 4f, 0);
            g.pose().scale(3, 3, 1);
            g.drawCenteredString(Minecraft.getInstance().font, "ENDER DRAGON", 0, 0, 0xFFD45CFF);
            g.pose().popPose();
        }
    }
}
