package com.github.dewittsmith.gtm_powerlines;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.data.chemical.material.event.MaterialRegistryEvent;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.api.sound.SoundEntry;
import com.gregtechceu.gtceu.common.data.GTCreativeModeTabs;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import com.github.dewittsmith.gtm_powerlines.config.GTMPowerlinesConfig;
import com.github.dewittsmith.gtm_powerlines.network.Net;
import com.github.dewittsmith.gtm_powerlines.registry.GTMPowerlinesRegistries;
import com.tterrag.registrate.util.entry.RegistryEntry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(GTMPowerlines.MOD_ID)
@SuppressWarnings("removal")
public class GTMPowerlines {

    public static final String MOD_ID = "gtm_powerlines";
    public static final Logger LOGGER = LogManager.getLogger();
    public static final ResourceLocation TRANSFORMER_RECIPE_TYPE_ID = id("powerline_transformer");
    private static final ResourceLocation TRANSFORMER_BUZZ_ID = id("transformer_buzz");
    public static GTRegistrate POWERLINE_REGISTRATE = GTRegistrate.create(GTMPowerlines.MOD_ID);

    public static final RegistryEntry<CreativeModeTab> POWERLINE_CREATIVE_TAB = POWERLINE_REGISTRATE
            .defaultCreativeTab(MOD_ID, builder -> builder
                    .displayItems(new GTCreativeModeTabs.RegistrateDisplayItemsGenerator(MOD_ID, POWERLINE_REGISTRATE))
                    .title(Component.translatable("itemGroup.gtm_powerlines.creative_tab"))
                    .icon(GTMPowerlinesRegistries.MULTIMETER::asStack)
                    .build())
            .register();

    public GTMPowerlines() {
        var context = FMLJavaModLoadingContext.get();
        var modEventBus = context.getModEventBus();

        GTMPowerlinesConfig.init();

        modEventBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(Net::init));
        modEventBus.addListener(this::addMaterialRegistries);

        modEventBus.addGenericListener(SoundEntry.class, this::registerSounds);
        modEventBus.addGenericListener(GTRecipeType.class, this::registerRecipeTypes);
        modEventBus.addGenericListener(MachineDefinition.class, this::registerMachines);

        MinecraftForge.EVENT_BUS.register(this);

        POWERLINE_REGISTRATE.registerRegistrate();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private void addMaterialRegistries(MaterialRegistryEvent event) {
        GTCEuAPI.materialManager.createRegistry(GTMPowerlines.MOD_ID);
    }

    private void registerSounds(GTCEuAPI.RegisterEvent<ResourceLocation, SoundEntry> event) {
        POWERLINE_REGISTRATE.sound(TRANSFORMER_BUZZ_ID).subtitle("Transformer buzzes").build();
    }

    private void registerRecipeTypes(GTCEuAPI.RegisterEvent<ResourceLocation, GTRecipeType> event) {
        var type = new GTRecipeType(TRANSFORMER_RECIPE_TYPE_ID, GTRecipeTypes.DUMMY)
                .setXEIVisible(false)
                .setSound(GTRegistries.SOUNDS.get(TRANSFORMER_BUZZ_ID));
        GTRegistries.register(BuiltInRegistries.RECIPE_TYPE, TRANSFORMER_RECIPE_TYPE_ID, type);
        GTRegistries.register(BuiltInRegistries.RECIPE_SERIALIZER, TRANSFORMER_RECIPE_TYPE_ID,
                new GTRecipeSerializer());
        event.register(TRANSFORMER_RECIPE_TYPE_ID, type);
    }

    private void registerMachines(GTCEuAPI.RegisterEvent<ResourceLocation, MachineDefinition> event) {
        GTMPowerlinesRegistries.init();
    }
}
