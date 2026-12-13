#!/usr/bin/env python3
"""
把 1.20.1 Forge 写法的数据文件转成 1.21.1 NeoForge 的写法：挪目录、改内容。

    python tools/port121/data.py                      # 转 common 的 src/main/resources、src/generated/resources 和 neoforge 的 src/main/resources
    python tools/port121/data.py --root <资源根> ...   # 只转给定的资源根（下面有 data/ 或 assets/）
    python tools/port121/data.py <文件> ...            # 只转这几个文件（路径里要有 /data/ 或 /assets/）
    python tools/port121/data.py --replace <文件> ...  # 新目录里已有同名文件时覆盖（从 1.20.1 搬修复时用）
    python tools/port121/data.py --dry-run ...         # 只打印，不写

可以重复跑，已经是新写法的文件不会再动。每条规则单独计数；转不了的地方打印成「警告」，不改原样留着。
"""
import argparse
import json
import os
import re
import sys
from collections import Counter, defaultdict

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
DEFAULT_ROOTS = [os.path.join(REPO, 'common', 'src', 'main', 'resources'), os.path.join(REPO, 'common', 'src', 'generated', 'resources'),
                 os.path.join(REPO, 'neoforge', 'src', 'main', 'resources')]

SINGULAR_DIRS = {
    'advancements': 'advancement',
    'recipes': 'recipe',
    'loot_tables': 'loot_table',
    'structures': 'structure',
    'predicates': 'predicate',
    'item_modifiers': 'item_modifier',
    'functions': 'function',
}
SINGULAR_TAG_DIRS = {
    'blocks': 'block',
    'items': 'item',
    'entity_types': 'entity_type',
    'fluids': 'fluid',
    'game_events': 'game_event',
    'functions': 'function',
}

# forge: 标签在 NeoForge 1.21.1 上的名字（照 NeoForge 21.1 自带的 data/c/tags 逐个对过）。不在表里的按同名 c: 处理并报警告。
FORGE_TAG_RENAMES = {
    'forge:is_magic': 'neoforge:is_magic',
    'forge:cobblestone': 'c:cobblestones',
    'forge:glass': 'c:glass_blocks',
    'forge:leather': 'c:leathers',
    'forge:netherrack': 'c:netherracks',
    'forge:obsidian': 'c:obsidians',
    'forge:shears': 'c:tools/shear',
    'forge:stone': 'c:stones',
    'forge:string': 'c:strings',
    'forge:slimeballs': 'c:slime_balls',
    # 1.21.1 没有 c:armors/*，原版改用这四个标签决定能上哪些附魔
    'forge:armors/boots': 'minecraft:foot_armor',
    'forge:armors/chestplates': 'minecraft:chest_armor',
    'forge:armors/helmets': 'minecraft:head_armor',
    'forge:armors/leggings': 'minecraft:leg_armor',
}
FORGE_TAG_SAME = {
    'is_snowy', 'bosses', 'ores', 'ore_rates/dense', 'ores_in_ground/stone', 'ores_in_ground/netherrack',
    'ores/coal', 'ores/copper', 'ores/diamond', 'ores/emerald', 'ores/gold', 'ores/iron', 'ores/lapis',
    'ores/netherite_scrap', 'ores/quartz', 'ores/redstone',
    # 本模组自己的矿，照通用标签的习惯挂在 c:ores/ 下
    'ores/elemental', 'ores/fire_elemental', 'ores/water_elemental', 'ores/earth_elemental', 'ores/air_elemental',
    'ores/mithriline',
    'chests/wooden', 'dusts', 'dusts/glowstone', 'dusts/redstone', 'dyes/black', 'dyes/cyan', 'dyes/magenta',
    'dyes/yellow', 'ender_pearls', 'feathers', 'gems/diamond', 'gems/emerald', 'gems/lapis', 'gems/quartz',
    'ingots/gold', 'ingots/iron', 'nether_stars', 'nuggets/gold', 'raw_materials/copper', 'raw_materials/gold',
    'raw_materials/iron', 'rods/wooden', 'storage_blocks/lapis', 'tools',
}

CONDITION_TYPES = {
    'forge:item_exists': 'neoforge:item_exists',
    'forge:mod_loaded': 'neoforge:mod_loaded',
    'forge:tag_empty': 'neoforge:tag_empty',
    'forge:not': 'neoforge:not',
    'forge:and': 'neoforge:and',
    'forge:or': 'neoforge:or',
    'forge:true': 'neoforge:true',
    'forge:false': 'neoforge:false',
}
MODIFIER_TYPES = {
    'forge:add_features': 'neoforge:add_features',
    'forge:remove_features': 'neoforge:remove_features',
    'forge:add_spawns': 'neoforge:add_spawns',
    'forge:remove_spawns': 'neoforge:remove_spawns',
}
MODEL_LOADERS = {'forge:obj', 'forge:composite', 'forge:item_layers', 'forge:separate_transforms',
                 'forge:fluid_container', 'forge:elements', 'forge:empty'}
