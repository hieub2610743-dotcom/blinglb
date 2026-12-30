package com.smp.forge.client;

import com.smp.forge.server.ForgeQualityHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

public final class ForgeBlingEffects {
    // Bụi ngọc pha lê trắng-tím nhạt giống amethyst (dùng chung Tinh xảo & Huyền thoại)
    private static final DustParticleEffect CRYSTAL_DUST =
            new DustParticleEffect(new Vector3f(0.88f, 0.78f, 1.0f), 0.70f);
    // Bụi ngọc xanh băng rất dịu khớp màu AQUA của Tinh xảo
    private static final DustParticleEffect AQUA_CRYSTAL_DUST =
            new DustParticleEffect(new Vector3f(0.60f, 0.94f, 1.0f), 0.62f);
    // Bụi ánh vàng kim riêng cho Huyền thoại
    private static final DustParticleEffect GOLD_DUST =
            new DustParticleEffect(new Vector3f(1.0f, 0.84f, 0.12f), 0.88f);

    private static int tickCounter = 0;
    private static int lastSlot = -1;
    private static Tier lastMainTier = Tier.NONE;
    private static int equipSoundCooldown = 0;
    private static int delayedChimeTick = -1;

    public enum Tier {
        NONE, FINE, LEGENDARY
    }

    private ForgeBlingEffects() {}

