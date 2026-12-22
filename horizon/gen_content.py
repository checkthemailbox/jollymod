#!/usr/bin/env python3
"""Writes the Horizon declarations (content/jollymod/horizon/...) and the block states the Fabric version builds in code
(content-assets/), from the Fabric version's own files. Run it again after adding a block or item to the Fabric version."""
import json, os, re, struct, shutil

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources')
OUT = os.path.join(HERE, 'content', 'jollymod', 'horizon')
ASSETS = os.path.join(HERE, 'content-assets', 'jollymod')
DIMS = ['frostgrave', 'bloodmire', 'hollow_woods', 'crystal_depths', 'ashen_void']
GROUND_SOUND = {'frostgrave': 'minecraft:snow_block', 'bloodmire': 'minecraft:honey_block', 'hollow_woods': 'minecraft:rooted_dirt',
                'crystal_depths': 'minecraft:amethyst_block', 'ashen_void': 'minecraft:soul_sand'}
RELICS = {  # dimension -> kind -> names (Worlds.java)
    'frostgrave': {'wood': ['frozen_pine', 'tall_frozen_pine', 'frozen_oak'], 'stone': ['gravestone', 'grave_cross', 'sword_grave', 'ice_spikes', 'frost_ruin'], 'plant': ['frozen_grass']},
    'bloodmire': {'wood': ['tendon_tree', 'flayed_tree'], 'stone': ['great_ribs', 'great_skull', 'teeth'], 'plant': ['veins']},
    'hollow_woods': {'wood': ['hollow_oak', 'crooked_oak', 'gaunt_tree', 'gallows_lantern'], 'stone': ['praying_statue', 'mossy_boulder', 'woods_ruin'], 'plant': ['dead_grass', 'ghost_mushrooms']},
    'crystal_depths': {'wood': ['crystal_tree'], 'stone': ['crystal_spire', 'crystal_cluster', 'stalagmite'], 'plant': ['crystal_sprouts']},
    'ashen_void': {'wood': ['burnt_tree'], 'stone': ['broken_pillar', 'pillar', 'ash_ruin', 'great_sword', 'bonfire', 'coffin', 'open_coffin'], 'plant': ['ember_shrub', 'ash_grass', 'candles']},
}
CARS = {'civic_type_r': None, 'trans_am': None, 'cybertruck': None, 'mustang': None, 'gr_supra': None, 'maybach': None, 'revuelto': 'rare', 'jesko': 'epic'}
TREATS = {  # name: (nutrition, drink, effect, seconds, amplifier)
    'gingerbread_cookie': (4, False, 'regeneration', 3, 0), 'candy_cane': (2, False, 'speed', 15, 0), 'hot_cocoa': (5, True, 'regeneration', 5, 0),
    'peppermint': (2, False, 'haste', 20, 0), 'gumdrop': (2, False, 'jump_boost', 20, 1), 'golden_walnut': (4, False, 'absorption', 60, 0),
    'hot_coffee': (3, True, 'haste', 60, 0), 'star_cookie': (4, False, 'night_vision', 60, 0)}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(data, f, indent=1)
        f.write('\n')


def block(name, data):
    write(os.path.join(OUT, 'block', name + '.json'), data)


def item(name, data):
    write(os.path.join(OUT, 'item', name + '.json'), data)


def blockstate(name, variants):
    write(os.path.join(ASSETS, 'blockstates', name + '.json'), {'variants': variants})


def relic_pieces(name):
    with open(os.path.join(RES, 'assets', 'jollymod', 'relics', name + '.bin'), 'rb') as f:
        magic, n = struct.unpack('<II', f.read(8))
    assert magic == 0x4C45524A, name
    return n


def relic_shapes(name, kind):
    """The brightest piece's light (shortcut: Horizon gives a block one light, so all its pieces shine alike), and what
    stops you, for each piece and direction, as Relic.load of the Fabric version reads it."""
    b = open(os.path.join(RES, 'assets', 'jollymod', 'relics', name + '.bin'), 'rb').read()
    at, light, values = 8, 0, {}
    for i in range(relic_pieces(name)):
        _, _, _, glow, x0, y0, z0, x1, y1, z1 = struct.unpack('<10b', b[at:at + 10])
        light = max(light, glow)
        for facing in ('north', 'east', 'south', 'west'):
            values[f'{facing},{i}'] = [[v / 16 for v in (x0, y0, z0, x1, y1, z1)]] if x1 > x0 else []
            x0, z0, x1, z1 = 16 - z1, x0, 16 - z0, x1
        at += 14 + struct.unpack('<i', b[at + 10:at + 14])[0] * 106
    solid = {'properties': ['facing', 'part'], 'values': values, 'default': []}
    outline = solid | {'values': {k: v or [[0.125, 0, 0.125, 0.875, 0.75, 0.875]] for k, v in values.items()}}
    return light, {'shapes': outline, 'collision_shapes': {'default': []} if kind == 'plant' else solid}


def facing_part(name, pieces):
    return {'facing': {'type': 'enum', 'values': ['north', 'south', 'west', 'east']},
            'part': {'type': 'enum', 'values': [str(i) for i in range(max(2, pieces))]}}


