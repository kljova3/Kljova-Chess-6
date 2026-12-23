package kljova;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import java.util.*;

public class KljovaMod implements ModInitializer {
    public record Challenge(int id, boolean friendly) implements CustomPacketPayload {
        public static final Type<Challenge> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("kljovachess", "challenge"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Challenge> CODEC = StreamCodec.of(
            (b, v) -> { b.writeInt(v.id); b.writeBoolean(v.friendly); }, b -> new Challenge(b.readInt(), b.readBoolean()));
        public Type<Challenge> type() { return TYPE; }
    }
    public record Result(int id, boolean won) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("kljovachess", "result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.of(
            (b, v) -> { b.writeInt(v.id); b.writeBoolean(v.won); }, b -> new Result(b.readInt(), b.readBoolean()));
        public Type<Result> type() { return TYPE; }
    }
    private record Later(int tick, Runnable run) {}
    static final String FIGHT = "kljova_fight", DYING = "kljova_dying";
    private final Map<UUID, Integer> pending = new HashMap<>(), cooldown = new HashMap<>(), streak = new HashMap<>();
    private final Set<UUID> friendlyGame = new HashSet<>();
    private final List<Later> later = new ArrayList<>();

    static boolean peaceful(Entity e) {
        boolean evil = e instanceof Enemy || e instanceof NeutralMob && !(e instanceof TamableAnimal t && t.isTame());
        return evil && !e.getTags().contains(FIGHT);
    }
    static void freeze(Mob m) { m.addTag("kljova_frozen"); m.setNoAi(true); }
    static void unfreeze(Mob m) { if (m.removeTag("kljova_frozen")) m.setNoAi(false); }