WRAPPED_PROVIDERS = {'minecraft:uniform', 'minecraft:biased_to_bottom', 'minecraft:clamped',
                     'minecraft:clamped_normal', 'minecraft:trapezoid'}
COOKING_TYPES = {'minecraft:smelting', 'minecraft:blasting', 'minecraft:smoking', 'minecraft:campfire_cooking'}
# 1.20.1 物品 NBT 里归原版管的键；1.21.1 上它们各自成了数据组件，不能塞进 custom_data
VANILLA_ITEM_NBT = {'Enchantments', 'StoredEnchantments', 'display', 'BlockEntityTag', 'EntityTag',
                    'AttributeModifiers', 'HideFlags', 'RepairCost', 'SkullOwner', 'CustomPotionEffects',
                    'CustomPotionColor', 'Trim', 'Fireworks', 'Explosion', 'pages', 'author', 'title'}


class Ctx:
    def __init__(self):
        self.hits = Counter()
        self.files = defaultdict(set)
        self.warnings = []
        self.cur = None

    def hit(self, rule, n=1):
        self.hits[rule] += n
        self.files[rule].add(self.cur)

    def warn(self, msg):
        self.warnings.append(f'{self.cur}: {msg}')


class Num:
    __slots__ = ('kind', 'value')

    def __init__(self, kind, value):
        self.kind = kind
        self.value = value


class SnbtError(ValueError):
    pass


def parse_snbt(text):
    pos = 0
    n = len(text)

    def ws():
        nonlocal pos
        while pos < n and text[pos].isspace():
            pos += 1

    def quoted():
        nonlocal pos
        q = text[pos]
        pos += 1
        out = []
        while pos < n:
            c = text[pos]
            if c == '\\':
                out.append(text[pos + 1])
                pos += 2
                continue
            if c == q:
                pos += 1
                return ''.join(out)
            out.append(c)
            pos += 1
        raise SnbtError('字符串没收尾')

    def bare():
        nonlocal pos
        start = pos
        while pos < n and (text[pos].isalnum() or text[pos] in '_-.+'):
            pos += 1
        if start == pos:
            raise SnbtError(f'第 {pos} 个字符读不懂')
        return text[start:pos]

    def scalar(word):
        low = word.lower()
        if low == 'true':
            return Num('b', 1)
        if low == 'false':
            return Num('b', 0)
        m = re.fullmatch(r'([-+]?\d+)([bBsSlL]?)', word)
        if m:
            kind = m.group(2).lower() or 'i'
            return Num(kind, int(m.group(1)))
        m = re.fullmatch(r'([-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?)([fFdD]?)', word)
        if m and ('.' in m.group(1) or m.group(2) or 'e' in m.group(1).lower()):
            return Num(m.group(2).lower() or 'd', float(m.group(1)))
        return word

    def value():
        nonlocal pos
        ws()
        if pos >= n:
            raise SnbtError('意外结束')
        c = text[pos]
        if c == '{':
            pos += 1
            out = {}
            ws()
            if pos < n and text[pos] == '}':
                pos += 1
                return out
            while True:
                ws()
                key = quoted() if text[pos] in '"\'' else bare()
                ws()
                if text[pos] != ':':
                    raise SnbtError('缺冒号')
                pos += 1
                out[key] = value()
                ws()
                if text[pos] == ',':
                    pos += 1
                    continue
                if text[pos] == '}':
                    pos += 1
                    return out
                raise SnbtError('复合标签没收尾')
        if c == '[':
            pos += 1
            ws()
            if re.match(r'[BIL];', text[pos:pos + 2]):
                raise SnbtError('不处理定长数组')
            out = []
            if pos < n and text[pos] == ']':
                pos += 1
                return out
            while True:
                out.append(value())
                ws()
                if text[pos] == ',':
                    pos += 1
                    continue
                if text[pos] == ']':
                    pos += 1
                    return out
                raise SnbtError('列表没收尾')
        if c in '"\'':
            return quoted()
        return scalar(bare())

    result = value()
    ws()
    if pos != n:
        raise SnbtError('结尾有多余内容')
    return result


def json_to_nbt(v):
    # Forge 1.20.1 读 JSON 对象形式的 nbt 时，是把 JSON 原文当 SNBT 解析的，数的类型按 SNBT 规则定
    if isinstance(v, bool):
        return Num('b', 1 if v else 0)
    if isinstance(v, int):
        return Num('i' if -2 ** 31 <= v < 2 ** 31 else 'l', v)
    if isinstance(v, float):
        return Num('d', v)
    if isinstance(v, dict):
        return {k: json_to_nbt(x) for k, x in v.items()}
    if isinstance(v, list):
        return [json_to_nbt(x) for x in v]
    return v


