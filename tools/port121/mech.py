"""1.20.1 Forge -> 1.21.1 NeoForge 的机械替换：只做形状确定、不用看语义的改写，其余留给手改。

用法:
  python -X utf8 tools/port121/mech.py                     改 common 和 neoforge 两个模块的 src/main/java
  python -X utf8 tools/port121/mech.py <文件或目录> ...       只改这些（类的继承关系仍按整个源码根算）
  --groups base,rename,...   只跑这几组（默认全部，顺序固定：base rename holder tick blockentity entity override menu result itemdata capability）
  --dry                      只统计不写
  --root DIR                 源码根，可给多次；默认 common/src/main/java 和 neoforge/src/main/java
  --exclude 前缀              跳过这些文件（相对源码根的路径前缀，可给多次）

原地改写，幂等：对改过的源码再跑一遍零改动。打印每条规则的命中数，以及看见了但形状不对、没改的地方。
"""
import argparse
import collections
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_ROOTS = [os.path.normpath(os.path.join(HERE, '..', '..', m, 'src', 'main', 'java')) for m in ('common', 'neoforge')]
GROUPS = ['base', 'rename', 'holder', 'tick', 'blockentity', 'entity', 'override', 'menu', 'result', 'itemdata',
          'capability']


# ---------------------------------------------------------------- 源码小工具

TOKENS = re.compile(r'//[^\n]*|/\*.*?(?:\*/|\Z)|"""(?:.*?)(?:"""|\Z)|"(?:\\.|[^"\\\n])*"?|\'(?:\\.|[^\'\\\n])*\'?',
                    re.S)
_mask_cache = {}


def _blank(m):
    t = m.group(0)
    if t.startswith('//') or t.startswith('/*'):
        return re.sub(r'[^\n]', ' ', t)
    q = 3 if t.startswith('"""') else 1
    inner = t[q:-q] if len(t) >= 2 * q and t.endswith(t[:q]) else t[q:]
    tail = t[q + len(inner):]
    return t[:q] + re.sub(r'[^\n]', ' ', inner) + tail


def mask(text):
    """注释、字符串、字符字面量换成空格（换行保留），长度不变，下标和原文一一对应。"""
    r = _mask_cache.get(text)
    if r is None:
        if len(_mask_cache) > 64:
            _mask_cache.clear()
        r = _mask_cache[text] = TOKENS.sub(_blank, text)
    return r


PAIRS = {'(': ')', '[': ']', '{': '}', '<': '>'}


def close_of(s, i):
    """s[i] 是开括号，返回配对的闭括号下标（s 应已 mask）；尖括号只数尖括号。"""
    o = s[i]
    c = PAIRS[o]
    depth = 0
    for k in range(i, len(s)):
        ch = s[k]
        if ch == o:
            depth += 1
        elif ch == c:
            depth -= 1
            if depth == 0:
                return k
    return -1


def split_top(s, seps):
    """按顶层的分隔符切开（seps 是字符串列表，如 [','] 或 ['||']），返回 [(起, 止)] 区间。"""
    res, depth, start, i, n = [], 0, 0, 0, len(s)
    while i < n:
        ch = s[i]
        if ch in '([{':
            depth += 1
        elif ch in ')]}':
            depth -= 1
        elif depth == 0:
            hit = next((sp for sp in seps if s.startswith(sp, i)), None)
            if hit:
                res.append((start, i))
                i += len(hit)
                start = i
                continue
        i += 1
    res.append((start, n))
    return res


def word(name):
    return re.compile(r'(?<![\w.$])' + re.escape(name) + r'\b')


def uses(masked_body, name):
    return bool(word(name).search(masked_body))


def line_start(text, i):
    return text.rfind('\n', 0, i) + 1


def line_end(text, i):
    j = text.find('\n', i)
    return len(text) if j < 0 else j + 1


# ---------------------------------------------------------------- import 管理

IMPORT_LINE = re.compile(r'^import\s+(static\s+)?([\w.]+)(\.\*)?\s*;[ \t]*\r?\n', re.M)


def imports_of(text):
    single, wild = {}, []
    for m in IMPORT_LINE.finditer(text):
        if m.group(1):
            continue
        if m.group(3):
            wild.append(m.group(2))
        else:
            single[m.group(2).rsplit('.', 1)[-1]] = m.group(2)
    return single, wild


def package_of(text):
    m = re.search(r'^package\s+([\w.]+)\s*;', text, re.M)
    return m.group(1) if m else ''


def body_without_imports(text):
    return IMPORT_LINE.sub(lambda m: '\n', mask(text))


def add_import(text, fqn):
    simple = fqn.rsplit('.', 1)[-1]
    single, wild = imports_of(text)
    if single.get(simple) == fqn:
        return text, False
    if simple in single:
        return text, False
    pkg = fqn.rsplit('.', 1)[0]
    if package_of(text) == pkg or pkg in wild:
        return text, False
    nl = '\n'
    line = 'import %s;%s' % (fqn, nl)
    ms = list(IMPORT_LINE.finditer(text))
    if ms:
        # 插在字典序该在的位置（只在非 static 的 import 里找），找不到就接在最后一条后面
        pos = ms[-1].end()
        for m in ms:
            if not m.group(1) and m.group(2) > fqn:
                pos = m.start()
                break
        return text[:pos] + line + text[pos:], True
    m = re.search(r'^package\s+[\w.]+\s*;[ \t]*\r?\n', text, re.M)
    pos = m.end() if m else 0
    return text[:pos] + nl + line + text[pos:], True


def drop_import(text, fqn):
    rx = re.compile(r'^import\s+' + re.escape(fqn) + r'\s*;[ \t]*\r?\n', re.M)
    return rx.subn('', text)


def drop_unused_import(text, fqn):
    simple = fqn.rsplit('.', 1)[-1]
    if uses(body_without_imports(text), simple):
        return text, 0
    # 文档注释里 {@link X} 还要靠这条 import
    if re.search(r'(?:\{@link(?:plain)?|@see|@throws)\s+%s\b' % re.escape(simple), text):
        return text, 0
    return drop_import(text, fqn)


def dedupe_imports(text):
    seen = set()

    def f(m):
        key = m.group(0).strip()
        if key in seen:
            return ''
        seen.add(key)
        return m.group(0)
    return IMPORT_LINE.sub(f, text)


# 用到了简单名就补 import；同名已有别的 import 时不动
WANTED_IMPORTS = {
    'EventBusSubscriber': 'net.neoforged.fml.common.EventBusSubscriber',
    'DeferredHolder': 'net.neoforged.neoforge.registries.DeferredHolder',
    'DeferredItem': 'net.neoforged.neoforge.registries.DeferredItem',
    'DeferredBlock': 'net.neoforged.neoforge.registries.DeferredBlock',
    'CommonHooks': 'net.neoforged.neoforge.common.CommonHooks',
    'EventHooks': 'net.neoforged.neoforge.event.EventHooks',
    'NeoForgeMod': 'net.neoforged.neoforge.common.NeoForgeMod',
    'ItemAbilities': 'net.neoforged.neoforge.common.ItemAbilities',
    'ItemAbility': 'net.neoforged.neoforge.common.ItemAbility',
    'LivingShieldBlockEvent': 'net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent',
    'FinalizeSpawnEvent': 'net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent',
    'EntityTickEvent': 'net.neoforged.neoforge.event.tick.EntityTickEvent',
    'PathType': 'net.minecraft.world.level.pathfinder.PathType',
    'BuiltInRegistries': 'net.minecraft.core.registries.BuiltInRegistries',
    'NeoForgeRegistries': 'net.neoforged.neoforge.registries.NeoForgeRegistries',
    'DeferredSpawnEggItem': 'net.neoforged.neoforge.common.DeferredSpawnEggItem',
    'GameType': 'net.minecraft.world.level.GameType',
    'ServerTickEvent': 'net.neoforged.neoforge.event.tick.ServerTickEvent',
    'PlayerTickEvent': 'net.neoforged.neoforge.event.tick.PlayerTickEvent',
    'LevelTickEvent': 'net.neoforged.neoforge.event.tick.LevelTickEvent',
    'ClientTickEvent': 'net.neoforged.neoforge.client.event.ClientTickEvent',
    'HolderLookup': 'net.minecraft.core.HolderLookup',
    'SynchedEntityData': 'net.minecraft.network.syncher.SynchedEntityData',
    'TriState': 'net.neoforged.neoforge.common.util.TriState',
    'SpawnPlacementTypes': 'net.minecraft.world.entity.SpawnPlacementTypes',
    'AdvancementHolder': 'net.minecraft.advancements.AdvancementHolder',
    'StackData': 'com.flameforge.essentialcraft5.data.StackData',
    'LegacyPos': 'com.flameforge.essentialcraft5.data.LegacyPos',
}

# 1.21.1 里已经没有、或被上面的规则换掉的类：没人用了就删掉 import
GONE_IMPORTS = [
    'net.neoforged.neoforge.registries.RegistryObject',
    'net.neoforged.neoforge.registries.ForgeRegistries',
    'net.neoforged.neoforge.common.ForgeHooks',
    'net.neoforged.neoforge.common.ForgeMod',
    'net.neoforged.neoforge.common.ToolAction',
    'net.neoforged.neoforge.common.ToolActions',
    'net.neoforged.neoforge.common.ForgeSpawnEggItem',
    'net.neoforged.neoforge.event.ForgeEventFactory',
    'net.neoforged.neoforge.event.entity.living.ShieldBlockEvent',
    'net.neoforged.neoforge.event.TickEvent',
    'net.neoforged.neoforge.network.NetworkHooks',
    'net.minecraft.world.level.pathfinder.BlockPathTypes',
    # 下面几个类还在，只是上面的改名、改写以后常常没人用了
    'net.neoforged.fml.common.Mod',
    'net.neoforged.fml.LogicalSide',
    'net.neoforged.neoforge.event.entity.living.LivingEvent',
    'net.neoforged.neoforge.event.entity.living.MobSpawnEvent',
    'net.neoforged.neoforge.event.entity.player.PlayerEvent',
    'net.minecraft.advancements.Advancement',
    'net.minecraft.world.entity.SpawnPlacements',
    'net.minecraft.world.entity.player.Player',
    'net.minecraft.world.level.Level',
    'net.minecraft.world.level.BlockGetter',
    'net.neoforged.bus.api.Event',
    'net.minecraft.nbt.NbtUtils',
    'net.minecraft.nbt.CompoundTag',
]


def fix_imports(text, orig, hits):
    """改动过的文件收尾：补用到的 import，删用不到的旧 import，去重。"""
    if text == orig:
        return text
    body = body_without_imports(text)
    for simple, fqn in WANTED_IMPORTS.items():
        if uses(body, simple):
            text, added = add_import(text, fqn)
            if added:
                hits['import +' + simple] += 1
    for fqn in GONE_IMPORTS:
        text, n = drop_unused_import(text, fqn)
        hits['import -' + fqn.rsplit('.', 1)[-1]] += n
    return dedupe_imports(text)


# ---------------------------------------------------------------- 工程索引：类的父类

CLASS_DECL = re.compile(r'\b(class|interface|enum|record)\s+([A-Za-z_]\w*)')


