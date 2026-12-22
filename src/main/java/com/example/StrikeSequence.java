package com.example;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.math.Transformation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

// Phases: 1) a flat light beam from the sky  2) satellite falls  3) impact crater  4) smoke
public final class StrikeSequence {

	private static final double SKY_HEIGHT = 300.0;  // the beam and the satellite start here
	private static final int LIGHT_TICKS = 60;       // how long the sky light stays on
	private static final double FALL_SPEED = 6.0;    // blocks per tick
	private static final int SMOKE_TICKS = 120;
	private static final int CRATER_RADIUS = 6;

	private static class Strike {
		final ServerLevel level;
		final Vec3 target;
		final RandomSource random;
		final Display.ItemDisplay beamWide;
		final Display.ItemDisplay beamCore;
		final Display.ItemDisplay flash;
		int age = 0;
		boolean impacted = false;

		Strike(ServerLevel level, Vec3 target, Display.ItemDisplay beamWide, Display.ItemDisplay beamCore, Display.ItemDisplay flash) {
			this.level = level;
			this.target = target;
			this.random = level.getRandom();
			this.beamWide = beamWide;
			this.beamCore = beamCore;
			this.flash = flash;
		}
	}

	private static final List<Strike> ACTIVE = new ArrayList<>();

	private StrikeSequence() {}

	public static void start(ServerLevel level, Vec3 target) {
		Display.ItemDisplay wide = makeSprite(level, ExampleMod.LIGHT_BEAM, target, 14.0f, SKY_HEIGHT, 1.0f);
		Display.ItemDisplay core = makeSprite(level, ExampleMod.LIGHT_BEAM, target, 4.0f, SKY_HEIGHT, 1.0f);
		Display.ItemDisplay flash = makeSprite(level, ExampleMod.GLOW_DISC, target, 24.0f, 0.0f, 0.1f);
		flash.setBillboardConstraints(Display.BillboardConstraints.CENTER);
		flash.setPos(target.x, target.y + 0.5, target.z);
		flash.setTransformation(new Transformation(
				new Vector3f(0, 0, 0), new Quaternionf(), new Vector3f(24f, 24f, 1f), new Quaternionf()));
		level.addFreshEntity(wide);
		level.addFreshEntity(core);
		level.addFreshEntity(flash);

		ACTIVE.add(new Strike(level, target, wide, core, flash));
		level.playSound(null, target.x, target.y, target.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 3.0f, 0.6f);
	}

	// Builds a sprite display: a flat image standing upright on the ground
	// width is in blocks; height is the beam length (0 means no vertical stretch)
	private static Display.ItemDisplay makeSprite(ServerLevel level, net.minecraft.world.item.Item item,
												  Vec3 target, float width, double height, float depth) {
		Display.ItemDisplay d = new Display.ItemDisplay(displayType("item_display"), level);
		d.setItemStack(new ItemStack(item));
		d.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		d.setPos(target.x, target.y, target.z);
		double h = height > 0 ? height : 1.0;
		// The model is centered, so lift it by half its height to stand on the ground
		d.setTransformation(new Transformation(
				new Vector3f(0, (float) (h / 2.0), 0),
				new Quaternionf(),
				new Vector3f(width, (float) h, depth),
				new Quaternionf()));
		return d;
	}

	@SuppressWarnings("unchecked")
	private static <T extends Display> EntityType<T> displayType(String name) {
		return (EntityType<T>) BuiltInRegistries.ENTITY_TYPE.getValue(
				Identifier.fromNamespaceAndPath("minecraft", name));
	}

	public static void tick(MinecraftServer server) {
		Iterator<Strike> it = ACTIVE.iterator();
		while (it.hasNext()) {
			Strike s = it.next();
			s.age++;

			if (s.age <= LIGHT_TICKS) {
				lightPhase(s);
			} else if (!s.impacted) {
				fallPhase(s);
			} else {
				smokePhase(s);
				if (s.age > LIGHT_TICKS + SMOKE_TICKS) {
					removeDisplays(s);
					it.remove();
				}
			}
		}
	}