def has_numbers(v):
    if isinstance(v, Num):
        return True
    if isinstance(v, dict):
        return any(has_numbers(x) for x in v.values())
    if isinstance(v, list):
        return any(has_numbers(x) for x in v)
    return False


def nbt_plain(v):
    if isinstance(v, dict):
        return {k: nbt_plain(x) for k, x in v.items()}
    if isinstance(v, list):
        return [nbt_plain(x) for x in v]
    if isinstance(v, Num):
        return v.value
    return v


def to_snbt(v):
    if isinstance(v, dict):
        return '{' + ','.join(f'{snbt_key(k)}:{to_snbt(x)}' for k, x in v.items()) + '}'
    if isinstance(v, list):
        return '[' + ','.join(to_snbt(x) for x in v) + ']'
    if isinstance(v, Num):
        suffix = {'i': '', 'd': 'd'}.get(v.kind, v.kind)
        return f'{v.value}{suffix}'
    return '"' + str(v).replace('\\', '\\\\').replace('"', '\\"') + '"'


def snbt_key(k):
    return k if re.fullmatch(r'[A-Za-z0-9._+-]+', k) else '"' + k.replace('\\', '\\\\').replace('"', '\\"') + '"'


def read_nbt(raw):
    if isinstance(raw, str):
        return parse_snbt(raw)
    if isinstance(raw, dict):
        return json_to_nbt(raw)
    raise SnbtError('nbt 既不是字符串也不是对象')


def custom_data_value(nbt):
    # custom_data 写成 JSON 对象时数会被读成最窄的类型（3 变成 byte），带数的一律写成 SNBT 字符串
    return to_snbt(nbt) if has_numbers(nbt) else nbt_plain(nbt)


def nbt_to_components(ctx, raw):
    """1.20.1 物品 NBT -> 1.21.1 数据组件；认得的原版键换成对应组件，其余进 custom_data，键名不动。"""
    try:
        nbt = read_nbt(raw)
    except SnbtError as e:
        ctx.warn(f'nbt 解析不了（{e}），原样留着：{raw!r}')
        return None
    if not isinstance(nbt, dict):
        ctx.warn(f'nbt 不是复合标签：{raw!r}')
        return None
    comps = {}
    rest = {}
    for k, v in nbt.items():
        if k == 'Potion' and isinstance(v, str):
            comps['minecraft:potion_contents'] = {'potion': v}
        elif k == 'Damage' and isinstance(v, Num):
            comps['minecraft:damage'] = v.value
        elif k == 'CustomModelData' and isinstance(v, Num):
            comps['minecraft:custom_model_data'] = v.value
        elif k == 'Unbreakable' and isinstance(v, Num):
            if v.value:
                comps['minecraft:unbreakable'] = {}
        else:
            if k in VANILLA_ITEM_NBT:
                ctx.warn(f'nbt 里的原版键 {k} 没有自动换成数据组件，先放进了 custom_data，要手改')
            rest[k] = v
    if rest:
        comps['minecraft:custom_data'] = custom_data_value(rest)
    return comps


def rename_key(d, old, new):
    """原地改键名，保持键的顺序。"""
    items = [(new if k == old else k, v) for k, v in d.items()]
    d.clear()
    d.update(items)


def insert_after(d, after, key, value):
    items = list(d.items())
    idx = next((i for i, (k, _) in enumerate(items) if k == after), len(items) - 1)
    items.insert(idx + 1, (key, value))
    d.clear()
    d.update(items)


def map_forge_tag(ctx, name):
    path = name[len('forge:'):]
    if name in FORGE_TAG_RENAMES:
        return FORGE_TAG_RENAMES[name]
    if path not in FORGE_TAG_SAME:
        ctx.warn(f'{name} 不在对照表里，先按 c:{path} 处理，要核对 NeoForge 有没有这个通用标签')
        ctx.hit('forge 标签不在对照表（按同名 c: 处理）')
    return 'c:' + path


def walk(o, fn):
    """深度优先，先处理子节点再处理自己；fn(dict) 原地改。"""
    if isinstance(o, dict):
        for v in list(o.values()):
            walk(v, fn)
        fn(o)
    elif isinstance(o, list):
        for v in o:
            walk(v, fn)


def fix_forge_tag_refs(ctx, o):
    def str_fix(s, as_tag_field):
        if s.startswith('#forge:'):
            ctx.hit('forge 标签引用改名')
            return '#' + map_forge_tag(ctx, s[1:])
        if as_tag_field and s.startswith('forge:'):
            ctx.hit('forge 标签引用改名')
            return map_forge_tag(ctx, s)
        return s

    def rec(x, key=None):
        if isinstance(x, dict):
            for k, v in list(x.items()):
                if isinstance(v, str):
                    x[k] = str_fix(v, k == 'tag')
                else:
                    rec(v, k)
        elif isinstance(x, list):
            for i, v in enumerate(x):
                if isinstance(v, str):
                    x[i] = str_fix(v, False)
                else:
                    rec(v, key)
    rec(o)


