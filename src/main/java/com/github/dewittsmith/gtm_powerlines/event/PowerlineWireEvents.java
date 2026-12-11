package com.github.dewittsmith.gtm_powerlines.event;

import com.gregtechceu.gtceu.api.GTValues;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import com.github.dewittsmith.gtm_powerlines.GTMPowerlines;
import com.github.dewittsmith.gtm_powerlines.block.PowerlineInsulatorBlock;
import com.github.dewittsmith.gtm_powerlines.blockentity.PowerlineInsulatorBlockEntity;
import com.github.dewittsmith.gtm_powerlines.graph.PowerlineGraph;
import com.github.dewittsmith.gtm_powerlines.graph.PowerlineNetwork;
import com.github.dewittsmith.gtm_powerlines.network.Net;
import com.github.dewittsmith.gtm_powerlines.network.ObstructionHighlightPacket;
import com.github.dewittsmith.gtm_powerlines.registry.GTMPowerlinesRegistries;
import com.github.dewittsmith.gtm_powerlines.util.ItemUtils;
import com.github.dewittsmith.gtm_powerlines.wire.WireAttachment;
import com.github.dewittsmith.gtm_powerlines.wire.WireGeometry;
import com.github.dewittsmith.gtm_powerlines.wire.WireObstruction;
import com.github.dewittsmith.gtm_powerlines.wire.WireStats;

import java.util.List;

import javax.annotation.Nullable;

