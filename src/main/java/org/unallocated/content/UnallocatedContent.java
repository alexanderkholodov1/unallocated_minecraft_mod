package org.unallocated.content;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Our own creature, blocks and sounds: nothing the player meets in the story is a vanilla asset. */
public final class UnallocatedContent {
    public static final String NAMESPACE = "unallocated";

    public static final SoundEvent THREAD_VIBRATE = sound("thread.vibrate");
    public static final SoundEvent THREAD_SNAP = sound("thread.snap");
    /** Out of the textures: what gives way, the floor going by, the ground of the other side, and somebody moved from one place to another. */
    public static final SoundEvent SLIP = sound("fx.slip"), THROUGH = sound("fx.through"), LAND = sound("fx.land"), VANISH = sound("fx.vanish");
    /** What Reclaimer does in the arena, its process ending and starting, and the sound it makes when it answers. */
    public static final SoundEvent DRAW = sound("reclaimer.draw"), SHOT = sound("reclaimer.shot"), HIT = sound("reclaimer.hit"), OPEN = sound("reclaimer.open"), SHUT = sound("reclaimer.shut"),
        STUN = sound("reclaimer.stun"), OFF = sound("reclaimer.off"), ON = sound("reclaimer.on"), SPEAKS = sound("reclaimer.speaks");
    public static final SoundEvent RECLAIMER_CLICK = sound("reclaimer.click");
    public static final SoundEvent RECLAIMER_STEP = sound("reclaimer.step");
    public static final SoundEvent RECLAIMER_BREATH = sound("reclaimer.breath");
    public static final SoundEvent RECLAIMER_ROAR = sound("reclaimer.roar");
    public static final SoundEvent RECLAIMER_WHISPER = sound("reclaimer.whisper");
    public static final SoundEvent GLITCH = sound("fx.glitch");
    public static final SoundEvent HEARTBEAT = sound("ui.heartbeat");
    public static final SoundEvent TERMINAL = sound("ui.terminal");
    /** Coming out into the copy; being found out. */
    public static final SoundEvent ARRIVAL = sound("music.arrival"), FOUND = sound("music.found");
    public static final SoundEvent SHRIEK = sound("screamer.shriek");

    public static final SoundType THREAD_SOUNDS = new SoundType(0.8F, 1.0F, THREAD_SNAP, THREAD_VIBRATE, THREAD_VIBRATE, THREAD_VIBRATE, THREAD_VIBRATE);
    public static final SoundType ROT_SOUNDS = new SoundType(0.6F, 0.7F, RECLAIMER_STEP, RECLAIMER_STEP, RECLAIMER_STEP, RECLAIMER_CLICK, RECLAIMER_STEP);

    public static Block THREAD;
    public static Block WEB;
    public static Block ROT;
    public static EntityType<ReclaimerEntity> RECLAIMER;
    public static EntityType<ThreadEntity> THREAD_ENTITY;
    public static EntityType<ArtifactEntity> ARTIFACT;
    private static AttributeSupplier reclaimerAttributes;
    private static AttributeSupplier threadAttributes;
    private static AttributeSupplier artifactAttributes;

    private UnallocatedContent() {}

    public static void initialize() {
        for (SoundEvent event : new SoundEvent[] {THREAD_VIBRATE, THREAD_SNAP, SLIP, THROUGH, LAND, VANISH, DRAW, SHOT, HIT, OPEN, SHUT, STUN, OFF, ON, SPEAKS, RECLAIMER_CLICK, RECLAIMER_STEP, RECLAIMER_BREATH,
                RECLAIMER_ROAR, RECLAIMER_WHISPER, GLITCH, HEARTBEAT, TERMINAL, SHRIEK, ARRIVAL, FOUND})
            Registry.register(BuiltInRegistries.SOUND_EVENT, event.location(), event);
        THREAD = block("thread", ThreadBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noCollision().instabreak()
            .noOcclusion().sound(THREAD_SOUNDS).lightLevel(state -> 2).pushReaction(PushReaction.POPPED));
        WEB = block("web", Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).noCollision().forceSolidOn()
            .requiresCorrectToolForDrops().strength(4.0F).noOcclusion().sound(THREAD_SOUNDS).pushReaction(PushReaction.POPPED));
        ROT = block("rot", Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.6F)
            .sound(ROT_SOUNDS)); // looks rotten, never slows or traps the player (no softlocks)
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id("reclaimer"));
        RECLAIMER = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(ReclaimerEntity::new, MobCategory.MONSTER)
            .sized(1.6F, 3.1F).eyeHeight(2.2F).clientTrackingRange(10).noLootTable().build(key));
        ResourceKey<EntityType<?>> threadKey = ResourceKey.create(Registries.ENTITY_TYPE, id("thread"));
        THREAD_ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE, threadKey, EntityType.Builder.of(ThreadEntity::new, MobCategory.MISC)
            .sized(1.2F, 1.3F).eyeHeight(0.6F).clientTrackingRange(10).updateInterval(1).noLootTable().build(threadKey));
        ResourceKey<EntityType<?>> artifactKey = ResourceKey.create(Registries.ENTITY_TYPE, id("artifact"));
        ARTIFACT = Registry.register(BuiltInRegistries.ENTITY_TYPE, artifactKey, EntityType.Builder.of(ArtifactEntity::new, MobCategory.MISC)
            .sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).updateInterval(1).noLootTable().build(artifactKey));
    }

    public static AttributeSupplier artifactAttributes() {
        if (artifactAttributes == null) artifactAttributes = ArtifactEntity.createAttributes().build();
        return artifactAttributes;
    }

    public static AttributeSupplier threadAttributes() {
        if (threadAttributes == null) threadAttributes = ThreadEntity.createAttributes().build();
        return threadAttributes;
    }

    /** Read by the DefaultAttributes mixin, which vanilla consults for every living entity type. */
    public static AttributeSupplier reclaimerAttributes() {
        if (reclaimerAttributes == null) reclaimerAttributes = ReclaimerEntity.createAttributes().build();
        return reclaimerAttributes;
    }

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(NAMESPACE, path); }

    private static SoundEvent sound(String path) { return SoundEvent.createVariableRangeEvent(id(path)); }

    private static Block block(String path, java.util.function.Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(path));
        return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
    }
}