# 1.20.3 以后改了注册名的原版物品 / 方块（只换整串相等的值）
VANILLA_ID_RENAMES = {
    'minecraft:grass': 'minecraft:short_grass',
    'minecraft:scute': 'minecraft:turtle_scute',
}
# 1.21 原版删掉、由通用标签接替的物品标签
VANILLA_TAG_RENAMES = {
    'minecraft:music_discs': 'c:music_discs',
}


def fix_vanilla_ids(ctx, o):
    def rec(x):
        items = x.items() if isinstance(x, dict) else enumerate(x) if isinstance(x, list) else ()
        for k, v in list(items):
            if isinstance(v, str) and v in VANILLA_ID_RENAMES:
                x[k] = VANILLA_ID_RENAMES[v]
                ctx.hit('原版改名的物品 / 方块 id')
            elif isinstance(v, str) and v.startswith('#') and v[1:] in VANILLA_TAG_RENAMES:
                x[k] = '#' + VANILLA_TAG_RENAMES[v[1:]]
                ctx.hit('原版删掉的标签引用改通用标签')
            elif isinstance(v, (dict, list)):
                rec(v)
    rec(o)


def fix_condition_list(ctx, conds):
    def rec(c):
        if isinstance(c, list):
            for x in c:
                rec(x)
            return
        if not isinstance(c, dict):
            return
        t = c.get('type')
        if t in CONDITION_TYPES:
            c['type'] = CONDITION_TYPES[t]
            ctx.hit('条件类型 forge:→neoforge:')
        rec(c.get('value'))
        rec(c.get('values'))
    rec(conds)


def fix_conditions(ctx, o, category):
    if not isinstance(o, dict):
        return
    if 'forge:conditions' in o:
        rename_key(o, 'forge:conditions', 'neoforge:conditions')
        ctx.hit('条件键 forge:conditions→neoforge:conditions')
    if category in ('recipe', 'advancement') and isinstance(o.get('conditions'), list) \
            and all(isinstance(c, dict) and 'type' in c for c in o['conditions']):
        rename_key(o, 'conditions', 'neoforge:conditions')
        ctx.hit('条件键 conditions→neoforge:conditions')
    if 'neoforge:conditions' in o:
        fix_condition_list(ctx, o['neoforge:conditions'])


def fix_stack(ctx, st, rule):
    """{"item", "count", "nbt"} -> {"id", "count", "components"}"""
    if not isinstance(st, dict):
        return
    if 'item' in st and 'id' not in st:
        rename_key(st, 'item', 'id')
        ctx.hit(rule)
    if 'nbt' in st:
        comps = nbt_to_components(ctx, st['nbt'])
        if comps is not None:
            merged = dict(st.get('components') or {})
            merged.update(comps)
            if 'components' in st:
                del st['nbt']
                st['components'] = merged
            else:
                rename_key(st, 'nbt', 'components')
                st['components'] = merged
            ctx.hit(rule.split(' ')[0] + ' nbt→components')


def fix_item_predicate(ctx, p):
    if not isinstance(p, dict):
        return
    if 'tag' in p:
        tag = p['tag']
        if 'items' in p:
            ctx.warn(f'物品谓词同时有 items 和 tag（{tag}），1.21.1 写不出「两者都要满足」，只留了 tag')
        rename_key(p, 'tag', 'items')
        p['items'] = '#' + tag
        ctx.hit('物品谓词 tag→items:#')
    preds = {}
    if 'nbt' in p:
        raw = p.pop('nbt')
        preds['minecraft:custom_data'] = raw if isinstance(raw, str) else to_snbt(json_to_nbt(raw))
        try:
            keys = read_nbt(raw).keys()
            bad = [k for k in keys if k in VANILLA_ITEM_NBT or k in ('Potion', 'Damage')]
            if bad:
                ctx.warn(f'物品谓词的 nbt 里有原版键 {bad}，换成 custom_data 后对不上，要手改')
        except (SnbtError, AttributeError):
            pass
        ctx.hit('物品谓词 nbt→predicates.custom_data')
    for old, new in (('enchantments', 'minecraft:enchantments'), ('stored_enchantments', 'minecraft:stored_enchantments')):
        if old in p:
            lst = []
            for e in p.pop(old):
                e = dict(e)
                if 'enchantment' in e:
                    rename_key(e, 'enchantment', 'enchantments')
                lst.append(e)
            preds[new] = lst
            ctx.hit('物品谓词 enchantments→predicates')
    if 'potion' in p:
        preds['minecraft:potion_contents'] = p.pop('potion')
        ctx.hit('物品谓词 potion→predicates')
    if 'durability' in p:
        preds['minecraft:damage'] = {'durability': p.pop('durability')}
        ctx.hit('物品谓词 durability→predicates')
    if preds:
        merged = dict(p.get('predicates') or {})
        merged.update(preds)
        p['predicates'] = merged


