package kljova;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.warden.Warden;
import java.util.Random;

/** Difficulty and personality of each opponent. elo > 0 means a full game, otherwise a puzzle of the given tier. */
public record Foe(int tier, int elo, int stars) {
    public static Foe of(LivingEntity e) {
        if (e instanceof EnderDragon) return new Foe(0, 1200, 5);
        if (e instanceof Warden || e instanceof WitherBoss) return new Foe(0, 1000, 5);
        if (e instanceof Piglin) return new Foe(0, 600, 3);
        if (e instanceof EnderMan) return new Foe(0, 400, 3);
        if (e instanceof Blaze) return new Foe(0, 200, 2);
        if (e instanceof AbstractPiglin || e instanceof Hoglin || e instanceof Ravager || e instanceof ElderGuardian
                || e instanceof Evoker) return new Foe(4, 0, 4);
        if (e instanceof AbstractSkeleton || e instanceof Creeper || e instanceof Witch || e instanceof Guardian
                || e instanceof Pillager || e instanceof Vindicator) return new Foe(3, 0, 3);
        if (e instanceof Zombie) return new Foe(1, 0, 1);
        return new Foe(2, 0, 2);
    }
    private static final Random R = new Random();

    public static String talk(LivingEntity e, String event) {
        String[] l = switch (event) {
            case "start" -> e instanceof EnderDragon ? new String[]{"You flew all this way just to lose?", "I've had eternity to study openings."}
                : e instanceof Blaze ? new String[]{"I'm on FIRE today!", "Feel the heat, noob."}
                : e instanceof EnderMan ? new String[]{"Don't look at me. Look at the board.", "I see every square."}
                : e instanceof Piglin ? new String[]{"You got gold? I got moves.", "Oink oink. That's checkmate in pig."}
                : new String[]{"This will be quick.", "Easy money."};
            case "capture" -> new String[]{"Yoink!", "Thanks for the free piece!", "Did you need that?", "Om nom nom."};
            case "lost" -> new String[]{"I meant to do that.", "That was bait. Obviously.", "Lag!", "Hey! I was using that."};
            case "check" -> new String[]{"CHECK!", "Run, little king!", "Knock knock."};
            case "brilliant" -> new String[]{"WAIT. WHAT?!", "No way you saw that.", "Are you cheating?!"};
            case "win" -> new String[]{"GG. EZ.", "Better luck next respawn."};
            case "defeat" -> new String[]{"No... NO!", "Rematch... please?"};
            default -> new String[]{"I'm waiting...", "Take your time. You'll need it.", "Tick tock.", "Scared?"};
        };
        return l[R.nextInt(l.length)];
    }
}