class ProjectIndex:
    """按简单类名记父类（简单名）。嵌套类也按自己的简单名记；重名时都记下，解析时取能解析出来的那个。"""

    def __init__(self, roots):
        self.supers = collections.defaultdict(set)
        # 常量名 -> 注册表对象的元素类型（简单名，或 DeferredHolder 的第一个类型参数）；同名还被声明成别的类型的另记
        self.holders = collections.defaultdict(set)
        self.others = set()
        for d, _, names in (w for r in roots for w in os.walk(r)):
            for n in names:
                if n.endswith('.java'):
                    with open(os.path.join(d, n), encoding='utf-8') as f:
                        s = mask(f.read())
                    self.scan(s)
                    self.scan_constants(s)

    TYPE_START = re.compile(r'\b([A-Z]\w*)\s*(<)?')
    CONST_DECL = re.compile(r'\s+([A-Z][A-Z0-9_]*)\s*[=;]')

    def scan_constants(self, s):
        for m in self.TYPE_START.finditer(s):
            t = m.group(1)
            j = m.end()
            targs = ''
            if m.group(2):
                c = close_of(s, m.end() - 1)
                if c < 0:
                    continue
                targs = s[m.end():c]
                j = c + 1
            d = self.CONST_DECL.match(s, j)
            if not d:
                continue
            name = d.group(1)
            if t in ('RegistryObject', 'DeferredItem', 'DeferredBlock', 'DeferredHolder'):
                if t == 'DeferredItem':
                    elem = 'Item'
                elif t == 'DeferredBlock':
                    elem = 'Block'
                else:
                    a, b = split_top(targs, [','])[0]
                    elem = strip_generics(targs[a:b]).strip().replace('? extends ', '')
                    elem = elem.rsplit('.', 1)[-1]
                self.holders[name].add(elem)
            elif not re.fullmatch(r'[A-Z][A-Z0-9_]*', t):
                self.others.add(name)

    def holder_kind(self, name, resolver):
        """name 只被声明成注册表对象时，返回它所在的注册表（REGISTRY_ROOTS 的键），否则 None。"""
        if name in self.others or name not in self.holders:
            return None
        kinds = {resolver.registry_of(e) for e in self.holders[name]}
        return kinds.pop() if len(kinds) == 1 else None

    def scan(self, s):
        for m in CLASS_DECL.finditer(s):
            # 头部一直到 { 为止
            j = m.end()
            depth = 0
            while j < len(s):
                ch = s[j]
                if ch == '<':
                    depth += 1
                elif ch == '>':
                    depth -= 1
                elif ch in '{;' and depth == 0:
                    break
                elif ch == '(' and depth == 0 and m.group(1) == 'record':
                    j = close_of(s, j)
                j += 1
            hdr = s[m.end():j]
            sup = None
            if m.group(1) == 'class':
                mm = re.search(r'\bextends\s+([\w.]+)', strip_generics(hdr))
                if mm:
                    sup = mm.group(1).rsplit('.', 1)[-1]
            self.supers[m.group(2)].add(sup)


def strip_generics(s):
    out, depth = [], 0
    for ch in s:
        if ch == '<':
            depth += 1
        elif ch == '>':
            depth = max(depth - 1, 0)
        elif depth == 0:
            out.append(ch)
    return ''.join(out)


# 注册表的元素类型：简单名 -> DeferredHolder 第一个类型参数
REGISTRY_ROOTS = {
    'Item': 'Item', 'Block': 'Block', 'SoundEvent': 'SoundEvent', 'MobEffect': 'MobEffect',
    'CreativeModeTab': 'CreativeModeTab', 'PoiType': 'PoiType', 'StructurePieceType': 'StructurePieceType',
    'Attribute': 'Attribute', 'Potion': 'Potion', 'Fluid': 'Fluid', 'VillagerProfession': 'VillagerProfession',
    'EntityType': 'EntityType<?>', 'BlockEntityType': 'BlockEntityType<?>', 'MenuType': 'MenuType<?>',
    'RecipeType': 'RecipeType<?>', 'RecipeSerializer': 'RecipeSerializer<?>', 'ParticleType': 'ParticleType<?>',
    'Feature': 'Feature<?>', 'PlacementModifierType': 'PlacementModifierType<?>',
    'StructurePlacementType': 'StructurePlacementType<?>', 'StructureType': 'StructureType<?>',
    'LootItemFunctionType': 'LootItemFunctionType<?>', 'LootItemConditionType': 'LootItemConditionType',
    'ArgumentTypeInfo': 'ArgumentTypeInfo<?, ?>', 'DataComponentType': 'DataComponentType<?>',
}

# 原版的中间类 -> 父类（只列本工程注册对象用得到的）
VANILLA_SUPERS = {
    'BlockItem': 'Item', 'TieredItem': 'Item', 'DiggerItem': 'TieredItem', 'SwordItem': 'TieredItem',
    'PickaxeItem': 'DiggerItem', 'AxeItem': 'DiggerItem', 'ShovelItem': 'DiggerItem', 'HoeItem': 'DiggerItem',
    'ArmorItem': 'Item', 'DyeableArmorItem': 'ArmorItem', 'BowItem': 'Item', 'CrossbowItem': 'Item',
    'ShieldItem': 'Item', 'SpawnEggItem': 'Item', 'ForgeSpawnEggItem': 'SpawnEggItem',
    'DeferredSpawnEggItem': 'SpawnEggItem', 'RecordItem': 'Item', 'BucketItem': 'Item', 'FoodItem': 'Item',
    'ProjectileWeaponItem': 'Item', 'TridentItem': 'Item', 'ElytraItem': 'Item', 'PotionItem': 'Item',
    'ThrowablePotionItem': 'PotionItem', 'SignItem': 'Item', 'StandingAndWallBlockItem': 'BlockItem',
    'DoubleHighBlockItem': 'BlockItem', 'ItemNameBlockItem': 'BlockItem', 'BottleItem': 'Item',
    'SimpleFoiledItem': 'Item', 'HorseArmorItem': 'Item',
    'DropExperienceBlock': 'Block', 'FenceBlock': 'Block', 'FenceGateBlock': 'Block', 'WallBlock': 'Block',
    'StairBlock': 'Block', 'SlabBlock': 'Block', 'DoorBlock': 'Block', 'TrapDoorBlock': 'Block',
    'ButtonBlock': 'Block', 'PressurePlateBlock': 'Block', 'RotatedPillarBlock': 'Block', 'BaseEntityBlock': 'Block',
    'BushBlock': 'Block', 'CropBlock': 'BushBlock', 'SaplingBlock': 'BushBlock', 'FlowerBlock': 'BushBlock',
    'LeavesBlock': 'Block', 'GlassBlock': 'Block', 'TransparentBlock': 'Block', 'HalfTransparentBlock': 'Block',
    'IronBarsBlock': 'Block', 'CrossCollisionBlock': 'Block', 'LiquidBlock': 'Block', 'TorchBlock': 'Block',
    'WallTorchBlock': 'TorchBlock', 'LanternBlock': 'Block', 'ChainBlock': 'Block', 'CarpetBlock': 'Block',
    'FallingBlock': 'Block', 'HorizontalDirectionalBlock': 'Block', 'DirectionalBlock': 'Block',
    'AmethystClusterBlock': 'Block', 'AmethystBlock': 'Block', 'BuddingAmethystBlock': 'Block',
    'DoublePlantBlock': 'BushBlock', 'TallGrassBlock': 'BushBlock', 'VineBlock': 'Block', 'LadderBlock': 'Block',
    'PipeBlock': 'Block', 'ChestBlock': 'Block', 'AbstractChestBlock': 'Block', 'FlowerPotBlock': 'Block',
    'SnowLayerBlock': 'Block', 'IceBlock': 'Block', 'HalfTransparentBlockBase': 'Block', 'StainedGlassBlock': 'Block',
    'StainedGlassPaneBlock': 'Block', 'BeaconBlock': 'Block', 'MagmaBlock': 'Block', 'SoulSandBlock': 'Block',
    'SimpleParticleType': 'ParticleType', 'CactusBlock': 'Block',
}


class Resolver:
    def __init__(self, index):
        self.index = index
        self.unknown = collections.Counter()

    def registry_of(self, simple, seen=None):
        """简单名 -> REGISTRY_ROOTS 的键；解析不出返回 None。"""
        seen = seen or set()
        while simple and simple not in seen:
            seen.add(simple)
            if simple in REGISTRY_ROOTS:
                return simple
            if simple in self.index.supers:
                for sup in self.index.supers[simple]:
                    r = self.registry_of(sup, set(seen)) if sup else None
                    if r:
                        return r
                return None
            simple = VANILLA_SUPERS.get(simple)
        return None


# ---------------------------------------------------------------- base：包名和最基础的改名

LOADER_PACKAGES = [
    ('net.minecraftforge.common.ForgeConfigSpec', 'net.neoforged.neoforge.common.ModConfigSpec'),
    ('net.minecraftforge.common.MinecraftForge', 'net.neoforged.neoforge.common.NeoForge'),
    ('net.minecraftforge.common.capabilities.ForgeCapabilities', 'net.neoforged.neoforge.capabilities.Capabilities'),
    ('net.minecraftforge.common.ForgeSpawnEggItem', 'net.neoforged.neoforge.common.DeferredSpawnEggItem'),
    ('net.minecraftforge.eventbus.api.', 'net.neoforged.bus.api.'),
    ('net.minecraftforge.api.distmarker.', 'net.neoforged.api.distmarker.'),
    ('net.minecraftforge.forgespi.', 'net.neoforged.neoforgespi.'),
    ('net.minecraftforge.fml.', 'net.neoforged.fml.'),
    ('net.minecraftforge.', 'net.neoforged.neoforge.'),
]
BASE_IDENTS = [
    ('ForgeConfigSpec', re.compile(r'\bForgeConfigSpec\b'), 'ModConfigSpec'),
    ('MinecraftForge.EVENT_BUS', re.compile(r'\bMinecraftForge\.EVENT_BUS\b'), 'NeoForge.EVENT_BUS'),
    ('ForgeCapabilities', re.compile(r'\bForgeCapabilities\b'), 'Capabilities'),
    ('ChunkStatus 挪包', re.compile(r'\bnet\.minecraft\.world\.level\.chunk\.ChunkStatus\b'),
     'net.minecraft.world.level.chunk.status.ChunkStatus'),
]
NEW_RL = re.compile(r'new\s+(?:net\.minecraft\.resources\.)?ResourceLocation\s*\(')


def g_base(path, text, ctx, hits):
    for old, new in LOADER_PACKAGES:
        n = text.count(old)
        if n:
            hits['包 ' + old] += n
            text = text.replace(old, new)
    for name, rx, rep in BASE_IDENTS:
        text, n = rx.subn(rep, text)
        hits[name] += n
    # new ResourceLocation(a, b) -> fromNamespaceAndPath，new ResourceLocation(s) -> parse
    s = mask(text)
    out, pos = [], 0
    for m in NEW_RL.finditer(s):
        o = m.end() - 1
        c = close_of(s, o)
        argc = len(split_top(s[o + 1:c], [','])) if s[o + 1:c].strip() else 0
        rep = {2: 'ResourceLocation.fromNamespaceAndPath(', 1: 'ResourceLocation.parse('}.get(argc)
        if not rep:
            continue
        hits['new ResourceLocation'] += 1
        out.append(text[pos:m.start()])
        out.append(rep)
        pos = m.end()
    out.append(text[pos:])
    return ''.join(out)


# ---------------------------------------------------------------- rename：一对一改名

REG_FIELDS = {
    'ITEMS': 'ITEM', 'BLOCKS': 'BLOCK', 'ENTITY_TYPES': 'ENTITY_TYPE', 'MOB_EFFECTS': 'MOB_EFFECT',
    'SOUND_EVENTS': 'SOUND_EVENT', 'RECIPE_TYPES': 'RECIPE_TYPE', 'RECIPE_SERIALIZERS': 'RECIPE_SERIALIZER',
    'PARTICLE_TYPES': 'PARTICLE_TYPE', 'MENU_TYPES': 'MENU', 'FEATURES': 'FEATURE',
    'BLOCK_ENTITY_TYPES': 'BLOCK_ENTITY_TYPE', 'ATTRIBUTES': 'ATTRIBUTE', 'POTIONS': 'POTION', 'FLUIDS': 'FLUID',
    'VILLAGER_PROFESSIONS': 'VILLAGER_PROFESSION', 'POI_TYPES': 'POINT_OF_INTEREST_TYPE',
}
NEO_KEYS = ['GLOBAL_LOOT_MODIFIER_SERIALIZERS', 'BIOME_MODIFIER_SERIALIZERS', 'STRUCTURE_MODIFIER_SERIALIZERS',
            'ENTITY_DATA_SERIALIZERS', 'FLUID_TYPES', 'HOLDER_SET_TYPES', 'INGREDIENT_TYPES', 'CONDITION_CODECS']