def fix_location_predicate(ctx, p):
    if not isinstance(p, dict):
        return
    for old, new in (('structure', 'structures'), ('biome', 'biomes')):
        if old in p and new not in p:
            rename_key(p, old, new)
            ctx.hit('位置谓词 structure/biome→复数')
    blk = p.get('block')
    if isinstance(blk, dict) and 'tag' in blk:
        rename_key(blk, 'tag', 'blocks')
        blk['blocks'] = '#' + blk['blocks']
        ctx.hit('方块谓词 tag→blocks:#')
    fl = p.get('fluid')
    if isinstance(fl, dict):
        if 'tag' in fl:
            rename_key(fl, 'tag', 'fluids')
            fl['fluids'] = '#' + fl['fluids']
            ctx.hit('流体谓词 tag→fluids:#')
        elif 'fluid' in fl:
            rename_key(fl, 'fluid', 'fluids')
            ctx.hit('流体谓词 fluid→fluids')


def fix_entity_predicate(ctx, p):
    if not isinstance(p, dict):
        return
    for k in ('location', 'stepping_on'):
        fix_location_predicate(ctx, p.get(k))
    eq = p.get('equipment')
    if isinstance(eq, dict):
        for v in eq.values():
            fix_item_predicate(ctx, v)
    for k in ('vehicle', 'passenger', 'targeted_entity'):
        fix_entity_predicate(ctx, p.get(k))


def fix_loot_condition(ctx, c):
    """对一个带 "condition" 键的对象做 1.21.1 的改名。"""
    t = c.get('condition')
    if t == 'minecraft:random_chance_with_looting':
        chance = c.get('chance', 0)
        mult = c.get('looting_multiplier', 0)
        items = []
        for k, v in c.items():
            if k == 'condition':
                items.append((k, 'minecraft:random_chance_with_enchanted_bonus'))
            elif k == 'chance':
                items.append(('enchanted_chance', {'type': 'minecraft:linear', 'base': round(chance + mult, 10),
                                                   'per_level_above_first': mult}))
                items.append(('enchantment', 'minecraft:looting'))
                items.append(('unenchanted_chance', chance))
            elif k == 'looting_multiplier':
                continue
            else:
                items.append((k, v))
        c.clear()
        c.update(items)
        ctx.hit('战利品条件 random_chance_with_looting→random_chance_with_enchanted_bonus')
    elif t == 'minecraft:match_tool':
        fix_item_predicate(ctx, c.get('predicate'))
    elif t == 'minecraft:entity_properties':
        fix_entity_predicate(ctx, c.get('predicate'))
    elif t == 'minecraft:location_check':
        fix_location_predicate(ctx, c.get('predicate'))


def fix_loot_function(ctx, f):
    t = f.get('function')
    if t == 'minecraft:looting_enchant':
        f['function'] = 'minecraft:enchanted_count_increase'
        insert_after(f, 'count' if 'count' in f else 'function', 'enchantment', 'minecraft:looting')
        ctx.hit('战利品函数 looting_enchant→enchanted_count_increase')
    elif t == 'minecraft:copy_nbt':
        f['function'] = 'minecraft:copy_custom_data'
        for op in f.get('ops', []):
            tgt = op.get('target', '')
            if isinstance(tgt, str) and tgt.split('.')[0].split('[')[0] in VANILLA_ITEM_NBT:
                ctx.warn(f'copy_nbt 写到物品 NBT 的 {tgt}，1.21.1 上会落进 custom_data.{tgt}，原版不再从这里读')
        ctx.hit('战利品函数 copy_nbt→copy_custom_data')
    elif t == 'minecraft:set_nbt':
        f['function'] = 'minecraft:set_custom_data'
        ctx.hit('战利品函数 set_nbt→set_custom_data')
    elif t == 'minecraft:enchant_with_levels':
        if 'treasure' in f:
            treasure = f.pop('treasure')
            if treasure:
                f['options'] = '#minecraft:on_random_loot'
            ctx.hit('战利品函数 enchant_with_levels treasure→options')
    elif t == 'minecraft:enchant_randomly':
        if 'enchantments' in f:
            rename_key(f, 'enchantments', 'options')
            ctx.hit('战利品函数 enchant_randomly enchantments→options')


def fix_loot(ctx, o):
    def fn(d):
        if 'condition' in d and isinstance(d['condition'], str):
            fix_loot_condition(ctx, d)
        if 'function' in d and isinstance(d['function'], str):
            fix_loot_function(ctx, d)
        if d.get('type') == 'minecraft:loot_table' and 'name' in d and 'value' not in d:
            rename_key(d, 'name', 'value')
            ctx.hit('战利品条目 loot_table 的 name→value')
    walk(o, fn)