@Mod.EventBusSubscriber(modid = GTMPowerlines.MOD_ID)
public class PowerlineWireEvents {

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) {
            PowerlineNetwork.get(level).tickShocks();
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (player.isSpectator()) return;
        var held = event.getItemStack();
        var wireInfo = WireStats.of(held.getItem()).orElse(null);
        if (wireInfo == null) return;

        var level = event.getLevel();
        var attach = WireAttachment.get(held);
        var pos = event.getPos();
        var clickedBe = level.getBlockEntity(pos) instanceof PowerlineInsulatorBlockEntity be ? be : null;
        if (attach == null && clickedBe == null) return;

        finish(event);
        if (level.isClientSide()) return;

        if (attach != null && player.isShiftKeyDown()) {
            cancelSelection(player, held);
        } else if (attach == null) {
            if (!clickedBe.hasConnectionCapacity()) {
                message(player, "message.gtm_powerlines.wire.too_many_connections");
                return;
            }

            var tier = clickedBe.getWireTier();
            if (tier != -1 && wireInfo.tier() != -1 && tier != wireInfo.tier()) {
                message(player, "message.gtm_powerlines.wire.incompatible_tier", GTValues.VNF[tier],
                        GTValues.VNF[wireInfo.tier()]);
                return;
            }

            WireAttachment.set(held, level, pos);
            playCablePlacementSound(level, pos, player, held.getItem());
            message(player, "message.gtm_powerlines.wire.attached_click_another");
        } else if (!attach.dimension().equals(level.dimension())) {
            message(player, "message.gtm_powerlines.wire.start_other_dimension");
        } else if (clickedBe == null) {
            placeInsulatorAndConnect(event, player, held, wireInfo, attach);
        } else if (attach.pos().equals(pos)) {
            message(player, "message.gtm_powerlines.wire.same_block_selected");
        } else {
            tryConnect(player, attach, clickedBe, held, wireInfo);
        }
    }

    private static void placeInsulatorAndConnect(PlayerInteractEvent.RightClickBlock event, Player player,
                                                 ItemStack held, WireStats wireInfo, WireAttachment attach) {
        var insulatorItem = GTMPowerlinesRegistries.INSULATOR.get().asItem();
        var stack = findInsulator(player);
        if (stack == null) {
            if (!player.getAbilities().instabuild) return;
            stack = new ItemStack(insulatorItem);
        }
        if (!(insulatorItem instanceof BlockItem blockItem)) return;

        var context = new BlockPlaceContext(player, event.getHand(), stack, event.getHitVec());
        var result = blockItem.place(context);
        if (!result.consumesAction()) {
            message(player, "message.gtm_powerlines.wire.cannot_place_insulator");
            return;
        }

        var level = event.getLevel();
        var placedPos = context.getClickedPos();
        if (!(level.getBlockEntity(placedPos) instanceof PowerlineInsulatorBlockEntity placed)) return;

        if (!tryConnect(player, attach, placed, held, wireInfo)) {
            level.removeBlock(placedPos, false);
            if (!player.getAbilities().instabuild) {
                player.getInventory().placeItemBackInInventory(new ItemStack(insulatorItem));
            }
        }
    }

    private static @Nullable ItemStack findInsulator(Player player) {
        var item = GTMPowerlinesRegistries.INSULATOR.get().asItem();
        var inventory = player.getInventory();
        for (var stack : inventory.offhand) if (stack.is(item)) return stack;
        for (var stack : inventory.items) if (stack.is(item)) return stack;
        return null;
    }

    private static boolean tryConnect(Player player, WireAttachment attach,
                                      PowerlineInsulatorBlockEntity clickedBe, ItemStack held, WireStats wireInfo) {
        var level = clickedBe.getLevel();
        var pos = clickedBe.getBlockPos();
        var wireItem = held.getItem();
        var wire = ForgeRegistries.ITEMS.getKey(wireItem);
        if (level == null) return false;

        if (!level.hasChunkAt(attach.pos()) ||
                !(level.getBlockEntity(attach.pos()) instanceof PowerlineInsulatorBlockEntity fromBe)) {
            message(player, "message.gtm_powerlines.wire.start_unavailable");
            return false;
        }

        var fromController = fromBe.getController();
        var toController = clickedBe.getController();

        if (fromController != null && fromController.equals(toController)) {
            var tier = clickedBe.getWireTier();
            if (tier != -1 && tier != wireInfo.tier()) {
                message(player, "message.gtm_powerlines.wire.incompatible_tier", GTValues.VNF[tier],
                        GTValues.VNF[wireInfo.tier()]);
                return false;
            }

            WireAttachment.set(held, level, pos);
            playCablePlacementSound(level, pos, player, wireItem);
            message(player, "message.gtm_powerlines.wire.attached_click_another");
            return true;
        }

        var flatDistance = Math.sqrt(attach.pos().atY(0).distSqr(pos.atY(0)));
        var maxDistance = clickedBe.maxConnectionRange() + fromBe.maxConnectionRange();
        if (flatDistance > maxDistance) {
            message(player, "message.gtm_powerlines.wire.too_long", Mth.ceil(flatDistance), Mth.floor(maxDistance));
            return false;
        }

        if (WireObstruction.enabled()) {
            var fromDir = fromBe.getBlockState().getValue(PowerlineInsulatorBlock.DIRECTION);
            var toDir = clickedBe.getBlockState().getValue(PowerlineInsulatorBlock.DIRECTION);
            var blocked = WireObstruction.find(level,
                    WireGeometry.getAttachmentPoint(attach.pos(), fromDir, wireInfo),
                    WireGeometry.getAttachmentPoint(pos, toDir, wireInfo));
            if (!blocked.isEmpty()) {
                message(player, "message.gtm_powerlines.wire.blocked");
                if (player instanceof ServerPlayer serverPlayer) {
                    Net.sendToPlayer(serverPlayer, new ObstructionHighlightPacket(blocked, List.of()));
                }
                return false;
            }
        }

        var count = PowerlineGraph.Edge.wireCount(attach.pos(),
                fromBe.getBlockState().getValue(PowerlineInsulatorBlock.DIRECTION), pos,
                clickedBe.getBlockState().getValue(PowerlineInsulatorBlock.DIRECTION));
        var haveCount = ItemUtils.countAvailable(player, held);
        if (haveCount < count) {
            message(player, "message.gtm_powerlines.wire.not_enough", haveCount, count);
            return false;
        }

        var connectResult = fromBe.connect(pos, wire);
        switch (connectResult.status()) {
            case SUCCESS -> {
                ItemUtils.consume(player, held, count);

                if (!held.isEmpty()) WireAttachment.set(held, level, pos);
                playCablePlacementSound(level, pos, player, wireItem);
                message(player, "message.gtm_powerlines.wire.connected");
                return true;
            }
            case SAME_BLOCK -> message(player, "message.gtm_powerlines.wire.same_block_selected");
            case ALREADY_CONNECTED -> message(player, "message.gtm_powerlines.wire.already_connected");
            case TOO_MANY_CONNECTIONS -> message(player, "message.gtm_powerlines.wire.too_many_connections");
            case INCOMPATIBLE_TIER -> message(player, "message.gtm_powerlines.wire.incompatible_tier",
                    GTValues.VNF[connectResult.value()], GTValues.VNF[wireInfo.tier()]);
        }
        return false;
    }

    @SubscribeEvent
    public static void onRightClickAir(PlayerInteractEvent.RightClickItem event) {
        var player = event.getEntity();
        var held = event.getItemStack();
        if (player.isSpectator() || !player.isShiftKeyDown() ||
                WireAttachment.get(held) == null || WireStats.of(held.getItem()).isEmpty())
            return;

        if (!event.getLevel().isClientSide()) cancelSelection(player, held);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static void playCablePlacementSound(Level level, BlockPos pos, Player player, Item cableItem) {
        var state = Block.byItem(cableItem).defaultBlockState();
        var sound = state.getSoundType(level, pos, player);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
    }

    private static void cancelSelection(Player player, ItemStack stack) {
        WireAttachment.clear(stack);
        message(player, "message.gtm_powerlines.wire.cancelled");
    }

    private static void message(Player p, String key, Object... args) {
        p.displayClientMessage(Component.translatable(key, args), true);
    }

    private static void finish(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