RENAMES = [
    ('@Mod.EventBusSubscriber', re.compile(r'\bMod\.EventBusSubscriber\b'), 'EventBusSubscriber'),
    ('ForgeRegistries.Keys', re.compile(r'\bForgeRegistries\.Keys\.(%s)\b' % '|'.join(NEO_KEYS)),
     r'NeoForgeRegistries.Keys.\1'),
    ('ForgeRegistries.X', re.compile(r'\bForgeRegistries\.(%s)\b' % '|'.join(REG_FIELDS)),
     lambda m: 'BuiltInRegistries.' + REG_FIELDS[m.group(1)]),
    ('注册表 getValue', re.compile(r'\b(BuiltInRegistries\.[A-Z_]+)\.getValue\('), r'\1.get('),
    ('ForgeEventFactory', re.compile(r'\bForgeEventFactory\b'), 'EventHooks'),
    ('ForgeHooks', re.compile(r'\bForgeHooks\b'), 'CommonHooks'),
    ('ForgeMod', re.compile(r'\bForgeMod\b'), 'NeoForgeMod'),
    ('ToolActions', re.compile(r'\bToolActions\b'), 'ItemAbilities'),
    ('ToolAction', re.compile(r'\bToolAction\b'), 'ItemAbility'),
    ('ForgeSpawnEggItem', re.compile(r'\bForgeSpawnEggItem\b'), 'DeferredSpawnEggItem'),
    ('MobSpawnEvent.FinalizeSpawn', re.compile(r'\bMobSpawnEvent\.FinalizeSpawn\b'), 'FinalizeSpawnEvent'),
    ('ShieldBlockEvent', re.compile(r'(?<![\w.])ShieldBlockEvent\b'), 'LivingShieldBlockEvent'),
    ('BlockPathTypes', re.compile(r'\bBlockPathTypes\b'), 'PathType'),
    ('Blocks.GRASS', re.compile(r'\bBlocks\.GRASS\b'), 'Blocks.SHORT_GRASS'),
    ('Items.GRASS', re.compile(r'\bItems\.GRASS\b'), 'Items.SHORT_GRASS'),
    ('KILLER_ENTITY', re.compile(r'\bLootContextParams\.KILLER_ENTITY\b'), 'LootContextParams.ATTACKING_ENTITY'),
    ('DIRECT_KILLER_ENTITY', re.compile(r'\bLootContextParams\.DIRECT_KILLER_ENTITY\b'),
     'LootContextParams.DIRECT_ATTACKING_ENTITY'),
    # 1.20.1 无参的 makeMockPlayer 是创造模式
    ('makeMockSurvivalPlayer()', re.compile(r'\bmakeMockSurvivalPlayer\(\)'), 'makeMockPlayer(GameType.SURVIVAL)'),
    ('makeMockPlayer()', re.compile(r'\bmakeMockPlayer\(\)'), 'makeMockPlayer(GameType.CREATIVE)'),
    ('isSameItemSameTags', re.compile(r'\bisSameItemSameTags\b'), 'isSameItemSameComponents'),
    ('Operation.ADDITION', re.compile(r'\bOperation\.ADDITION\b'), 'Operation.ADD_VALUE'),
    ('Operation.MULTIPLY_BASE', re.compile(r'\bOperation\.MULTIPLY_BASE\b'), 'Operation.ADD_MULTIPLIED_BASE'),
    ('Operation.MULTIPLY_TOTAL', re.compile(r'\bOperation\.MULTIPLY_TOTAL\b'), 'Operation.ADD_MULTIPLIED_TOTAL'),
    ('getAdvancements().getAdvancement', re.compile(r'\.getAdvancements\(\)\.getAdvancement\('),
     '.getAdvancements().get('),
    # 进度管理器按名字取出来的是 AdvancementHolder，award / getOrStartProgress 也收它
    ('Advancement x = ...getAdvancements().get()',
     re.compile(r'(?<![\w.])Advancement(\s+\w+\s*=\s*[^;{}]*?\.getAdvancements\(\)\.get\()'), r'AdvancementHolder\1'),
    ('LivingEvent.LivingTickEvent', re.compile(r'\bLivingEvent\.LivingTickEvent\b'), 'EntityTickEvent.Pre'),
    ('EntityTickEvent 全限定名', re.compile(r'\bnet\.neoforged\.neoforge\.event\.entity\.living\.EntityTickEvent\b'),
     'net.neoforged.neoforge.event.tick.EntityTickEvent'),
    ('EventBusSubscriber.Bus.FORGE', re.compile(r'\bEventBusSubscriber\.Bus\.FORGE\b'), 'EventBusSubscriber.Bus.GAME'),
    ('SpawnPlacementRegisterEvent', re.compile(r'\bSpawnPlacementRegisterEvent\b'), 'RegisterSpawnPlacementsEvent'),
    # Curios 9 的 getCuriosInventory 直接返回 Optional
    ('getCuriosInventory().resolve()',
     re.compile(r'(\bgetCuriosInventory\((?:[^()]|\([^()]*\))*\))\.resolve\(\)'), r'\1'),
    # 包名规则和 ForgeRegistries.X 叠在一起时全限定名会拼错
    ('BuiltInRegistries 全限定名', re.compile(r'\bnet\.neoforged\.neoforge\.registries\.BuiltInRegistries\b'),
     'net.minecraft.core.registries.BuiltInRegistries'),
    ('SpawnPlacements.Type', re.compile(r'\bSpawnPlacements\.Type\.(ON_GROUND|IN_WATER|IN_LAVA|NO_RESTRICTIONS)\b'),
     r'SpawnPlacementTypes.\1'),
    ('EquipmentSlot.Type.ARMOR', re.compile(r'\bEquipmentSlot\.Type\.ARMOR\b'), 'EquipmentSlot.Type.HUMANOID_ARMOR'),
    ('setSecondsOnFire', re.compile(r'\.setSecondsOnFire\('), '.igniteForSeconds('),
    # 1.20.1 的 setTame(boolean) 本身就带驯服后的属性调整
    ('setTame(x)', re.compile(r'\.setTame\(((?:[^(),]|\([^()]*\))+)\)'), r'.setTame(\1, true)'),
    ('CommonHooks.getBurnTime(stack, type)',
     re.compile(r'\bCommonHooks\.getBurnTime\(\s*([A-Za-z_]\w*|new\s+ItemStack\((?:[^()]|\([^()]*\))*\))\s*,\s*'
                r'((?:[^()]|\([^()]*\))+)\)'), r'\1.getBurnTime(\2)'),
]


def g_rename(path, text, ctx, hits):
    for name, rx, rep in RENAMES:
        text, n = rx.subn(rep, text)
        hits[name] += n
    # 剩下的 ForgeRegistries import 换成 BuiltInRegistries（ENCHANTMENTS、tags() 这些留给手改，照样报错）
    text, n = re.subn(r'^import\s+net\.neoforged\.neoforge\.registries\.ForgeRegistries\s*;',
                      'import net.minecraft.core.registries.BuiltInRegistries;', text, flags=re.M)
    hits['import ForgeRegistries'] += n
    return text


# ---------------------------------------------------------------- holder：RegistryObject -> DeferredHolder

RO_TYPE = re.compile(r'\bRegistryObject\s*<')


def type_var_bound(masked, name, at):
    """at 之前最近的 <name extends Bound 声明，返回 Bound 的简单名。"""
    best = None
    for m in re.finditer(r'[<,]\s*' + re.escape(name) + r'\s+extends\s+([\w.]+)', masked[:at]):
        best = m.group(1).rsplit('.', 1)[-1]
    return best


def holder_type(arg, masked, at, resolver):
    a = arg.strip()
    if a == '?':
        return 'DeferredHolder<?, ?>'
    inner = a[len('? extends '):].strip() if a.startswith('? extends ') else a
    raw = strip_generics(inner).strip().rsplit('.', 1)[-1]
    if re.fullmatch(r'[A-Z]\w{0,2}', raw) and raw not in REGISTRY_ROOTS:
        bound = type_var_bound(masked, raw, at)
        if bound:
            raw = bound
    reg = resolver.registry_of(raw)
    if not reg:
        resolver.unknown[raw] += 1
        return None
    if reg == 'Item':
        return 'DeferredItem<%s>' % a
    if reg == 'Block':
        return 'DeferredBlock<%s>' % a
    return 'DeferredHolder<%s, %s>' % (REGISTRY_ROOTS[reg], a)


def split_args(text, s, o):
    c = close_of(s, o)
    return c, [text[o + 1 + a:o + 1 + b].strip() for a, b in split_top(s[o + 1:c], [','])]


def g_holder(path, text, ctx, hits):
    resolver = ctx['resolver']
    # DeferredRegister<Block> / <Item> 换成专用的子类，register 才返回 DeferredBlock / DeferredItem
    for kind, regs in (('Blocks', r'(?:ForgeRegistries\.BLOCKS|BuiltInRegistries\.BLOCK|Registries\.BLOCK)'),
                       ('Items', r'(?:ForgeRegistries\.ITEMS|BuiltInRegistries\.ITEM|Registries\.ITEM)')):
        rx = re.compile(r'\bDeferredRegister<\s*%s\s*>(\s+\w+\s*=\s*)DeferredRegister\.create\(\s*%s\s*,\s*([^()]+?)\s*\)'
                        % (kind[:-1], regs))
        text, n = rx.subn(lambda m: 'DeferredRegister.%s%screate%s(%s)' % (kind, m.group(1), kind, m.group(2)), text)
        hits['DeferredRegister.' + kind] += n
    # RegistryObject.create(id, 注册表) -> DeferredHolder / DeferredBlock / DeferredItem 的工厂
    s = mask(text)
    out, pos = [], 0
    for m in re.finditer(r'\bRegistryObject\.create\s*\(', s):
        o = m.end() - 1
        c, args = split_args(text, s, o)
        rep = None
        if len(args) == 2 and re.fullmatch(r'(ForgeRegistries\.BLOCKS|BuiltInRegistries\.BLOCK)', args[1]):
            rep = 'DeferredBlock.createBlock(%s)' % args[0]
        elif len(args) == 2 and re.fullmatch(r'(ForgeRegistries\.ITEMS|BuiltInRegistries\.ITEM)', args[1]):
            rep = 'DeferredItem.createItem(%s)' % args[0]
        elif len(args) == 3 and args[1].startswith('Registries.'):
            rep = 'DeferredHolder.create(%s, %s)' % (args[1], args[0])
        if rep is None:
            hits['?RegistryObject.create 形状不对'] += 1
            continue
        hits['RegistryObject.create'] += 1
        out.append(text[pos:m.start()])
        out.append(rep)
        pos = c + 1
    out.append(text[pos:])
    text = ''.join(out)
    # RegistryObject<T> -> DeferredItem<T> / DeferredBlock<T> / DeferredHolder<注册表类型, T>
    s = mask(text)
    out, pos = [], 0
    for m in RO_TYPE.finditer(s):
        o = m.end() - 1
        c = close_of(s, o)
        if c < 0:
            continue
        rep = holder_type(text[o + 1:c], s, m.start(), resolver)
        if rep is None:
            hits['?RegistryObject<> 元素类型解析不出'] += 1
            continue
        hits['RegistryObject<T>'] += 1
        out.append(text[pos:m.start()])
        out.append(rep)
        pos = c + 1
    out.append(text[pos:])
    text = ''.join(out)
    # 注释里的 {@link RegistryObject#create} 之类
    text, n = re.subn(r'\bRegistryObject#create\b', 'DeferredHolder#create', text)
    hits['RegistryObject 文档链接'] += n
    text, n = re.subn(r'\{@link RegistryObject\}', '{@link DeferredHolder}', text)
    hits['RegistryObject 文档链接'] += n
    index = ctx['index']

    # 注册表对象常量上的 isPresent() -> isBound()
    def bound(m):
        if index.holder_kind(m.group(2), resolver) is None:
            return m.group(0)
        hits['注册表常量 isPresent -> isBound'] += 1
        return m.group(1) + '.isBound()'
    text = re.sub(r'(?<![\w.])((?:[A-Z]\w*\.)*([A-Z][A-Z0-9_]*))\.isPresent\(\)', bound, text)
    # 药水效果要 Holder<MobEffect>：本模组效果常量直接传，不再 .get()
    s = mask(text)
    out, pos = [], 0
    for m in re.finditer(r'(?:\bnew\s+MobEffectInstance|\.hasEffect|\.getEffect|\.removeEffect)\s*\(', s):
        o = m.end() - 1
        mm = re.match(r'\s*((?:[A-Z]\w*\.)*([A-Z][A-Z0-9_]*))\.get\(\)\s*[,)]', s[o + 1:])
        if not mm or index.holder_kind(mm.group(2), resolver) != 'MobEffect':
            continue
        b = o + 1 + mm.end(1)
        out.append(text[pos:b])
        pos = b + len('.get()')
        hits['效果常量 .get() 去掉'] += 1
    out.append(text[pos:])
    return ''.join(out)


