package com.tuan.fpsboost;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * FPS Boost 1.3 - giảm lag, KHÔNG đổi số mob, KHÔNG đổi hiển thị.
 * 1) Mob rất xa người chơi, đang rảnh: xử lý thưa 1 nửa số tick.
 * 2) Gộp item rơi cùng loại ở gần nhau (không mất đồ, chỉ bớt entity).
 */
@Mod(modid = "fpsboost", name = "FPS Boost", version = "1.3",
     acceptedMinecraftVersions = "[1.12.2]")
public class FpsBoost {

    private static final double FAR_DIST = 64.0D;     // block
    private static final int MERGE_INTERVAL = 40;     // tick (2 giây)
    private static final int MERGE_MIN_ITEMS = 20;    // chỉ gộp khi có từ ngần này item
    private static final int MERGE_MAX_SCAN = 300;    // tối đa item quét mỗi lần
    private static final double MERGE_RADIUS = 2.5D;  // block

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
    }

    // (1) Giảm tick mob ở rất xa
    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent e) {
        EntityLivingBase base = e.getEntityLiving();
        if (base.world.isRemote) return;
        if (!(base instanceof EntityLiving)) return;
        EntityLiving ent = (EntityLiving) base;

        if ((ent.ticksExisted & 1) != 0) return;
        if (!ent.isNonBoss()) return;
        if (ent instanceof EntityTameable) return;
        if (ent.getAttackTarget() != null || ent.getRevengeTarget() != null) return;
        if (ent.getLeashed() || ent.isRiding() || ent.isBeingRidden()) return;
        if (!ent.onGround || ent.isInWater() || ent.isBurning() || ent.hurtTime > 0) return;

        if (ent.world.getClosestPlayerToEntity(ent, FAR_DIST) == null) {
            e.setCanceled(true);
        }
    }

    // (2) Gộp item rơi cùng loại, cùng NBT, không vượt quá stack tối đa
    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.world.isRemote) return;
        if (e.world.getTotalWorldTime() % MERGE_INTERVAL != 0) return;

        List<EntityItem> items = new ArrayList<EntityItem>();
        for (Entity ent : e.world.loadedEntityList) {
            if (ent instanceof EntityItem && !ent.isDead) {
                items.add((EntityItem) ent);
                if (items.size() >= MERGE_MAX_SCAN) break;
            }
        }
        if (items.size() < MERGE_MIN_ITEMS) return;

        for (EntityItem a : items) {
            if (a.isDead) continue;
            ItemStack sa = a.getItem();
            if (sa.isEmpty() || sa.getCount() >= sa.getMaxStackSize()) continue;

            AxisAlignedBB box = a.getEntityBoundingBox().grow(MERGE_RADIUS, 1.0D, MERGE_RADIUS);
            for (EntityItem b : e.world.getEntitiesWithinAABB(EntityItem.class, box)) {
                if (b == a || b.isDead) continue;
                ItemStack sb = b.getItem();
                if (sb.isEmpty()) continue;
                if (!ItemStack.areItemsEqual(sa, sb) || !ItemStack.areItemStackTagsEqual(sa, sb)) continue;

                int room = sa.getMaxStackSize() - sa.getCount();
                if (room <= 0) break;
                int move = Math.min(room, sb.getCount());
                sa.grow(move);
                sb.shrink(move);
                if (sb.isEmpty()) {
                    b.setDead();
                } else {
                    b.setItem(sb);
                }
                a.setItem(sa);
            }
        }
    }
}
