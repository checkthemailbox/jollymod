#!/usr/bin/env python3
"""Writes the data of the mod's dimensions: types, terrain, biomes, features, loot, tags, recipes, textures, item models, names, portals and advancements.

Usage: tools/make_dimensions.py <folder with the game's own data/minecraft, unpacked from its jar>
The game's files are only read for their format and for long formulas that should stay as they are.
Run the scripts in blender/worlds first (tiles.py, relics.py --look, creatures.py --look): textures and icons come from build/blender.
"""
import copy, json, pathlib, sys
import numpy as np
from PIL import Image

VANILLA = pathlib.Path(sys.argv[1])
RES = pathlib.Path(__file__).resolve().parent.parent / 'src/main/resources'
DATA, ASSETS = RES / 'data/jollymod', RES / 'assets/jollymod'


def vanilla(path):
    return json.loads((VANILLA / (path + '.json')).read_text())


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent='\t') + '\n')


def mc(name):
    return name if ':' in name else 'minecraft:' + name


def state(name, **properties):
    return {'id': mc(name), 'properties': properties} if properties else {'id': mc(name)}


# ---------------------------------------------------------------- terrain

def op(kind, **args):
    return {'type': 'minecraft:' + kind, **args}


def add(a, b): return op('add', left=a, right=b)
def mul(a, b): return op('mul', left=a, right=b)
def slope(zero, per): return op('gradient', axis='y', from_coordinate=-64, from_value=(zero + 64) / per, to_coordinate=320, to_value=(zero - 320) / per)
def flat(noise, scale=1.0): return op('noise', noise='jollymod:' + noise, xz_scale=scale, y_scale=0.0)
def finish(density): return add(op('squeeze', input=op('interpolated', cell_size_xz=4, cell_size_y=8, input=mul(op('blend_density', input=density), 0.64))), op('beardifier'))


def block(name): return op('block', result_state=mc(name))
def when(condition, then): return op('condition', if_true=condition, then_run=then)
def seq(*rules): return op('sequence', sequence=list(rules))
TOP, UNDER = 'minecraft:on_floor', 'minecraft:under_floor'


def terrain(name, base, rule, density=None, **more):
    n = vanilla('worldgen/noise_settings/' + base)
    n['debug_functions'] = []
    n['material_rule'] = rule
    n['spawn_target'] = []
    if density is not None:
        n['noise_router'] = {k: 0.0 for k in n['noise_router']} | {'final_density': finish(density)}
        n.pop('aquifers', None)
    n.update(more)
    write(DATA / f'worldgen/noise_settings/{name}.json', n)


for name, octave, count in (('hills', -8, 4), ('bumps', -5, 3)):
    write(DATA / f'worldgen/noise/{name}.json', {'base_amplitude': 1.0, 'base_octave': octave, 'octave_count': count})

# ---------------------------------------------------------------- features

ART = pathlib.Path(__file__).resolve().parent.parent / 'build/blender'
WORLDS = ['frostgrave', 'bloodmire', 'hollow_woods', 'crystal_depths', 'ashen_void']
RELICS = json.loads((ASSETS / 'relics/relics.json').read_text())
ORES = ['iron', 'gold', 'diamond', 'soul']


def place(name, configured, placement):
    write(DATA / f'worldgen/feature/{name}.json', configured)
    write(DATA / f'worldgen/placed_feature/{name}.json', {'feature': 'jollymod:' + name, 'placement': placement + [op('biome')]})
    return 'jollymod:' + name


def count(n): return op('count', count=n)
def rarely(n): return op('rarity_filter', chance=n)
SQUARE, GROUND = op('in_square'), op('heightmap', heightmap='MOTION_BLOCKING')
ON_LAND = op('surface_water_depth_filter', max_water_depth=0)
def between(low, high): return op('height_range', height=op('uniform', min_inclusive={'absolute': low}, max_inclusive={'absolute': high}))
def layers(n): return op('count_on_every_layer', count=n)
def scattered(n): return [count(n), SQUARE, ON_LAND, GROUND]  # so many in each chunk
def seldom(n): return [rarely(n), SQUARE, ON_LAND, GROUND]  # one in so many chunks
def together(every, n): return [rarely(every), count(n), SQUARE, ON_LAND, GROUND]  # many in a chunk, in few chunks


def relics(name, placement, **weights):
    """Trees, ruins or plants from blender/worlds/relics.py, some more often than others."""
    return place(name, {'type': 'jollymod:relic', 'relics': ['jollymod:' + r for r, w in weights.items() for _ in range(w)]}, placement)


