package dev.jolly.client.alpha;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.client.mixin.HandAccessor;
import dev.jolly.client.mixin.HeldAccessor;
import dev.jolly.client.mixin.LastItemAccessor;
import dev.jolly.client.mixin.StepAccessor;
import dev.jolly.client.render.Figure;
import dev.jolly.entity.Steve;
import dev.jolly.feature.Alpha;
import dev.jolly.feature.Clip;
import dev.jolly.feature.Guide;
import dev.jolly.net.Net;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import org.joml.Quaternionf;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.RandomSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.resources.Identifier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.Registries;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import dev.jolly.client.render.CarGpu;
import dev.jolly.client.mixin.FogAccessor;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * The hole in the air that Steve pulls open (dev.jolly.feature.Guide): behind it lies the land where the player comes out. The server
 * sends a copy of that land; it is made into one big model and drawn, from where the player would stand there, into a picture of its
 * own, which the hole shows. When the player walks through, the picture fills their whole view until the real land is there, and they
 * keep their place and their step. The hole stays open behind them: through it they see the Alpha world, of which their game kept a
 * copy, and Steve, who waits until they look back and waves goodbye. What happens when he wants to push it shut is in
 * blender/build_steve.py (steve_fight). All the while the server tells what changes over there and where its creatures are.
 * shortcut: no sounds and no smoke from over there, and creatures only walk and get hurt; until somebody misses the rest.
 */
public final class Glimpse {
	/** The projection of the world in this frame, with everything that shakes the view. */
	public static final Matrix4f projection = new Matrix4f();

	private Glimpse() {}

	/** How many chunks around the hole the player sees when they look back, and in how many ticks the real land at home takes over from its picture. */
	private static final int BACK = Guide.BACK, CLEAR = 24;

