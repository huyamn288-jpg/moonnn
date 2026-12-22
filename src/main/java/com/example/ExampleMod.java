package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExampleMod implements ModInitializer {
	public static final String MOD_ID = "satellite-strike";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<Item> REMOTE_KEY =
			ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, "sat_remote"));

	public static final Item SAT_REMOTE = Registry.register(
			BuiltInRegistries.ITEM,
			REMOTE_KEY,
			new RemoteItem(new Item.Properties().setId(REMOTE_KEY).stacksTo(1))
	);

	// Flat light sprites used by the sky beam and the impact glow
	public static final Item LIGHT_BEAM = registerSprite("light_beam");
	public static final Item GLOW_DISC = registerSprite("glow_disc");

	private static Item registerSprite(String name) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)));
	}

	@Override
	public void onInitialize() {
		ServerTickEvents.END_SERVER_TICK.register(StrikeSequence::tick);
		LOGGER.info("Satellite Strike loaded!");
	}
}
