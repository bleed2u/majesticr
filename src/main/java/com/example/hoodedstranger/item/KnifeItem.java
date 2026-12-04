package com.example.hoodedstranger.item;

import com.example.hoodedstranger.HoodedStrangerMod;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.sound.SoundCategory;

/** The stranger's knife: weaker than a sword per hit, but faster. */
public class KnifeItem extends SwordItem {
    public KnifeItem(Settings settings) {
        super(ToolMaterials.IRON, 2, -1.8F, settings);
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        attacker.getWorld().playSound(null, target.getX(), target.getY(), target.getZ(),
                HoodedStrangerMod.KNIFE_HIT, SoundCategory.PLAYERS, 0.9F, 1.0F);
        return super.postHit(stack, target, attacker);
    }
}