# Horizon lets a mod copy only a few vanilla mobs (zombie, skeleton, drowned, villager, wandering trader, wolf, cat,
# parrot): tame helpers copy the wolf, other peaceful mobs the wandering trader, hostile ones the zombie.
# name: (template, width, height, health, speed, damage, sounds, spawn)
V = 'minecraft:entity.'
def own(name): return [f'jollymod:{name}.{s}' for s in ('ambient', 'hurt', 'death')]
def van(mob, a='ambient', h='hurt', d='death'): return [V + mob + '.' + a, V + mob + '.' + h, V + mob + '.' + d]
LAND = '#jollymod:has_sheep_or_pigs'
MOBS = {
    'duck': ('minecraft:wandering_trader', 0.5, 0.75, 6, 0.25, 0, own('duck'), None),
    'elf': ('minecraft:wandering_trader', 0.5, 1.35, 16, 0.32, 0, own('elf'), None),
    'penguin': ('minecraft:wandering_trader', 0.6, 1.3, 8, 0.2, 0, own('penguin'), ('creature', LAND, 8, 2, 5)),
    'reindeer': ('minecraft:wandering_trader', 0.9, 1.8, 20, 0.25, 0, own('reindeer'), ('creature', LAND, 8, 2, 4)),
    'christmas_hedgehog': ('minecraft:wandering_trader', 0.6, 0.7, 6, 0.22, 0, own('christmas_hedgehog'), ('creature', LAND, 8, 1, 3)),
    'candy_cane_walrus': ('minecraft:wandering_trader', 0.95, 1.0, 24, 0.16, 0, own('candy_cane_walrus'), ('creature', LAND, 5, 1, 2)),
    'gingerbread_man': ('minecraft:zombie', 0.6, 1.6, 16, 0.32, 3, own('gingerbread_man'), ('monster', '#minecraft:is_overworld', 30, 1, 3)),
    'nutcracker': ('minecraft:zombie', 0.7, 2.6, 28, 0.25, 5, own('nutcracker'), ('monster', '#minecraft:is_overworld', 25, 1, 2)),
    'evergrim': ('minecraft:zombie', 0.95, 2.6, 40, 0.21, 7, own('evergrim'), ('monster', '#minecraft:is_overworld', 15, 1, 1)),
    'krampus': ('minecraft:zombie', 0.9, 2.7, 100, 0.3, 8, ['jollymod:krampus.voice', V + 'warden.hurt', V + 'warden.death'], None),
    'jabba': ('minecraft:wolf', 0.95, 1.6, 30, 0.36, 4, own('jabba'), ('creature', '#jollymod:jabba_land', 8, 1, 2)),
    'jabba_worker': ('minecraft:wandering_trader', 0.95, 1.6, 30, 0.36, 0, own('jabba'), None),
    # the dimensions' creatures (Worlds.java)
    'hollow_knight': ('minecraft:zombie', 0.7, 1.95, 34, 0.24, 7, van('wither_skeleton'), ('monster', 'jollymod:frostgrave', 60, 1, 2)),
    'frost_wolf': ('minecraft:zombie', 0.9, 1.15, 22, 0.33, 5, van('polar_bear', 'warning'), ('monster', 'jollymod:frostgrave', 60, 1, 3)),
    'snow_elk': ('minecraft:wandering_trader', 0.9, 2.0, 26, 0.22, 0, van('camel'), ('creature', 'jollymod:frostgrave', 12, 2, 3)),
    'frozen_king': ('minecraft:zombie', 1.3, 4.3, 320, 0.25, 14, van('wither'), ('monster', 'jollymod:frostgrave', 2, 1, 1)),
    'flayed_one': ('minecraft:zombie', 0.8, 2.1, 30, 0.3, 6, van('drowned'), ('monster', 'jollymod:bloodmire', 60, 1, 2)),
    'flesh_crawler': ('minecraft:zombie', 0.95, 1.3, 28, 0.29, 5, van('zoglin'), ('monster', 'jollymod:bloodmire', 60, 1, 3)),
    'bone_hog': ('minecraft:wandering_trader', 0.9, 0.95, 22, 0.22, 0, van('hoglin'), ('creature', 'jollymod:bloodmire', 12, 2, 3)),
    'great_maw': ('minecraft:zombie', 1.9, 3.0, 340, 0.27, 13, van('ravager'), ('monster', 'jollymod:bloodmire', 2, 1, 1)),
    'bark_walker': ('minecraft:zombie', 0.95, 2.5, 45, 0.21, 8, [V + 'creaking.ambient', V + 'creaking.sway', V + 'creaking.death'], ('monster', 'jollymod:hollow_woods', 60, 1, 2)),
    'thorn_stalker': ('minecraft:zombie', 0.95, 1.35, 26, 0.32, 5, van('spider'), ('monster', 'jollymod:hollow_woods', 60, 1, 3)),
    'lantern_deer': ('minecraft:wandering_trader', 0.8, 1.7, 20, 0.22, 0, van('camel'), ('creature', 'jollymod:hollow_woods', 12, 2, 3)),
    'elder_root': ('minecraft:zombie', 1.4, 4.8, 380, 0.22, 15, [V + 'creaking.ambient', V + 'creaking.sway', V + 'creaking.death'], ('monster', 'jollymod:hollow_woods', 2, 1, 1)),
    'crystal_golem': ('minecraft:zombie', 0.95, 2.2, 60, 0.2, 9, ['minecraft:block.amethyst_block.chime', 'minecraft:block.amethyst_block.hit', V + 'iron_golem.death'], ('monster', 'jollymod:crystal_depths', 60, 1, 2)),
    'crystal_spider': ('minecraft:zombie', 0.95, 0.9, 18, 0.35, 4, [V + 'spider.ambient', 'minecraft:block.amethyst_block.hit', V + 'spider.death'], ('monster', 'jollymod:crystal_depths', 60, 1, 3)),
    'glow_beetle': ('minecraft:wandering_trader', 0.7, 0.6, 10, 0.22, 0, ['minecraft:block.amethyst_block.chime', V + 'silverfish.hurt', V + 'silverfish.death'], ('creature', 'jollymod:crystal_depths', 12, 2, 3)),
    'crystal_titan': ('minecraft:zombie', 1.6, 4.4, 420, 0.22, 16, [V + 'warden.ambient', 'minecraft:block.amethyst_block.break', V + 'warden.death'], ('monster', 'jollymod:crystal_depths', 2, 1, 1)),
    'ash_knight': ('minecraft:zombie', 0.8, 2.1, 44, 0.23, 9, van('wither_skeleton'), ('monster', 'jollymod:ashen_void', 60, 1, 2)),
    'ash_wraith': ('minecraft:zombie', 0.7, 2.3, 26, 0.28, 6, van('phantom'), ('monster', 'jollymod:ashen_void', 60, 1, 3)),
    'cinder_ram': ('minecraft:wandering_trader', 0.95, 1.35, 28, 0.22, 0, van('goat'), ('creature', 'jollymod:ashen_void', 12, 2, 3)),
    'lord_of_ash': ('minecraft:zombie', 1.3, 4.5, 460, 0.26, 17, van('wither'), ('monster', 'jollymod:ashen_void', 2, 1, 1)),
}


