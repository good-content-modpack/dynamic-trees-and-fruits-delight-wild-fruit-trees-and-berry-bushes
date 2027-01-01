# SPDX-License-Identifier: AGPL-3.0-or-later
"""Generate native DT tree packs, branch assets and data, not client render hooks.

Keep the species IDs selected by DT Fruits Delight 1.0.0 and the pack's Midgard
rules. The addon supplies leaves, fruits (including falling fruit), and selectors.
Do not add a second selector or replace any ordinary DT family.
"""
import json
from pathlib import Path
import sys
from typing import NamedTuple


class Tree(NamedTuple):
    max_radius: int
    taper: float
    energy: int
    up: int
    rate: float
    season: int | None
    fruit_radius: int | None
    clear_trunk: int
    # Crown profile from bottom to top: horizontal reach at successive tiers.
    crown: tuple[int, ...]


TREES = {
    'pear':       Tree(8,  .40, 10, 1, .7, 3, 6, 4, (3, 3, 2, 1)),
    'apple':      Tree(8,  .40, 10, 1, .7, None, None, 4, (3, 4, 3)),
    'bayberry':   Tree(24, .30, 14, 2, .9, 0, None, 4, (4, 3, 3, 2)),
    'durian':     Tree(24, .40, 16, 4, .9, 0, None, 5, (3, 4, 4, 3, 2)),
    'fig':        Tree(24, .45, 14, 1, .8, 1, None, 4, (5, 5, 3)),
    'hawberry':   Tree(24, .30, 8, 4, .8, 2, 5, 3, (3, 3, 2)),
    'kiwi':       Tree(24, .20, 15, 5, .8, 2, None, 2, (5, 4, 2)),
    'lychee':     Tree(24, .25, 10, 2, .8, 0, 6, 2, (3, 4, 3, 2)),
    'mango':      Tree(24, .20, 16, 4, .9, 0, None, 4, (4, 5, 5, 3)),
    'mangosteen': Tree(8,  .30, 8, 4, .8, 0, 5, 3, (2, 3, 2, 1)),
    'orange':     Tree(8,  .20, 10, 3, 1.2, 1, 6, 3, (3, 4, 2)),
    'peach':      Tree(24, .30, 12, 2, .8, 3, None, 2, (4, 4, 3)),
    'persimmon':  Tree(24, .30, 12, 4, 1.2, 2, None, 3, (3, 4, 3, 2)),
}