	private static void removeDisplays(Strike s) {
		s.beamWide.discard();
		s.beamCore.discard();
		s.flash.discard();
	}

	// Phase 1: the beam stands in the sky, with light sparks falling along it
	private static void lightPhase(Strike s) {
		RandomSource r = s.random;
		for (int i = 0; i < 4; i++) {
			double x = s.target.x + (r.nextDouble() - 0.5) * 6.0;
			double z = s.target.z + (r.nextDouble() - 0.5) * 6.0;
			double y = s.target.y + SKY_HEIGHT * r.nextDouble();
			s.level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0, 0, 0, 0.02);
		}
		if (s.age == 1) {
			s.level.playSound(null, s.target.x, s.target.y + SKY_HEIGHT, s.target.z,
					SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 4.0f, 0.5f);
		}
	}

	// Phase 2: the satellite falls fast from the top of the beam
	private static void fallPhase(Strike s) {
		int fallTicks = s.age - LIGHT_TICKS;
		double y = s.target.y + SKY_HEIGHT - fallTicks * FALL_SPEED;

		if (y <= s.target.y) {
			impact(s);
			s.impacted = true;
			return;
		}

		double x = s.target.x;
		double z = s.target.z;
		for (int i = 0; i < 6; i++) {
			s.level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.4, 0.4, 0.4, 0.05);
		}
		for (int i = 1; i <= 5; i++) {
			double ty = y + i * 1.5;
			s.level.sendParticles(ParticleTypes.FLAME, x, ty, z, 3, 0.3, 0.3, 0.3, 0.02);
			s.level.sendParticles(ParticleTypes.LARGE_SMOKE, x, ty, z, 2, 0.4, 0.4, 0.4, 0.02);
		}
	}

	// Phase 3: crater, debris, fire, explosion. The light beam goes off here
	private static void impact(Strike s) {
		Vec3 t = s.target;
		BlockPos center = new BlockPos((int) Math.floor(t.x), (int) Math.floor(t.y), (int) Math.floor(t.z));
		RandomSource r = s.random;

		s.beamWide.discard();
		s.beamCore.discard();

		for (int dx = -CRATER_RADIUS; dx <= CRATER_RADIUS; dx++) {
			for (int dy = -CRATER_RADIUS; dy <= 1; dy++) {
				for (int dz = -CRATER_RADIUS; dz <= CRATER_RADIUS; dz++) {
					if (dx * dx + dy * dy + dz * dz > CRATER_RADIUS * CRATER_RADIUS) continue;

					BlockPos p = center.offset(dx, dy, dz);
					BlockState state = s.level.getBlockState(p);
					if (state.isAir() || state.getDestroySpeed(s.level, p) < 0) continue;

					if (r.nextInt(4) == 0) {
						s.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
								p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 1, 0, 0, 0, 0.9);
					}
					s.level.removeBlock(p, false);
				}
			}
		}

		s.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, t.x, t.y + 1, t.z, 3, 1.5, 1.0, 1.5, 0.0);
		s.level.sendParticles(ParticleTypes.FLAME, t.x, t.y + 1, t.z, 150, 4.0, 1.0, 4.0, 0.15);
		s.level.sendParticles(ParticleTypes.LARGE_SMOKE, t.x, t.y + 1, t.z, 80, 4.0, 1.5, 4.0, 0.08);
		s.level.playSound(null, t.x, t.y, t.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 6.0f, 0.7f);
	}

	// Phase 4: smoke and embers over the crater; the impact glow fades out after a while
	private static void smokePhase(Strike s) {
		if (s.age == LIGHT_TICKS + 20) s.flash.discard();
		if (s.age % 3 != 0) return;
		RandomSource r = s.random;
		double x = s.target.x + (r.nextDouble() - 0.5) * 6.0;
		double z = s.target.z + (r.nextDouble() - 0.5) * 6.0;
		s.level.sendParticles(ParticleTypes.LARGE_SMOKE, x, s.target.y + 1, z, 2, 1.0, 0.5, 1.0, 0.03);
		s.level.sendParticles(ParticleTypes.FLAME, x, s.target.y + 0.5, z, 1, 0.5, 0.2, 0.5, 0.01);
	}
}