def ores(world, low, high, many=1.0):
    return [place(f'{world}_{kind}', op('ore', size=size, discard_chance_on_air_exposure=0.0, targets=[{'state': {'id': f'jollymod:{world}_ore', 'properties': {'ore': kind}},
        'target': {'predicate_type': 'minecraft:block_match', 'block': f'jollymod:{world}_rock'}}]), [count(round(n * many)), SQUARE, between(low, low + round((high - low) * top))])
        for kind, size, n, top in (('iron', 9, 18, 1.0), ('gold', 8, 8, 0.6), ('diamond', 6, 6, 0.4), ('soul', 8, 10, 1.0))]


# ---------------------------------------------------------------- biomes, dimension types, dimensions

def spawns(*entries):
    return [{'type': 'jollymod:' + t, 'weight': w, 'count': op('uniform', min_inclusive=a, max_inclusive=b) if a != b else a} for t, w, a, b in entries]


def dimension(name, monsters, creatures, features, water, carvers=(), kind='the_end', particle=None, sounds=None, music=None, **attributes):
    look = {'minecraft:gameplay/natural_mob_spawns': {'argument': {'spawn_costs': {}, 'spawns_by_category': {'monster': spawns(*monsters), 'creature': spawns(*creatures)}}, 'modifier': 'overlay'}}
    if particle:
        look['minecraft:visual/ambient_particles'] = {'argument': [{'particle': {'type': f'jollymod:{name}_mote'}, 'probability': particle}], 'modifier': 'append'}
    write(DATA / f'worldgen/biome/{name}.json', {'attributes': look, 'carvers': [mc(c) for c in carvers], 'downfall': 0.0, 'effects': {'water_color': water}, 'features': features, 'has_precipitation': False, 'temperature': 0.5})
    t = vanilla('dimension_type/' + kind)
    t |= {'has_ender_dragon_fight': False, 'coordinate_scale': 1.0}
    a = t['attributes']
    for rule, value in vanilla('dimension_type/overworld')['attributes'].items():
        if rule.endswith('bed_rule'):
            a[rule] = value
    a['minecraft:gameplay/nether_portal_spawns_piglin'] = False
    a['minecraft:gameplay/sky_light_level'] = 4.0  # never day: monsters come out at any time
    biome = vanilla('worldgen/biome/' + sounds)['attributes']
    a['minecraft:audio/ambient_sounds'] = biome['minecraft:audio/ambient_sounds']
    a['minecraft:audio/background_music'] = {'default': {'max_delay': 12000, 'min_delay': 3000, 'sound': 'minecraft:' + music}}
    for key, value in attributes.pop('attributes').items():
        a['minecraft:' + key] = value
    t |= attributes
    write(DATA / f'dimension_type/{name}.json', t)
    write(DATA / f'dimension/{name}.json', {'type': 'jollymod:' + name, 'generator': {'type': 'minecraft:noise', 'settings': 'jollymod:' + name, 'biome_source': {'type': 'minecraft:fixed', 'biome': 'jollymod:' + name}}})


def land(name, surface=False):
    """Ground on whatever is flat, rock everywhere else."""
    ground, rock = 'jollymod:' + name + '_ground', 'jollymod:' + name + '_rock'
    top = seq(when(TOP, seq(when(op('steep'), block(rock)), block(ground))), when(UNDER, seq(when(op('steep'), block(rock)), block(ground))))
    return when(op('above_preliminary_surface'), top) if surface else top


BEDROCK = 'minecraft:bedrock_floor'
CAVES = ['cave', 'cave_extra_underground', 'canyon']
WIDE = {'height': 384, 'logical_height': 384, 'min_y': -64, 'monster_spawn_block_light_limit': 7}


def air(fog, ambient, sky, far, near=0.0, **more):
    """Colours of the fog, of what no light reaches and of the sky's light; and how far you see."""
    return {'visual/fog_color': fog, 'visual/sky_color': fog, 'visual/ambient_light_color': ambient, 'visual/sky_light_color': sky, 'visual/sky_light_factor': 1.0,
            'visual/fog_start_distance': near, 'visual/fog_end_distance': float(far)} | more