    public static Tier getTier(ItemStack stack) {
        String quality = ForgeQualityHelper.getQuality(stack);
        if ("LEGENDARY".equals(quality)) return Tier.LEGENDARY;
        if ("FINE".equals(quality)) return Tier.FINE;
        return Tier.NONE;
    }

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            lastSlot = -1;
            lastMainTier = Tier.NONE;
            equipSoundCooldown = 0;
            delayedChimeTick = -1;
            return;
        }
        if (client.isPaused()) return;

        tickCounter++;
        if (equipSoundCooldown > 0) equipSoundCooldown--;

        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        boolean inForgeScreen = client.currentScreen instanceof ForgeMinigameScreen;

        // Nốt chime thứ 2 ngân cao cho Huyền thoại
        if (delayedChimeTick > 0 && tickCounter >= delayedChimeTick) {
            delayedChimeTick = -1;
            if (!inForgeScreen) {
                float pitch2 = 1.56f + world.getRandom().nextFloat() * 0.14f;
                world.playSound(
                        player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                        SoundCategory.PLAYERS, 0.52f, pitch2, false
                );
            }
        }

        Tier mainTier = getTier(player.getMainHandStack());
        Tier offTier = getTier(player.getOffHandStack());
        Tier heldTier = maxTier(mainTier, offTier);
        int currentSlot = player.getInventory().selectedSlot;

        // Phát tiếng ngọc khi đổi sang món Tinh xảo / Huyền thoại hoặc món mới rơi đúng ô đang cầm
        boolean slotChanged = (currentSlot != lastSlot);
        boolean newlyAppeared = (!slotChanged && lastMainTier == Tier.NONE && mainTier != Tier.NONE);
        lastSlot = currentSlot;
        lastMainTier = mainTier;

        if (!inForgeScreen && (slotChanged || newlyAppeared) && mainTier != Tier.NONE && equipSoundCooldown == 0) {
            playAmethystChime(world, player.getX(), player.getY(), player.getZ(), mainTier, false);
            equipSoundCooldown = 18;
        }

        // Hạt lấp lánh quanh bản thân (tính cả giáp đang mặc)
        Tier selfVisual = getPlayerVisualTier(player);
        if (selfVisual != Tier.NONE && tickCounter % 6 == 0) {
            spawnSparkles(world, player.getX(), player.getBodyY(0.55), player.getZ(), 0.72, 1.05, selfVisual);
        }

        // Tiếng ngọc ngân khẽ định kỳ khi đang cầm trên tay (tránh gây mỏi tai)
        if (!inForgeScreen && heldTier != Tier.NONE && tickCounter % 180 == 0) {
            float chance = (heldTier == Tier.LEGENDARY) ? 0.45f : 0.28f;
            if (world.getRandom().nextFloat() < chance) {
                playAmethystChime(world, player.getX(), player.getY(), player.getZ(), heldTier, true);
            }
        }

        // Hạt lấp lánh quanh người chơi khác đang cầm/mặc đồ Tinh xảo hoặc Huyền thoại
        if (tickCounter % 8 == 0) {
            for (AbstractClientPlayerEntity other : world.getPlayers()) {
                if (other == player || other.squaredDistanceTo(player) > 18.0 * 18.0) continue;
                Tier otherTier = getPlayerVisualTier(other);
                if (otherTier != Tier.NONE) {
                    spawnSparkles(world, other.getX(), other.getBodyY(0.55), other.getZ(), 0.65, 1.05, otherTier);
                }
            }
        }

        // Đồ rơi dưới đất trong bán kính 14 block
        if (tickCounter % 5 == 0) {
            Box scanBox = player.getBoundingBox().expand(14.0);
            for (ItemEntity item : world.getEntitiesByClass(ItemEntity.class, scanBox, e -> true)) {
                Tier dropTier = getTier(item.getStack());
                if (dropTier != Tier.NONE) {
                    spawnSparkles(world, item.getX(), item.getY() + 0.35, item.getZ(), 0.36, 0.45, dropTier);
                }
            }
        }
    }

    private static Tier getPlayerVisualTier(AbstractClientPlayerEntity p) {
        Tier best = maxTier(getTier(p.getMainHandStack()), getTier(p.getOffHandStack()));
        if (best == Tier.LEGENDARY) return Tier.LEGENDARY;
        for (ItemStack armor : p.getArmorItems()) {
            best = maxTier(best, getTier(armor));
            if (best == Tier.LEGENDARY) return Tier.LEGENDARY;
        }
        return best;
    }

    private static void spawnSparkles(
            ClientWorld world, double x, double y, double z, double spread, double heightSpread, Tier tier
    ) {
        Random r = world.getRandom();
        boolean isLeg = (tier == Tier.LEGENDARY);

        // Hạt ngọc pha lê theo vòng quanh người để không che tầm nhìn góc thứ nhất
        int crystalCount = isLeg ? 3 : 2;
        for (int i = 0; i < crystalCount; i++) {
            double angle = r.nextDouble() * Math.PI * 2.0;
            double dist = (spread * 0.42) + r.nextDouble() * (spread * 0.62);
            double px = x + Math.cos(angle) * dist;
            double py = y + (r.nextDouble() - 0.45) * heightSpread;
            double pz = z + Math.sin(angle) * dist;

            DustParticleEffect dust = r.nextFloat() < 0.65f ? CRYSTAL_DUST : AQUA_CRYSTAL_DUST;
            world.addParticle(dust, px, py, pz, 0.0, 0.02, 0.0);

            if (r.nextFloat() < 0.55f) {
                world.addParticle(r.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.GLOW,
                        px, py, pz, 0.0, 0.015, 0.0);
            }
        }

        // Thêm ánh vàng kim cho Huyền thoại
        if (isLeg) {
            for (int i = 0; i < 3; i++) {
                double angle = r.nextDouble() * Math.PI * 2.0;
                double dist = (spread * 0.48) + r.nextDouble() * (spread * 0.72);
                double px = x + Math.cos(angle) * dist;
                double py = y + (r.nextDouble() - 0.45) * (heightSpread * 1.1);
                double pz = z + Math.sin(angle) * dist;

                world.addParticle(GOLD_DUST, px, py, pz, 0.0, 0.025, 0.0);
            }
            if (r.nextFloat() < 0.70f) {
                double angle = r.nextDouble() * Math.PI * 2.0;
                double dist = spread * (0.45 + r.nextDouble() * 0.65);
                world.addParticle(ParticleTypes.WAX_ON,
                        x + Math.cos(angle) * dist,
                        y + (r.nextDouble() - 0.4) * heightSpread,
                        z + Math.sin(angle) * dist,
                        0.0, 0.012, 0.0);
            }
        }
    }

    private static void playAmethystChime(
            ClientWorld world, double x, double y, double z, Tier tier, boolean ambient
    ) {
        Random r = world.getRandom();
        boolean isLeg = (tier == Tier.LEGENDARY);
        float pitch1 = 1.18f + r.nextFloat() * 0.24f;
        float vol = ambient ? (isLeg ? 0.34f : 0.24f) : (isLeg ? 0.65f : 0.48f);

        world.playSound(x, y, z, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                SoundCategory.PLAYERS, vol, pitch1, false);

        if (isLeg) {
            world.playSound(x, y, z, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE,
                    SoundCategory.PLAYERS, ambient ? 0.20f : 0.38f, 1.24f, false);
            if (!ambient) {
                delayedChimeTick = tickCounter + 4;
            }
        }
    }

    private static Tier maxTier(Tier a, Tier b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
