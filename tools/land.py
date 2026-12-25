"""Makes the Overworld of new worlds out of the game's own: the same biomes, ground and structures, with more and higher mountains and with
caverns. Run it again with every new version of the game:  python3 -I tools/land.py minecraft-common.jar"""
import json
import os
import shutil
import sys
import zipfile

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/data')
GAME = 'data/minecraft/worldgen/'
ERODES, WEARS = 1.4, -0.3  # erosion: further from the middle (more mountains and more plains), and towards mountains
FOOT, STRETCH = 90, 0.55  # what rises above this height rises that much more
TOP = 56  # how much further up the sky begins (the game's own land ends at 256)
CHEESE = 0.2  # the game's ordinary big caves: 0.27, less is more
HALLS = 0.36  # caverns, less is more
SOLID = 0.3  # how much of the game's roughness is left on the highest peaks, or they fall to pieces
DEEP = 0.05  # the deep dark begins below about y 0, however high the mountain above
DRY = -0.25  # how much less caves are flooded

jar = zipfile.ZipFile(sys.argv[1])


def read(path):
    return json.loads(jar.read(GAME + path + '.json'))


def walk(node, change):
    """The same with every object and every name in it changed."""
    if isinstance(node, dict):
        return change({k: walk(v, change) for k, v in node.items()})
    return [walk(v, change) for v in node] if isinstance(node, list) else change(node)


def op(kind, left, right):
    return {'type': 'minecraft:' + kind, 'left': left, 'right': right}


def noise(name, xz, y):
    return {'type': 'minecraft:noise', 'noise': 'minecraft:' + name, 'xz_scale': xz, 'y_scale': y}


def write(path, node):
    path = os.path.join(OUT, path + '.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(node, f, separators=(',', ':'))


found = {'n': 0}


def expect(n, what):
    assert found['n'] == n, f'{what}: {found["n"]} places instead of {n}'
    found['n'] = 0


OWN = {'erosion', 'offset', 'factor', 'jaggedness', 'depth', 'sloped_cheese', 'preliminary_surface_level', 'chunk_surface_level', 'final_density'}


def ours(node):
    name = node.removeprefix('minecraft:overworld/') if isinstance(node, str) else None
    return 'jollymod:land/' + name if name != node and name in OWN else node


def higher(node):
    if isinstance(node, dict) and node.get('from_coordinate') == 240:
        found['n'] += 1
        return node | {'from_coordinate': 240 + TOP, 'to_coordinate': 256 + TOP}
    return node


def caverns(node):
    if node == op('mul', 'minecraft:overworld/caves/entrances', 5.0):
        found['n'] += 1  # no mouths of caves in the peaks: they cut them off
        return op('add', node, {'type': 'minecraft:gradient', 'axis': 'y', 'from_coordinate': 150, 'from_value': 0.0, 'to_coordinate': 210, 'to_value': 4.0})
    if isinstance(node, dict) and node.get('right') == 0.27:
        found['n'] += 1
        return node | {'right': CHEESE}
    if isinstance(node, dict) and node.get('type') == 'minecraft:min' and node['right'] == 'minecraft:overworld/caves/entrances':
        found['n'] += 1  # the caverns: closed towards the surface like the game's caves, but without the layers of rock in them
        deep = {'type': 'minecraft:clamp', 'input': op('add', op('mul', 'jollymod:land/sloped_cheese', -0.64), 1.7), 'min': 0.0, 'max': 0.7}
        return op('min', node, op('add', op('add', noise('cave_cheese', 0.45, 0.5), HALLS), deep))
    return node


shutil.rmtree(os.path.join(OUT, 'jollymod/worldgen/density_function/land'), ignore_errors=True)
for name in sorted(OWN):
    node = walk(read('density_function/overworld/' + name), ours)
    if name == 'erosion':
        node = op('add', op('mul', 'minecraft:overworld/erosion', ERODES), WEARS)
        node = {'type': 'minecraft:cache', 'input': node}
    if name == 'offset':
        write('jollymod/worldgen/density_function/land/base_offset', node)
        base = 'jollymod:land/base_offset'
        node = {'type': 'minecraft:cache', 'input': op('add', base, op('mul', op('max', op('add', base, (128 - FOOT) / 128), 0.0), STRETCH))}
    if name in ('final_density', 'preliminary_surface_level'):
        node = walk(node, higher)
        expect(1, 'top of the land')
    if name == 'final_density':
        node = walk(node, caverns)
        expect(3, 'caves')
    if name == 'depth':  # what biomes go by
        write('jollymod/worldgen/density_function/land/biome_depth', walk(node, lambda n: op('min', 'jollymod:land/base_offset', DEEP) if n == 'jollymod:land/offset' else n))
    if name == 'sloped_cheese':
        fade = {'type': 'minecraft:gradient', 'axis': 'y', 'from_coordinate': 140, 'from_value': 1.0, 'to_coordinate': 240, 'to_value': SOLID}
        node = walk(node, lambda n: op('mul', n, fade) if n == 'minecraft:overworld/base_3d_noise' else n)
    write('jollymod/worldgen/density_function/land/' + name, node)

settings = walk(read('noise_settings/overworld'), ours)
settings.pop('debug_functions')
wet = settings['aquifers']
wet['fluid_level_floodedness'] = op('add', wet['fluid_level_floodedness'], DRY)
wet['exclusion'] = walk(wet['exclusion'], lambda n: 'jollymod:land/biome_depth' if n == 'jollymod:land/depth' else n)
settings['noise_router']['depth'] = 'jollymod:land/biome_depth'
settings['spawn_target'] = [{ours(k): v for k, v in t.items()} for t in settings['spawn_target']]
write('jollymod/worldgen/noise_settings/land', settings)
preset = read('world_preset/normal')
preset['dimensions']['minecraft:overworld']['generator']['settings'] = 'jollymod:land'
write('minecraft/worldgen/world_preset/normal', preset)
