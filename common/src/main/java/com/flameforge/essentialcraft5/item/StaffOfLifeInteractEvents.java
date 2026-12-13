package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 原版先发 EntityInteract，再是生物自己的 mobInteract，返回 PASS 才轮到物品；幼年村民、野生小马、自己的小狗会先把右键吃掉，法杖催不熟。
// 所以在 EntityInteract 里先调 interactLivingEntity，不是 PASS 就取消事件；取消以后原版不再发 ENTITY_INTERACT 游戏事件，成了的时候这里补发。
// 最低优先级：保护类模组在前面取消了的就不做；混合端的实体交互事件在 interactOn 之前，插件照样管得到。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class StaffOfLifeInteractEvents {

    private StaffOfLifeInteractEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof StaffOfLifeItem staff) || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        Player player = event.getEntity();
        InteractionResult result = staff.interactLivingEntity(stack, player, target, event.getHand());
        if (result == InteractionResult.PASS) {
            return;
        }
        if (result.consumesAction()) {
            player.level().gameEvent(GameEvent.ENTITY_INTERACT, target.position(), GameEvent.Context.of(player));
        }
        event.setCancellationResult(result);
        event.setCanceled(true);
    }
}