def fix_recipe(ctx, o):
    if not isinstance(o, dict):
        return
    t = o.get('type')
    res = o.get('result')
    if isinstance(res, str) and (t in COOKING_TYPES or t == 'minecraft:stonecutting'):
        st = {'id': res}
        if t == 'minecraft:stonecutting' and 'count' in o:
            st['count'] = o.pop('count')
        o['result'] = st
        ctx.hit('配方结果 字符串→{id}')
    elif isinstance(res, dict):
        fix_stack(ctx, res, '配方结果 item→id')
    if t == 'essentialcraft5:ore_smelting' and isinstance(o.get('output'), dict) and 'tag' not in o['output']:
        fix_stack(ctx, o['output'], '矿石冶炼 output item→id')
    if t == 'essentialcraft5:magician_table_keep_nbt' and isinstance(o.get('set_nbt'), dict):
        nbt = json_to_nbt(o['set_nbt'])
        if has_numbers(nbt):
            # 写成对象的话，1.21.1 的 CompoundTag 编解码器会把 3 读成 byte，和进度谓词里的 int 对不上
            o['set_nbt'] = to_snbt(nbt)
            ctx.hit('魔术师台 set_nbt 对象→SNBT 字符串')

    def fn(d):
        tt = d.get('type')
        if tt in ('forge:nbt', 'forge:partial_nbt'):
            comps = nbt_to_components(ctx, d.get('nbt'))
            if comps is None:
                return
            items = d.get('items', d.get('item'))
            strict = tt == 'forge:nbt'
            d.clear()
            d['type'] = 'neoforge:components'
            d['items'] = items
            d['components'] = comps
            if strict:
                d['strict'] = True
            ctx.hit('原料 forge:nbt/partial_nbt→neoforge:components')
    walk(o, fn)


def fix_advancement(ctx, o):
    if not isinstance(o, dict):
        return
    disp = o.get('display')
    if isinstance(disp, dict) and isinstance(disp.get('icon'), dict):
        fix_stack(ctx, disp['icon'], '进度图标 item→id')
    crit = o.get('criteria')
    if isinstance(crit, dict):
        for c in crit.values():
            cond = c.get('conditions') if isinstance(c, dict) else None
            if not isinstance(cond, dict):
                continue
            if isinstance(cond.get('items'), list):
                for p in cond['items']:
                    fix_item_predicate(ctx, p)
            if isinstance(cond.get('item'), dict):
                fix_item_predicate(ctx, cond['item'])
            for k in ('entity', 'player', 'killer', 'source', 'parent', 'partner', 'child', 'projectile',
                      'shooter', 'villager', 'zombie', 'bystander', 'lightning'):
                v = cond.get(k)
                if isinstance(v, dict) and 'condition' not in v:
                    fix_entity_predicate(ctx, v)
            fix_loot(ctx, cond)


def flatten_providers(ctx, o):
    def fn(d):
        if set(d.keys()) == {'type', 'value'} and d['type'] in WRAPPED_PROVIDERS \
                and isinstance(d['value'], dict) and 'type' not in d['value']:
            inner = d.pop('value')
            d.update(inner)
            ctx.hit('整数/浮点提供器去掉 value 一层')
    walk(o, fn)


def fix_biome_modifier(ctx, o):
    if isinstance(o, dict) and o.get('type') in MODIFIER_TYPES:
        o['type'] = MODIFIER_TYPES[o['type']]
        ctx.hit('群系修改器类型 forge:→neoforge:')


def fix_model(ctx, o):
    if not isinstance(o, dict):
        return
    if o.get('loader') in MODEL_LOADERS:
        o['loader'] = 'neoforge:' + o['loader'][len('forge:'):]
        ctx.hit('模型 loader forge:→neoforge:')
    par = o.get('parent')
    if isinstance(par, str) and par.startswith('forge:'):
        o['parent'] = 'neoforge:' + par[len('forge:'):]
        ctx.hit('模型 parent forge:→neoforge:')