# Frostgrave: a graveyard among the highest mountains the game can make, under a pale moon
terrain('frostgrave', 'amplified', seq(BEDROCK, land('frostgrave', True)), default_block='jollymod:frostgrave_rock')
dimension('frostgrave', [('hollow_knight', 100, 1, 2), ('frost_wolf', 80, 2, 4), ('frozen_king', 2, 1, 1)], [('snow_elk', 10, 2, 4)],
    [[], [], [], [], [relics('frost_ruins', seldom(14), frost_ruin=1), relics('ice_spike_field', seldom(5), ice_spikes=1)], [], ores('frostgrave', -60, 180, 1.6), [], [],
     [relics('frost_pines', scattered(1), frozen_pine=3, tall_frozen_pine=2, frozen_oak=2), relics('graveyard', together(5, 14), gravestone=4, grave_cross=3, sword_grave=1), relics('lone_graves', seldom(3), gravestone=2, grave_cross=2, sword_grave=2),
      relics('frost_grass', scattered(5), frozen_grass=1), relics('frost_bonfires', seldom(40), bonfire=1), relics('frost_coffins', seldom(30), coffin=1)], []],
    '#2b4457', CAVES, particle=0.02, sounds='soul_sand_valley', music='music.nether.soul_sand_valley', attributes=air('#6b7782', '#2a3138', '#aebfd0', 190), **WIDE)

# Bloodmire: low flesh hills between pools of blood, under a red eclipse
terrain('bloodmire', 'overworld', seq(BEDROCK, land('bloodmire')), add(slope(65, 34), add(mul(flat('hills', 1.5), 0.6), mul(flat('bumps'), 0.12))), default_block='jollymod:bloodmire_rock')
dimension('bloodmire', [('flayed_one', 100, 1, 3), ('flesh_crawler', 90, 1, 3), ('great_maw', 2, 1, 1)], [('bone_hog', 10, 2, 4)],
    [[], [], [], [], [relics('giant_bones', seldom(5), great_ribs=3, great_skull=2)], [], ores('bloodmire', -60, 70), [], [],
     [relics('flesh_trees', [rarely(2), SQUARE, ON_LAND, GROUND], tendon_tree=1, flayed_tree=1), relics('teeth_patch', scattered(1), teeth=1), relics('vein_patch', scattered(5), veins=1),
      relics('blood_bonfires', seldom(40), bonfire=1), relics('blood_coffins', seldom(30), coffin=1)], []],
    '#5c0606', CAVES, particle=0.02, sounds='crimson_forest', music='music.nether.crimson_forest', attributes=air('#47140f', '#3a1512', '#c8735a', 150), **WIDE)

# Hollow Woods: a dead forest on broken, overhanging land
terrain('hollow_woods', 'overworld', seq(BEDROCK, land('hollow_woods')), add(slope(84, 44), add(mul(flat('hills'), 0.25), mul('minecraft:overworld/base_3d_noise', 0.9))), default_block='jollymod:hollow_woods_rock')
dimension('hollow_woods', [('bark_walker', 80, 1, 2), ('thorn_stalker', 90, 1, 3), ('elder_root', 2, 1, 1)], [('lantern_deer', 10, 2, 4)],
    [[], [], [], [], [relics('woods_ruins', seldom(12), woods_ruin=1), relics('boulders', seldom(2), mossy_boulder=1)], [], ores('hollow_woods', -60, 110, 1.3), [], [],
     [relics('dead_trees', scattered(1), hollow_oak=3, crooked_oak=3, gaunt_tree=2), relics('woods_lights', seldom(4), gallows_lantern=2, praying_statue=1), relics('woods_plants', scattered(7), dead_grass=4, ghost_mushrooms=1),
      relics('woods_graves', together(12, 10), gravestone=2, grave_cross=3, candles=1), relics('woods_bonfires', seldom(40), bonfire=1), relics('woods_coffins', seldom(30), coffin=1)], []],
    '#26301c', CAVES[:2], particle=0.01, sounds='warped_forest', music='music.overworld.deep_dark', attributes=air('#39402f', '#33392b', '#a3ab84', 130), **WIDE)