def mobs(eggs):
    data = os.path.join(HERE, 'content', 'jollymod')
    # a car copies a mob too, which the code keeps from having any will of its own (src/car.rs)
    write(os.path.join(data, 'horizon', 'entity_type', 'car.json'), {
        'template': 'minecraft:wandering_trader', 'width': 2.0, 'height': 1.5, 'shadow_radius': 1.4,
        'attributes': {'minecraft:max_health': 40, 'minecraft:movement_speed': 0.0, 'minecraft:step_height': 1.1, 'minecraft:knockback_resistance': 1.0},
        'passenger_attachments': [[0.36, 0.2, -0.25], [-0.36, 0.2, -0.25], [0.36, 0.22, -0.95], [-0.36, 0.22, -0.95]],
        'sounds': {'ambient': 'none', 'hurt': 'none', 'death': 'none', 'step': 'none'}})
    # neither of these does anything by itself either (src/christmas.rs, src/nuke.rs)
    for name, wide, high in (('santa_sleigh', 5.0, 4.0), ('nuke', 6.0, 32.0)):
        write(os.path.join(data, 'horizon', 'entity_type', name + '.json'), {
            'template': 'minecraft:wandering_trader', 'width': wide, 'height': high, 'shadow_radius': 0.0, 'attributes': {'minecraft:movement_speed': 0.0},
            'sounds': {'ambient': 'none', 'hurt': 'none', 'death': 'none', 'step': 'none'}})
    write(os.path.join(data, 'horizon', 'entity_type', 'motorist.json'), {
        'template': 'minecraft:wandering_trader', 'width': 0.6, 'height': 1.95, 'attributes': {'minecraft:max_health': 20, 'minecraft:movement_speed': 0.5},
        'sounds': {'ambient': 'minecraft:entity.villager.ambient', 'hurt': 'minecraft:entity.villager.hurt', 'death': 'minecraft:entity.villager.death'}})
    for name, (template, w, h, health, speed, damage, sounds, spawn) in MOBS.items():
        attrs = {'minecraft:max_health': health, 'minecraft:movement_speed': speed}
        if template == 'minecraft:zombie': attrs |= {'minecraft:attack_damage': damage, 'minecraft:follow_range': 40 if health > 200 else 24}
        if template == 'minecraft:wolf': attrs |= {'minecraft:attack_damage': damage}
        if health > 200: attrs |= {'minecraft:knockback_resistance': 1.0, 'minecraft:armor': 8.0}
        decl = {'template': template, 'width': w, 'height': h, 'attributes': attrs,
                'sounds': {'ambient': sounds[0], 'hurt': sounds[1], 'death': sounds[2]}}
        write(os.path.join(data, 'horizon', 'entity_type', name + '.json'), decl)
        if spawn:
            category, biomes, weight, least, most = spawn
            write(os.path.join(data, 'neoforge', 'biome_modifier', 'spawn_' + name + '.json'), {
                'type': 'neoforge:add_spawns', 'biomes': biomes,
                'spawners': {'type': 'jollymod:' + name, 'weight': weight, 'minCount': least, 'maxCount': most}})
    # ducks take the chickens' place, and live by rivers and in swamps too
    write(os.path.join(data, 'neoforge', 'biome_modifier', 'ducks_replace_chickens.json'), {
        'type': 'neoforge:remove_spawns', 'biomes': '#jollymod:has_chickens', 'entity_types': 'minecraft:chicken'})
    write(os.path.join(data, 'neoforge', 'biome_modifier', 'spawn_duck.json'), {
        'type': 'neoforge:add_spawns', 'biomes': '#jollymod:has_ducks', 'spawners': {'type': 'jollymod:duck', 'weight': 10, 'minCount': 2, 'maxCount': 4}})
    tags = os.path.join(data, 'tags', 'worldgen', 'biome')
    sheep_pigs = ['minecraft:plains', 'minecraft:sunflower_plains', 'minecraft:meadow', 'minecraft:forest', 'minecraft:flower_forest', 'minecraft:birch_forest',
                  'minecraft:old_growth_birch_forest', 'minecraft:dark_forest', 'minecraft:taiga', 'minecraft:old_growth_pine_taiga', 'minecraft:old_growth_spruce_taiga',
                  'minecraft:savanna', 'minecraft:savanna_plateau', 'minecraft:windswept_hills', 'minecraft:windswept_gravelly_hills', 'minecraft:windswept_forest',
                  'minecraft:snowy_plains', 'minecraft:snowy_taiga', 'minecraft:jungle', 'minecraft:sparse_jungle', 'minecraft:cherry_grove', 'minecraft:pale_garden']
    write(os.path.join(tags, 'has_sheep_or_pigs.json'), {'values': sheep_pigs})
    write(os.path.join(tags, 'jabba_land.json'), {'values': ['#jollymod:has_sheep_or_pigs', 'minecraft:desert']})
    write(os.path.join(tags, 'has_chickens.json'), {'values': [b for b in sheep_pigs if b not in ('minecraft:snowy_plains', 'minecraft:windswept_hills',
                                                                                            'minecraft:windswept_gravelly_hills', 'minecraft:windswept_forest')]})
    write(os.path.join(tags, 'has_ducks.json'), {'values': ['#minecraft:is_river', 'minecraft:swamp', 'minecraft:mangrove_swamp']})
    # the land each thing Jabba is sent for is found in
    for line in open(os.path.join(HERE, 'hand-assets', 'jollymod', 'code', 'jabba', 'choices.txt')):
        icon, land = line.split(' ')[1], line.split(' ')[4].strip()
        if land != '-': write(os.path.join(tags, 'jabba', icon + '.json'), {'values': ['minecraft:' + b for b in land.split(',')]})
    write(os.path.join(OUT, 'menu', 'jabba.json'), {'slots': 36})
    missing = [m for m in eggs if m not in MOBS]
    assert not missing, f'spawn eggs without a mob: {missing}'