def new_data_parts(ctx, parts):
    """parts 是 data/ 之后的各段（含文件名），返回新的各段。"""
    p = list(parts)
    if len(p) < 2:
        return p
    if p[0] == 'forge' and p[1] == 'loot_modifiers':
        ctx.hit('目录 data/forge/loot_modifiers→data/neoforge/loot_modifiers')
        return ['neoforge'] + p[1:]
    if p[0] == 'forge' and p[1] == 'tags' and len(p) >= 4 and p[-1].endswith('.json'):
        reg = SINGULAR_TAG_DIRS.get(p[2], p[2])
        sub = 3
        if p[2] == 'worldgen':
            reg = 'worldgen/' + p[3]
            sub = 4
        name = 'forge:' + '/'.join(p[sub:])[:-len('.json')]
        new = map_forge_tag(ctx, name)
        ns, path = new.split(':', 1)
        ctx.hit('forge 标签文件挪到新命名空间')
        return [ns, 'tags'] + reg.split('/') + (path + '.json').split('/')
    if len(p) >= 3 and p[1] == 'forge' and p[2] in ('biome_modifier', 'structure_modifier'):
        p[1] = 'neoforge'
        ctx.hit('目录 forge/biome_modifier→neoforge/biome_modifier')
    if p[1] == 'tags' and len(p) >= 4 and p[2] in ('item', 'items') and p[-1].endswith('.json'):
        name = p[0] + ':' + '/'.join(p[3:])[:-len('.json')]
        if name in VANILLA_TAG_RENAMES:
            ns, path = VANILLA_TAG_RENAMES[name].split(':', 1)
            ctx.hit('原版删掉的标签文件挪到通用标签')
            return [ns, 'tags', 'item'] + (path + '.json').split('/')
    if p[1] in SINGULAR_DIRS:
        ctx.hit(f'目录 {p[1]}→{SINGULAR_DIRS[p[1]]}')
        p[1] = SINGULAR_DIRS[p[1]]
    if p[1] == 'tags' and len(p) >= 3 and p[2] in SINGULAR_TAG_DIRS:
        ctx.hit(f'目录 tags/{p[2]}→tags/{SINGULAR_TAG_DIRS[p[2]]}')
        p[2] = SINGULAR_TAG_DIRS[p[2]]
    return p


def convert_json(ctx, kind, parts, o):
    if kind == 'assets':
        if len(parts) >= 3 and parts[1] == 'models':
            fix_model(ctx, o)
        return
    cat = parts[1] if len(parts) > 1 else ''
    fix_conditions(ctx, o, cat)
    fix_forge_tag_refs(ctx, o)
    fix_vanilla_ids(ctx, o)
    if cat == 'recipe':
        fix_recipe(ctx, o)
    elif cat == 'advancement':
        fix_advancement(ctx, o)
    elif cat in ('loot_table', 'loot_modifiers'):
        fix_loot(ctx, o)
    elif cat in ('worldgen', 'dimension_type', 'dimension'):
        flatten_providers(ctx, o)
    elif cat == 'neoforge' and len(parts) > 2 and parts[2] in ('biome_modifier', 'structure_modifier'):
        fix_biome_modifier(ctx, o)


def split_root(path, root=None):
    """返回 (资源根, 'data'|'assets', data/ 或 assets/ 之后的各段)。没给资源根时取路径里第一个 /data/ 或 /assets/。"""
    norm = os.path.abspath(path).replace('\\', '/')
    if root is not None:
        rel = os.path.relpath(norm, root).replace('\\', '/').split('/')
        return root, rel[0], rel[1:]
    m = re.search(r'/(data|assets)/', norm)
    if not m:
        return None, None, None
    return norm[:m.start()], m.group(1), norm[m.end():].split('/')


def dump(o, like):
    text = json.dumps(o, indent=2, ensure_ascii=False)
    eol = '\r\n' if '\r\n' in like else '\n'
    if like.rstrip('\r\n') != like:
        text += '\n'
    return text.replace('\n', eol)


def merge_tags(ctx, dst_text, src_obj):
    dst = json.loads(dst_text)
    vals = list(dst.get('values', []))
    for v in src_obj.get('values', []):
        if v not in vals:
            vals.append(v)
    dst['values'] = vals
    if src_obj.get('replace'):
        dst['replace'] = True
    ctx.hit('标签文件合并进已有文件')
    return dst