# Crystal Depths: one endless cave, lit by what grows in it
terrain('crystal_depths', 'nether', seq(BEDROCK, 'minecraft:bedrock_roof', land('crystal_depths')), default_block='jollymod:crystal_depths_rock', default_fluid='minecraft:water')
dimension('crystal_depths', [('crystal_golem', 70, 1, 2), ('crystal_spider', 100, 1, 3), ('crystal_titan', 2, 1, 1)], [('glow_beetle', 10, 2, 4)],
    [[], [], [], [], [relics('crystal_spires', [rarely(2), layers(1)], crystal_spire=2, crystal_tree=1), relics('crystal_clusters', [layers(1)], crystal_cluster=3, stalagmite=3)], [], ores('crystal_depths', 5, 122, 2.0), [], [],
     [relics('crystal_plants', [layers(5)], crystal_sprouts=1), relics('crystal_bonfires', [rarely(30), layers(1)], bonfire=1), relics('crystal_coffins', [rarely(24), layers(1)], coffin=1)], []],
    '#3a1f7a', kind='the_nether', particle=0.0008, sounds='soul_sand_valley', music='music.overworld.dripstone_caves', has_skylight=False, skybox='none', infiniburn='#minecraft:infiniburn_overworld', ambient_light=0.18, monster_spawn_block_light_limit=15,
    attributes=air('#1b1130', '#9386c4', '#7a7aff', 130) | {'gameplay/water_evaporates': False, 'gameplay/fast_lava': False, 'gameplay/snow_golem_melts': False, 'gameplay/respawn_anchor_works': False, 'visual/sky_light_factor': 0.0})

# Ashen Void: islands of ash inside the End, with what is left of a kingdom
terrain('ashen_void', 'floating_islands', land('ashen_void'), default_block='jollymod:ashen_void_rock', default_fluid='minecraft:air', sea_level=-64)
dimension('ashen_void', [('ash_knight', 90, 1, 2), ('ash_wraith', 80, 1, 2), ('lord_of_ash', 2, 1, 1)], [('cinder_ram', 10, 1, 3)],
    [[], [], [], [], [relics('ash_ruins', seldom(7), ash_ruin=2, great_sword=1), relics('pillars', together(5, 5), broken_pillar=2, pillar=1)], [], ores('ashen_void', 0, 200, 1.6), [], [],
     [relics('burnt_trees', seldom(2), burnt_tree=1), relics('ash_plants', scattered(5), ash_grass=4, ember_shrub=1), relics('ash_graves', together(8, 8), sword_grave=3, candles=2, gravestone=2),
      relics('ash_bonfires', seldom(26), bonfire=1), relics('ash_coffins', seldom(16), coffin=1)], []],
    '#20150f', particle=0.03, sounds='basalt_deltas', music='music.nether.basalt_deltas', monster_spawn_block_light_limit=7, attributes=air('#54443a', '#2e2723', '#d79a6a', 170))

# ---------------------------------------------------------------- tags and recipes

def tag(path, *values):
    write(RES / f'data/minecraft/tags/{path}.json', {'values': ['jollymod:' + v for v in values]})


of = lambda kind: [f'{w}_{kind}' for w in WORLDS]
built = {kind: [n for n, r in RELICS.items() if r['kind'] == kind] for kind in ('wood', 'stone', 'plant', 'bonfire', 'coffin')}
tag('block/animals_spawnable_on', *of('ground'), *of('rock'))
tag('block/portals', *(w + '_portal' for w in WORLDS))
for path in ('blocks_motion', 'blocks_motion_no_leaves'):  # trees and monsters stand on it, water does not run through it
    tag('block/' + path, *of('ground'), *of('rock'), *of('ore'), *of('wood'))
tag('block/blocks_fluid_flow', *RELICS)
tag('block/mineable/shovel', *of('ground'))
tag('block/mineable/pickaxe', *of('rock'), *of('ore'), *built['stone'], *built['bonfire'], *built['coffin'])
tag('block/mineable/axe', *of('wood'), *built['wood'])
tag('block/needs_iron_tool', *of('ore'))
for kind in ('block', 'item'):
    tag(kind + '/logs_that_burn', *of('wood'))
tag('item/stone_tool_materials', *of('rock'))
tag('item/stone_crafting_materials', *of('rock'))
for world, planks in zip(WORLDS, ('spruce', 'crimson', 'dark_oak', 'warped', 'pale_oak')):
    write(DATA / f'recipe/{world}_planks.json', {'type': 'minecraft:crafting_shapeless', 'category': 'building', 'group': 'planks', 'ingredients': [f'jollymod:{world}_wood'], 'result': {'id': f'minecraft:{planks}_planks', 'count': 4}})