    private void challenge(ServerPlayer p, Mob m, boolean friendly) {
        freeze(m);
        pending.put(p.getUUID(), m.getId());
        if (friendly) friendlyGame.add(p.getUUID()); else friendlyGame.remove(p.getUUID());
        ServerPlayNetworking.send(p, new Challenge(m.getId(), friendly));
    }

    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(Challenge.TYPE, Challenge.CODEC);
        PayloadTypeRegistry.playC2S().register(Result.TYPE, Result.CODEC);

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) -> {
            Entity from = source.getEntity();
            if (target instanceof ServerPlayer && from != null && peaceful(from)) return false;
            if (from instanceof ServerPlayer p && peaceful(target)) {
                if (target instanceof EnderDragon d) { // hitting the dragon = asking for a game
                    if (!pending.containsKey(p.getUUID()) && !p.isCreative()) challenge(p, d, false);
                    return false;
                }
                target.addTag(FIGHT);
            }
            return true;
        });

        // Right click a piglin for a friendly game (gold ingots still barter as usual).
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof Piglin piglin) || piglin.isBaby()
                    || !peaceful(piglin) || player.getMainHandItem().is(Items.GOLD_INGOT)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && !pending.containsKey(p.getUUID())) challenge(p, piglin, true);
            return InteractionResult.SUCCESS;
        });

        ServerPlayNetworking.registerGlobalReceiver(Result.TYPE, (r, ctx) -> {
            ServerPlayer p = ctx.player();
            UUID u = p.getUUID();
            if (!Objects.equals(pending.get(u), r.id())) return;
            pending.remove(u);
            int now = p.server.getTickCount();
            cooldown.put(u, now + 60);
            boolean friendly = friendlyGame.remove(u);
            if (!(p.serverLevel().getEntity(r.id()) instanceof Mob m)) return;
            unfreeze(m);
            if (r.won()) reward(p);
            if (friendly) {
                say(m, r.won() ? "Fine... take your gold." : "Ha! Come back any time.");
                if (r.won()) {
                    m.spawnAtLocation(new ItemStack(Items.GOLD_INGOT, 6 + p.getRandom().nextInt(7)));
                    particles(m, ParticleTypes.HAPPY_VILLAGER, 25);
                }
                later.add(new Later(now + 100, () -> m.setCustomNameVisible(false)));
                return;
            }
            if (!r.won()) { streak.remove(u); m.addTag(FIGHT); m.setTarget(p); return; }
            say(m, defeatLine(m));
            m.addTag(DYING);
            freeze(m);
            later.add(new Later(now + 45, () -> die(p, m)));
        });

        // destroying an End Crystal earns a rematch against the dragon
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (!(entity instanceof EndCrystal) || entity.getRemovalReason() != Entity.RemovalReason.KILLED
                    || level.dimension() != Level.END) return;
            for (EnderDragon d : level.getDragons()) if (d.removeTag(FIGHT)) {
                for (ServerPlayer p : level.players()) {
                    cooldown.put(p.getUUID(), level.getServer().getTickCount() + 40);
                    p.displayClientMessage(Component.literal("\u00a7d\u00a7lREMATCH UNLOCKED!"), false);
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int now = server.getTickCount();
            List<Later> due = later.stream().filter(l -> l.tick() <= now).toList();
            later.removeAll(due);
            due.forEach(l -> l.run().run());

            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.isSpectator() || p.isCreative() || !p.isAlive()) { pending.remove(p.getUUID()); continue; }
                ServerLevel level = p.serverLevel();
                Integer cur = pending.get(p.getUUID());
                if (cur != null && level.getEntity(cur) == null) { pending.remove(p.getUUID()); cur = null; }
                boolean ready = now >= cooldown.getOrDefault(p.getUUID(), 0);
                for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(16), KljovaMod::peaceful)) {
                    if (m.getTags().contains(DYING)) continue;
                    if (m.getTarget() instanceof Player) m.setTarget(null);
                    if (cur == null || cur != m.getId()) unfreeze(m);
                    if (m instanceof Creeper c) c.setSwellDir(-1);
                    if (cur == null && ready && !(m instanceof EnderDragon) && !(m instanceof Piglin)
                            && m.distanceTo(p) <= 3 && p.hasLineOfSight(m)) {
                        cur = m.getId();
                        challenge(p, m, false);
                    }
                }
                if (cur == null && ready && level.dimension() == Level.END) for (EnderDragon d : level.getDragons()) {
                    if (!d.getTags().contains(DYING)) unfreeze(d);
                    if (peaceful(d) && !d.getTags().contains(DYING) && d.isAlive() && d.distanceTo(p) < 80) {
                        challenge(p, d, false);
                        break;
                    }
                }
            }
        });
    }

    private void reward(ServerPlayer p) {
        int n = streak.merge(p.getUUID(), 1, Integer::sum);
        if (n < 2) return;
        p.displayClientMessage(Component.literal("\u00a76\u00a7lWIN STREAK x" + n + (n % 3 == 0 ? "  +Golden Apple!" : "")), true);
        if (n % 3 == 0) p.getInventory().add(new ItemStack(Items.GOLDEN_APPLE));
    }
    private static void say(Mob m, String line) {
        m.setCustomName(Component.literal("\u00a7e\"" + line + "\""));
        m.setCustomNameVisible(true);
    }
    private static String defeatLine(Mob m) {
        if (m instanceof Creeper) return "I can't handle this defeat...";
        if (m instanceof AbstractSkeleton) return "I'm falling apart!";
        if (m instanceof Zombie) return "Braaains... not enough brains...";
        if (m instanceof Spider) return "Caught in my own web...";
        if (m instanceof EnderMan) return "I never want to see a board again.";
        if (m instanceof Blaze) return "My flame... is going out...";
        if (m instanceof EnderDragon) return "Impossible... well played, human.";
        return "How did you see that?!";
    }
    private static void particles(Mob m, net.minecraft.core.particles.SimpleParticleType type, int count) {
        ((ServerLevel) m.level()).sendParticles(type, m.getX(), m.getY() + m.getBbHeight() / 2, m.getZ(), count, 0.5, 0.6, 0.5, 0.05);
    }
    private static void die(ServerPlayer p, Mob m) {
        if (!m.isAlive()) return;
        if (m instanceof Creeper) { // fake explosion: no damage, no broken blocks
            particles(m, ParticleTypes.EXPLOSION, 12);
            m.level().playSound((Player) null, m.getX(), m.getY(), m.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1f, 1f);
        } else if (m instanceof EnderMan) particles(m, ParticleTypes.PORTAL, 120);
        else if (m instanceof Blaze) particles(m, ParticleTypes.LARGE_SMOKE, 60);
        else particles(m, ParticleTypes.SOUL, 25);
        if (m instanceof EnderDragon d) d.kill();
        else m.hurt(p.damageSources().playerAttack(p), 100000f); // drops loot
    }
}