def graphics_card():
    """The Radeon as models of tinted boxes, which src/render.rs puts together: the card, and its three fans, which spin."""
    boxes = json.load(open(os.path.join(RES, 'assets', 'jollymod', 'jollymodels', 'gpu.json')))['parts']
    named = {b['name']: b for b in boxes}
    colours, models = [], {'card': [], 'fan0': [], 'fan1': [], 'fan2': []}
    for b in [b for b in boxes if 'size' in b]:
        at, angle, up = b['pivot'], b['rot'][1], named[b['parent']]
        fan = b['parent'][4:]
        while up:  # the parents only move, never turn
            at, up = [a + p for a, p in zip(at, up['pivot'])], named.get(up['parent'])
        middle, half = [8 + at[2], 7.04 + at[1], 8 - at[0]], [s / 2 for s in b['size']]
        if b['color'] not in colours: colours.append(b['color'])
        models[fan or 'card'].append({'from': [round(m - h, 4) for m, h in zip(middle, half)], 'to': [round(m + h, 4) for m, h in zip(middle, half)],
                         'rotation': {'origin': [round(m, 4) for m in middle], 'axis': 'y', 'angle': round((angle * 57.29578 + 270) % 360 - 180, 3)},
                         'light_emission': 15 if b['glow'] else 0,
                         'faces': {f: {'uv': [0, 0, 16, 16], 'texture': '#0', 'tintindex': colours.index(b['color'])} for f in ('north', 'south', 'west', 'east', 'up', 'down')}})
    for part, elements in models.items():
        write(os.path.join(ASSETS, 'models', 'gpu', part + '.json'), {'textures': {'0': 'jollymod:entity/white', 'particle': 'jollymod:entity/white'}, 'elements': elements})
    fans = [named[f'gpu_fan{i}']['pivot'] for i in range(3)]
    assert all(f[0] == 0 for f in fans)
    with open(os.path.join(HERE, 'src', 'gpu.rs'), 'w') as f:
        f.write('//! Written by gen_content.py: the colours of the graphics card (models/gpu), and how far along it each fan turns, in blocks.\n'
                f'pub const COLOURS: [u32; {len(colours)}] = [' + ', '.join('0xFF' + c[1:].upper() for c in colours) + '];\n'
                'pub const FANS: [f32; 3] = [' + ', '.join(repr((8 + f[2]) / 16) for f in fans) + '];\n')


def stains():
    """What blood leaves on the ground and on walls (src/blood.rs): one flat face each, thin as paint."""
    for i in range(1, 5):
        write(os.path.join(ASSETS, 'models', 'blood', f'{i}.json'), {'textures': {'0': f'jollymod:particle/blood_{i}', 'particle': f'jollymod:particle/blood_{i}'},
              'elements': [{'from': [0, 0, 0], 'to': [16, 0, 16], 'shade': False, 'faces': {'up': {'uv': [0, 0, 16, 16], 'texture': '#0'}}}]})