write(DATA / 'recipe/bonfire.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': [' S ', 'BCB', 'RRR'], 'key': {'S': 'minecraft:iron_sword', 'B': 'minecraft:bone', 'C': '#minecraft:coals', 'R': '#minecraft:stone_crafting_materials'}, 'result': {'id': 'jollymod:bonfire', 'count': 1}})
write(DATA / 'advancement/recipes/misc/bonfire.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_bone': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'minecraft:bone'}]}},
    'has_the_recipe': {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipes': 'jollymod:bonfire'}}}, 'requirements': [['has_the_recipe', 'has_bone']], 'rewards': {'recipes': ['jollymod:bonfire']}})

# ---------------------------------------------------------------- loot

def drop(item, low=1, high=1, chance=None, looting=False, weight=None, fortune=False, enchant=None):
    e = {'type': 'minecraft:item', 'name': mc(item)}
    how = []
    if (low, high) != (1, 1):
        how.append({'type': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': low, 'max': high}})
    if looting:
        how.append({'type': 'minecraft:enchanted_count_increase', 'count': {'type': 'minecraft:uniform', 'min': 0.0, 'max': 1.0}, 'enchantment': 'minecraft:looting'})
    if fortune:
        how.append({'type': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune', 'formula': 'minecraft:ore_drops'})
    if enchant:
        how.append({'type': 'minecraft:enchant_with_levels', 'levels': enchant, 'options': '#minecraft:on_random_loot'})
    if how:
        e['modifier'] = how
    if weight:
        e['weight'] = weight
    pool = {'rolls': 1, 'entries': [e]}
    if chance:
        pool['condition'] = {'type': 'minecraft:random_chance', 'chance': chance}
    return pool


def loot(path, kind, *pools):
    write(DATA / f'loot_table/{path}.json', {'type': 'minecraft:' + kind, 'random_sequence': 'jollymod:' + path, 'pools': list(pools)})


for world in WORLDS:
    for kind in ('ground', 'rock', 'wood'):
        loot(f'blocks/{world}_{kind}', 'block', drop(f'jollymod:{world}_{kind}'))
    pools = []
    for kind, (item, low, high) in {'iron': ('raw_iron', 1, 2), 'gold': ('raw_gold', 1, 2), 'diamond': ('diamond', 1, 1), 'soul': ('experience_bottle', 1, 3)}.items():
        pool = drop(item, low, high, fortune=True)
        pool['condition'] = {'type': 'minecraft:match_block', 'blocks': f'jollymod:{world}_ore', 'state': {'ore': kind}}
        pools.append(pool)
    loot(f'blocks/{world}_ore', 'block', *pools)
OWN = {'bonfire': drop('jollymod:bonfire', chance=0.5), 'great_ribs': drop('bone_block', chance=0.3), 'great_skull': drop('bone_block', chance=0.3), 'teeth': drop('bone', 1, 3), 'veins': drop('rotten_flesh', chance=0.3),
       'ghost_mushrooms': drop('brown_mushroom'), 'candles': drop('candle', 1, 4), 'crystal_sprouts': drop('amethyst_shard', 1, 2), 'crystal_cluster': drop('amethyst_shard', 1, 3), 'crystal_spire': drop('amethyst_shard', chance=0.6),
       'ice_spikes': drop('packed_ice', chance=0.5), 'great_sword': drop('iron_nugget', 1, 5, 0.5), 'sword_grave': drop('iron_nugget', 2, 6), 'ember_shrub': drop('blaze_powder', chance=0.35), 'frozen_grass': drop('stick', chance=0.2), 'dead_grass': drop('stick', chance=0.2), 'ash_grass': drop('stick', chance=0.2)}
for name, relic in RELICS.items():  # a tree has some 200 pieces, so few of them drop something
    loot(f'blocks/{name}', 'block', OWN.get(name) or drop(f"jollymod:{relic['dimension']}_{'wood' if relic['kind'] == 'wood' else 'rock'}", chance=0.25))

loot('chests/coffin', 'chest', {'rolls': {'type': 'minecraft:uniform', 'min': 3, 'max': 5}, 'entries': [drop(i, a, b, weight=w, enchant=e)['entries'][0] for i, a, b, w, e in (
        ('bone', 2, 6, 20, None), ('iron_ingot', 2, 6, 14, None), ('gold_ingot', 2, 5, 12, None), ('experience_bottle', 2, 6, 10, None), ('ender_pearl', 1, 3, 8, None), ('golden_apple', 1, 1, 5, None), ('diamond', 1, 3, 5, None),
        ('book', 1, 1, 8, 30), ('iron_sword', 1, 1, 5, 25), ('diamond_sword', 1, 1, 2, 25), ('diamond_chestplate', 1, 1, 1, 25), ('name_tag', 1, 1, 4, None), ('totem_of_undying', 1, 1, 1, None))]})

BOSS = [drop('diamond', 4, 8), drop('netherite_scrap', 1, 3), drop('enchanted_golden_apple', chance=0.5), drop('experience_bottle', 8, 16)]
MOBS = {
    'hollow_knight': ('Hollow Knight', [drop('iron_ingot', 0, 2, looting=True), drop('bone', 0, 2, looting=True)]), 'frost_wolf': ('Frost Wolf', [drop('bone', 0, 2, looting=True), drop('leather', chance=0.4)]),
    'snow_elk': ('Snow Elk', [drop('mutton', 1, 3, looting=True), drop('leather', 0, 2, looting=True)]), 'frozen_king': ('The Frozen King', BOSS + [drop('diamond_sword', enchant=40)]),
    'flayed_one': ('Flayed One', [drop('rotten_flesh', 1, 3, looting=True), drop('iron_nugget', 0, 4, looting=True)]), 'flesh_crawler': ('Flesh Crawler', [drop('rotten_flesh', 0, 2, looting=True), drop('spider_eye', chance=0.4)]),
    'bone_hog': ('Bone Hog', [drop('porkchop', 1, 3, looting=True), drop('bone', 0, 2, looting=True)]), 'great_maw': ('The Great Maw', BOSS + [drop('netherite_upgrade_smithing_template')]),
    'bark_walker': ('Bark Walker', [drop('jollymod:hollow_woods_wood', 1, 4, looting=True), drop('apple', chance=0.3)]), 'thorn_stalker': ('Thorn Stalker', [drop('string', 0, 3, looting=True), drop('bone', chance=0.5)]),
    'lantern_deer': ('Lantern Deer', [drop('mutton', 1, 2, looting=True), drop('glowstone_dust', 0, 3, looting=True)]), 'elder_root': ('The Elder Root', BOSS + [drop('totem_of_undying')]),
    'crystal_golem': ('Crystal Golem', [drop('amethyst_shard', 2, 5, looting=True), drop('iron_ingot', 0, 2, looting=True)]), 'crystal_spider': ('Crystal Spider', [drop('string', 0, 2, looting=True), drop('amethyst_shard', 0, 2, looting=True)]),
    'glow_beetle': ('Glow Beetle', [drop('glow_ink_sac', 0, 2, looting=True)]), 'crystal_titan': ('The Crystal Titan', BOSS + [drop('diamond_chestplate', enchant=40)]),
    'ash_knight': ('Ash Knight', [drop('gold_ingot', 0, 2, looting=True), drop('coal', 0, 3, looting=True)]), 'ash_wraith': ('Ash Wraith', [drop('ender_pearl', chance=0.4), drop('blaze_powder', 0, 2, looting=True)]),
    'cinder_ram': ('Cinder Ram', [drop('mutton', 1, 3, looting=True), drop('blaze_powder', chance=0.3)]), 'lord_of_ash': ('The Lord of Ash', BOSS + [drop('nether_star'), drop('netherite_ingot', chance=0.5)])}
for name, (title, pools) in MOBS.items():
    loot('entities/' + name, 'entity', *pools)

# ---------------------------------------------------------------- textures, item models and names

def picture(name):
    return Image.open(ART / (name + '.png'))


def shadowed(rock, ore):
    """Ore in rock, with a dark edge so that it lies in it and not on it."""
    from PIL import ImageChops, ImageFilter
    dark = ore.getchannel('A').filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(2)).point(lambda a: int(a * 0.7))
    out = Image.composite(Image.new('RGB', rock.size, (8, 8, 10)), rock.convert('RGB'), ImageChops.offset(dark, 1, 2))
    return Image.composite(ore.convert('RGB'), out, ore.getchannel('A'))


def icon(name, image):
    """An item that shows a picture of the model."""
    box = image.getbbox()
    side = max(box[2] - box[0], box[3] - box[1]) + 4
    cut = Image.new('RGBA', (side, side))
    cut.paste(image.crop(box), ((side - box[2] + box[0]) // 2, (side - box[3] + box[1]) // 2))
    (ASSETS / 'textures/item').mkdir(exist_ok=True)
    cut.resize((64, 64), Image.LANCZOS).save(ASSETS / f'textures/item/{name}.png', optimize=True)
    write(ASSETS / f'models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jollymod:item/' + name}})
    write(ASSETS / f'items/{name}.json', {'model': {'type': 'minecraft:model', 'model': 'jollymod:item/' + name}})


def cube(name, texture, state=False):
    write(ASSETS / f'models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'jollymod:block/' + texture}})
    write(ASSETS / f'items/{name}.json', {'model': {'type': 'minecraft:model', 'model': 'jollymod:block/' + name}})
    if state:
        write(ASSETS / f'blockstates/{name}.json', {'variants': {'': {'model': 'jollymod:block/' + name}}})


for tile in [f'{w}_{k}' for w in WORLDS for k in ('ground', 'rock', 'wood')] + ['ruin', 'bone', 'iron', 'crystal']:
    picture('tile_' + tile).convert('RGB').save(ASSETS / f'textures/block/{tile}.png', optimize=True)
for world in WORLDS:
    for ore in ORES:
        shadowed(picture(f'tile_{world}_rock'), picture('tile_ore_' + ore).convert('RGBA')).save(ASSETS / f'textures/block/{world}_ore_{ore}.png', optimize=True)
    for kind in ('ground', 'rock', 'wood'):
        cube(f'{world}_{kind}', f'{world}_{kind}', kind == 'wood')
    cube(world + '_ore', world + '_ore_diamond')
for name in RELICS:
    icon(name, picture('relic_' + name))
for name in MOBS:
    icon(name + '_spawn_egg', picture('creature_' + name))
for skin, tile in {'flesh': 'bloodmire_ground', 'bark': 'hollow_woods_wood', 'rock': 'crystal_depths_rock', 'iron': 'iron', 'fur': 'ashen_void_ground'}.items():  # only light and dark: the colours are in the meshes
    grey = np.asarray(picture('tile_' + tile).convert('L'), float)
    grey = np.clip(205 + (grey - grey.mean()) / grey.std() * 24, 90, 255).astype(np.uint8)
    Image.fromarray(grey).convert('RGB').save(ASSETS / f'textures/entity/skin_{skin}.png', optimize=True)
y, x = np.mgrid[-1:1:32j, -1:1:32j]
for i, stretch in enumerate((1.0, 1.5)):  # what drifts through the air: soft specks
    soft = np.clip(1.15 - np.hypot(x * stretch + y * (stretch - 1) * 0.6, y), 0, 1) ** 2
    (ASSETS / 'textures/particle').mkdir(exist_ok=True)
    Image.fromarray(np.dstack([np.full((32, 32, 3), 255), np.clip(soft * 255, 0, 255)]).astype(np.uint8)).save(ASSETS / f'textures/particle/mote_{i}.png')
for world in WORLDS:
    write(ASSETS / f'particles/{world}_mote.json', {'textures': ['jollymod:mote_0', 'jollymod:mote_1']})
Image.new('RGB', (4, 4), 'white').save(ASSETS / 'textures/entity/white.png')
for sky in (ASSETS / 'textures/environment').glob('*.png'):
    sky.with_suffix('.png.mcmeta').write_text('{"texture": {"blur": true}}\n')

TITLES = {'frostgrave': 'Frostgrave', 'bloodmire': 'Bloodmire', 'hollow_woods': 'Hollow Woods', 'crystal_depths': 'Crystal Depths', 'ashen_void': 'Ashen Void'}
LANG = ASSETS / 'lang/en_us.json'
names = json.loads(LANG.read_text())
for world, title in TITLES.items():
    for kind in ('ground', 'rock', 'ore', 'wood', 'portal'):
        names[f'block.jollymod.{world}_{kind}'] = f'{title} {kind.title()}'
for name in RELICS:
    names['block.jollymod.' + name] = name.replace('_', ' ').title()
for name, (title, _) in MOBS.items():
    names['entity.jollymod.' + name] = title
    names[f'item.jollymod.{name}_spawn_egg'] = title.removeprefix('The ') + ' Spawn Egg'
names |= {'itemGroup.jollymod.dimensions': 'Jolly Dimensions', 'message.jollymod.bonfire_lit': 'BONFIRE LIT', 'message.jollymod.bonfire_rest': 'RESTED'}
LANG.write_text(json.dumps(names, indent=2, ensure_ascii=False))

# ---------------------------------------------------------------- portal blocks

PORTALS = {'frostgrave': (170, 205, 235), 'bloodmire': (190, 20, 14), 'hollow_woods': (120, 150, 60), 'crystal_depths': (150, 95, 255), 'ashen_void': (255, 120, 35)}
for index, (name, colour) in enumerate(PORTALS.items()):
    frames, size = 32, 64
    sheet = np.zeros((size * frames, size, 4), np.uint8)
    y, x = np.mgrid[0:size, 0:size] / size * 2 * np.pi
    for f in range(frames):  # waves that meet their own start in both directions and in time
        t = 2 * np.pi * f / frames
        wave = np.sin(x + 2 * np.sin(y + t)) + np.sin(2 * y - t + np.sin(x * 2 + t + index)) + 0.6 * np.sin(x * 3 + y * 2 + 2 * t)
        light = np.clip((wave + 2.6) / 5.2, 0, 1) ** 1.6 * 1.25 + np.clip(1 - np.abs(wave) * 5, 0, 1) * 0.25  # mist with bright threads
        for c in range(3):
            sheet[f * size:(f + 1) * size, :, c] = np.clip(colour[c] * (0.45 + 0.75 * light), 0, 255)
        sheet[f * size:(f + 1) * size, :, 3] = np.clip(165 + 70 * light, 0, 255)
    texture = ASSETS / f'textures/block/{name}_portal.png'
    Image.fromarray(sheet, 'RGBA').save(texture, optimize=True)
    texture.with_suffix('.png.mcmeta').write_text('{"animation": {"frametime": 2}}\n')
    for side in ('ns', 'ew'):
        write(ASSETS / f'models/block/{name}_portal_{side}.json', {'parent': f'minecraft:block/nether_portal_{side}', 'textures': {'particle': f'jollymod:block/{name}_portal', 'portal': f'jollymod:block/{name}_portal'}})
    write(ASSETS / f'blockstates/{name}_portal.json', {'variants': {f'axis={a}': {'model': f'jollymod:block/{name}_portal_{m}'} for a, m in (('x', 'ns'), ('z', 'ew'))}})

# ---------------------------------------------------------------- advancements, which also tell how to get there

FRAMES = {'frostgrave': ('snow_block', 'Light a portal frame of snow blocks with flint and steel'), 'bloodmire': ('bone_block', 'Light a portal frame of bone blocks with flint and steel'),
    'hollow_woods': ('moss_block', 'Light a portal frame of moss blocks with flint and steel'), 'crystal_depths': ('amethyst_block', 'Light a portal frame of blocks of amethyst with flint and steel'),
    'ashen_void': ('purpur_block', 'In the End, light a portal frame of purpur blocks with flint and steel')}
BOSSES = {'frostgrave': 'frozen_king', 'bloodmire': 'great_maw', 'hollow_woods': 'elder_root', 'crystal_depths': 'crystal_titan', 'ashen_void': 'lord_of_ash'}
ADVANCEMENTS = DATA / 'advancement/dimensions'
write(ADVANCEMENTS / 'root.json', {'criteria': {'start': {'trigger': 'minecraft:tick'}}, 'display': {'announce_to_chat': False, 'show_toast': False, 'background': 'jollymod:block/ashen_void_rock', 'icon': {'id': 'jollymod:bonfire'},
    'title': 'Jolly Dimensions', 'description': 'Five dark worlds, each behind a portal of its own block'}})
for name, (frame, how) in FRAMES.items():
    write(ADVANCEMENTS / f'{name}.json', {'parent': 'jollymod:dimensions/root', 'criteria': {'entered': {'trigger': 'minecraft:changed_dimension', 'conditions': {'to': 'jollymod:' + name}}},
        'display': {'icon': {'id': 'minecraft:' + frame}, 'title': TITLES[name], 'description': how}})
    boss = BOSSES[name]
    write(ADVANCEMENTS / f'{boss}.json', {'parent': 'jollymod:dimensions/' + name, 'criteria': {'killed': {'trigger': 'minecraft:player_killed_entity', 'conditions': {'entity': {'type': 'minecraft:entity_properties', 'entity': 'this', 'predicate': {'minecraft:entity_type': 'jollymod:' + boss}}}}},
        'display': {'icon': {'id': f'jollymod:{boss}_spawn_egg'}, 'title': MOBS[boss][0], 'description': 'Defeat the boss of ' + TITLES[name], 'frame': 'challenge'}, 'rewards': {'experience': 500}})
write(ADVANCEMENTS / 'all.json', {'parent': 'jollymod:dimensions/root', 'criteria': {n: {'trigger': 'minecraft:changed_dimension', 'conditions': {'to': 'jollymod:' + n}} for n in TITLES},
    'display': {'icon': {'id': 'minecraft:ender_eye'}, 'title': 'Been Everywhere', 'description': 'Visit all five Jolly dimensions', 'frame': 'challenge'}, 'rewards': {'experience': 1000}})