def shape(tree, radius, variant):
    # JoCode: 1 up, 2/3 north/south, 4/5 west/east, 6 fork, 7 return.
    # Alternate the scaffold axes so that adjacent tiers don't reconnect.
    code = [1] * (tree.clear_trunk + variant % 2)
    for tier, reach in enumerate(tree.crown):
        axis = 2 if tier % 2 == 0 else 4
        for side in (0, 1):
            span = min(radius, reach + (radius - 5) // 2)
            if (tier + side + variant) % 3 == 0:
                span = max(1, span - 1)
            code.extend([6] + [axis + side] * span)
            if span >= 3:
                # Split distal twigs out of the main plane, leaving exposed leaf undersides.
                cross = 6 - axis + (side + variant + tier) % 2
                code.extend([6, cross, cross, 7])
            # A vertical tip one block away would reconnect to the trunk.
            if span > 1:
                code.append(1)
            code.append(7)
        code.extend([1, 1])
    validate_shape(code, radius)
    if len(code) % 2:
        code.append(7)
    alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'
    return ''.join(alphabet[a * 8 + b] for a, b in zip(code[::2], code[1::2]))


def validate_shape(code, radius):
    """DT rejects branch loops, including incidental face-to-face connections."""
    directions = [(0, -1, 0), (0, 1, 0), (0, 0, -1), (0, 0, 1), (-1, 0, 0), (1, 0, 0)]
    position = (0, 0, 0)
    visited = {position}
    forks = []
    for step in code:
        if step == 6:
            forks.append(position)
        elif step == 7:
            position = forks.pop()
        else:
            position = tuple(a + b for a, b in zip(position, directions[step]))
            x, y, z = position
            neighbors = sum((x + i, y + j, z + k) in visited for i, j, k in directions)
            if max(abs(x), abs(z)) > radius or position in visited or neighbors != 1:
                raise ValueError(f'Invalid crown at {position} for radius {radius}')
            visited.add(position)
    if forks:
        raise ValueError('Unbalanced JoCode fork')


def species(name, tree):
    fruit = 'dynamictrees:apple' if name == 'apple' else f'dtfruitsdelight:{name}'
    properties = {'fruit': fruit}
    if tree.fruit_radius:
        properties['fruiting_radius'] = tree.fruit_radius
    result = dict(family=f'wild_fruit_trees:{name}', leaves_properties=f'dtfruitsdelight:{name}',
                  generate_seed=True, generate_sapling=True, tapering=tree.taper,
                  signal_energy=tree.energy, growth_rate=tree.rate, up_probability=tree.up,
                  lowest_branch_height=tree.clear_trunk, perfect_biomes={'tag': f'#fruitsdelight:plants/{name}_biomes'},
                  fruits=[fruit], features=[dict(name='fruit', properties=properties)],
                  primitive_saplings=[dict(sapling_block=f'fruitsdelight:{name}_sapling'),
                                      dict(sapling_item='apple' if name == 'apple' else f'fruitsdelight:{name}',
                                           can_craft_seed_to_sapling=False)])
    if tree.season is not None:
        result.update(seasonal_fruiting_offset=tree.season, inherit_fruiting_offset_to_fruits=True)
    if name == 'apple':
        result['environment_factors'] = {'#forge:is_cold': .75, '#forge:is_hot': .75, '#forge:is_dry': .25}
    if name in ('durian', 'mango'):
        result['acceptable_soils'] = ['dirt_like']
    if name == 'fig':
        result.update(soil_longevity=8, max_branch_radius=24)
        result['features'].extend([dict(name='roots', properties=dict(min_trunk_radius=9, scale_factor=20, level_limit=4)),
                                   'bottom_flare', 'mound'])
    return result


def branch_loot(log):
    # Keep DT volume accounting: the unconverted remainder produces sticks.
    def pool(item, material):
        functions = [{'function': f'dynamictrees:multiply_{material}_count'}, {'function': 'minecraft:explosion_decay'}]
        return dict(rolls=1, entries=[dict(type='minecraft:item', name=item, functions=functions)])
    return dict(type='minecraft:block', pools=[pool(log, 'logs'), pool('minecraft:stick', 'sticks')])


def timber(write, lang, name):
    assets = 'assets/wild_fruit_trees'
    data = 'data/wild_fruit_trees'
    wood = f'wild_fruit_trees:block/wood/{name}'
    for suffix in ('log', 'wood', 'planks', 'stripped_log', 'stripped_wood'):
        prefix = 'stripped_' if suffix.startswith('stripped_') else ''
        form = suffix.removeprefix(prefix)
        key = f'{prefix}{name}_{form}'
        item = f'wild_fruit_trees:{key}'
        model = f'wild_fruit_trees:block/{key}'
        lang[f'block.wild_fruit_trees.{key}'] = key.replace('_', ' ').title()
        if form == 'planks':
            variants = {'': dict(model=model)}
            block = dict(parent='minecraft:block/cube_all', textures=dict(all=f'{wood}_planks'))
        else:
            side = f'{wood}_stripped_log' if prefix else f'wild_fruit_trees:block/bark/{name}'
            end = side if form == 'wood' else f'{wood}_{prefix}log_top'
            block = dict(parent='minecraft:block/cube_column', textures=dict(side=side, end=end))
            variants = {'axis=y': dict(model=model), 'axis=x': dict(model=model, x=90, y=90),
                        'axis=z': dict(model=model, x=90)}
        write(f'{assets}/blockstates/{key}.json', dict(variants=variants))
        write(f'{assets}/models/block/{key}.json', block)
        write(f'{assets}/models/item/{key}.json', dict(parent=model))
        pool = dict(rolls=1, entries=[dict(type='minecraft:item', name=item)],
                    conditions=[{'condition': 'minecraft:survives_explosion'}])
        write(f'{data}/loot_tables/blocks/{key}.json', dict(type='minecraft:block', pools=[pool]))
        if form == 'wood':
            write(f'{data}/recipes/{key}.json', dict(type='minecraft:crafting_shaped', category='building',
                  pattern=['##', '##'], key={'#': dict(item=f'wild_fruit_trees:{prefix}{name}_log')},
                  result=dict(item=item, count=3)))
        elif form == 'planks':
            write(f'{data}/recipes/{key}.json', dict(type='minecraft:crafting_shapeless', category='building',
                  ingredients=[dict(tag=f'wild_fruit_trees:{name}_logs')], result=dict(item=item, count=4)))


def wood_tags(write):
    for kind in ('blocks', 'items'):
        for name in TREES:
            logs = [f'wild_fruit_trees:{prefix}{name}_{form}' for prefix in ('', 'stripped_') for form in ('log', 'wood')]
            write(f'data/wild_fruit_trees/tags/{kind}/{name}_logs.json', dict(values=logs))
        write(f'data/minecraft/tags/{kind}/logs_that_burn.json', dict(values=[f'#wild_fruit_trees:{n}_logs' for n in TREES]))
        write(f'data/minecraft/tags/{kind}/planks.json', dict(values=[f'wild_fruit_trees:{n}_planks' for n in TREES]))
        for tag, form in [('stripped_logs', 'log'), ('stripped_wood', 'wood')]:
            write(f'data/forge/tags/{kind}/{tag}.json', dict(values=[f'wild_fruit_trees:stripped_{n}_{form}' for n in TREES]))


def generate(out):
    def write(path, data):
        dest = out / path
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(data if isinstance(data, str) else json.dumps(data, indent=2) + '\n', encoding='utf8')

    assets = 'assets/wild_fruit_trees'
    lang = {}
    for name, tree in TREES.items():
        namespace, key = ('dynamictrees', 'apple_oak') if name == 'apple' else ('dtfruitsdelight', name)
        write(f'trees/wild_fruit_trees/families/{name}.json', dict(
            common_species=f'{namespace}:{key}', common_leaves=f'dtfruitsdelight:{name}',
            primitive_log=f'wild_fruit_trees:{name}_log', primitive_stripped_log=f'wild_fruit_trees:stripped_{name}_log',
            max_branch_radius=tree.max_radius))
        timber(write, lang, name)
        write(f'trees/{namespace}/species/{key}.json', species(name, tree))
        write(f'trees/{namespace}/jo_codes/{key}.txt', ''.join(
            f'{r}:{shape(tree, r, v)}\n' for r in range(2, 9) for v in range(4)))
        # Override only the 13 native add_features entries; leave lemon and fields alone.
        write(f'data/fruitsdelight/forge/biome_modifier/{name}.json', {'type': 'forge:none'})
        for prefix in ('', 'stripped_'):
            branch = f'{prefix}{name}_branch'
            wood = f'wild_fruit_trees:block/wood/{name}'
            bark = f'{wood}_stripped_log' if prefix else f'wild_fruit_trees:block/bark/{name}'
            textures = dict(bark=bark, rings=f'{wood}_{prefix}log_top')
            write(f'{assets}/blockstates/{branch}.json', {'variants': {'': {'model': f'wild_fruit_trees:block/{branch}'}}})
            write(f'{assets}/models/block/{branch}.json', dict(loader='dynamictrees:branch', textures=textures))
            lang[f'block.wild_fruit_trees.{branch}'] = ('Stripped ' if prefix else '') + name.title() + ' Branch'
            if not prefix:
                write(f'{assets}/models/item/{branch}.json', dict(parent='dynamictrees:item/branch', textures=textures))
            write(f'data/wild_fruit_trees/loot_tables/trees/branches/{prefix}{name}.json',
                  branch_loot(f'wild_fruit_trees:{prefix}{name}_log'))
    wood_tags(write)
    write(f'{assets}/lang/en_us.json', lang)
    for kind, prefix in [('blocks', ''), ('blocks', 'stripped_'), ('items', '')]:
        write(f'data/dynamictrees/tags/{kind}/{prefix}branches_that_burn.json',
              dict(values=[f'wild_fruit_trees:{prefix}{n}_branch' for n in TREES]))


if __name__ == '__main__':
    generate(Path(sys.argv[1]))