	private static final RenderPipeline.Snippet LAND = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withBindGroupLayout(BindGroupLayouts.PROJECTION)
		.withVertexShader(JollyMod.id("core/glimpse_land")).withFragmentShader(JollyMod.id("core/glimpse_land"))
		.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS).withBindGroupLayout(BindGroupLayouts.SAMPLER0)
		.withVertexBinding(0, DefaultVertexFormat.BLOCK).withPrimitiveTopology(PrimitiveTopology.QUADS).buildSnippet();
	private static final RenderPipeline SOLID = RenderPipelines.register(RenderPipeline.builder(LAND).withLocation(JollyMod.id("pipeline/glimpse_land"))
		.withColorTargetState(ColorTargetState.DEFAULT).withDepthStencilState(DepthStencilState.DEFAULT).build());
	private static final RenderPipeline WATER = RenderPipelines.register(RenderPipeline.builder(LAND).withLocation(JollyMod.id("pipeline/glimpse_water"))
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).build());
	private static final RenderPipeline.Snippet FULL = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withVertexShader("core/screenquad")
		.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).buildSnippet();
	private static final RenderPipeline SKY = RenderPipelines.register(RenderPipeline.builder(FULL).withLocation(JollyMod.id("pipeline/glimpse_sky")).withFragmentShader(JollyMod.id("core/glimpse_sky"))
		.withColorTargetState(ColorTargetState.DEFAULT).build());
	private static final RenderPipeline VIEW = RenderPipelines.register(RenderPipeline.builder(FULL).withLocation(JollyMod.id("pipeline/glimpse_view")).withFragmentShader(JollyMod.id("core/glimpse_view"))
		.withBindGroupLayout(BindGroupLayouts.SAMPLER0).withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build());
	private static final RenderPipeline HOLE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withBindGroupLayout(BindGroupLayouts.PROJECTION)
		.withLocation(JollyMod.id("pipeline/glimpse_hole")).withVertexShader(JollyMod.id("core/glimpse_hole")).withFragmentShader(JollyMod.id("core/glimpse_hole"))
		.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS).withBindGroupLayout(BindGroupLayouts.SAMPLER0).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false)
		.withColorTargetState(ColorTargetState.DEFAULT).withDepthStencilState(DepthStencilState.DEFAULT).build());

	/** Its land on the graphics card: solid things, things with holes, water. */
	private record Land(GpuBuffer[] corners, int[] quads) {
		void close() {
			for (GpuBuffer b : corners) if (b != null) b.close();
		}
	}

	/** What came from the server: where it is, and its sections by place. */
	private record Copy(Net.GlimpseS2C info, Map<Long, Part> parts, AtomicInteger missing) {}

	private record Part(LevelChunkSection section, DataLayer sky, DataLayer block, List<BlockEntity> things) {}

	/** A land that can be seen through the hole, and the picture of it. */
	private static final class View {
		final Copy copy;
		/** Its whole model; which quads of it belong to which section, for each layer; and the sections that have changed since. */
		@Nullable Land land;
		Map<Long, int[][]> spans = Map.of();
		final Map<Long, Land> fresh = new HashMap<>();
		/** The quads of the whole model that are still right: where each run of them begins, and how long it is. */
		final List<List<int[]>> runs = new ArrayList<>();
		/** Makes the models, one after the other. */
		@Nullable SectionCompiler compiler;
		final ExecutorService maker = Executors.newSingleThreadExecutor(r -> Thread.ofPlatform().name("JollyMod glimpse").daemon().priority(Thread.MIN_PRIORITY + 1).unstarted(r));
		/** Its memory for that, and what it still has to do. */
		@Nullable SectionBufferBuilderPack buffers;
		final Set<Long> due = ConcurrentHashMap.newKeySet();
		final Map<Integer, Entity> creatures = new HashMap<>();
		@Nullable Lightmap light;
		@Nullable TextureTarget picture;

		View(Copy copy) {
			this.copy = copy;
		}

		/** Its light at a place in it. */
		int light(Vec3 at) {
			BlockPos pos = BlockPos.containing(at);
			Part part = copy.parts.get(SectionPos.asLong(pos));
			int x = pos.getX() & 15, y = pos.getY() & 15, z = pos.getZ() & 15;
			return part == null ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.pack(part.block.get(x, y, z), part.sky.get(x, y, z));
		}

		void sort() {
			runs.clear();
			for (int i = 0; i < land.quads.length; i++) {
				List<int[]> all = new ArrayList<>();
				for (Map.Entry<Long, int[][]> e : spans.entrySet()) {
					int[] span = e.getValue()[i];
					if (span[1] == 0 || fresh.containsKey(e.getKey())) continue;
					if (!all.isEmpty() && all.getLast()[0] + all.getLast()[1] == span[0]) all.getLast()[1] += span[1];
					else all.add(span.clone());
				}
				runs.add(all);
			}
		}

		void close() {
			maker.execute(() -> {
				if (buffers != null) buffers.close();
			});
			maker.shutdown();
			if (light != null) light.close();
			fresh.values().forEach(Land::close);
			fresh.clear();
			if (land != null) land.close();
			if (picture != null) picture.destroyBuffers();
			land = null;
			picture = null;
		}
	}

	/** Home, as seen from the Alpha world, and the Alpha world, as seen from home. */
	private static @Nullable View there, back;
	/** The hole's foot in the world where the player is, how it is turned, and how many ticks it has been there or been closing; age is -1 without one. */
	private static Vec3 at = Vec3.ZERO;
	private static float yaw;
	private static int age = -1, closing = -1;
	/** Ticks since the player's view went through it, since the player is over there, and since the land there can be seen; or -1. */
	private static int crossed = -1, over = -1, clear = -1;
	private static double side = -1;
	/** Steve on the other side, when the player is home: him, his way in front of the hole, how far he is, and how long they have looked. And who comes then. */
	private static @Nullable Steve friend, foe;
	private static List<Vec3> way = List.of();
	private static int stop, looked;
	private static boolean away;
	private static ItemStack sword = ItemStack.EMPTY;
	private static final SubmitNodeStorage storage = new SubmitNodeStorage();
	/** The light and the looks of the land that is being drawn, if it isn't the player's. */
	private static @Nullable Lightmap lamp;
	/** The player as they were when the worlds changed. */
	private static @Nullable LocalPlayer before;

	/** Makes sure the pipelines are known before the game compiles them all. */
	public static void init() {}

	private static void drop() {
		if (there != null) there.close();
		if (back != null) back.close();
		there = back = null;
		friend = foe = null;
		before = null;
		age = closing = crossed = over = clear = -1;
		side = -1;
	}

	public static void begin(Net.GlimpseS2C p) {
		drop();
		there = new View(new Copy(p, new ConcurrentHashMap<>(), new AtomicInteger(p.chunks())));
	}

	public static void chunk(Net.GlimpseChunkS2C p) {
		ClientLevel level = Minecraft.getInstance().level;
		View v = over < 0 ? there : back;
		if (v == null || level == null || p.first() && v.copy.missing.get() <= 0) return;
		Copy c = v.copy;
		RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(p.data()), level.registryAccess());
		int y = SectionPos.blockToSectionCoord(c.info.to().y) - Guide.DOWN;
		for (int i = 0; i < Guide.SECTIONS; i++) {
			if (!in.readBoolean()) continue;
			LevelChunkSection section = new LevelChunkSection(level.palettedContainerFactory());
			section.read(in);
			DataLayer[] light = new DataLayer[2];
			for (LightLayer layer : LightLayer.values()) {
				DataLayer d;
				if (in.readBoolean()) {
					byte[] data = new byte[2048];
					in.readBytes(data);
					d = new DataLayer(data);
				} else d = new DataLayer(in.readByte());
				light[layer.ordinal()] = d;
			}
			List<BlockEntity> things = new ArrayList<>();
			for (int n = in.readVarInt(); n > 0; n--) {
				BlockPos pos = in.readBlockPos();
				BlockEntityType<?> type = ByteBufCodecs.registry(Registries.BLOCK_ENTITY_TYPE).decode(in);
				CompoundTag tag = in.readNbt();
				BlockState state = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
				if (!type.isValid(state)) continue;
				BlockEntity b = type.create(pos, state);
				b.setLevel(level);
				if (tag != null) b.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
				things.add(b);
			}
			long key = SectionPos.asLong(p.x(), y + i, p.z());
			c.parts.put(key, new Part(section, light[LightLayer.SKY.ordinal()], light[LightLayer.BLOCK.ordinal()], things));
			if (!p.first() && v.compiler != null) renew(level, v, key);
		}
		if (!p.first() || c.missing.decrementAndGet() > 0) return;
		build(level, v, AlphaLook.today(), Minecraft.getInstance().options.ambientOcclusion().get());
	}

	/** Who is over there now. They are no part of any world here, only shown. */
	public static void things(Net.GlimpseThingsS2C p) {
		Minecraft mc = Minecraft.getInstance();
		View v = over < 0 ? there : back;
		if (v == null || mc.level == null) return;
		Map<Integer, Entity> all = v.creatures;
		for (var add : p.added()) {
			Entity e;
			if (add.getType() == EntityTypes.PLAYER) {
				PlayerInfo info = mc.getConnection().getPlayerInfo(add.getUUID());
				e = info == null ? null : new RemotePlayer(mc.level, info.getProfile());
			} else e = add.getType().create(mc.level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true));
			if (e == null) continue;
			e.recreateFromPacket(add);
			e.setOldPosAndRot();
			all.put(add.getId(), e);
		}
		for (var look : p.looks()) {
			Entity e = all.get(look.id());
			if (e == null) continue;
			float before = e instanceof LivingEntity l ? l.getHealth() : 0;
			e.getEntityData().assignValues(look.packedItems());
			if (e instanceof LivingEntity l && l.tickCount > 0 && l.getHealth() < before) l.hurtTime = l.hurtDuration = 10;
		}
		for (var worn : p.worn()) if (all.get(worn.getEntity()) instanceof LivingEntity l) worn.getSlots().forEach(slot -> l.setItemSlot(slot.getFirst(), slot.getSecond()));
		Set<Integer> still = new HashSet<>();
		for (var spot : p.all()) {
			still.add(spot.id());
			Entity e = all.get(spot.id());
			if (e == null) continue;
			e.setOldPosAndRot();
			e.tickCount++;
			e.setPos(spot.at());
			e.setYRot(spot.yaw());
			e.setXRot(spot.pitch());
			if (!(e instanceof LivingEntity l)) continue;
			l.yBodyRotO = l.yBodyRot;
			l.yHeadRotO = l.yHeadRot;
			l.yBodyRot = Mth.approachDegrees(l.yBodyRot, spot.yaw(), 20);
			l.yHeadRot = spot.head();
			if (l.hurtTime > 0) l.hurtTime--;
			if (l.isDeadOrDying()) l.deathTime++;
			l.walkAnimation.update(Math.min((float) l.position().subtract(l.xo, l.yo, l.zo).horizontalDistance() * 4, 1), 0.4F, l.isBaby() ? 3 : 1);
		}
		all.keySet().retainAll(still);
	}

	/** Makes the model of a land, beside the game. */
	private static void build(ClientLevel level, View v, BlockStateModelSet blocks, boolean soft) {
		Minecraft mc = Minecraft.getInstance();
		v.compiler = new SectionCompiler(soft, mc.options.cutoutLeaves().get(), blocks, mc.getModelManager().getFluidStateModelSet(), mc.getBlockColors());
		v.maker.execute(() -> {
			try {
				Map<Long, int[][]> spans = new LinkedHashMap<>();
				ByteBuffer[] made = make(level, v, v.copy.parts.keySet(), spans);
				mc.execute(() -> {
					if (there != v && back != v) return;
					v.land = upload(made);
					v.spans = spans;
					v.sort();
				});
			} catch (Exception e) {
				JollyMod.LOG.warn("Could not draw the land behind the hole", e);
			}
		});
	}

	/** Makes a section anew that has changed, and those around it, whose sides may be free now. */
	private static void renew(ClientLevel level, View v, long key) {
		SectionPos pos = SectionPos.of(key);
		List<Long> all = new ArrayList<>(List.of(key));
		for (Direction d : Direction.values()) all.add(pos.offset(d.getStepX(), d.getStepY(), d.getStepZ()).asLong());
		for (long one : all) {
			if (!v.copy.parts.containsKey(one) || !v.due.add(one)) continue;
			v.maker.execute(() -> {
				v.due.remove(one);
				if (there != v && back != v) return;
				try {
					ByteBuffer[] made = make(level, v, List.of(one), new HashMap<>());
					Minecraft.getInstance().execute(() -> {
						if (there != v && back != v || v.land == null) return;
						Land old = v.fresh.put(one, upload(made));
						if (old != null) old.close();
						v.sort();
					});
				} catch (Exception e) {
					JollyMod.LOG.warn("Could not draw what has changed behind the hole", e);
				}
			});
		}
	}

	/** Keeps the land around the hole, to look back at from the other side. */
	private static void keep(ClientLevel level) {
		Map<Long, Part> parts = new ConcurrentHashMap<>();
		SectionPos middle = SectionPos.of(BlockPos.containing(at));
		for (int x = -BACK; x <= BACK; x++) for (int z = -BACK; z <= BACK; z++) {
			LevelChunk chunk = level.getChunkSource().getChunk(middle.x() + x, middle.z() + z, ChunkStatus.FULL, false);
			if (chunk == null) continue;
			for (int y = middle.y() - Guide.DOWN; y <= middle.y() + Guide.UP; y++) {
				int i = chunk.getSectionIndexFromSectionY(y);
				if (i < 0 || i >= chunk.getSectionsCount()) continue;
				SectionPos pos = SectionPos.of(chunk.getPos(), y);
				DataLayer[] light = new DataLayer[2];
				for (LightLayer layer : LightLayer.values()) {
					DataLayer d = level.getLightEngine().getLayerListener(layer).getDataLayerData(pos);
					light[layer.ordinal()] = d == null ? new DataLayer(level.getBrightness(layer, pos.center())) : d.copy();
				}
				parts.put(pos.asLong(), new Part(chunk.getSection(i).copy(), light[LightLayer.SKY.ordinal()], light[LightLayer.BLOCK.ordinal()],
					chunk.getBlockEntities().values().stream().filter(b -> SectionPos.blockToSectionCoord(b.getBlockPos().getY()) == pos.y()).toList()));
			}
		}
		var air = level.environmentAttributes();
		var sky = air.getValue(EnvironmentAttributes.SKY_COLOR, at);
		var fog = air.getValue(EnvironmentAttributes.FOG_COLOR, at);
		if (back != null) back.close();
		back = new View(new Copy(new Net.GlimpseS2C(at, ARGB.colorFromFloat(1, sky.x(), sky.y(), sky.z()), ARGB.colorFromFloat(1, fog.x(), fog.y(), fog.z()), air.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, at), 0), parts, new AtomicInteger()));
		build(level, back, Minecraft.getInstance().getModelManager().getBlockStateModelSet(), false);
		// his way from beside the hole to the middle in front of it, on the ground, seen from its foot
		Vec3 stand = Guide.world(Vec3.ZERO, yaw, Guide.AT).scale(-1), right = new Vec3(Mth.cos(yaw * Mth.DEG_TO_RAD), 0, Mth.sin(yaw * Mth.DEG_TO_RAD)), front = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
		double beside = stand.dot(right);
		way = Stream.of(stand, right.scale(beside * 0.75).add(front.scale(1.5)), front.scale(1.7)).map(v -> v.add(0, ground(level, at.add(v)) - at.y, 0)).toList();
	}

	private static double ground(ClientLevel level, Vec3 at) {
		for (int y = Mth.floor(at.y + 1.2); y > at.y - 3; y--) {
			BlockPos pos = BlockPos.containing(at.x, y, at.z);
			var shape = level.getBlockState(pos).getCollisionShape(level, pos);
			if (!shape.isEmpty()) return y + shape.max(Direction.Axis.Y);
		}
		return at.y;
	}

	/** The corners of all quads of some sections, from the place, for each layer; spans: which quads are whose. */
	private static ByteBuffer[] make(ClientLevel level, View v, Collection<Long> sections, Map<Long, int[][]> spans) {
		Copy c = v.copy;
		int size = DefaultVertexFormat.BLOCK.getVertexSize();
		Region region = new Region(level, c.parts);
		ByteBuffer[] all = new ByteBuffer[ChunkSectionLayer.values().length];
		if (v.buffers == null) v.buffers = new SectionBufferBuilderPack();
		for (long key : sections) {
			if (there != v && back != v) break;
			SectionPos pos = SectionPos.of(key);
			if (c.parts.get(key).section.hasOnlyAir()) continue;
			int[][] span = new int[all.length][2];
			spans.put(key, span);
			var results = v.compiler.compile(pos, region, VertexSorting.DISTANCE_TO_ORIGIN, v.buffers);
			float x = (float) (pos.minBlockX() - c.info.to().x), y = (float) (pos.minBlockY() - c.info.to().y), z = (float) (pos.minBlockZ() - c.info.to().z);
			for (Map.Entry<ChunkSectionLayer, MeshData> e : results.renderedLayers.entrySet()) {
				int layer = e.getKey().ordinal();
				ByteBuffer from = e.getValue().vertexBuffer().order(ByteOrder.nativeOrder());
				if (all[layer] == null || all[layer].remaining() < from.remaining()) {
					ByteBuffer more = ByteBuffer.allocateDirect(all[layer] == null ? Math.max(sections.size() > 1 ? 1 << 20 : 0, from.remaining()) : all[layer].capacity() * 2 + from.remaining()).order(ByteOrder.nativeOrder());
					if (all[layer] != null) more.put(all[layer].flip());
					all[layer] = more;
				}
				ByteBuffer to = all[layer];
				int start = to.position();
				to.put(from);
				span[layer] = new int[] {start / size / 4, (to.position() - start) / size / 4};
				for (int i = start; i < to.position(); i += size) to.putFloat(i, to.getFloat(i) + x).putFloat(i + 4, to.getFloat(i + 4) + y).putFloat(i + 8, to.getFloat(i + 8) + z);
			}
			results.release();
			v.buffers.clearAll();
		}
		return all;
	}

	private static Land upload(ByteBuffer[] made) {
		GpuBuffer[] corners = new GpuBuffer[made.length];
		int[] quads = new int[made.length];
		for (int i = 0; i < made.length; i++) {
			if (made[i] == null) continue;
			quads[i] = made[i].flip().remaining() / DefaultVertexFormat.BLOCK.getVertexSize() / 4;
			corners[i] = RenderSystem.getDevice().createBuffer(() -> "Jolly glimpse", GpuBuffer.USAGE_VERTEX, made[i]);
		}
		return new Land(corners, quads);
	}

	/** Whether the land over there can be drawn. */
	public static boolean ready() {
		return there != null && there.land != null;
	}

	/** How far the player's view is gone through: for tests. */
	public static int over() {
		return over;
	}

	public static void open(Net.GlimpseOpenS2C p) {
		if (there == null) return;
		if (!p.open()) {
			closing = 0;
			return;
		}
		at = p.at();
		yaw = p.yaw();
		age = 0;
		closing = -1;
		side = -1;
		keep(Minecraft.getInstance().level);
	}

	/** The world changes: whether the player went through the hole, so that there is nothing to wait for. */
	public static boolean arrive(ClientLevel to, LocalPlayer old) {
		if (!ready() || age < 0 || over >= 0 || to.dimension() == Alpha.LEVEL || crossed < 0 && old.position().distanceTo(at) > 3) {
			drop();
			return false;
		}
		over = stop = looked = 0;
		closing = -1;
		away = false;
		before = old;
		if (!way.isEmpty()) {
			friend = new Steve(JollyRegistry.STEVE, to);
			friend.setId(-7171); // he is in no world, but the game's drawing asks
			friend.setPos(way.getFirst());
			friend.face(yaw);
			friend.setOldPosAndRot();
			friend.yBodyRotO = friend.yHeadRotO = yaw;
		}
		return true;
	}

	/** What is left of a step at home, before its land has arrived there. */
	public static Vec3 walls(LocalPlayer p, Vec3 step) {
		if (over < 0 || there == null || !waits(p)) return step;
		for (Vec3 v : new Vec3[] {step, new Vec3(step.x, 0, step.z), new Vec3(step.x, 0, 0), new Vec3(0, 0, step.z)}) if (!blocked(p.getBoundingBox().move(v))) return v;
		return Vec3.ZERO;
	}

	/** Whether something is in the way in the copy of home. */
	private static boolean blocked(AABB box) {
		AABB in = box.deflate(1e-4);
		return BlockPos.betweenClosedStream(in).anyMatch(pos -> {
			Part part = there.copy.parts.get(SectionPos.asLong(pos));
			if (part == null) return false;
			for (AABB b : part.section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15).getCollisionShape(EmptyBlockGetter.INSTANCE, pos).toAabbs()) if (b.move(pos).intersects(in)) return true;
			return false;
		});
	}

	/** The server has put the player down at home, where it last knew them to be. They are a step further by now, and in the middle of it: nothing about them may jump. */
	public static void placed(LocalPlayer p) {
		LocalPlayer old = before;
		if (old == null) return;
		before = null;
		Vec3 home = there.copy.info.to(), move = home.subtract(at);
		at = home;
		double height = Math.max(home.y, old.getY() + move.y);
		Vec3 here = new Vec3(old.getX() + move.x, height, old.getZ() + move.z);
		if (here.subtract(p.position()).horizontalDistance() > 2.5 || Math.abs(here.y - p.getY()) > 2.5 || blocked(p.getBoundingBox().move(here.subtract(p.position())))) return; // no room there: they stand somewhere else
		p.setPos(here);
		p.xo = p.xOld = old.xo + move.x;
		p.yo = p.yOld = Math.max(home.y, old.yo + move.y);
		p.zo = p.zOld = old.zo + move.z;
		p.setYRot(old.getYRot());
		p.setXRot(old.getXRot());
		p.yRotO = old.yRotO;
		p.xRotO = old.xRotO;
		p.yHeadRot = old.yHeadRot;
		p.yHeadRotO = old.yHeadRotO;
		p.yBodyRot = old.yBodyRot;
		p.yBodyRotO = old.yBodyRotO;
		p.xBob = old.xBob;
		p.xBobO = old.xBobO;
		p.yBob = old.yBob;
		p.yBobO = old.yBobO;
		p.setDeltaMovement(old.getDeltaMovement());
		p.setOnGround(old.onGround());
		StepAccessor from = (StepAccessor) old.avatarState(), to = (StepAccessor) p.avatarState();
		to.jolly$walkDist(from.jolly$walkDist());
		to.jolly$walkDistO(from.jolly$walkDistO());
		to.jolly$bob(from.jolly$bob());
		to.jolly$bobO(from.jolly$bobO());
		HandAccessor hand = (HandAccessor) old, now = (HandAccessor) p;
		now.jolly$attackStrength(hand.jolly$attackStrength());
		now.jolly$itemSwap(hand.jolly$itemSwap());
		p.getInventory().replaceWith(old.getInventory()); // the server sends it too, but a moment later
		((LastItemAccessor) p).jolly$lastItem(old.getMainHandItem().copy());
		HeldAccessor held = (HeldAccessor) old.firstPersonHandsAndItems(), holds = (HeldAccessor) p.firstPersonHandsAndItems();
		holds.jolly$mainHandItem(held.jolly$mainHandItem());
		holds.jolly$offHandItem(held.jolly$offHandItem());
		holds.jolly$mainHandHeight(held.jolly$mainHandHeight());
		holds.jolly$oMainHandHeight(held.jolly$oMainHandHeight());
		holds.jolly$offHandHeight(held.jolly$offHandHeight());
		holds.jolly$oOffHandHeight(held.jolly$oOffHandHeight());
	}

	/** Whether the player is over there, but the ground under them is not yet. */
	public static boolean waits(LocalPlayer p) {
		return over >= 0 && over < 100 && !p.level().getChunkSource().hasChunk(p.chunkPosition().x(), p.chunkPosition().z()); // the level itself always says yes
	}

	public static void tick(Minecraft mc) {
		if (there == null && back == null) return;
		if (mc.level == null || mc.player == null || Alpha.in(mc.level) != over < 0) {
			drop();
			return;
		}
		if (over >= 0) {
			over++;
			if (waits(mc.player)) {
				mc.player.setDeltaMovement(mc.player.getDeltaMovement().multiply(1, 0, 1));
				if (there != null && blocked(mc.player.getBoundingBox().move(0, -0.05, 0))) mc.player.setOnGround(true); // or they would glide instead of walk
			}
			if (there != null) {
				if (clear < 0 && (over > 200 || over > 8 && AlphaFall.drawn(mc, 2))) clear = 0;
				if (clear >= 0 && ++clear > CLEAR) {
					there.close();
					there = null;
				}
			}
			if (friend != null && back != null) goodbye(mc, friend);
			else if (there == null) drop();
			if (closing >= 0 && ++closing > 12) leave();
			return;
		}
		if (crossed >= 0 && ++crossed > 60) crossed = -1; // the server did not agree
		if (age >= 0) age++;
		if (closing >= 0 && ++closing > 12) drop();
	}

	/** The hole behind the player is gone. */
	private static void leave() {
		friend = foe = null;
		ClientPlayNetworking.send(new Net.HomeC2S());
		if (there == null) drop();
	}

	/** What Steve does on the other side: he steps in front of the hole, waits for them to look back, waves, and pushes it shut. */
	private static void goodbye(Minecraft mc, Steve s) {
		s.setOldPosAndRot();
		s.yBodyRotO = s.yBodyRot;
		s.yHeadRotO = s.yHeadRot;
		s.tickCount++;
		age++;
		Vec3 eye = mc.player.getEyePosition().subtract(at), middle = at.add(0, 1.5, 0).subtract(mc.player.getEyePosition());
		Vec3 behind = new Vec3(Mth.sin(yaw * Mth.DEG_TO_RAD), 0, -Mth.cos(yaw * Mth.DEG_TO_RAD));
		double far = eye.dot(behind);
		away |= far > 1.3;
		if (away && far < 0.8 && middle.horizontalDistance() < 1.4 && closing < 0) closing = 0; // it only leads one way
		int t = s.tickCount - s.since;
		switch (s.act()) {
			case WALK -> {
				if (over < 5) return;
				Vec3 next = way.get(Math.min(stop + 1, way.size() - 1)), step = next.subtract(s.position());
				if (step.horizontalDistance() < 0.2) {
					if (++stop >= way.size() - 1) s.act(Steve.Act.IDLE);
				} else {
					Vec3 flat = step.multiply(1, 0, 1);
					s.setPos(s.position().add(flat.normalize().scale(0.17)).add(0, step.y * Math.min(1, 0.17 / flat.length()), 0));
					turn(s, step);
				}
			}
			case IDLE -> {
				turn(s, eye.subtract(s.position()));
				looked = mc.player.getLookAngle().dot(middle.normalize()) > 0.72 && far > 0 ? looked + 1 : 0;
				if (looked >= 5 || t > 240) s.act(Steve.Act.BYE);
			}
			case BYE -> {
				turn(s, eye.subtract(s.position()));
				if (t < Steve.Act.BYE.ticks()) return;
				s.act(Steve.Act.FIGHT);
				sword = new ItemStack(Items.DIAMOND_SWORD);
				foe = new Steve(JollyRegistry.STEVE, mc.level);
				foe.setId(-7172);
				foe.watch();
			}
			case FIGHT -> {
				turn(s, behind);
				fight(mc, t);
				return;
			}
			default -> {}
		}
		s.walkAnimation.update(Math.min((float) s.position().subtract(s.xo, s.yo, s.zo).horizontalDistance() * 4, 1), 0.4F, 1);
		if (s.act() != Steve.Act.WALK) s.stare(eye);
	}

	/** The moments of the fight. */
	private static void fight(Minecraft mc, int t) {
		Clip clip = Clip.of(Steve.Act.FIGHT.clip);
		clip.marks.forEach((name, when) -> {
			if (t != Math.round(when * 20)) return;
			switch (name) {
				case "shut", "close" -> sound(mc, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.7F, 0.75F);
				case "appear" -> {
					sound(mc, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 0.5F);
					sound(mc, SoundEvents.AMBIENT_CAVE.value(), 1, 0.7F);
				}
				case "spring" -> sound(mc, SoundEvents.AMETHYST_BLOCK_RESONATE, 1, 1.4F);
				case "punch" -> {
					sound(mc, SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.9F);
					sound(mc, SoundEvents.PLAYER_HURT, 1, 1);
				}
				case "lift" -> sound(mc, SoundEvents.PLAYER_ATTACK_WEAK, 0.8F, 0.6F);
				case "throw" -> {
					sound(mc, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
					sound(mc, SoundEvents.PLAYER_HURT, 1, 0.95F);
				}
				case "land" -> sound(mc, SoundEvents.PLAYER_BIG_FALL, 0.8F, 0.9F);
				case "stare" -> sound(mc, SoundEvents.WARDEN_HEARTBEAT, 1.5F, 0.7F);
				case "sword" -> sound(mc, SoundEvents.TRIDENT_THROW.value(), 1, 1.1F);
				case "hit" -> {
					sound(mc, SoundEvents.TRIDENT_HIT, 1, 1);
					sound(mc, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.8F);
				}
				case "poof" -> {
					sound(mc, SoundEvents.ENDERMAN_DEATH, 0.8F, 0.5F);
					sound(mc, SoundEvents.FIRE_EXTINGUISH, 0.6F, 0.7F);
				}
				case "fall" -> sound(mc, SoundEvents.TRIDENT_HIT_GROUND, 0.5F, 1.5F);
				case "take" -> sound(mc, SoundEvents.ITEM_PICKUP, 0.6F, 1.2F);
				case "gone" -> sound(mc, SoundEvents.AMETHYST_BLOCK_RESONATE, 1, 0.8F);
				default -> {}
			}
		});
		if (friend.getMainHandItem().isEmpty() == (clip.at("sword", t / 20F).amount() == 1)) friend.setItemSlot(EquipmentSlot.MAINHAND, clip.at("sword", t / 20F).amount() == 1 ? sword : ItemStack.EMPTY);
		foe.tickCount++;
		if (t > clip.mark("gone") * 20 + 1) leave();
	}

	private static void turn(Steve s, Vec3 to) {
		s.face(Mth.approachDegrees(s.getYRot(), (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 16));
	}

	private static void sound(Minecraft mc, SoundEvent sound, float loud, float pitch) {
		mc.level.playLocalSound(at.x, at.y + 1.5, at.z, sound, SoundSource.NEUTRAL, loud, pitch, false);
	}

	/** Where the player stands, seen from the hole's foot: for tests. */
	public static Vec3 from(LocalPlayer p) {
		return p.position().subtract(at);
	}

	/** Which creatures and things of the other side are to be seen: for tests. */
	public static String seen() {
		View v = over < 0 ? there : back;
		if (v == null) return "";
		StringBuilder all = new StringBuilder();
		v.creatures.values().forEach(e -> all.append(e.typeHolder().getRegisteredName()).append(' '));
		v.copy.parts.values().forEach(part -> part.things.forEach(b -> all.append(b.getBlockState().getBlock().getDescriptionId()).append(' ')));
		return all.append(v.fresh.size()).append(" new sections").toString();
	}

	/** What happens at the hole after coming home: for tests. */
	public static String goodbye() {
		return friend == null ? "gone" : friend.act() + (back == null || back.land == null ? " unseen" : "");
	}

	/** How far it is open, up and to the sides. */
	private static float open(String track, float partial) {
		float a;
		if (over < 0) a = Clip.of(Steve.Act.OPEN.clip).at(track, (age + partial) / 20).amount();
		else if (friend == null) return 0;
		else a = friend.act() == Steve.Act.FIGHT ? Clip.of(Steve.Act.FIGHT.clip).at(track, (friend.tickCount - friend.since + partial) / 20).amount() : 1;
		return closing < 0 ? a : a * Mth.clamp(1 - (closing + partial) / 12, 0, 1);
	}

	/** Draws the land over there into its own picture, before the world is drawn. */
	public static void prepare(CameraRenderState camera) {
		if (age < 0 && over < 0) return;
		Vec3 place = over >= 0 && there != null ? there.copy.info.to() : at;
		Vector3f eye = camera.pos.subtract(place).toVector3f(); // in the space of the land's model
		Vector3f behind = new Vector3f(Mth.sin(yaw * Mth.DEG_TO_RAD), 0, -Mth.cos(yaw * Mth.DEG_TO_RAD));
		double now = behind.dot(eye);
		if (over < 0) {
			double was = side, across = new Vector3f(behind).cross(0, 1, 0).dot(eye);
			boolean inside = Math.abs(across) < Guide.WIDE / 2 * open("portal_wide", 0) && eye.y > -0.5F && eye.y < Guide.HIGH;
			if (was < 0 && now >= 0 && inside && ready()) crossed = 0;
			if (now < 0) crossed = -1;
			near = now < 0 && now > -0.12 && inside;
		}
		side = now;
		boolean through = over >= 0 || crossed >= 0;
		// the land on the player's side of the hole must not hide what is behind it
		if (through && back != null && back.land != null && (over < 0 || friend != null)) draw(back, camera, eye, new Vector4f(behind.negate(new Vector3f()), -0.02F), BACK * 16 - 40, BACK * 16 - 6, false);
		if (there != null && there.land != null) draw(there, camera, eye, new Vector4f(behind, through ? 1000 : -0.02F), Guide.VIEW * 16 - 44, Guide.VIEW * 16 - 6, through);
	}

	/** hole: whether the hole back is in this picture too. */
	private static void draw(View v, CameraRenderState camera, Vector3f eye, Vector4f plane, float fogFrom, float fogTo, boolean hole) {
		Minecraft mc = Minecraft.getInstance();
		var main = mc.gameRenderer.mainRenderTarget();
		if (v.picture == null) v.picture = new TextureTarget("jollymod glimpse", main.width, main.height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
		else if (v.picture.width != main.width || v.picture.height != main.height) v.picture.resize(main.width, main.height);
		TextureTarget picture = v.picture;
		Land land = v.land;
		int fog = v.copy.info.fog(), sky = v.copy.info.sky();
		Matrix4f turn = new Matrix4f(camera.viewRotationMatrix);
		Matrix4f back = new Matrix4f(projection).mul(turn).invert();
		var transforms = RenderSystem.getDynamicUniforms();
		GpuBufferSlice air = transforms.writeTransform(back, new Vector4f(ARGB.redFloat(fog), ARGB.greenFloat(fog), ARGB.blueFloat(fog), 1), new Vector3f(ARGB.redFloat(sky), ARGB.greenFloat(sky), ARGB.blueFloat(sky)), new Matrix4f());
		// what the shader has to know goes where the game keeps a texture's matrix
		Matrix4f more = new Matrix4f().setRow(0, plane).setRow(1, new Vector4f(fogFrom, fogTo, v.copy.info.light(), 0));
		GpuBufferSlice ground = transforms.writeTransform(turn, new Vector4f(ARGB.redFloat(fog), ARGB.greenFloat(fog), ARGB.blueFloat(fog), 1), eye.negate(new Vector3f()), more);
		if (v.light == null) {
			v.light = new Lightmap();
			LightmapRenderState now = mc.gameRenderer.gameRenderState().lightmapRenderState, own = new LightmapRenderState();
			own.needsUpdate = true;
			own.blockFactor = 1.4F;
			own.blockLightTint = now.blockLightTint;
			own.skyFactor = v.copy.info.light();
			own.ambientColor = now.ambientColor;
			own.brightness = mc.options.gamma().get().floatValue();
			v.light.render(own);
		}

		var encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.clearColorAndDepthTextures(picture.getColorTexture(), new Vector4f(0), picture.getDepthTexture(), 0.0);
		var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		int most = 0;
		for (int q : land.quads) most = Math.max(most, q);
		for (Land l : v.fresh.values()) for (int q : l.quads) most = Math.max(most, q);
		GpuBuffer index = indices.getBuffer(Math.max(6, most * 6));
		try (RenderPass pass = encoder.createRenderPass(() -> "Jolly glimpse sky", picture.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(SKY));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", air);
			pass.draw(3, 1, 0, 0);
		}
		// creatures and things, through the game's own renderers, with the light and the looks they have there
		lamp = v.light;
		AlphaLook.land(v == Glimpse.back);
		CarGpu.begin();
		RenderSystem.setShaderFog(((FogAccessor) mc.gameRenderer).jolly$fog().getBuffer(FogRenderer.FogMode.NONE));
		mc.gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
		try {
			submit(v, camera, eye, plane);
			try (FeatureRenderDispatcher.PreparedFrame frame = mc.gameRenderer.featureRenderDispatcher().prepareFrame(storage);
				RenderPass pass = encoder.createRenderPass(() -> "Jolly glimpse", picture.getColorTextureView(), Optional.empty(), picture.getDepthTextureView(), OptionalDouble.empty())) {
				for (int i = 0; i < land.quads.length; i++) if (i != ChunkSectionLayer.TRANSLUCENT.ordinal()) land(pass, v, i, ground, index, indices.type());
				RenderSystem.bindDefaultUniforms(pass);
				FeatureRenderDispatcher.renderAllFeatures(pass, frame);
				CarGpu.drawSolid(pass);
				CarGpu.drawGlass(pass);
				land(pass, v, ChunkSectionLayer.TRANSLUCENT.ordinal(), ground, index, indices.type());
				if (hole) pane(pass, camera, eye.negate(new Vector3f()));
			}
		} finally {
			lamp = null;
			AlphaLook.land(null);
		}
	}

	/** Draws one layer of a land. */
	private static void land(RenderPass pass, View v, int layer, GpuBufferSlice ground, GpuBuffer index, IndexType type) {
		pass.setPipeline(RenderSystem.getCompiledPipeline(layer == ChunkSectionLayer.TRANSLUCENT.ordinal() ? WATER : SOLID));
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", ground);
		pass.setUniform("Sampler0", Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
		pass.setIndexBuffer(index, type);
		if (!v.runs.get(layer).isEmpty()) {
			pass.setVertexBuffer(0, v.land.corners[layer].slice());
			for (int[] run : v.runs.get(layer)) pass.drawIndexed(run[1] * 6, 1, run[0] * 6, 0, 0);
		}
		for (Land l : v.fresh.values()) {
			if (l.quads[layer] == 0) continue;
			pass.setVertexBuffer(0, l.corners[layer].slice());
			pass.drawIndexed(l.quads[layer] * 6, 1, 0, 0, 0);
		}
	}

	/** The light for what is drawn now: that of the land behind the hole, or the game's own. */
	public static GpuTextureView lamp(GpuTextureView own) {
		return lamp == null ? own : lamp.getTextureView();
	}

	/** Hands the creatures, chests and signs of a land to the game's renderers; eye: the camera, from the hole's foot. */
	private static void submit(View v, CameraRenderState camera, Vector3f eye, Vector4f plane) {
		Minecraft mc = Minecraft.getInstance();
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 from = v.copy.info.to().add(eye.x, eye.y, eye.z);
		PoseStack pose = new PoseStack();
		var creatures = mc.getEntityRenderDispatcher();
		for (Entity e : v.creatures.values()) {
			Entity real = v == there && over >= 0 ? mc.level.getEntity(e.getId()) : null; // the player is there by now, and knows better
			if (real != null) e = real;
			Vec3 at = e.getPosition(partial), off = at.subtract(v.copy.info.to());
			if (e == mc.player || off.x * plane.x + off.z * plane.z + plane.w < 0) continue;
			EntityRenderState state = creatures.extractEntity(e, partial);
			state.lightCoords = v.light(at.add(0, e.getEyeHeight(), 0));
			state.shadowPieces.clear();
			state.nameTag = null;
			state.leashStates = null;
			creatures.submit(state, camera, state.x - from.x, state.y - from.y, state.z - from.z, pose, storage);
		}
		var things = mc.getBlockEntityRenderDispatcher();
		things.prepare(from);
		for (Part part : v.copy.parts.values()) for (BlockEntity b : part.things) {
			Vec3 middle = Vec3.atCenterOf(b.getBlockPos()), off = middle.subtract(v.copy.info.to());
			if (off.x * plane.x + off.z * plane.z + plane.w < 0) continue;
			BlockEntityRenderState state = things.tryExtractRenderState(b, partial, null, false);
			if (state == null) continue;
			state.lightCoords = v.light(middle);
			pose.pushPose();
			pose.translate(b.getBlockPos().getX() - from.x, b.getBlockPos().getY() - from.y, b.getBlockPos().getZ() - from.z);
			things.submit(state, pose, storage, camera);
			pose.popPose();
		}
		things.prepare(camera.pos);
		if (v == back && friend != null) cast(storage, camera, v, from, partial, 0);
	}

	/** What of the fight comes through the hole is in the player's world, not in the picture. */
	public static void out(SubmitNodeCollector to, CameraRenderState camera) {
		if (foe == null || back == null || side < 0) return;
		AlphaLook.land(true);
		cast(to, camera, back, camera.pos.subtract(at).add(back.copy.info.to()), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false),
			LightCoordsUtil.getLightCoords(Minecraft.getInstance().level, BlockPos.containing(at.add(0, 1, 0))));
		AlphaLook.land(null);
	}

	/** Steve, Herobrine, the sword and the smoke. from: the camera, in their land. light: 0 for the picture, or that of the player's world, where only those at the hole are drawn. */
	private static void cast(SubmitNodeCollector to, CameraRenderState camera, View v, Vec3 from, float partial, int light) {
		Minecraft mc = Minecraft.getInstance();
		Vec3 foot = v.copy.info.to();
		PoseStack pose = new PoseStack();
		if (friend.act() != Steve.Act.FIGHT) {
			if (light == 0) one(to, camera, v, from, friend.getPosition(partial).add(foot), friend, null, partial, 0);
			return;
		}
		Clip clip = Clip.of(Steve.Act.FIGHT.clip);
		float t = (friend.tickCount - friend.since + partial) / 20;
		for (Steve s : new Steve[] {friend, foe}) {
			String who = s == friend ? "steve" : "herobrine";
			Clip.Key root = clip.at(who + ".root", t);
			if (root.amount() < 0.5F || light != 0 && root.at().z > 1) continue;
			// he turns to the hole by himself at first
			float turn = s == friend ? s.getYRot(partial) : yaw + 180;
			Vec3 at = place(v, root.at());
			State state = new State(new Figure(clip, who, t, new Quaternionf().rotationY((180 - turn) * Mth.DEG_TO_RAD).mul(root.turn()), 1),
				s == friend ? t > clip.mark("punch") && t < clip.mark("punch") + 0.5F || t > clip.mark("land") && t < clip.mark("land") + 0.5F : t > clip.mark("hit") && t < clip.mark("hit") + 0.5F);
			one(to, camera, v, from, at, s, state, partial, light);
		}
		Clip.Key blade = clip.at("sword", t);
		if (blade.amount() > 1.5F && (light == 0 || blade.at().z < 1)) {
			Vec3 at = place(v, blade.at());
			pose.pushPose();
			pose.translate(at.x - from.x, at.y - from.y, at.z - from.z);
			pose.rotate(new Quaternionf().rotationY(-yaw * Mth.DEG_TO_RAD).mul(blade.turn()));
			pose.rotate(new Quaternionf().rotationZ(Mth.PI / 4)); // its picture has the point at the top right: up with it
			ItemStackRenderState state = new ItemStackRenderState();
			mc.getItemModelResolver().updateForTopItem(state, sword, ItemDisplayContext.NONE, mc.level, null, 0);
			state.submit(pose, to, light == 0 ? v.light(at) : light, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		smoke(to, camera, v, from, clip, t, "appear", light);
		smoke(to, camera, v, from, clip, t, "poof", light);
	}

	private record State(Figure figure, boolean hurt) {}

	private static void one(SubmitNodeCollector to, CameraRenderState camera, View v, Vec3 from, Vec3 at, Steve s, @Nullable State how, float partial, int light) {
		var creatures = Minecraft.getInstance().getEntityRenderDispatcher();
		SteveRenderer.State state = (SteveRenderer.State) creatures.extractEntity(s, partial);
		if (how != null) state.show(how.figure, how.hurt);
		state.lightCoords = light == 0 ? v.light(at.add(0, 1, 0)) : light;
		state.shadowPieces.clear();
		creatures.submit(state, camera, at.x - from.x, at.y - from.y, at.z - from.z, new PoseStack(), to);
	}

	/** From the space of the fight into its land, up or down with the ground there. */
	private static Vec3 place(View v, Vector3f k) {
		Vec3 at = Guide.world(v.copy.info.to(), yaw + 180, new Vec3(k.x, k.y, k.z));
		if (k.z < 0.6F) return at;
		double x = at.x, z = at.z, foot = v.copy.info.to().y;
		for (int y = Mth.floor(foot + 1.2); y > foot - 4; y--) {
			BlockPos pos = BlockPos.containing(x, y, z);
			Part part = v.copy.parts.get(SectionPos.asLong(pos));
			if (part == null) break;
			var shape = part.section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15).getCollisionShape(EmptyBlockGetter.INSTANCE, pos);
			if (!shape.isEmpty()) return at.add(0, (y + shape.max(Direction.Axis.Y) - foot) * Math.min(1, (k.z - 0.6) / 0.8), 0);
		}
		return at;
	}

	/** The puffs of the game when something is gone at once, around Herobrine. */
	private static void smoke(SubmitNodeCollector to, CameraRenderState camera, View v, Vec3 from, Clip clip, float t, String when, int light) {
		float age = (t - clip.mark(when)) * 20;
		if (age < 0 || age > 24) return;
		Vec3 middle = place(v, clip.at("herobrine.root", clip.mark(when) - 0.05F).at());
		RandomSource random = RandomSource.create(7);
		for (int i = 0; i < 40; i++) {
			double x = random.nextGaussian(), y = random.nextDouble() * 1.9, z = random.nextGaussian(), up = random.nextDouble() * 0.05;
			float life = 12 + random.nextFloat() * 12, size = 0.12F + random.nextFloat() * 0.14F, shade = 0.7F + random.nextFloat() * 0.3F;
			if (age >= life) continue;
			double far = 0.25 + 0.5 * (1 - Math.pow(0.86, age)); // fast at first
			Vec3 at = middle.add(x * far, y + up * age, z * far);
			if (light != 0 && at.subtract(v.copy.info.to()).dot(new Vec3(Mth.sin(yaw * Mth.DEG_TO_RAD), 0, -Mth.cos(yaw * Mth.DEG_TO_RAD))) < 0) continue; // that is still over there
			int frame = 7 - Math.min(7, (int) (age / life * 8)), color = ARGB.colorFromFloat(1, shade, shade, shade), bright = light == 0 ? v.light(at) : light;
			PoseStack pose = new PoseStack();
			pose.translate(at.x - from.x, at.y - from.y, at.z - from.z);
			pose.rotate(camera.orientation);
			to.submitCustomGeometry(pose, RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/particle/generic_" + frame + ".png")), (p, out) -> {
				for (int c = 0; c < 4; c++) {
					float a = c == 1 || c == 2 ? 1 : 0, b = c > 1 ? 1 : 0;
					out.addVertex(p, (a - 0.5F) * 2 * size, (b - 0.5F) * 2 * size, 0).setColor(color).setUv(a, 1 - b).setOverlay(OverlayTexture.NO_OVERLAY).setLight(bright).setNormal(p, 0, 1, 0);
				}
			});
		}
	}

	private static boolean near;

	/** The hole itself, among the solid things of the world. */
	public static void drawHole(RenderPass pass, CameraRenderState camera) {
		if (over >= 0 || age >= 0 && crossed < 0 && side < 0) pane(pass, camera, at.subtract(camera.pos).toVector3f());
	}

	/** Draws the hole with what is to be seen in it; foot: from the camera. */
	private static void pane(RenderPass pass, CameraRenderState camera, Vector3f foot) {
		boolean through = over >= 0 || crossed >= 0;
		View v = through ? back : there;
		if (v == null || through && (side < 0 || v.land == null)) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float wide = open("portal_wide", partial), high = open("portal_high", partial);
		if (wide <= 0 || high <= 0) return;
		Vector3f right = new Vector3f(Mth.cos(yaw * Mth.DEG_TO_RAD), 0, Mth.sin(yaw * Mth.DEG_TO_RAD));
		Matrix4f place = new Matrix4f().setRow(0, new Vector4f(foot, v.land == null || v.picture == null ? 0 : 1)).setRow(1, new Vector4f(right, Guide.WIDE * wide)).setRow(2, new Vector4f(age + partial, 0, 0, Guide.HIGH * high));
		int fog = v.copy.info.fog();
		pass.setPipeline(RenderSystem.getCompiledPipeline(HOLE));
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(camera.viewRotationMatrix), new Vector4f(ARGB.redFloat(fog), ARGB.greenFloat(fog), ARGB.blueFloat(fog), 1), new Vector3f(), place));
		var shown = v.picture == null ? Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView() : v.picture.getColorTextureView();
		pass.setUniform("Sampler0", shown, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		pass.draw(6, 1, 0, 0);
	}

	/** Over everything, while the player goes through and until the real land is there. */
	public static void cover() {
		if (there == null || there.picture == null || there.land == null || over < 0 && crossed < 0 && !near) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float a = clear < 0 ? 1 : 1 - Mth.smoothstep(Mth.clamp((clear + partial) / CLEAR, 0, 1));
		var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Jolly glimpse view", main.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(VIEW));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(), new Vector4f(1, 1, 1, a), new Vector3f(over < 0 ? 0 : Mth.clamp((over + partial - 3) / 20, 0, 1), 0, 0), new Matrix4f()));
			pass.setUniform("Sampler0", there.picture.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.draw(3, 1, 0, 0);
		}
	}

	/** The copied land, for the game's own maker of models. */
	private static final class Region extends RenderSectionRegion {
		private final Map<Long, Part> parts;

		private Region(ClientLevel level, Map<Long, Part> parts) {
			super(level, 0, 0, 0, new SectionCopy[0]);
			this.parts = parts;
		}

		private @Nullable Part part(BlockPos pos) {
			return parts.get(SectionPos.asLong(pos));
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			Part p = part(pos);
			return p == null ? Blocks.STONE.defaultBlockState() : p.section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15); // no walls at the edges
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return getBlockState(pos).getFluidState();
		}

		@Override
		public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public int getBrightness(LightLayer layer, BlockPos pos) {
			Part p = part(pos);
			return p == null ? layer == LightLayer.SKY ? 15 : 0 : (layer == LightLayer.SKY ? p.sky : p.block).get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			Part p = part(pos);
			return p == null ? -1 : resolver.getColor(p.section.getNoiseBiome((pos.getX() & 15) >> 2, (pos.getY() & 15) >> 2, (pos.getZ() & 15) >> 2).value(), pos.getX(), pos.getZ());
		}
	}
}