# ---------------------------------------------------------------- tick：TickEvent.XxxTickEvent + phase -> Xxx.Pre / Post

TICK_PARAM = re.compile(r'\(\s*(?:final\s+)?TickEvent\.(PlayerTickEvent|ServerTickEvent|ClientTickEvent|LevelTickEvent)'
                        r'\s+(\w+)\s*\)\s*(?:throws\s+[\w.,\s]+)?\{')
PHASE_OP = r'\s*%s\.phase\s*(==|!=)\s*(?:TickEvent\.)?Phase\.(START|END)\s*'
# 方法体里这些写法换成 1.21.1 的取法；剩下的 event.xxx 字段访问说明形状不认识，整个方法不动
TICK_FIELDS = {
    'PlayerTickEvent': [(r'\.player\b(?!\s*\()', '.getEntity()')],
    'LevelTickEvent': [(r'\.level\b(?!\s*\()', '.getLevel()'), (r'\.haveTime\(\)', '.hasTime()')],
    'ServerTickEvent': [(r'\.haveTime\(\)', '.hasTime()')],
    'ClientTickEvent': [],
}
TICK_SIDE_OWNER = {'PlayerTickEvent': '%s.getEntity().level()', 'LevelTickEvent': '%s.getLevel()'}


def true_at_end(op, const):
    """phase 比较式在 END 阶段成立（== END、!= START）。"""
    return (op == '==') == (const == 'END')


def parse_if(text, s, i):
    """s[i:] 以 if 开头：返回 (条件开括号, 条件闭括号, then 起, then 止)；then 是块或单条语句。"""
    m = re.match(r'if\s*\(', s[i:])
    if not m:
        return None
    o = i + m.end() - 1
    c = close_of(s, o)
    if c < 0:
        return None
    j = c + 1
    while j < len(s) and s[j] in ' \t\r\n':
        j += 1
    if s[j] == '{':
        e = close_of(s, j)
        return o, c, j, e + 1
    e = s.find(';', j)
    return o, c, j, e + 1


def remove_operand(cond_text, cond_masked, seps, rx):
    """在顶层 seps 切开的条件里删掉匹配 rx 的那一项，返回 (新条件, 命中的 match)；没有或不止一项返回 None。"""
    parts = split_top(cond_masked, seps)
    hit = [(a, b) for a, b in parts if rx.fullmatch(cond_masked[a:b])]
    if len(hit) != 1:
        return None
    a, b = hit[0]
    m = rx.fullmatch(cond_masked[a:b])
    rest = [cond_text[x:y].strip() for x, y in parts if (x, y) != (a, b)]
    return (' %s ' % seps[0]).join(rest), m


def convert_tick_method(text, s, m, hits):
    """改一个处理方法；返回 (新文本, 新的方法尾下标) 或 None。"""
    kind, ev = m.group(1), m.group(2)
    bo = m.end() - 1
    bc = close_of(s, bo)
    if bc < 0:
        return None
    body_m = s[bo + 1:bc]
    body = text[bo + 1:bc]
    phase_rx = re.compile(PHASE_OP % re.escape(ev))
    first = len(body_m) - len(body_m.lstrip())
    # 守卫前面只允许取 Minecraft 实例这种没有副作用的一句
    lead = re.match(r'(?:final\s+)?Minecraft\s+\w+\s*=\s*Minecraft\.getInstance\(\)\s*;\s*', body_m[first:])
    if lead:
        first += lead.end()
    if not body_m[first:].startswith('if'):
        return None
    pi = parse_if(body, body_m, first)
    if not pi:
        return None
    o, c, t0, t1 = pi
    cond_t, cond_m = body[o + 1:c], body_m[o + 1:c]
    then_m = body_m[t0:t1]
    rest_m = body_m[t1:]
    new_body = None
    if re.fullmatch(r'\{\s*return\s*;\s*\}|return\s*;', then_m.strip()):
        # 开头的守卫：if (event.phase != END || ...) return;
        r = remove_operand(cond_t, cond_m, ['||'], phase_rx)
        if not r:
            return None
        cond, pm = r
        keep_end = not true_at_end(pm.group(1), pm.group(2))
        if cond:
            new_body = body[:o + 1] + cond + body[c:]
        else:
            ls = line_start(body, first)
            le = line_end(body, t1 - 1)
            if body[t1:le].strip():
                return None
            new_body = body[:ls] + body[le:]
            # 守卫后面紧跟的空行一并去掉
            if not new_body[ls:line_end(new_body, ls)].strip() and line_end(new_body, ls) < len(new_body):
                new_body = new_body[:ls] + new_body[line_end(new_body, ls):]
    elif rest_m.strip() == '' and then_m.strip().startswith('{') and not re.match(r'\s*else\b', rest_m):
        # 整个方法体就是一个 if (event.phase == END && ...) { ... }
        r = remove_operand(cond_t, cond_m, ['&&'], phase_rx)
        if not r:
            return None
        cond, pm = r
        keep_end = true_at_end(pm.group(1), pm.group(2))
        if cond:
            new_body = body[:o + 1] + cond + body[c:]
        else:
            # 去掉 if，块里的内容左移一级缩进
            ls = line_start(body, first)
            if body[ls:first].strip() or body[t1:line_end(body, t1 - 1)].strip():
                return None
            indent = body[ls:first]
            unit = '    '
            ded = []
            for ln in body[t0 + 1:t1 - 1].strip('\r\n').split('\n'):
                if ln.startswith(indent + unit):
                    ded.append(indent + ln[len(indent + unit):])
                elif not ln.strip():
                    ded.append(ln.strip(' \t'))
                else:
                    return None
            new_body = body[:ls] + '\n'.join(ded).rstrip() + '\n' + body[line_end(body, t1 - 1):]
    if new_body is None:
        return None
    nb_m = mask(new_body)
    if re.search(re.escape(ev) + r'\.phase\b', nb_m):
        return None
    for rx, rep in TICK_FIELDS[kind]:
        new_body = re.sub(re.escape(ev) + rx, ev + rep, new_body)
    owner = TICK_SIDE_OWNER.get(kind)
    if owner:
        own = owner % ev
        side = re.escape(ev) + r'\.side'
        new_body = re.sub(side + r'\s*==\s*LogicalSide\.SERVER\b', '!%s.isClientSide()' % own, new_body)
        new_body = re.sub(side + r'\s*!=\s*LogicalSide\.SERVER\b', '%s.isClientSide()' % own, new_body)
        new_body = re.sub(side + r'\s*==\s*LogicalSide\.CLIENT\b', '%s.isClientSide()' % own, new_body)
        new_body = re.sub(side + r'\s*!=\s*LogicalSide\.CLIENT\b', '!%s.isClientSide()' % own, new_body)
        new_body = re.sub(side + r'\.isServer\(\)', '!%s.isClientSide()' % own, new_body)
        new_body = re.sub(side + r'\.isClient\(\)', '%s.isClientSide()' % own, new_body)
    # 还剩直接读字段（event.side、event.type ……）就是没认出来的形状
    if re.search(re.escape(ev) + r'\.(?!get|has|is|set)[a-z]\w*\b(?!\s*\()', mask(new_body)):
        return None
    stage = 'Post' if keep_end else 'Pre'
    head = text[m.start():bo + 1].replace('TickEvent.' + kind, '%s.%s' % (kind, stage), 1)
    new_text = text[:m.start()] + head + new_body + text[bc:]
    hits['tick %s.%s' % (kind, stage)] += 1
    return new_text, m.start() + len(head) + len(new_body) + 1


TICK_NEW = re.compile(r'\bnew\s+TickEvent\.(PlayerTickEvent|ServerTickEvent|ClientTickEvent)\s*\(\s*'
                      r'TickEvent\.Phase\.(START|END)\s*(?:,\s*|(?=\)))')
TICK_LOCAL = re.compile(r'\bTickEvent\.(PlayerTickEvent|ServerTickEvent|ClientTickEvent)(\s+\w+\s*=\s*new\s+)\1\.(Pre|Post)\(')


def g_tick(path, text, ctx, hits):
    # 测试里直接构造的事件：new TickEvent.PlayerTickEvent(Phase.END, p) -> new PlayerTickEvent.Post(p)
    text, n = TICK_NEW.subn(lambda m: 'new %s.%s(' % (m.group(1), 'Post' if m.group(2) == 'END' else 'Pre'), text)
    hits['tick new XxxTickEvent(phase, ...)'] += n
    text, n = TICK_LOCAL.subn(lambda m: '%s.%s%s%s.%s(' % (m.group(1), m.group(3), m.group(2), m.group(1), m.group(3)), text)
    hits['tick 局部变量类型'] += n
    pos = 0
    while True:
        s = mask(text)
        m = TICK_PARAM.search(s, pos)
        if not m:
            break
        r = convert_tick_method(text, s, m, hits)
        if r is None:
            hits['?tick 处理方法形状不对，没改'] += 1
            pos = m.end()
            continue
        text, pos = r
    s = mask(text)
    if not re.search(r'(?<![\w.])TickEvent\.', body_without_imports(text)):
        text, n = drop_import(text, 'net.neoforged.neoforge.event.TickEvent')
        hits['import -TickEvent'] += n
    return text


# ---------------------------------------------------------------- blockentity：存读档方法加 HolderLookup.Provider

BE_ROOTS = {'BlockEntity', 'BaseContainerBlockEntity', 'RandomizableContainerBlockEntity', 'ChestBlockEntity',
            'AbstractFurnaceBlockEntity', 'SignBlockEntity', 'SpawnerBlockEntity'}


def descends(index, simple, roots):
    seen = set()
    stack = [simple]
    while stack:
        x = stack.pop()
        if x in roots:
            return True
        if not x or x in seen:
            continue
        seen.add(x)
        if x in index.supers:
            stack.extend(index.supers[x])
    return False


def class_spans(s):
    """[(名字, 父类简单名, 体开, 体闭)]，含嵌套类。"""
    res = []
    for m in CLASS_DECL.finditer(s):
        j = m.end()
        depth = 0
        while j < len(s):
            ch = s[j]
            if ch == '<':
                depth += 1
            elif ch == '>':
                depth -= 1
            elif ch == '(' and depth == 0:
                j = close_of(s, j)
            elif ch in '{;' and depth == 0:
                break
            j += 1
        if j >= len(s) or s[j] != '{':
            continue
        sup = None
        if m.group(1) == 'class':
            mm = re.search(r'\bextends\s+([\w.]+)', strip_generics(s[m.end():j]))
            if mm:
                sup = mm.group(1).rsplit('.', 1)[-1]
        res.append((m.group(2), sup, j, close_of(s, j)))
    return res


def innermost_class(spans, i):
    best = None
    for sp in spans:
        if sp[2] < i < sp[3] and (best is None or sp[2] > best[2]):
            best = sp
    return best