def models():
    """The mobs' and cars' models as the code reads them: src/files.rs (binary files), src/box_models.rs (the box models) and
    content-assets/jollymod/code/skins (textures as plain RGBA: a dynamic texture takes no PNG), and a model file for each part of a car."""
    from PIL import Image
    import random
    meshes = os.path.join(RES, 'assets', 'jollymod', 'meshes')
    names = sorted(f[:-4] for f in os.listdir(meshes))
    parts = []
    for name in [n for n in names if n.startswith('car_')]:
        b = open(os.path.join(meshes, name + '.bin'), 'rb').read()
        count, corners, quads = struct.unpack('<iii', b[4:16])
        at = 16 + count * 12
        solid, = struct.unpack('<i', b[at + corners * 16:at + corners * 16 + 4])
        first = struct.unpack(f'<{quads * 4}i', b[at + corners * 16 + 4:at + corners * 16 + 4 + quads * 16])[::4]
        found = {f'{b[at + c * 16 + 15]}' + ('t' if q >= solid else 'g' if b[at + c * 16 + 14] else '') for q, c in enumerate(first)}
        if not name.endswith('_far'):  # what can be bent has a dented copy: not the wheels (6 to 9), nor the windscreen (4)
            found |= {p + 'd' for p in found if p.rstrip('g').isdigit() and int(p.rstrip('g')) in (0, 1, 2, 3, 5, 10, 11, 12, 13)}
        parts += [f'{name[4:]}/{p}' for p in sorted(found)]
    parts += [f'krampus/{bone}' for bone in range(15)]
    for part in parts:
        write(os.path.join(ASSETS, 'models', 'parts', part + '.json'), {'loader': 'jollymod:parts', 'textures': {'0': 'jollymod:entity/palette', 'particle': 'jollymod:entity/palette'}})
    textures = os.path.join(ASSETS, 'textures', 'entity')
    os.makedirs(textures, exist_ok=True)
    palette = Image.new('RGB', (256, 128))
    palette.putdata([tuple((i >> s & 31) * 255 // 31 for s in (0, 5, 10)) for i in range(32768)])
    palette.save(os.path.join(textures, 'palette.png'))
    grain, rnd = Image.new('RGB', (16, 16)), random.Random(1)
    grain.putdata([(int(255 * (0.92 + rnd.random() * 0.08) * (0.82 if x in (0, 15) or y in (0, 15) else 1)),) * 3 for y in range(16) for x in range(16)])
    grain.save(os.path.join(textures, 'grain.png'))
    skins = os.path.join(HERE, 'content-assets', 'jollymod', 'code', 'skins')
    shutil.rmtree(skins, ignore_errors=True)
    os.makedirs(skins)
    sizes = {}
    for name in ['white', 'jabba', 'nuke'] + ['skin_' + k for k in ('bark', 'flesh', 'fur', 'iron', 'rock')] + [f'motorist_{i}' for i in range(5)]:
        image = Image.open(os.path.join(RES, 'assets', 'jollymod', 'textures', 'entity', name + '.png')).convert('RGBA')
        if name == 'jabba': image = image.resize((768, 512), Image.LANCZOS)
        sizes[name] = image.size
        open(os.path.join(skins, name + '.rgba'), 'wb').write(image.tobytes())
    skies = [d for d in DIMS if d != 'crystal_depths']
    for d in skies:
        image = Image.open(os.path.join(RES, 'assets', 'jollymod', 'textures', 'environment', d + '.png')).convert('RGB').resize((1024, 512), Image.LANCZOS)
        open(os.path.join(skins, f'sky_{d}.rgb'), 'wb').write(image.tobytes())
    with open(os.path.join(HERE, 'src', 'files.rs'), 'w') as f:
        f.write('//! Written by gen_content.py: the models and textures compiled into the code.\n')
        f.write('/// Baked models: a car (or its `_far`) or krampus, and the part.\npub const PARTS: &[&str] = &[\n' + ''.join(f'    "{p}",\n' for p in parts) + '];\n')
        f.write('pub const CARS: &[(&str, &[u8])] = &[\n' + ''.join(f'    ("{n[4:]}", include_bytes!("../assets/jollymod/meshes/{n}.bin")),\n' for n in names if n.startswith('car_')) + '];\n')
        f.write('pub const KRAMPUS: &[u8] = include_bytes!("../assets/jollymod/meshes/krampus.bin");\n')
        f.write('pub const NUKE: &[u8] = include_bytes!("../assets/jollymod/meshes/nuke.bin");\n')
        rigs = [n for n in names if not n.startswith('car_') and n not in ('krampus', 'nuke')]
        f.write('pub const RIGS: &[(&str, &[u8])] = &[\n' + ''.join(f'    ("{n}", include_bytes!("../assets/jollymod/meshes/{n}.bin")),\n' for n in rigs) + '];\n')
        f.write('/// Name, width, height and pixels.\npub const SKINS: &[(&str, u32, u32, &[u8])] = &[\n'
                + ''.join(f'    ("{n}", {w}, {h}, include_bytes!("../assets/jollymod/code/skins/{n}.rgba")),\n' for n, (w, h) in sizes.items()) + '];\n')
        f.write('/// Dimension and picture, 1024 x 512.\npub const SKIES: &[(&str, &[u8])] = &[\n' + ''.join(f'    ("{d}", include_bytes!("../assets/jollymod/code/skins/sky_{d}.rgb")),\n' for d in skies) + '];\n')
    three = lambda v: '[' + ', '.join(repr(round(float(x), 5)) for x in v) + ']'
    folder = os.path.join(RES, 'assets', 'jollymod', 'jollymodels')
    with open(os.path.join(HERE, 'src', 'box_models.rs'), 'w') as f:
        f.write('//! Written by gen_content.py from the Fabric version\'s jollymodels.\n#![allow(clippy::approx_constant, clippy::excessive_precision)]\n'
                'use crate::boxes::{Animation, Model, Part};\n\npub const MODELS: &[(&str, Model)] = &[\n')
        for name in sorted(MOBS) + ["cap_attendant", "cap_mechanic", "phone", "tv", "gpu", "santa_sleigh"]:
            if not os.path.exists(os.path.join(folder, name + '.json')): continue
            model = json.load(open(os.path.join(folder, name + '.json')))
            index = {p['name']: i for i, p in enumerate(model['parts'])}
            f.write(f'    ("{name}", Model {{ parts: &[\n')
            for p in model['parts']:
                f.write(f'        Part {{ name: "{p["name"]}", parent: {index[p["parent"]] if p["parent"] else -1}, pivot: {three(p["pivot"])}, rot: {three(p["rot"])}, '
                        f'size: {three(p.get("size") or (0, 0, 0))}, colour: 0x{p.get("color", "#ffffff")[1:7]}, glow: {str(bool(p.get("glow"))).lower()} }},\n')
            f.write('    ], animations: &[\n')
            for a, data in (model.get('animations') or {}).items():
                f.write(f'        Animation {{ name: "{a}", fps: {float(data["fps"])}, tracks: &[\n')
                for part, frames in data['tracks'].items():
                    f.write(f'            ({index[part]}, &[' + ', '.join(three(x) for x in frames) + ']),\n')
                f.write('        ] },\n')
            f.write('    ] }),\n')
        f.write('];\n')


def bare(texture):
    """The model of a block that src/ground.rs draws: nothing but the bits it breaks into."""
    write(os.path.join(ASSETS, 'models', 'block', 'bare_' + texture + '.json'), {'elements': [], 'textures': {'particle': 'jollymod:block/' + texture}})
    return 'jollymod:block/bare_' + texture


SKY = '''const WIDE: i32 = 1024;
const HIGH: i32 = 512;

fn texel(x: i32, y: i32) -> vec3<f32> {
    let i = clamp(y, 0, HIGH - 1) * WIDE + (x + WIDE) % WIDE;
    let c = u32(sky[i / 4][i % 4]);
    return pow(vec3(f32(c & 255u), f32(c >> 8u & 255u), f32(c >> 16u & 255u)) / 255.0, vec3(2.2));
}

fn pipeline_fragment(input: PipelineInput) -> vec4<f32> {
    let ray = normalize(input.position - frame.eye);
    let at = vec2(atan2(-ray.x, ray.z) / 6.2831853 * f32(WIDE), acos(clamp(ray.y, -1.0, 1.0)) / 3.1415927 * f32(HIGH)) - 0.5;
    let low = floor(at);
    let part = at - low;
    let i = vec2<i32>(low);
    let above = mix(texel(i.x, i.y), texel(i.x + 1, i.y), part.x);
    let below = mix(texel(i.x, i.y + 1), texel(i.x + 1, i.y + 1), part.x);
    return vec4(mix(above, below, part.y), 1.0);
}
'''


def slopes():
    """Roads and the grass beside them: ground in eighths of a block, and the roads (src/road_piece.rs) that are built of it."""
    eighths = [str(i) for i in range(1, 9)]
    lines = ['none', 'yellow_x', 'yellow_z', 'white_x', 'white_z']
    boxes = {e: [[0, 0, 0, 1, int(e) / 8, 1]] for e in eighths}
    for name, template, sounds in (('asphalt', 'minecraft:stone', 'minecraft:deepslate'), ('grass_slope', 'minecraft:dirt', 'minecraft:grass_block')):
        road = name == 'asphalt'
        block(name, {'template': template, 'properties': {'hardness': 1.2 if road else 0.6, 'sounds': sounds, 'occludes': False, 'requires_tool': False, 'dynamic_light': True},
                     'state_properties': {'layers': {'type': 'enum', 'values': eighths}} | ({'line': {'type': 'enum', 'values': lines}} if road else {}),
                     'default_state': {'layers': '1'} | ({'line': 'none'} if road else {}), 'shapes': {'properties': ['layers'], 'values': boxes}})
        model = bare(name)
        blockstate(name, {f'layers={e}' + (f',line={line}' if road else ''): {'model': model} for e in eighths for line in (lines if road else ['none'])})
    data = os.path.join(HERE, 'content', 'jollymod', 'worldgen')
    for name, step, spacing, salt in (('road', 'surface_structures', 1, 71), ('parked_car', 'surface_structures', 14, 72), ('gas_station', 'surface_structures', 24, 73), ('garage', 'surface_structures', 24, 74)):
        write(os.path.join(data, 'structure', name + '.json'), {'type': 'jollymod:' + name, 'biomes': '#minecraft:is_overworld', 'step': step, 'spawn_overrides': {}, 'terrain_adaptation': 'none'})
        write(os.path.join(data, 'structure_set', name + '.json'), {'structures': [{'structure': 'jollymod:' + name, 'weight': 1}],
                                                                   'placement': {'type': 'minecraft:random_spread', 'spacing': spacing, 'separation': spacing // 2 if spacing > 14 else 0, 'salt': salt}})


# the data packs of 26.3
PACK_FORMAT = [129, 0]


def fonts():
    """The letters of the phone and the TV: Noto Sans, cut down to what people write in, and symbols it lacks."""
    from fontTools import subset
    noto = '/usr/share/fonts/noto/NotoSans'
    letters = [*range(0x20, 0x180), *range(0x370, 0x530), *range(0x1E00, 0x1F00), *range(0x2010, 0x2070), *range(0x20A0, 0x20C0), *range(0x2100, 0x2140), *range(0x2190, 0x2200), 0x2212, 0x2248, 0x2260, 0x2264, 0x2265]
    symbols = [*range(0x2190, 0x2200), *range(0x2300, 0x2400), *range(0x2500, 0x2800), 0x1F4F7]
    for name, source, points in (('regular', '-Regular', letters), ('bold', '-Bold', letters), ('symbols', 'Symbols2-Regular', symbols)):
        if not os.path.exists(noto + source + '.ttf'):
            continue  # the ones made before are still there
        options = subset.Options(hinting=False, layout_features=[], notdef_outline=False)
        font = subset.load_font(noto + source + '.ttf', options)
        cut = subset.Subsetter(options)
        cut.populate(unicodes=points)
        cut.subset(font)
        subset.save_font(font, os.path.join(HERE, 'hand-assets', 'jollymod', 'code', 'fonts', name + '.ttf'), options)


def main():
    for d in (os.path.join(HERE, 'content'), os.path.join(HERE, 'content-assets')):
        shutil.rmtree(d, ignore_errors=True)
    lang = json.load(open(os.path.join(RES, 'assets', 'jollymod', 'lang', 'en_us.json')))

    # Christmas blocks
    for colour in ('red', 'green', 'blue'):
        block(colour + '_present', {'template': 'minecraft:white_wool', 'properties': {
            'hardness': 0.4, 'sounds': 'minecraft:white_wool', 'occludes': False, 'push_reaction': 'POPPED'},
            'shapes': {'default': [[0.125, 0, 0.125, 0.875, 0.75, 0.875]]}, 'collision_shapes': {'default': [[0.125, 0, 0.125, 0.875, 0.75, 0.875]]}})
    flat = {'north': [0, 0, 0.9375, 1, 1, 1], 'south': [0, 0, 0, 1, 1, 0.0625], 'west': [0.9375, 0, 0, 1, 1, 1], 'east': [0, 0, 0, 0.0625, 1, 1], 'up': [0, 0, 0, 1, 0.0625, 1], 'down': [0, 0.9375, 0, 1, 1, 1]}
    block('christmas_lights', {'template': 'minecraft:small_amethyst_bud', 'properties': {
        'hardness': 0.0, 'light': 9, 'sounds': 'minecraft:glass', 'push_reaction': 'POPPED', 'replaceable': True},
        'state_properties': {'style': {'type': 'enum', 'values': ['0', '1', '2', '3']}},
        'shapes': {'properties': ['facing'], 'values': {side: [box] for side, box in flat.items()}}, 'collision_shapes': {'default': []}})
    def turned(*boxes):
        """The shapes of a block that faces a side, from its boxes (in sixteenths) when it faces north."""
        turn = {'north': lambda x, z: (x, z), 'east': lambda x, z: (16 - z, x), 'south': lambda x, z: (16 - x, 16 - z), 'west': lambda x, z: (z, 16 - x)}
        def box(side, b):
            (x1, z1), (x2, z2) = turn[side](b[0], b[2]), turn[side](b[3], b[5])
            return [round(v / 16, 5) for v in (min(x1, x2), b[1], min(z1, z2), max(x1, x2), b[4], max(z1, z2))]
        return {'properties': ['facing'], 'values': {side: [box(side, b) for b in boxes] for side in turn}}
    # as in the Fabric version: one can click all of the screen
    block('tv', {'template': 'minecraft:carved_pumpkin', 'properties': {'hardness': 1.5, 'sounds': 'minecraft:iron_block', 'occludes': False},
                 'shapes': turned([-14.6, 5.5, 7.4, 30.6, 31.5, 9.6], [-1, 0, 5.8, 17, 5.5, 11.8])})
    for name, light, *boxes in (('gas_pump', 6, [2, 0, 3, 14, 2, 13], [3, 2, 4, 13, 32, 12]),
                                ('jolly_gas_sign', 0, [-7, 0, 7, -5, 15, 9], [21, 0, 7, 23, 15, 9], [-14.5, 14, 7, 30.5, 32, 9]),
                                ('garage_sign', 0, [-14.5, 0, 6.8, 30.5, 16, 9.2])):
        block(name, {'template': 'minecraft:carved_pumpkin', 'properties': {
            'hardness': 2.0, 'explosion_resistance': 6.0, 'light': light, 'sounds': 'minecraft:iron_block', 'occludes': False}, 'shapes': turned(*boxes)})
    block('green_apple_plant', {'template': 'minecraft:beetroots', 'item': False, 'pick_item': 'jollymod:green_apple_seeds'})
    # beetroots have one age more than the Fabric version's plant: both last ones are ripe
    loot = open(os.path.join(RES, 'data', 'jollymod', 'loot_table', 'blocks', 'green_apple_plant.json')).read()
    ripe = json.loads(re.sub(r'"age":\s*"2"', '"age": {"min": "2"}', loot))
    write(os.path.join(HERE, 'content', 'jollymod', 'loot_table', 'blocks', 'green_apple_plant.json'), ripe)
    blockstate('green_apple_plant', {'age=0': {'model': 'jollymod:block/green_apple_stage0'}, 'age=1': {'model': 'jollymod:block/green_apple_stage1'},
                                     'age=2': {'model': 'jollymod:block/green_apple_stage2'}, 'age=3': {'model': 'jollymod:block/green_apple_stage2'}})

    slopes()
    shaders = os.path.join(ASSETS, 'shaders', 'pipeline')
    os.makedirs(shaders)
    with open(os.path.join(shaders, 'sky.wgsl'), 'w') as f:
        f.write(SKY)

    # the dimensions' own blocks
    relic_names = []
    for d in DIMS:
        block(d + '_ground', {'template': 'minecraft:dirt', 'properties': {'hardness': 0.7, 'sounds': GROUND_SOUND[d]}})
        block(d + '_rock', {'template': 'minecraft:stone', 'properties': {'hardness': 1.8, 'explosion_resistance': 6.0, 'requires_tool': True, 'sounds': 'minecraft:deepslate'}})
        block(d + '_ore', {'template': 'minecraft:iron_ore', 'properties': {'hardness': 3.0, 'explosion_resistance': 4.0, 'requires_tool': True, 'sounds': 'minecraft:deepslate'},
                           'state_properties': {'ore': {'type': 'enum', 'values': ['iron', 'gold', 'diamond', 'soul']}}})
        block(d + '_wood', {'template': 'minecraft:oak_planks', 'properties': {'hardness': 2.0, 'sounds': 'minecraft:oak_planks'}})
        block(d + '_portal', {'template': 'minecraft:nether_portal', 'item': False, 'properties': {'light': 11, 'sounds': 'minecraft:glass'}})
        blockstate(d + '_wood', {'': {'model': f'jollymod:block/{d}_wood'}})
        for kind in ('ground', 'rock'):
            blockstate(f'{d}_{kind}', {'': {'model': bare(f'{d}_{kind}')}})
        blockstate(d + '_ore', {f'ore={o}': {'model': bare(f'{d}_ore_{o}')} for o in ('iron', 'gold', 'diamond', 'soul')})
        for o in ('iron', 'gold', 'diamond', 'soul'):
            write(os.path.join(ASSETS, 'models', 'block', f'{d}_ore_{o}.json'), {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'jollymod:block/{d}_ore_{o}'}})
        for kind, names in RELICS[d].items():
            for name in names:
                stone_sound = 'minecraft:bone_block' if d == 'bloodmire' else 'minecraft:amethyst_block' if d == 'crystal_depths' else 'minecraft:stone'
                wood_sound = 'minecraft:honey_block' if d == 'bloodmire' else 'minecraft:amethyst_block' if d == 'crystal_depths' else 'minecraft:oak_planks'
                props = {'occludes': False, 'dynamic_light': True}
                if kind == 'wood': template, props = 'minecraft:oak_planks', props | {'hardness': 1.6, 'sounds': wood_sound}
                elif kind == 'plant': template, props = 'minecraft:short_grass', props | {'hardness': 0.0, 'sounds': 'minecraft:short_grass', 'replaceable': False}
                else: template, props = 'minecraft:stone', props | {'hardness': 2.0, 'explosion_resistance': 6.0, 'sounds': stone_sound, 'requires_tool': False}
                light, shapes = relic_shapes(name, kind)
                if light: props = props | {'light': light}
                block(name, {'template': template, 'properties': props, 'state_properties': facing_part(name, relic_pieces(name)),
                             'default_state': {'facing': 'north', 'part': '0'}} | shapes)
                # each piece is a model the relic loader (src/relic.rs) fills from assets/jollymod/relics/NAME.bin; facing turns
                # it as Relic.turn does in the Fabric version (north none, then a quarter turn each clockwise)
                textures = [d + '_wood', d + '_rock', 'ruin', 'bone', 'iron', 'crystal', d + '_ground']
                tex = {str(i): 'jollymod:block/' + t for i, t in enumerate(textures)}
                tex['particle'] = tex['0' if kind == 'wood' else '6' if kind == 'plant' else '1']
                pieces = relic_pieces(name)
                for i in range(pieces):
                    write(os.path.join(ASSETS, 'models', 'block', 'relic', name, f'{i}.json'), {'loader': 'jollymod:relic', 'textures': tex})
                write(os.path.join(ASSETS, 'blockstates', name + '.json'), {'variants': {
                    f'facing={f},part={i}': {'model': f'jollymod:block/relic/{name}/{i}', **({'y': t * 90} if t else {})}
                    for t, f in enumerate(('north', 'east', 'south', 'west')) for i in range(pieces)}})
                relic_names.append(name)

    # items
    for name, (nutrition, drink, effect, seconds, amp) in TREATS.items():
        item(name, {'template': 'minecraft:apple', 'components': {
            'minecraft:food': {'nutrition': nutrition, 'saturation': nutrition * 0.4 * 2, 'can_always_eat': True},
            'minecraft:consumable': {'animation': 'drink' if drink else 'eat', 'sound': 'minecraft:entity.generic.drink' if drink else 'minecraft:entity.generic.eat',
                                     'on_consume_effects': [{'type': 'minecraft:apply_effects', 'effects': [
                                         {'id': 'minecraft:' + effect, 'duration': seconds * 20, 'amplifier': amp}]}]}}})
    item('green_apple', {'template': 'minecraft:apple'})
    item('green_apple_seeds', {'template': 'minecraft:wheat_seeds', 'block': 'jollymod:green_apple_plant'})
    item('frostball', {'template': 'minecraft:snowball', 'max_stack_size': 16})
    item('radeon_rx_9070_xt', {'template': 'minecraft:stick', 'max_stack_size': 16})
    item('jabba_egg', {'template': 'minecraft:egg', 'max_stack_size': 16})
    item('jabba_goggles', {'template': 'minecraft:stick', 'max_stack_size': 1, 'components': {
        'minecraft:equippable': {'slot': 'head', 'allowed_entities': 'jollymod:jabba'}}})
    item('wheel', {'template': 'minecraft:stick', 'max_stack_size': 64})
    item('engine', {'template': 'minecraft:stick', 'max_stack_size': 16})
    item('turbo_engine', {'template': 'minecraft:stick', 'max_stack_size': 16, 'rarity': 'uncommon'})
    item('v12_engine', {'template': 'minecraft:stick', 'max_stack_size': 16, 'rarity': 'rare'})
    for car, rarity in CARS.items():
        item(car, {'template': 'minecraft:stick', 'max_stack_size': 1} | ({'rarity': rarity} if rarity else {}))
    eggs = sorted(k.split('.')[2][:-len('_spawn_egg')] for k in lang if k.startswith('item.jollymod.') and k.endswith('_spawn_egg'))
    for mob in eggs:
        item(mob + '_spawn_egg', {'template': 'minecraft:pig_spawn_egg', 'components': {'minecraft:entity_data': {'id': 'jollymod:' + mob}}})

    mobs(eggs)
    models()
    graphics_card()
    stains()
    fonts()

    # the relic files, compiled into the code (src/relic.rs reads them)
    with open(os.path.join(HERE, 'src', 'relic_files.rs'), 'w') as f:
        f.write('// Written by gen_content.py.\npub const FILES: &[(&str, &[u8])] = &[\n')
        for name in relic_names:
            f.write(f'    ("{name}", include_bytes!("../assets/jollymod/relics/{name}.bin")),\n')
        f.write('];\n')

    # Horizon reads no noise settings from a mod, but does from a data pack, so the terrain is one that src/worlds.rs brings
    pack = os.path.join(ASSETS, 'terrain')
    write(os.path.join(pack, 'pack.mcmeta'), {'pack': {'description': 'Terrain of the Jolly Mod dimensions', 'min_format': PACK_FORMAT, 'max_format': PACK_FORMAT}})
    at = os.path.join(pack, 'data', 'jollymod')
    shutil.copytree(os.path.join(RES, 'data', 'jollymod', 'worldgen', 'noise'), os.path.join(at, 'worldgen', 'noise'), dirs_exist_ok=True)
    for d in DIMS:
        write(os.path.join(at, 'dimension', d + '.json'), json.load(open(os.path.join(RES, 'data', 'jollymod', 'dimension', d + '.json'))))
        settings = json.load(open(os.path.join(RES, 'data', 'jollymod', 'worldgen', 'noise_settings', d + '.json')))
        # Horizon wants the rule for the ground named, not written out in the settings
        write(os.path.join(at, 'worldgen', 'material_rule', d + '.json'), settings['material_rule'])
        settings['material_rule'] = 'jollymod:' + d
        write(os.path.join(at, 'worldgen', 'noise_settings', d + '.json'), settings)

    # creative tabs, in the Fabric version's order
    christmas = ['jollymod:tv', 'jollymod:radeon_rx_9070_xt', 'jollymod:christmas_lights'] + [f'jollymod:{c}_present' for c in ('red', 'green', 'blue')] \
        + [f'jollymod:{t}' for t in TREATS] + ['jollymod:frostball', 'jollymod:green_apple', 'jollymod:green_apple_seeds'] \
        + [f'jollymod:{m}_spawn_egg' for m in ('penguin', 'reindeer', 'christmas_hedgehog', 'candy_cane_walrus', 'gingerbread_man', 'nutcracker', 'evergrim')] \
        + ['jollymod:jabba_egg', 'jollymod:jabba_goggles', 'jollymod:jabba_spawn_egg'] \
        + [f'jollymod:{n}' for n in ('gas_pump', 'jolly_gas_sign', 'garage_sign', 'wheel', 'engine', 'turbo_engine', 'v12_engine', *CARS, 'asphalt', 'grass_slope')]
    write(os.path.join(OUT, 'creative_tab', 'jolly.json'), {'title': 'Jolly Mod', 'icon': 'jollymod:red_present', 'items': christmas})
    worlds = [f'jollymod:{d}_{k}' for d in DIMS for k in ('ground', 'rock', 'ore', 'wood')] \
        + [f'jollymod:{n}' for d in DIMS for names in RELICS[d].values() for n in names] \
        + [f'jollymod:{m}_spawn_egg' for m in eggs if f'jollymod:{m}_spawn_egg' not in christmas]
    write(os.path.join(OUT, 'creative_tab', 'dimensions.json'), {'title': 'Jolly Dimensions', 'icon': 'jollymod:bonfire', 'items': worlds})
    print('declared', len(os.listdir(os.path.join(OUT, 'block'))), 'blocks and', len(os.listdir(os.path.join(OUT, 'item'))), 'items')


main()
