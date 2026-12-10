package com.gtnewhorizon.randomboubles.items;

import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.gtnewhorizon.randomboubles.RandomBoubles;

import baubles.api.BaubleType;
import baubles.api.expanded.BaubleExpandedSlots;
import baubles.common.BaubleItemBase;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 无限戒指 (Infinity Ring)。
 * <p>
 * 戴着的时候持续给夜视，并且每 5 秒把饥饿值和饱和度补满。
 * 另外血量低于 2.5 颗心时，每 5 秒检查一次周围 16 格，没有怪物就回满血。
 * 素材直接复用矿工指环的贴图 (textures/items/ring_0.png)，不额外画图。
 */
public class ItemInfinityRing extends BaubleItemBase {

    /**
     * 夜视维持的时长（240 tick = 12 秒）。
     * 原版 EntityRenderer.getNightVisionBrightness() 是：剩余时间 > 200 tick 时亮度恒为 1.0，
     * <= 200 tick 时变成 0.7±0.3 的高频明暗闪烁。所以不能"刚好 10 秒"（200 tick 正好在临界线上会闪），
     * 这里保持在 11 秒以上，亮度就是恒定的。
     */
    private static final int EFFECT_DURATION = 240;
    /** 剩余时间低于这个值就续满。必须 > 200，否则会掉进上面那个闪烁区间。 */
    private static final int REFRESH_THRESHOLD = 220;
    /** 周期性检查的间隔，单位 tick（100 tick = 5 秒）：补饱食和低血量自救都走这个节奏。 */
    private static final int PERIODIC_INTERVAL = 100;
    /** 血量低于这个值才尝试自救（5 点 = 2.5 颗心）。 */
    private static final float LOW_HEALTH_THRESHOLD = 5.0F;
    /** 自救前检查周围有没有怪物的半径，单位格。 */
    private static final double MONSTER_RADIUS = 16.0D;

    public ItemInfinityRing() {
        super();
        this.setMaxStackSize(1);
        this.setUnlocalizedName("infinityRing");
        // 复用矿工指环的图标，registered as randomboubles:ring_0
        this.setTextureName(RandomBoubles.MODID + ":ring_0");
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {
        return BaubleType.RING;
    }

    static final String[] BAUBLE_TYPES = { BaubleExpandedSlots.ringType };

    @Override
    public String[] getBaubleTypes(ItemStack itemstack) {
        return BAUBLE_TYPES;
    }

    @Override
    public void onWornTick(ItemStack itemstack, EntityLivingBase player) {
        if (player.worldObj.isRemote) {
            return;
        }

        refresh(player, Potion.nightVision);

        if (player.worldObj.getTotalWorldTime() % PERIODIC_INTERVAL == 0) {
            tickPeriodic(player);
        }
    }

    /** 每 5 秒一次的周期性效果：补饱食，以及低血量且无怪时回满血。 */
    private static void tickPeriodic(EntityLivingBase player) {
        if (player instanceof EntityPlayer) {
            EntityPlayer entityPlayer = (EntityPlayer) player;
            if (entityPlayer.getFoodStats()
                .getFoodLevel() < 20
                || entityPlayer.getFoodStats()
                    .getSaturationLevel() < 20F) {
                entityPlayer.getFoodStats()
                    .addStats(20, 20F);
            }
        }

        if (player.getHealth() < LOW_HEALTH_THRESHOLD && !isMonsterNearby(player)) {
            player.heal(player.getMaxHealth());
        }
    }

    /** 16 格内（按球形距离算）是否还有活着的敌对生物。 */
    private static boolean isMonsterNearby(EntityLivingBase player) {
        AxisAlignedBB area = player.boundingBox.expand(MONSTER_RADIUS, MONSTER_RADIUS, MONSTER_RADIUS);
        double maxDistanceSq = MONSTER_RADIUS * MONSTER_RADIUS;

        for (IMob mob : player.worldObj.getEntitiesWithinAABB(IMob.class, area)) {
            Entity entity = (Entity) mob;
            if (entity.isEntityAlive() && entity.getDistanceSqToEntity(player) <= maxDistanceSq) {
                return true;
            }
        }

        return false;
    }

    private static void refresh(EntityLivingBase player, Potion potion) {
        PotionEffect current = player.getActivePotionEffect(potion);
        if (current == null || current.getDuration() < REFRESH_THRESHOLD) {
            // combine() 取较大时长，所以这里只会把剩余时间拉回 EFFECT_DURATION，不会缩短玩家自己的长时药水
            player.addPotionEffect(new PotionEffect(potion.id, EFFECT_DURATION, 0, true));
        }
    }

    @Override
    public void onEquipped(ItemStack itemStack, EntityLivingBase player) {
        if (!player.worldObj.isRemote) {
            player.worldObj.playSoundAtEntity(player, "random.orb", 0.1F, 1.3f);
        }
    }

    @Override
    public void onUnequipped(ItemStack itemStack, EntityLivingBase player) {
        // 只清掉我们自己刷上去的短时夜视，别抢玩家自己喝药水拿到的长时效果
        if (!player.worldObj.isRemote) {
            PotionEffect current = player.getActivePotionEffect(Potion.nightVision);
            if (current != null && current.getDuration() <= EFFECT_DURATION + 40) {
                player.removePotionEffect(Potion.nightVision.id);
            }
        }
    }

    @Override
    public boolean hasEffect(ItemStack itemStack, int a) {
        return false;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.epic;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean debug) {
        if (GuiScreen.isShiftKeyDown()) {
            tooltip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(getUnlocalizedName() + ".desc"));
            tooltip.add(
                EnumChatFormatting.BLUE + StatCollector.translateToLocal(getUnlocalizedName() + ".effect.nightvision"));
            tooltip.add(
                EnumChatFormatting.GOLD + StatCollector.translateToLocal(getUnlocalizedName() + ".effect.saturation"));
            tooltip.add(
                EnumChatFormatting.GREEN + StatCollector.translateToLocal(getUnlocalizedName() + ".effect.laststand"));
            tooltip.add("");
        }
        super.addInformation(stack, player, tooltip, debug);
    }
}