BE_METHODS = [
    # (方法头正则, 新方法头模板, 方法体里的改写)
    (re.compile(r'\b(void\s+saveAdditional\s*\(\s*(?:final\s+)?CompoundTag\s+(\w+))\s*\)'),
     r'\1, HolderLookup.Provider registries)', 'save'),
    (re.compile(r'\bvoid\s+load\s*\(\s*((?:final\s+)?CompoundTag\s+(\w+))\s*\)'),
     r'void loadAdditional(\1, HolderLookup.Provider registries)', 'load'),
    (re.compile(r'\b(CompoundTag\s+getUpdateTag\s*\()\s*\)'), r'\1HolderLookup.Provider registries)', 'update'),
    (re.compile(r'\b(void\s+handleUpdateTag\s*\(\s*(?:final\s+)?CompoundTag\s+(\w+))\s*\)'),
     r'\1, HolderLookup.Provider registries)', 'handle'),
    (re.compile(r'\b(void\s+onDataPacket\s*\(\s*(?:final\s+)?Connection\s+\w+\s*,\s*(?:final\s+)?'
                r'ClientboundBlockEntityDataPacket\s+\w+)\s*\)'),
     r'\1, HolderLookup.Provider registries)', 'packet'),
]
BE_CALLS = [
    (r'\bsuper\.saveAdditional\(((?:[^()]|\([^()]*\))*)\)', r'super.saveAdditional(\1, registries)'),
    (r'\bsuper\.load\(((?:[^()]|\([^()]*\))*)\)', r'super.loadAdditional(\1, registries)'),
    (r'\bsuper\.getUpdateTag\(\)', r'super.getUpdateTag(registries)'),
    (r'\bsuper\.handleUpdateTag\(((?:[^()]|\([^()]*\))*)\)', r'super.handleUpdateTag(\1, registries)'),
    (r'\bsuper\.onDataPacket\(([^(),]+,[^(),]+)\)', r'super.onDataPacket(\1, registries)'),
    (r'(?<![\w.])(this\.)?saveWithoutMetadata\(\)', r'\1saveWithoutMetadata(registries)'),
    (r'(?<![\w.])(this\.)?saveAdditional\(([^(),]+)\)', r'\1saveAdditional(\2, registries)'),
    (r'(?<![\w.])(this\.)?load\(([^(),]+)\)', r'\1loadAdditional(\2, registries)'),
    (r'(?<![\w.])(this\.)?handleUpdateTag\(([^(),]+)\)', r'\1handleUpdateTag(\2, registries)'),
]


def g_blockentity(path, text, ctx, hits):
    index = ctx['index']
    changed = True
    done = set()
    while changed:
        changed = False
        s = mask(text)
        spans = class_spans(s)
        for rx, rep, tag in BE_METHODS:
            for m in rx.finditer(s):
                if (tag, m.start()) in done:
                    continue
                cls = innermost_class(spans, m.start())
                if not cls or not descends(index, cls[0], BE_ROOTS):
                    continue
                # 方法头后面是 { 才算声明
                k = m.end()
                tail = re.match(r'\s*(?:throws\s+[\w.,\s]+)?\{', s[k:])
                if not tail:
                    continue
                bo = k + tail.end() - 1
                bc = close_of(s, bo)
                body = text[bo + 1:bc]
                if re.search(r'\bregistries\b', mask(body)):
                    done.add((tag, m.start()))
                    hits['?BE %s 方法体里已有 registries，没改' % tag] += 1
                    continue
                new_body = body
                for crx, crep in BE_CALLS:
                    new_body = re.sub(crx, crep, new_body)
                head = rx.sub(rep, text[m.start():m.end()], count=1)
                text = text[:m.start()] + head + text[m.end():bo + 1] + new_body + text[bc:]
                hits['BE %s' % tag] += 1
                changed = True
                break
            if changed:
                break
    return text


# ---------------------------------------------------------------- entity：defineSynchedData 改 Builder

SYNC_DECL = re.compile(r'\bvoid\s+defineSynchedData\s*\(\s*\)\s*\{')


def g_entity(path, text, ctx, hits):
    pos = 0
    while True:
        s = mask(text)
        m = SYNC_DECL.search(s, pos)
        if not m:
            break
        bo = m.end() - 1
        bc = close_of(s, bo)
        body = text[bo + 1:bc]
        if re.search(r'\bbuilder\b', mask(body)):
            hits['?defineSynchedData 方法体里已有 builder，没改'] += 1
            pos = m.end()
            continue
        nb = re.sub(r'\bsuper\.defineSynchedData\(\)', 'super.defineSynchedData(builder)', body)
        nb = re.sub(r'(?<![\w.])(?:this\.)?(?:entityData|getEntityData\(\))\.define\(', 'builder.define(', nb)
        if re.search(r'\bentityData\b|\bgetEntityData\(\)', mask(nb)):
            hits['?defineSynchedData 里还有别的 entityData 用法，没改'] += 1
            pos = m.end()
            continue
        head = text[m.start():bo + 1].replace('defineSynchedData()', 'defineSynchedData(SynchedEntityData.Builder builder)', 1)
        text = text[:m.start()] + head + nb + text[bc:]
        hits['defineSynchedData(Builder)'] += 1
        pos = m.start() + len(head)
    return text


# ---------------------------------------------------------------- menu：NetworkHooks.openScreen -> player.openMenu

def g_menu(path, text, ctx, hits):
    s = mask(text)
    out, pos = [], 0
    for m in re.finditer(r'\bNetworkHooks\.openScreen\s*\(', s):
        o = m.end() - 1
        c, args = split_args(text, s, o)
        if len(args) not in (2, 3):
            hits['?NetworkHooks.openScreen 形状不对'] += 1
            continue
        who = args[0]
        if re.fullmatch(r'[A-Za-z_]\w*', who):
            recv = who
        elif re.fullmatch(r'\(\s*ServerPlayer\s*\)\s*[A-Za-z_]\w*', who):
            recv = '(%s)' % who
        else:
            hits['?NetworkHooks.openScreen 第一个参数不是变量'] += 1
            continue
        out.append(text[pos:m.start()])
        out.append('%s.openMenu(%s)' % (recv, ', '.join(args[1:])))
        pos = c + 1
        hits['NetworkHooks.openScreen'] += 1
    out.append(text[pos:])
    return ''.join(out)


# ---------------------------------------------------------------- result：Event.Result 的固定写法

def g_result(path, text, ctx, hits):
    tri = {'ALLOW': 'TRUE', 'DENY': 'FALSE', 'DEFAULT': 'DEFAULT'}
    rx = re.compile(r'\.(setUseBlock|setUseItem)\(\s*(?:Event\.)?Result\.(ALLOW|DENY|DEFAULT)\s*\)')
    text, n = rx.subn(lambda m: '.%s(TriState.%s)' % (m.group(1), tri[m.group(2)]), text)
    hits['setUseBlock / setUseItem(TriState)'] += n
    return text


# ---------------------------------------------------------------- override：覆写方法的签名跟着原版改

def method_body(s, end):
    """方法头（到右括号为止）结束在 end，返回方法体 { } 的下标；不是带体的声明返回 None。"""
    t = re.match(r'\s*(?:throws\s+[\w.,\s]+)?\{', s[end:])
    if not t:
        return None
    bo = end + t.end() - 1
    return bo, close_of(s, bo)


def body_indent(text, bo):
    m = re.match(r'\n([ \t]*)\S', text[bo + 1:])
    return m.group(1) if m else '        '


OVERRIDES = [
    # (名字, 方法头正则, 新参数表(m), 方法体里 super 调用的正则, 换成, 方法体里不能已经出现的名字, 要补的 import)
    ('appendHoverText(TooltipContext)',
     re.compile(r'\bvoid\s+appendHoverText\s*\(\s*((?:final\s+)?ItemStack\s+\w+)\s*,\s*((?:@[\w.]+\s+)*)(?:final\s+)?'
                r'(Level|BlockGetter)\s+(\w+)\s*,\s*((?:final\s+)?List\s*<\s*Component\s*>\s+\w+)\s*,\s*'
                r'((?:final\s+)?TooltipFlag\s+\w+)\s*\)'),
     lambda m: 'void appendHoverText(%s, Item.TooltipContext context, %s, %s)' % (m.group(1), m.group(5), m.group(6)),
     lambda m: r'\bsuper\.appendHoverText\(([^(),]+),\s*%s\s*,' % m.group(4), r'super.appendHoverText(\1, context,',
     ['context'], ['net.minecraft.world.item.Item']),
    ('canChangeDimensions(from, to)',
     re.compile(r'\bboolean\s+canChangeDimensions\s*\(\s*\)'),
     lambda m: 'boolean canChangeDimensions(Level from, Level to)',
     lambda m: r'\bsuper\.canChangeDimensions\(\)', 'super.canChangeDimensions(from, to)',
     ['from', 'to'], ['net.minecraft.world.level.Level']),
    ('getUseDuration(stack, entity)',
     re.compile(r'\bint\s+getUseDuration\s*\(\s*((?:final\s+)?ItemStack\s+(\w+))\s*\)'),
     lambda m: 'int getUseDuration(%s, LivingEntity entity)' % m.group(1),
     lambda m: r'\bsuper\.getUseDuration\(([^(),]+)\)', r'super.getUseDuration(\1, entity)',
     ['entity'], ['net.minecraft.world.entity.LivingEntity']),
    ('canBeLeashed()',
     re.compile(r'\bboolean\s+canBeLeashed\s*\(\s*(?:final\s+)?Player\s+(\w+)\s*\)'),
     lambda m: 'boolean canBeLeashed()',
     lambda m: r'\bsuper\.canBeLeashed\(\s*%s\s*\)' % m.group(1), 'super.canBeLeashed()',
     [], []),
]


def g_override(path, text, ctx, hits):
    for name, rx, params, sup_rx, sup_rep, fresh, imports in OVERRIDES:
        pos = 0
        while True:
            s = mask(text)
            m = rx.search(s, pos)
            if not m:
                break
            mb = method_body(s, m.end())
            if not mb:
                pos = m.end()
                continue
            bo, bc = mb
            body = text[bo + 1:bc]
            body_m = mask(body)
            if any(re.search(r'\b%s\b' % f, body_m) for f in fresh):
                hits['?%s 方法体里已有同名变量，没改' % name] += 1
                pos = m.end()
                continue
            new_body = re.sub(sup_rx(m), sup_rep, body)
            if name.startswith('appendHoverText'):
                old = m.group(4)
                if re.search(r'\b%s\b' % re.escape(old), mask(new_body)):
                    # 方法体还在用原来的 level 参数：从 context 取出来，类型照旧
                    ind = body_indent(text, bo)
                    new_body = '\n%s%s %s = context.level();%s' % (ind, m.group(3), old, new_body)
            elif name.startswith('canBeLeashed'):
                if re.search(r'\b%s\b' % re.escape(m.group(1)), mask(new_body)):
                    hits['?canBeLeashed 方法体用到了 player，没改'] += 1
                    pos = m.end()
                    continue
            head = params(m)
            text = text[:m.start()] + head + text[m.end():bo + 1] + new_body + text[bc:]
            hits[name] += 1
            pos = m.start() + len(head)
            for fqn in imports:
                text, _ = add_import(text, fqn)
    return text


# ---------------------------------------------------------------- itemdata：物品 NBT 换成 StackData，坐标换成 LegacyPos
#
# 只换能看出「只读」或「一句话改一个键」的写法。取到局部变量以后又改、整份复制或比较、拿标签引用做缓存、
# 传给别的方法的，都不动，留给手改（打印里 ? 开头的几行）。

def open_of(s, i):
    """s[i] 是闭括号，返回配对的开括号下标（s 应已 mask）。"""
    c = s[i]
    o = {')': '(', ']': '[', '}': '{'}[c]
    depth = 0
    for k in range(i, -1, -1):
        ch = s[k]
        if ch == c:
            depth += 1
        elif ch == o:
            depth -= 1
            if depth == 0:
                return k
    return -1


def _ident_char(ch):
    return ch.isalnum() or ch in '_$'


def receiver_start(s, dot):
    """s[dot] 是方法调用前的点，往左找接收者表达式的起点（标识符、点、成对括号、new）。"""
    i = dot
    while True:
        j = i - 1
        if j < 0:
            return None
        ch = s[j]
        if ch in ')]':
            o = open_of(s, j)
            if o < 0:
                return None
            i = o
            continue
        if _ident_char(ch):
            k = j
            while k >= 0 and _ident_char(s[k]):
                k -= 1
            i = k + 1
            if k >= 0 and s[k] == '.':
                i = k
                continue
            m = re.search(r'\bnew\s+$', s[max(0, i - 20):i])
            if m:
                i = i - (len(s[max(0, i - 20):i]) - m.start())
            break
        break
    return i if i < dot else None