class Runner:
    def __init__(self, dry, replace=False):
        self.ctx = Ctx()
        self.dry = dry
        self.replace = replace
        self.moved = []
        self.changed = []
        self.errors = []
        self.emptied = set()

    def process(self, path, root=None):
        ctx = self.ctx
        root, kind, parts = split_root(path, root)
        if root is None:
            self.errors.append(f'{path}: 路径里没有 /data/ 或 /assets/')
            return
        rel = kind + '/' + '/'.join(parts)
        ctx.cur = rel
        if kind == 'assets' and not path.endswith('.json'):
            return
        new_parts = new_data_parts(ctx, parts) if kind == 'data' else parts
        new_rel = kind + '/' + '/'.join(new_parts)
        dst = os.path.join(root, *new_rel.split('/'))
        src = os.path.join(root, *rel.split('/'))
        moved = new_rel != rel
        ctx.cur = new_rel

        if not path.endswith('.json'):
            if moved:
                self._move_raw(src, dst, rel, new_rel)
            return

        with open(src, encoding='utf-8', newline='') as fh:
            raw = fh.read()
        try:
            o = json.loads(raw)
        except json.JSONDecodeError as e:
            self.errors.append(f'{rel}: JSON 解析失败：{e}')
            return
        before = json.dumps(o, sort_keys=False)
        convert_json(ctx, kind, new_parts, o)
        changed = json.dumps(o, sort_keys=False) != before

        if moved and os.path.exists(dst):
            with open(dst, encoding='utf-8', newline='') as fh:
                dst_raw = fh.read()
            if len(new_parts) > 1 and new_parts[1] == 'tags':
                o = merge_tags(ctx, dst_raw, o)
                text = dump(o, dst_raw)
                self._write(dst, text)
                self._remove(src)
                self.moved.append((rel, new_rel))
                self.changed.append(new_rel)
                return
            if not self.replace:
                self.errors.append(f'{rel}: 目标 {new_rel} 已存在，没动（要覆盖加 --replace）')
                return
            self._write(dst, dump(o, raw))
            self._remove(src)
            self.moved.append((rel, new_rel))
            self.changed.append(new_rel)
            return
        if changed:
            self.changed.append(new_rel)
        if moved:
            self.moved.append((rel, new_rel))
        if changed:
            self._write(dst, dump(o, raw))
            if moved:
                self._remove(src)
        elif moved:
            self._move_raw(src, dst, rel, new_rel, record=False)

    def _move_raw(self, src, dst, rel, new_rel, record=True):
        if os.path.exists(dst):
            self.errors.append(f'{rel}: 目标 {new_rel} 已存在，没动')
            return
        if record:
            self.moved.append((rel, new_rel))
        if self.dry:
            return
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        os.replace(src, dst)
        self.emptied.add(os.path.dirname(src))

    def _write(self, dst, text):
        if self.dry:
            return
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        with open(dst, 'w', encoding='utf-8', newline='') as fh:
            fh.write(text)

    def _remove(self, src):
        if self.dry:
            return
        os.remove(src)
        self.emptied.add(os.path.dirname(src))

    def prune(self, roots):
        stop = {os.path.abspath(r) for r in roots}
        for d in sorted(self.emptied, key=len, reverse=True):
            d = os.path.abspath(d)
            while d not in stop and os.path.isdir(d) and not os.listdir(d):
                os.rmdir(d)
                d = os.path.dirname(d)


def convert_for(path, o):
    """tools/gen 下的生成脚本写文件前调：表还是按 1.20.1 写的，按要写到的路径原地转成 1.21.1 写法，返回同一个对象。"""
    root, kind, parts = split_root(path)
    if root is None:
        raise ValueError(f'{path}: 路径里没有 /data/ 或 /assets/')
    ctx = Ctx()
    ctx.cur = path
    convert_json(ctx, kind, new_data_parts(ctx, parts) if kind == 'data' else parts, o)
    for w in ctx.warnings:
        print('警告', w)
    return o


def iter_tree(root):
    for kind in ('data', 'assets'):
        base = os.path.join(root, kind)
        if not os.path.isdir(base):
            continue
        for d, dirs, files in os.walk(base):
            dirs.sort()
            for f in sorted(files):
                yield os.path.join(d, f)


def main():
    ap = argparse.ArgumentParser(description='1.20.1 Forge 数据文件转 1.21.1 NeoForge')
    ap.add_argument('files', nargs='*', help='只转这几个文件')
    ap.add_argument('--root', action='append', help='资源根（下面有 data/ 或 assets/），可给多个')
    ap.add_argument('--dry-run', action='store_true', help='只打印，不写')
    ap.add_argument('--replace', action='store_true',
                    help='新目录里已有同名文件时用转好的旧文件覆盖它（搬 1.20.1 的修复时用；标签文件总是合并）')
    ap.add_argument('-v', '--verbose', action='store_true', help='逐个列出挪了和改了的文件')
    args = ap.parse_args()

    run = Runner(args.dry_run, args.replace)
    roots = []
    if args.files:
        paths = [os.path.abspath(p) for p in args.files]
        for p in paths:
            if not os.path.isfile(p):
                run.errors.append(f'{p}: 不是文件')
        paths = [p for p in paths if os.path.isfile(p)]
        roots = sorted({split_root(p)[0] for p in paths if split_root(p)[0]})
        for p in paths:
            run.process(p)
    else:
        roots = [os.path.abspath(r).replace('\\', '/') for r in (args.root or DEFAULT_ROOTS)]
        paths = []
        for r in roots:
            found = list(iter_tree(r))
            paths += found
            for p in found:
                run.process(p, r)
    if not args.dry_run:
        run.prune([os.path.join(r, k) for r in roots for k in ('data', 'assets')])

    ctx = run.ctx
    print(('（试跑，没写）' if args.dry_run else '') + f'看了 {len(paths)} 个文件，挪目录 {len(run.moved)} 个，改内容 {len(set(run.changed))} 个')
    width = max([len(k) for k in ctx.hits] + [4])
    for rule in sorted(ctx.hits):
        print(f'  {rule.ljust(width)}  {ctx.hits[rule]:5d} 处  {len(ctx.files[rule]):5d} 个文件')
    if args.verbose:
        for a, b in run.moved:
            print('  挪', a, '->', b)
        for c in sorted(set(run.changed)):
            print('  改', c)
    for w in ctx.warnings:
        print('警告', w)
    for e in run.errors:
        print('错误', e)
    return 1 if run.errors else 0


if __name__ == '__main__':
    sys.exit(main())