def not_itemstack(s, recv_m):
    """接收者是本文件里声明成别的类型的变量（方块快照、更新包之类也有 getTag()），或者不是 ItemStack 的常量。"""
    m = re.fullmatch(r'(?:[\w$]+\s*\.\s*)*([\w$]+)', recv_m.strip())
    if not m:
        return False
    name = m.group(1)
    types = set(re.findall(r'\b([A-Z]\w*|var)(?:\s*<[^<>;]*>)?(?:\s*\[\s*\])?\s+%s\s*[=;,):]' % re.escape(name), s))
    if types:
        return not (types & {'ItemStack', 'var'})
    return bool(re.fullmatch(r'[A-Z][A-Z0-9_]*', name))


ND_READS = {'contains', 'getInt', 'getString', 'getBoolean', 'getFloat', 'getDouble', 'getLong', 'getByte',
            'getShort', 'getIntArray', 'getLongArray', 'getByteArray', 'getUUID', 'hasUUID', 'getAllKeys',
            'getTagType', 'isEmpty', 'size'}
# 取子标签：后面必须接着只读的方法，否则拿去的人可能改它
ND_DESCEND = {'getCompound', 'getList'}
ND_LIST_READS = {'size', 'isEmpty', 'getCompound', 'getString', 'getInt', 'getFloat', 'getDouble', 'getIntArray',
                 'getLongArray', 'getList', 'stream', 'get'}
ND_WRITES = {'putInt', 'putString', 'put', 'putBoolean', 'putFloat', 'putDouble', 'putLong', 'putByte', 'putShort',
             'putUUID', 'putIntArray', 'putLongArray', 'putByteArray', 'remove'}
ND_KEYWORDS = {'true', 'false', 'null', 'this', 'super', 'new', 'instanceof', 'return', 'int', 'long', 'float',
               'double', 'boolean', 'byte', 'short', 'char', 'final', 'var', 'class'}


def read_chain_ok(s, j):
    """s[j:] 以 .方法(...) 开头：这一串调用是否只读。返回 (是否只读, 调用串结束位置)。"""
    in_list = False
    while True:
        m = re.match(r'\s*\.\s*(\w+)\s*\(', s[j:])
        if not m:
            return False, j
        name = m.group(1)
        op = j + m.end() - 1
        cp = close_of(s, op)
        if cp < 0:
            return False, j
        allowed = ND_LIST_READS if in_list else ND_READS | ND_DESCEND
        if name not in allowed:
            return False, j
        descend = name in ('getCompound', 'getList', 'get') if in_list else name in ND_DESCEND
        in_list = name == 'getList'
        j = cp + 1
        if not descend:
            return True, j


def lambda_name(masked_file):
    for n in ('d', 'nbt', 'own', 'tg', 'edited'):
        if not re.search(r'(?<![\w.$])%s\b' % n, masked_file):
            return n
    return None


# 1.20.1 物品 NBT 里原版自己的键：1.21.1 变成原版组件，不能当自有数据进 custom_data
VANILLA_KEY = re.compile(r'\s*(?:"(?:display|Damage|Enchantments|StoredEnchantments|RepairCost|HideFlags|Unbreakable|'
                         r'CustomModelData|EntityTag|BlockEntityTag|BlockStateTag|Potion|CustomPotionEffects|'
                         r'CustomPotionColor|SkullOwner|pages|title|author|generation|resolved|Fireworks|Explosion|'
                         r'Trim|AttributeModifiers|CanDestroy|CanPlaceOn|LodestonePos|LodestoneDimension|'
                         r'LodestoneTracked|ChargedProjectiles)"|PotionUtils\s*\.|EnchantedBookItem\s*\.|'
                         r'ItemStack\s*\.\s*TAG_|BlockItem\s*\.|TAG_DISPLAY\b|TAG_ENCH)')


def call_first_arg(text, s, j):
    """s[j:] 以 .方法( 开头时，返回第一个参数的原文；否则 None。"""
    m = re.match(r'\s*\.\s*\w+\s*\(', s[j:])
    if not m:
        return None
    op = j + m.end() - 1
    cp = close_of(s, op)
    if cp < 0:
        return None
    a, b = split_top(s[op + 1:cp], [','])[0]
    return text[op + 1 + a:op + 1 + b]


def vanilla_key(arg):
    return arg is not None and bool(VANILLA_KEY.match(arg))


ASSIGN_OPS = r'(?:[-+*/%&|^]|<<|>>>?)?=(?!=)'


def not_effectively_final(masked_file, args_masked):
    """参数里用到的局部变量有没有在文件里被重新赋值（按名字粗查，字段也算进去，宁可少改）。"""
    names = set()
    for m in re.finditer(r'(?<![\w.$])([a-z_]\w*)\b(?!\s*\()', args_masked):
        if m.group(1) not in ND_KEYWORDS:
            names.add(m.group(1))
    for n in names:
        if re.search(r'(?:\+\+|--)\s*%s\b|(?<![\w.$])%s\s*(?:\+\+|--)' % (n, n), masked_file):
            return n
        for a in re.finditer(r'(?<![\w.$])%s\s*%s' % (n, ASSIGN_OPS), masked_file):
            before = masked_file[:a.start()].rstrip()
            # 声明（int n = ...、List<X> n = ...）不算重新赋值
            if before and (_ident_char(before[-1]) or before[-1] in '>]') and \
                    not re.search(r'\breturn$', before):
                continue
            return n
    return None


STMT_PREV = re.compile(r'(?:[;{})]|->|\belse|:)\s*$')


def statement_head(s, start):
    """start 处是不是一条语句的开头；是 lambda 表达式体时返回 'lambda'。"""
    before = s[max(0, start - 80):start]
    m = STMT_PREV.search(before)
    if not m:
        return None
    if m.group(0).strip().startswith('->'):
        return 'lambda'
    if m.group(0).strip() == ':':
        # 三目运算符的冒号不算
        q = s.rfind('?', max(0, start - 200), start)
        c = s.rfind(';', max(0, start - 200), start)
        if q > c:
            return None
    return 'stmt'


WRITE_HEAD = re.compile(r'\.\s*(getOrCreateTag\s*\(\s*\)|getTag\s*\(\s*\)|getOrCreateTagElement\s*\(|getTagElement\s*\()')


def parse_write(text, s, dot):
    """dot 处是 X.getOrCreateTag().putY(...) 这类整句写。返回 dict 或 None。"""
    m = WRITE_HEAD.match(s, dot)
    if not m:
        return None
    rs = receiver_start(s, dot)
    if rs is None or not_itemstack(s, s[rs:dot]):
        return None
    key = None
    j = m.end()
    head = m.group(1)
    if head.endswith('('):
        op = m.end() - 1
        cp = close_of(s, op)
        if cp < 0:
            return None
        key = text[op + 1:cp].strip()
        if not key or ',' in s[op + 1:cp]:
            return None
        j = cp + 1
    w = re.match(r'\s*\.\s*(\w+)\s*\(', s[j:])
    if not w or w.group(1) not in ND_WRITES:
        return None
    if vanilla_key(key) or vanilla_key(call_first_arg(text, s, j)):
        return None
    op = j + w.end() - 1
    cp = close_of(s, op)
    if cp < 0:
        return None
    kind = statement_head(s, rs)
    if not kind:
        return None
    if kind == 'stmt' and not re.match(r'\s*;', s[cp + 1:]):
        return None
    if kind == 'lambda' and not re.match(r'\s*[;),]', s[cp + 1:]):
        return None
    return {'start': rs, 'end': cp + 1, 'recv': text[rs:dot], 'recv_m': s[rs:dot], 'key': key,
            'call': text[j + w.start(1):cp + 1], 'args': text[op + 1:cp],
            'method': w.group(1), 'args_m': s[op + 1:cp], 'kind': kind, 'head': head}


def nd_write(text, hits):
    pos = 0
    name = lambda_name(mask(text))
    while True:
        s = mask(text)
        m = WRITE_HEAD.search(s, pos)
        if not m:
            return text
        w = parse_write(text, s, m.start())
        if not w:
            pos = m.end()
            continue
        recv = w['recv']
        # remove 一个键：不用 lambda
        if w['method'] == 'remove' and w['key'] is None:
            if ',' in w['args_m']:
                pos = m.end()
                continue
            new = 'StackData.remove(%s, %s)' % (recv, w['args'].strip())
            text = text[:w['start']] + new + text[w['end']:]
            hits['StackData.remove'] += 1
            pos = w['start'] + len(new)
            continue
        if not name:
            hits['?物品数据：找不到能用的 lambda 参数名'] += 1
            pos = m.end()
            continue
        # 同一个接收者、同一个子标签的连续几句并成一次 edit
        group = [w]
        if w['kind'] == 'stmt' and '(' not in w['recv_m']:
            while True:
                semi = s.find(';', group[-1]['end'])
                nxt = re.match(r'[ \t]*\n[ \t]*', s[semi + 1:])
                if not nxt:
                    break
                p2 = semi + 1 + nxt.end()
                if not s.startswith(w['recv_m'], p2):
                    break
                d2 = p2 + len(w['recv_m'])
                if not WRITE_HEAD.match(s, d2):
                    break
                w2 = parse_write(text, s, d2)
                if not w2 or w2['start'] != p2 or w2['recv'] != recv or w2['key'] != w['key'] or w2['kind'] != 'stmt':
                    break
                group.append(w2)
        bad = None
        for g in group:
            bad = bad or not_effectively_final(s, g['args_m'])
        if bad:
            hits['?物品数据：整句写的参数用到会变的变量，没改'] += 1
            pos = m.end()
            continue
        head = 'StackData.edit(%s, ' % recv if w['key'] is None else 'StackData.edit(%s, %s, ' % (recv, w['key'])
        if len(group) == 1:
            new = '%s%s -> %s.%s)' % (head, name, name, w['call'])
            end = w['end']
        else:
            ind = re.match(r'[ \t]*', text[line_start(text, w['start']):]).group(0)
            body = ''.join('%s    %s.%s;\n' % (ind, name, g['call']) for g in group)
            new = '%s%s -> {\n%s%s})' % (head, name, body, ind)
            end = group[-1]['end']
        text = text[:w['start']] + new + text[end:]
        hits['StackData.edit（整句写，%d 句一组）' % len(group) if len(group) > 1 else 'StackData.edit（整句写）'] += 1
        pos = w['start'] + len(new)


READ_HEAD = re.compile(r'\.\s*(getTag|getOrCreateTag|getTagElement|getOrCreateTagElement)\s*\(')
DECL_BEFORE = re.compile(r'(?:\bfinal\s+)?\b(?:CompoundTag|var)\s+(\w+)\s*=\s*$')


def enclosing_block_end(s, i):
    depth = 0
    for k in range(i - 1, -1, -1):
        ch = s[k]
        if ch == '}':
            depth += 1
        elif ch == '{':
            if depth == 0:
                return close_of(s, k)
            depth -= 1
    return len(s)


def var_uses_read_only(text, s, name, start, end):
    """name 在 [start, end) 里的每次出现都只是判空或者只读调用。返回 (只读, 有没有判空)。"""
    nullchk = False
    for u in re.finditer(r'(?<![\w.$])%s\b' % re.escape(name), s[start:end]):
        p = start + u.start()
        q = start + u.end()
        if re.match(r'\s*[!=]=\s*null\b', s[q:]) or re.search(r'\bnull\s*[!=]=\s*$', s[max(0, p - 12):p]):
            nullchk = True
            continue
        ok, _ = read_chain_ok(s, q)
        if ok and not vanilla_key(call_first_arg(text, s, q)):
            continue
        # CompoundTag child = name.getCompound(k); 以后 child 也只读
        d = DECL_BEFORE.search(s[max(0, p - 120):p])
        c = re.match(r'\s*\.\s*getCompound\s*\(', s[q:])
        if d and c:
            cp = close_of(s, q + c.end() - 1)
            if cp > 0 and re.match(r'\s*;', s[cp + 1:]):
                child = d.group(1)
                stmt_end = s.find(';', cp) + 1
                reassigned = re.search(r'(?<![\w.$])%s\s*%s' % (re.escape(child), ASSIGN_OPS), s[stmt_end:end])
                child_ro, _ = var_uses_read_only(text, s, child, stmt_end, end)
                if child_ro and not reassigned:
                    continue
        return False, nullchk
    return True, nullchk


def nd_read(text, hits):
    pos = 0
    while True:
        s = mask(text)
        m = READ_HEAD.search(s, pos)
        if not m:
            return text
        dot = m.start()
        kind = m.group(1)
        rs = receiver_start(s, dot)
        op = m.end() - 1
        cp = close_of(s, op)
        if rs is None or cp < 0 or not_itemstack(s, s[rs:dot]):
            pos = m.end()
            continue
        key = None
        if kind.endswith('Element'):
            key = text[op + 1:cp].strip()
            if not key or ',' in s[op + 1:cp] or vanilla_key(key):
                pos = m.end()
                continue
        elif s[op + 1:cp].strip():
            # getTag(TagKey) 之类是注册表的方法
            pos = m.end()
            continue
        recv = text[rs:dot]
        after = cp + 1
        new = None
        # 判空
        nm = re.match(r'\s*([!=])=\s*null\b', s[after:])
        if nm and key is None:
            neg = nm.group(1) == '='
            new = ('!' if neg else '') + 'StackData.hasAny(%s)' % recv
            end = after + nm.end()
            text = text[:rs] + new + text[end:]
            hits['StackData.hasAny（getTag() 判空）'] += 1
            pos = rs + len(new)
            continue
        if nm and key is not None and kind == 'getTagElement':
            new = 'StackData.peekOrNull(%s, %s)' % (recv, key)
        if new is None:
            ok, _ = read_chain_ok(s, after)
            if ok and not vanilla_key(call_first_arg(text, s, after)):
                new = 'StackData.peek(%s)' % recv if key is None else 'StackData.peek(%s, %s)' % (recv, key)
        if new is None:
            d = DECL_BEFORE.search(s[max(0, rs - 120):rs])
            if d and re.match(r'\s*;', s[after:]):
                var = d.group(1)
                blk_end = enclosing_block_end(s, rs)
                stmt_end = s.find(';', after) + 1
                reassigned = re.search(r'(?<![\w.$])%s\s*%s' % (re.escape(var), ASSIGN_OPS), s[stmt_end:blk_end])
                ro, nullchk = var_uses_read_only(text, s, var, stmt_end, blk_end)
                if ro and not reassigned:
                    nullable = nullchk and kind in ('getTag', 'getTagElement')
                    fn = 'peekOrNull' if nullable else 'peek'
                    new = 'StackData.%s(%s)' % (fn, recv) if key is None else 'StackData.%s(%s, %s)' % (fn, recv, key)
        if new is None:
            hits['?物品数据：%s 的结果不是只读用法，没改' % kind] += 1
            pos = m.end()
            continue
        text = text[:rs] + new + text[after:]
        hits['StackData.%s（%s）' % (new.split('(')[0].split('.')[-1], kind)] += 1
        pos = rs + len(new)


HAS_TAG = re.compile(r'\.\s*hasTag\s*\(\s*\)')


def nd_has(text, hits):
    pos = 0
    while True:
        s = mask(text)
        m = HAS_TAG.search(s, pos)
        if not m:
            return text
        rs = receiver_start(s, m.start())
        if rs is None or not_itemstack(s, s[rs:m.start()]):
            pos = m.end()
            continue
        recv = text[rs:m.start()]
        neg = rs > 0 and s[rs - 1] == '!' and (rs < 2 or s[rs - 2] != '!')
        if neg:
            new, a = 'StackData.isPlain(%s)' % recv, rs - 1
        else:
            new, a = '!StackData.isPlain(%s)' % recv, rs
        text = text[:a] + new + text[m.end():]
        hits['StackData.isPlain（hasTag）'] += 1
        pos = a + len(new)


REMOVE_KEY = re.compile(r'\.\s*removeTagKey\s*\(')


def nd_remove_key(text, hits):
    pos = 0
    while True:
        s = mask(text)
        m = REMOVE_KEY.search(s, pos)
        if not m:
            return text
        rs = receiver_start(s, m.start())
        cp = close_of(s, m.end() - 1)
        if rs is None or cp < 0 or not_itemstack(s, s[rs:m.start()]):
            pos = m.end()
            continue
        new = 'StackData.remove(%s, %s)' % (text[rs:m.start()], text[m.end():cp].strip())
        text = text[:rs] + new + text[cp + 1:]
        hits['StackData.remove（removeTagKey）'] += 1
        pos = rs + len(new)


METHOD_HEAD = re.compile(r'\(([^()]*)\)\s*(?:throws\s+[\w.,\s]+)?\{')


def provider_in_scope(s, i):
    """i 所在的方法（含外层方法）参数里的 HolderLookup.Provider；没有就看 GameTestHelper，再没有返回 None。"""
    k = i
    while True:
        k = s.rfind('{', 0, k)
        if k < 0:
            return None
        if close_of(s, k) < i:
            continue
        hdr = s[max(0, k - 400):k + 1]
        m = None
        for m in METHOD_HEAD.finditer(hdr):
            pass
        if m and m.end() == len(hdr):
            params = m.group(1)
            p = re.search(r'\bHolderLookup\.Provider\s+(\w+)', params)
            if p:
                return p.group(1)
            p = re.search(r'\bGameTestHelper\s+(\w+)', params)
            if p:
                return '%s.getLevel().registryAccess()' % p.group(1)


def declared_itemstack(s, name):
    return bool(re.search(r'\bItemStack\s+%s\b' % re.escape(name), s))


ITEM_OF = re.compile(r'(?<![\w.$])ItemStack\s*\.\s*of\s*\(')
ITEM_SAVE = re.compile(r'\.\s*save\s*\(\s*new\s+CompoundTag\s*\(\s*\)\s*\)')


def nd_of_save(text, hits):
    pos = 0
    while True:
        s = mask(text)
        m = ITEM_OF.search(s, pos)
        if not m:
            break
        cp = close_of(s, m.end() - 1)
        prov = provider_in_scope(s, m.start())
        if cp < 0 or not prov:
            hits['?物品数据：ItemStack.of 附近没有 HolderLookup.Provider，没改'] += 1
            pos = m.end()
            continue
        new = 'StackData.load(%s, %s)' % (text[m.end():cp].strip(), prov)
        text = text[:m.start()] + new + text[cp + 1:]
        hits['StackData.load（ItemStack.of）'] += 1
        pos = m.start() + len(new)
    pos = 0
    while True:
        s = mask(text)
        m = ITEM_SAVE.search(s, pos)
        if not m:
            return text
        rs = receiver_start(s, m.start())
        if rs is None:
            pos = m.end()
            continue
        recv = text[rs:m.start()]
        simple = re.sub(r'^this\.', '', recv)
        is_stack = re.match(r'new\s+ItemStack\s*\(', recv) or \
            (re.fullmatch(r'\w+', simple) and declared_itemstack(s, simple))
        if not is_stack:
            pos = m.end()
            continue
        prov = provider_in_scope(s, m.start())
        if not prov:
            hits['?物品数据：ItemStack.save 附近没有 HolderLookup.Provider，没改'] += 1
            pos = m.end()
            continue
        new = 'StackData.save(%s, %s)' % (recv, prov)
        text = text[:rs] + new + text[m.end():]
        hits['StackData.save（save(new CompoundTag())）'] += 1
        pos = rs + len(new)


POS_TERNARY = re.compile(r'(?<![\w.$])([\w.]+)\s*\.\s*contains\s*\(\s*([^(),]+?)\s*,\s*(?:Tag\s*\.\s*)?TAG_COMPOUND\s*\)\s*\?\s*'
                         r'NbtUtils\s*\.\s*readBlockPos\s*\(\s*\1\s*\.\s*getCompound\s*\(\s*\2\s*\)\s*\)\s*:\s*')
POS_BARE = re.compile(r'NbtUtils\s*\.\s*readBlockPos\s*\(\s*([\w.]+)\s*\.\s*getCompound\s*\(\s*([^()]+?)\s*\)\s*\)')


def nd_pos(text, hits):
    pos = 0
    while True:
        s = mask(text)
        m = POS_TERNARY.search(s, pos)
        if not m:
            break
        # 冒号后面的默认值：到这一层表达式结束（; , ) 或 }）为止
        j = m.end()
        depth = 0
        k = j
        while k < len(s):
            ch = s[k]
            if ch in '([{':
                depth += 1
            elif ch in ')]}':
                if depth == 0:
                    break
                depth -= 1
            elif ch in ';,' and depth == 0:
                break
            k += 1
        fallback = text[j:k].rstrip()
        if '?' in s[j:k]:
            pos = m.end()
            continue
        new = 'LegacyPos.read(%s, %s).orElse(%s)' % (text[m.start(1):m.end(1)], text[m.start(2):m.end(2)], fallback)
        tail = k - len(s[j:k]) + len(s[j:k].rstrip())
        text = text[:m.start()] + new + text[tail:]
        hits['LegacyPos.read（contains ? readBlockPos : 默认）'] += 1
        pos = m.start() + len(new)
    pos = 0
    while True:
        s = mask(text)
        m = POS_BARE.search(s, pos)
        if not m:
            return text
        new = 'LegacyPos.readOrOrigin(%s, %s)' % (text[m.start(1):m.end(1)], text[m.start(2):m.end(2)])
        text = text[:m.start()] + new + text[m.end():]
        hits['LegacyPos.readOrOrigin（readBlockPos）'] += 1
        pos = m.start() + len(new)


CACHE_CMP = re.compile(r'(?<![\w.$])((?:this\.)?(\w+)(?:\[[^\[\]]*\])?)\s*([!=]=)\s*$')
CACHE_SET = re.compile(r'(?<![\w.$])((?:this\.)?(\w+)(?:\[[^\[\]]*\])?)\s*=\s*$')


def nd_cache(text, hits):
    """字段里存 getTag() 的引用、下回按引用比有没有变：字段改成 Object，两头都换 StackData.identity。"""
    s = mask(text)
    sites = collections.defaultdict(list)   # 字段名 -> [(接收者起, getTag() 止)]
    for m in re.finditer(r'\.\s*getTag\s*\(\s*\)', s):
        rs = receiver_start(s, m.start())
        if rs is None or not_itemstack(s, s[rs:m.start()]):
            continue
        before = s[max(0, rs - 80):rs]
        after = s[m.end():m.end() + 80]
        f = None
        c = CACHE_CMP.search(before)
        if c:
            f = c.group(2)
        else:
            c = CACHE_SET.search(before)
            if c and re.match(r'\s*;', after):
                f = c.group(2)
        if f is None:
            a = re.match(r'\s*[!=]=\s*((?:this\.)?(\w+)(?:\[[^\[\]]*\])?)(?![\w.(\[])', after)
            if a and a.group(2) != 'null':
                f = a.group(2)
        if f:
            sites[f].append((rs, m.start(), m.end()))
    edits = []
    for f, spots in sites.items():
        decls = list(re.finditer(r'(?<![\w.$])CompoundTag(\s*\[\s*\])?(\s+)%s\b(\s*=\s*new\s+CompoundTag\s*\[)?' % re.escape(f), s))
        if len(decls) != 1:
            continue
        d = decls[0]
        # 判断这个名字是不是字段：声明在方法体外（简单看声明行开头有没有访问修饰符）
        line = s[line_start(s, d.start()):d.start()]
        if not re.search(r'\b(private|protected|public|static|final)\b', line):
            continue
        covered = [(a, b) for a, _, b in spots]
        ok = True
        for u in re.finditer(r'(?<![\w$])(?:this\.)?%s\b' % re.escape(f), s):
            p = u.start()
            if d.start() <= p < d.end():
                continue
            if s[p - 1:p] == '.' and not s[max(0, p - 5):p] == 'this.':
                ok = False
                break
            near = s[p:p + 120]
            if re.match(r'(?:this\.)?%s(?:\[[^\[\]]*\])?\s*=\s*null\s*;' % re.escape(f), near):
                continue
            if re.search(r'Arrays\s*\.\s*fill\s*\(\s*$', s[max(0, p - 20):p]) and re.match(r'%s\s*,\s*null\s*\)' % re.escape(f), near):
                continue
            # 每次出现都得挨着一处被换的 getTag()
            if not any(abs(p - a) < 90 or abs(p - b) < 90 for a, b in covered):
                ok = False
                break
        if not ok:
            hits['?物品数据：缓存字段 %s 还有别的用法，没改' % f] += 1
            continue
        edits.append(('decl', d))
        for spot in spots:
            edits.append(('site', spot))
    if not edits:
        return text
    reps = []
    for kind, v in edits:
        if kind == 'decl':
            d = v
            new = 'Object%s%s%s' % (d.group(1) or '', d.group(2), s[d.end(2):d.end(2) + len(re.match(r'\w+', s[d.end(2):]).group(0))])
            tail = ''
            if d.group(3):
                tail = re.sub(r'CompoundTag', 'Object', text[d.start(3):d.end(3)])
            reps.append((d.start(), d.end(), new + tail))
            hits['缓存字段 CompoundTag → Object'] += 1
        else:
            a, dot, b = v
            reps.append((a, b, 'StackData.identity(%s)' % text[a:dot]))
            hits['StackData.identity（getTag() 做缓存）'] += 1
    for a, b, new in sorted(reps, reverse=True):
        text = text[:a] + new + text[b:]
    return text


def g_itemdata(path, text, ctx, hits):
    if path.replace('\\', '/').rsplit('/essentialcraft5/', 1)[-1].startswith('data/'):
        return text
    text = nd_cache(text, hits)
    text = nd_write(text, hits)
    text = nd_read(text, hits)
    text = nd_has(text, hits)
    text = nd_remove_key(text, hits)
    text = nd_of_save(text, hits)
    text = nd_pos(text, hits)
    return text


# ---------------------------------------------------------------- 能力

CAP_METHODS = {
    'ECCapabilities.MRU_ITEM': 'mruItem',
    'ECCapabilities.MRU': 'mru',
    'ECCapabilities.ESPE': 'espe',
    'ECCapabilities.PLAYER_DATA': 'playerData',
    'Capabilities.ITEM_HANDLER': 'items',
    'Capabilities.FLUID_HANDLER': 'fluids',
    'Capabilities.ENERGY': 'energy',
}
# 只有 (方块实体, 面) 这一种写法的，没给面也要补 null
CAP_SIDE_REQUIRED = {'fluids', 'energy'}
# 物品、玩家不分面
CAP_NO_SIDE = {'mruItem', 'playerData'}
CAP_CALL = re.compile(r'(?<![\w$])getCapability\s*\(')
EC_CAPS_FQN = 'com.flameforge.essentialcraft5.api.ECCapabilities'
INIT_CAPS = re.compile(r'public\s+(?:@Nullable\s+)?ICapabilityProvider\s+initCapabilities\s*\(\s*(?:final\s+)?ItemStack\s+(\w+)\s*,'
                       r'\s*(?:@Nullable\s+)?CompoundTag\s+\w+\s*\)')


def cap_key(arg):
    a = re.sub(r'\s+', '', arg)
    a = a.replace(EC_CAPS_FQN + '.', 'ECCapabilities.')
    a = a.replace('net.neoforged.neoforge.capabilities.Capabilities.', 'Capabilities.')
    return CAP_METHODS.get(a)


def cap_queries(text, hits):
    while True:
        s = mask(text)
        done = True
        for m in CAP_CALL.finditer(s):
            o = m.end() - 1
            c = close_of(s, o)
            if c < 0:
                continue
            args = [(a + o + 1, b + o + 1) for a, b in split_top(s[o + 1:c], [','])]
            if len(args) > 2:
                continue
            method = cap_key(text[args[0][0]:args[0][1]])
            if method is None:
                continue
            side = text[args[1][0]:args[1][1]].strip() if len(args) == 2 else None
            if side == 'null':
                side = None
            if method in CAP_NO_SIDE and side is not None:
                hits['?能力：物品 / 玩家的查询带了面，没改'] += 1
                continue
            # 接收者：点前面允许换行缩进
            k = m.start() - 1
            while k >= 0 and s[k] in ' \t\n':
                k -= 1
            if k >= 0 and s[k] == '.':
                dot = k
                e = dot - 1
                while e >= 0 and s[e] in ' \t\n':
                    e -= 1
                rs = receiver_start(s, e + 1)
                if rs is None:
                    hits['?能力：接收者认不出，没改'] += 1
                    continue
                recv = text[rs:e + 1].strip()
                start = rs
            else:
                recv = 'this'
                start = m.start()
            if recv == 'super':
                continue
            if method in CAP_SIDE_REQUIRED and side is None:
                side = 'null'
            new = 'ECCapabilities.%s(%s%s)' % (method, recv, ', ' + side if side else '')
            end = c + 1
            r = re.match(r'\s*\.\s*resolve\s*\(\s*\)', s[end:])
            if r:
                end += r.end()
                hits['能力：去掉 .resolve()'] += 1
            text = text[:start] + new + text[end:]
            hits['能力查询 → ECCapabilities.%s' % method] += 1
            done = False
            break
        if done:
            return text


def cap_types(text, hits):
    def f(m):
        hits['能力：LazyOptional 变量 → Optional'] += 1
        return 'Optional<' + m.group(1)
    rx = re.compile(r'(?<![\w.$])LazyOptional<([^<>;=]*>\s+\w+\s*=\s*ECCapabilities\.\w+\()')
    text = rx.sub(f, text)
    n = len(re.findall(r'(ECCapabilities\.\w+\([^;]*?\))\s*\.\s*lazyMap\s*\(', text))
    if n:
        text = re.sub(r'(ECCapabilities\.\w+\([^;]*?\))(\s*\.\s*)lazyMap(\s*\()', r'\1\2map\3', text)
        hits['能力：lazyMap → map'] += n
    return text


def mru_item_providers(ctx):
    got = ctx.get('mru_item_providers')
    if got is None:
        got = set()
        for d, _, names in (w for r in ctx['roots'] for w in os.walk(r)):
            for n in names:
                if n.endswith('.java'):
                    with open(os.path.join(d, n), encoding='utf-8') as fh:
                        s = mask(fh.read())
                    for m in re.finditer(r'(?:ICapabilityProvider\s+initCapabilities|IMRUHandlerItem\s+createMRUHandler)\s*\(\s*(?:final\s+)?ItemStack\b', s):
                        spans = class_spans(s)
                        cls = innermost_class(spans, m.start())
                        if cls:
                            got.add(cls[0])
        ctx['mru_item_providers'] = got
    return got


def inherits_provider(index, name, providers, seen=None):
    seen = seen or set()
    for sup in index.supers.get(name, ()):
        if sup is None or sup in seen:
            continue
        if sup in providers:
            return True
        seen.add(sup)
        if inherits_provider(index, sup, providers, seen):
            return True
    return False


def cap_item_providers(text, ctx, hits):
    s = mask(text)
    ms = list(INIT_CAPS.finditer(s))
    if not ms:
        return text
    providers = mru_item_providers(ctx)
    spans = class_spans(s)
    headers = []
    for m in reversed(ms):
        sp = innermost_class(spans, m.start())
        cls = sp[0] if sp else None
        text = text[:m.start()] + 'public IMRUHandlerItem createMRUHandler(ItemStack %s)' % m.group(1) + text[m.end():]
        hits['物品能力：initCapabilities → createMRUHandler'] += 1
        if cls and not inherits_provider(ctx['index'], cls, providers):
            headers.append(cls)
    for cls in set(headers):
        s = mask(text)
        d = re.search(r'\bclass\s+%s\b' % re.escape(cls), s)
        if not d:
            continue
        j = d.end()
        depth = 0
        while j < len(s) and not (s[j] == '{' and depth == 0):
            if s[j] == '<':
                depth += 1
            elif s[j] == '>':
                depth -= 1
            j += 1
        hdr = s[d.end():j]
        if re.search(r'\bIMRUItemProvider\b', hdr):
            continue
        im = re.search(r'\bimplements\b', hdr)
        end = j
        while end > d.end() and s[end - 1] in ' \t\n':
            end -= 1
        if im:
            text = text[:end] + ', IMRUItemProvider' + text[end:]
        else:
            text = text[:end] + ' implements IMRUItemProvider' + text[end:]
        hits['物品能力：类头加 implements IMRUItemProvider'] += 1
    for fqn in ('com.flameforge.essentialcraft5.api.IMRUHandlerItem', 'com.flameforge.essentialcraft5.api.IMRUItemProvider'):
        if uses(body_without_imports(text), fqn.rsplit('.', 1)[-1]):
            text, _ = add_import(text, fqn)
    return text


def g_capability(path, text, ctx, hits):
    rel = path.replace('\\', '/').rsplit('/essentialcraft5/', 1)[-1]
    if rel == 'api/ECCapabilities.java':
        return text
    orig = text
    text = cap_queries(text, hits)
    text = cap_types(text, hits)
    text = cap_item_providers(text, ctx, hits)
    if text == orig:
        return text
    body = body_without_imports(text)
    if uses(body, 'ECCapabilities') and package_of(text) != 'com.flameforge.essentialcraft5.api':
        text, _ = add_import(text, EC_CAPS_FQN)
    if re.search(r'(?<![\w.$])Optional\s*<', body):
        text, _ = add_import(text, 'java.util.Optional')
    for fqn in ('net.neoforged.neoforge.capabilities.Capabilities', 'net.neoforged.neoforge.common.util.LazyOptional',
                'net.neoforged.neoforge.common.capabilities.ICapabilityProvider'):
        text, n = drop_unused_import(text, fqn)
        hits['import -' + fqn.rsplit('.', 1)[-1]] += n
    return text


GROUP_FUNCS = {'override': g_override, 'base': g_base, 'rename': g_rename, 'holder': g_holder, 'tick': g_tick,
               'blockentity': g_blockentity, 'entity': g_entity, 'menu': g_menu, 'result': g_result,
               'itemdata': g_itemdata, 'capability': g_capability}


# ---------------------------------------------------------------- 入口

def collect(paths):
    files = []
    for p in paths:
        if os.path.isdir(p):
            for d, _, names in os.walk(p):
                files.extend(os.path.join(d, n) for n in names if n.endswith('.java'))
        elif p.endswith('.java') and os.path.isfile(p):
            files.append(p)
        else:
            sys.exit('不是 .java 文件或目录：' + p)
    return sorted(set(os.path.normpath(f) for f in files))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('paths', nargs='*')
    ap.add_argument('--root', action='append')
    ap.add_argument('--groups', default=','.join(GROUPS))
    ap.add_argument('--dry', action='store_true')
    ap.add_argument('--exclude', action='append', default=[])
    a = ap.parse_args()
    groups = [g for g in GROUPS if g in a.groups.split(',')]
    roots = [os.path.abspath(r) for r in (a.root or DEFAULT_ROOTS)]
    files = collect(a.paths or roots)
    if a.exclude:
        def rel(f):
            for r in roots:
                if os.path.abspath(f).startswith(r + os.sep):
                    return os.path.relpath(f, r).replace(os.sep, '/')
            return f
        files = [f for f in files if not any(rel(f).startswith(e) for e in a.exclude)]
    index = ProjectIndex(roots)
    ctx = {'index': index, 'resolver': Resolver(index), 'roots': roots}
    hits = collections.Counter()
    changed = 0
    for p in files:
        with open(p, 'rb') as f:
            raw = f.read()
        orig = raw.decode('utf-8')
        # 规则一律按 \n 写，处理完再还原成文件原来的换行
        crlf = '\r\n' in orig
        start = orig.replace('\r\n', '\n')
        text = start
        for g in groups:
            text = GROUP_FUNCS[g](p, text, ctx, hits)
        text = fix_imports(text, start, hits)
        if crlf:
            text = text.replace('\n', '\r\n')
        if text != orig:
            changed += 1
            if not a.dry:
                with open(p, 'wb') as f:
                    f.write(text.encode('utf-8'))
    print('文件 %d 个，改动 %d 个%s' % (len(files), changed, '（未写入）' if a.dry else ''))
    for k, v in sorted(hits.items(), key=lambda kv: (kv[0].startswith('?'), kv[0].startswith('import'), -kv[1])):
        if v:
            print('%6d  %s' % (v, k))
    unk = ctx['resolver'].unknown
    if unk:
        print('RegistryObject 元素类型解析不出：' + ', '.join('%s×%d' % kv for kv in unk.most_common()))


if __name__ == '__main__':
    main()
