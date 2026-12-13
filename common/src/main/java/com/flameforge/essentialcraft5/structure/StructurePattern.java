package com.flameforge.essentialcraft5.structure;

import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

// 按机器朝北时写：x 向东、y 向上、z 向南，判定时按朝向旋转；layer 从下往上调，行从北往南、行内从西往东，空格是不管。
// anchor 的字符在全部层里恰好出现一次，所在层是 y = 0；各层行数、行长必须一样，不对的在 build() 时直接抛异常。
// 定义在类加载时构造，那时方块还没注册，规则里的方块一律传 Supplier。
// 只读已完全加载的区块，绝不触发区块加载；判定和研究手册画图共用这一份。
public final class StructurePattern {

    public static final String KEY_AIR = "structure.essentialcraft5.rule.air";
    public static final String KEY_ANY_BLOCK = "structure.essentialcraft5.rule.any_block";
    public static final String KEY_MISMATCH = "structure.essentialcraft5.mismatch";

    private static final Comparator<BlockPos> ORDER = Comparator.<BlockPos>comparingInt(BlockPos::getY)
            .thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getX);

    // 按 y、z、x 排序：第一个不符的就是最下层、最北、最西那格，和玩家从下往上搭的顺序一致
    private final BlockPos[] offsets;
    private final Rule[] rules;
    private final BlockPos[][] rotated = new BlockPos[Rotation.values().length][];
    private final Map<BlockPos, Rule> ruleMap;
    private final List<Layer> layers;
    private final int requiredCount;

    private StructurePattern(Map<BlockPos, Rule> entries) {
        List<Map.Entry<BlockPos, Rule>> sorted = new ArrayList<>(entries.entrySet());
        sorted.sort(Map.Entry.comparingByKey(ORDER));
        offsets = new BlockPos[sorted.size()];
        rules = new Rule[sorted.size()];
        Map<BlockPos, Rule> map = new LinkedHashMap<>();
        int required = 0;
        for (int i = 0; i < sorted.size(); i++) {
            offsets[i] = sorted.get(i).getKey();
            rules[i] = sorted.get(i).getValue();
            map.put(offsets[i], rules[i]);
            if (!rules[i].isOptional()) {
                required++;
            }
        }
        for (Rotation rotation : Rotation.values()) {
            BlockPos[] out = new BlockPos[offsets.length];
            for (int i = 0; i < offsets.length; i++) {
                out[i] = offsets[i].rotate(rotation);
            }
            rotated[rotation.ordinal()] = out;
        }
        ruleMap = Collections.unmodifiableMap(map);
        requiredCount = required;
        layers = buildLayers();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static Rotation rotation(Direction facing) {
        return switch (facing) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public Map<BlockPos, Rule> rules() {
        return ruleMap;
    }

    public int size() {
        return rules.length;
    }

    public int requiredCount() {
        return requiredCount;
    }

    public static BlockPos toWorld(BlockPos origin, BlockPos offset, Direction facing) {
        return origin.offset(offset.rotate(rotation(facing)));
    }

    public List<BlockPos> offsets(Rule rule) {
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < rules.length; i++) {
            if (rules[i] == rule) {
                out.add(offsets[i]);
            }
        }
        return out;
    }

    // 取方块实体用 ECLevels.loadedBlockEntity，别用 level.getBlockEntity，会触发区块加载
    public List<BlockPos> positions(Rule rule, BlockPos origin, Direction facing) {
        BlockPos[] offs = rotated[rotation(facing).ordinal()];
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < rules.length; i++) {
            if (rules[i] == rule) {
                out.add(origin.offset(offs[i]));
            }
        }
        return out;
    }

    public List<Layer> layers() {
        return layers;
    }

    // 不缓存，机器里用 StructureCache。超出世界高度的格子按虚空空气算，不算没加载
    public Match match(Level level, BlockPos origin, Direction facing) {
        BlockPos[] offs = rotated[rotation(facing).ordinal()];
        boolean unknown = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < rules.length; i++) {
            Rule rule = rules[i];
            if (rule.isOptional()) {
                continue;
            }
            pos.setWithOffset(origin, offs[i]);
            BlockState state;
            if (level.isOutsideBuildHeight(pos)) {
                state = Blocks.VOID_AIR.defaultBlockState();
            } else if (!ECLevels.isFullyLoaded(level, pos)) {
                // 先别下结论：后面已加载的格子里若有确定不符的，结果仍是 MISMATCH
                unknown = true;
                continue;
            } else {
                state = level.getBlockState(pos);
            }
            if (!rule.test(level, pos, state)) {
                return new Match(StructureResult.MISMATCH, new Mismatch(pos.immutable(), offsets[i], rule, state));
            }
        }
        return unknown ? Match.UNKNOWN : Match.MATCHED;
    }

    private List<Layer> buildLayers() {
        // 网格包含原点（机器自己），即使原点没写规则，手册也要画出机器在哪
        int minX = 0;
        int maxX = 0;
        int minY = 0;
        int maxY = 0;
        int minZ = 0;
        int maxZ = 0;
        for (BlockPos offset : offsets) {
            minX = Math.min(minX, offset.getX());
            maxX = Math.max(maxX, offset.getX());
            minY = Math.min(minY, offset.getY());
            maxY = Math.max(maxY, offset.getY());
            minZ = Math.min(minZ, offset.getZ());
            maxZ = Math.max(maxZ, offset.getZ());
        }
        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;
        List<Layer> out = new ArrayList<>();
        for (int y = minY; y <= maxY; y++) {
            Rule[] cells = new Rule[width * depth];
            for (int i = 0; i < offsets.length; i++) {
                if (offsets[i].getY() == y) {
                    cells[(offsets[i].getZ() - minZ) * width + (offsets[i].getX() - minX)] = rules[i];
                }
            }
            out.add(new Layer(y, minX, minZ, width, depth, Collections.unmodifiableList(Arrays.asList(cells))));
        }
        return List.copyOf(out);
    }

    public record Match(StructureResult result, @Nullable Mismatch mismatch) {

        static final Match MATCHED = new Match(StructureResult.MATCH, null);
        static final Match UNKNOWN = new Match(StructureResult.UNKNOWN, null);

        public boolean matches() {
            return result == StructureResult.MATCH;
        }
    }

    public record Mismatch(BlockPos pos, BlockPos offset, Rule rule, BlockState found) {

        public Component message() {
            return Component.translatable(KEY_MISMATCH, rule.legend(), pos.getX(), pos.getY(), pos.getZ());
        }
    }

    public record Layer(int y, int minX, int minZ, int width, int depth, List<Rule> cells) {

        @Nullable
        public Rule at(int column, int row) {
            return cells.get(row * width + column);
        }

        public int anchorColumn() {
            return -minX;
        }

        public int anchorRow() {
            return -minZ;
        }

        public List<Rule> distinctRules() {
            Set<Rule> seen = new LinkedHashSet<>();
            for (Rule rule : cells) {
                if (rule != null) {
                    seen.add(rule);
                }
            }
            return List.copyOf(seen);
        }

        public boolean isEmpty() {
            for (Rule rule : cells) {
                if (rule != null) {
                    return false;
                }
            }
            return true;
        }
    }

    // 只该看传进来的 state；要看别的格子，自己保证区块已加载
    @FunctionalInterface
    public interface Test {

        boolean test(BlockGetter level, BlockPos pos, BlockState state);
    }

    // positions 按实例找格子，要列位置的规则存成静态字段复用
    public static final class Rule {

        private enum Kind {
            BLOCK, TAG, AIR, ANY_BLOCK, PREDICATE
        }

        private final Kind kind;
        private final List<Supplier<? extends Block>> blocks;
        @Nullable
        private final TagKey<Block> tag;
        @Nullable
        private final Test test;
        @Nullable
        private final Supplier<BlockState> display;
        @Nullable
        private final String legendKey;
        private final boolean optional;

        private Rule(Kind kind, List<Supplier<? extends Block>> blocks, @Nullable TagKey<Block> tag, @Nullable Test test,
                     @Nullable Supplier<BlockState> display, @Nullable String legendKey, boolean optional) {
            this.kind = kind;
            this.blocks = blocks;
            this.tag = tag;
            this.test = test;
            this.display = display;
            this.legendKey = legendKey;
            this.optional = optional;
        }

        public static Rule block(Supplier<? extends Block> block) {
            return new Rule(Kind.BLOCK, List.of(Objects.requireNonNull(block)), null, null, null, null, false);
        }

        public static Rule block(Supplier<? extends Block> block, String legendKey) {
            return new Rule(Kind.BLOCK, List.of(Objects.requireNonNull(block)), null, null, null, Objects.requireNonNull(legendKey), false);
        }

        @SafeVarargs
        public static Rule anyOf(String legendKey, Supplier<? extends Block>... blocks) {
            if (blocks.length == 0) {
                throw new IllegalArgumentException("anyOf 至少要一个方块");
            }
            return new Rule(Kind.BLOCK, List.of(blocks), null, null, null, Objects.requireNonNull(legendKey), false);
        }

        public static Rule tag(TagKey<Block> tag, Supplier<BlockState> display, String legendKey) {
            return new Rule(Kind.TAG, List.of(), Objects.requireNonNull(tag), null, Objects.requireNonNull(display), Objects.requireNonNull(legendKey), false);
        }

        public static Rule air() {
            return new Rule(Kind.AIR, List.of(), null, null, null, null, false);
        }

        public static Rule anyBlock() {
            return new Rule(Kind.ANY_BLOCK, List.of(), null, null, null, null, false);
        }

        public static Rule predicate(Test test, Supplier<BlockState> display, String legendKey) {
            return new Rule(Kind.PREDICATE, List.of(), null, Objects.requireNonNull(test), Objects.requireNonNull(display), Objects.requireNonNull(legendKey), false);
        }

        public Rule optional() {
            return new Rule(kind, blocks, tag, test, display, legendKey, true);
        }

        public Rule legend(String legendKey) {
            return new Rule(kind, blocks, tag, test, display, Objects.requireNonNull(legendKey), optional);
        }

        public boolean test(BlockGetter level, BlockPos pos, BlockState state) {
            return switch (kind) {
                case BLOCK -> {
                    for (Supplier<? extends Block> block : blocks) {
                        if (state.is(block.get())) {
                            yield true;
                        }
                    }
                    yield false;
                }
                case TAG -> state.is(Objects.requireNonNull(tag));
                case AIR -> state.isAir();
                case ANY_BLOCK -> !state.isAir();
                case PREDICATE -> Objects.requireNonNull(test).test(level, pos, state);
            };
        }

        public boolean isOptional() {
            return optional;
        }

        public boolean isAir() {
            return kind == Kind.AIR;
        }

        public boolean usesBlockName() {
            return kind == Kind.BLOCK && legendKey == null;
        }

        @Nullable
        public TagKey<Block> tag() {
            return tag;
        }

        @Nullable
        public String legendKey() {
            return legendKey;
        }

        public BlockState displayState() {
            return switch (kind) {
                case BLOCK -> blocks.get(0).get().defaultBlockState();
                case AIR -> Blocks.AIR.defaultBlockState();
                case ANY_BLOCK -> display != null ? display.get() : Blocks.STONE.defaultBlockState();
                case TAG, PREDICATE -> Objects.requireNonNull(display).get();
            };
        }

        public List<Block> displayBlocks() {
            switch (kind) {
                case AIR -> {
                    return List.of();
                }
                case BLOCK -> {
                    List<Block> out = new ArrayList<>();
                    for (Supplier<? extends Block> block : blocks) {
                        out.add(block.get());
                    }
                    return out;
                }
                case TAG -> {
                    List<Block> out = new ArrayList<>();
                    for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(Objects.requireNonNull(tag))) {
                        out.add(holder.value());
                    }
                    return out.isEmpty() ? List.of(displayState().getBlock()) : out;
                }
                default -> {
                    return List.of(displayState().getBlock());
                }
            }
        }

        public Component legend() {
            if (legendKey != null) {
                return Component.translatable(legendKey);
            }
            return switch (kind) {
                case AIR -> Component.translatable(KEY_AIR);
                case ANY_BLOCK -> Component.translatable(KEY_ANY_BLOCK);
                default -> displayState().getBlock().getName();
            };
        }

        @Override
        public String toString() {
            return "Rule[" + kind + (legendKey != null ? " " + legendKey : "") + (optional ? " optional" : "") + "]";
        }
    }

    // 字符网格和 at() 可以混用，同一格不能写两次
    public static final class Builder {

        private final Map<Character, Rule> symbols = new LinkedHashMap<>();
        private final List<String[]> layers = new ArrayList<>();
        private final Map<BlockPos, Rule> explicit = new LinkedHashMap<>();
        @Nullable
        private Character anchor;

        private Builder() {
        }

        public Builder where(char symbol, Rule rule) {
            if (symbol == ' ') {
                throw new IllegalArgumentException("空格表示「不管」，不能定义成规则");
            }
            if (symbols.put(symbol, Objects.requireNonNull(rule)) != null) {
                throw new IllegalArgumentException("字符「" + symbol + "」定义了两次");
            }
            return this;
        }

        public Builder layer(String... rows) {
            if (rows.length == 0) {
                throw new IllegalArgumentException("一层至少要一行");
            }
            layers.add(rows.clone());
            return this;
        }

        // 可以再用 where 给它定义规则，那样原点也参与判定
        public Builder anchor(char symbol) {
            if (symbol == ' ') {
                throw new IllegalArgumentException("原点字符不能是空格");
            }
            anchor = symbol;
            return this;
        }

        public Builder at(int x, int y, int z, Rule rule) {
            if (explicit.put(new BlockPos(x, y, z), Objects.requireNonNull(rule)) != null) {
                throw new IllegalArgumentException("偏移 " + x + ", " + y + ", " + z + " 写了两次");
            }
            return this;
        }

        public StructurePattern build() {
            Map<BlockPos, Rule> entries = new LinkedHashMap<>();
            if (!layers.isEmpty()) {
                addLayers(entries);
            }
            for (Map.Entry<BlockPos, Rule> entry : explicit.entrySet()) {
                if (entries.put(entry.getKey(), entry.getValue()) != null) {
                    throw new IllegalStateException("偏移 " + entry.getKey().toShortString() + " 在字符网格和 at() 里都写了");
                }
            }
            if (entries.isEmpty()) {
                throw new IllegalStateException("结构里一格规则都没有");
            }
            return new StructurePattern(entries);
        }

        private void addLayers(Map<BlockPos, Rule> entries) {
            if (anchor == null) {
                throw new IllegalStateException("用了 layer() 就要用 anchor() 指定机器所在的字符");
            }
            int rows = layers.get(0).length;
            int columns = layers.get(0)[0].length();
            int anchorLayer = -1;
            int anchorRow = -1;
            int anchorColumn = -1;
            for (int l = 0; l < layers.size(); l++) {
                String[] layer = layers.get(l);
                if (layer.length != rows) {
                    throw new IllegalStateException("第 " + (l + 1) + " 层有 " + layer.length + " 行，第 1 层有 " + rows + " 行（各层必须一样大，否则上下对不齐）");
                }
                for (int r = 0; r < rows; r++) {
                    if (layer[r].length() != columns) {
                        throw new IllegalStateException("第 " + (l + 1) + " 层第 " + (r + 1) + " 行长 " + layer[r].length() + "，应为 " + columns + "（空位用空格补齐）");
                    }
                    for (int c = 0; c < columns; c++) {
                        char ch = layer[r].charAt(c);
                        if (ch == anchor) {
                            if (anchorLayer >= 0) {
                                throw new IllegalStateException("原点字符「" + ch + "」出现了不止一次");
                            }
                            anchorLayer = l;
                            anchorRow = r;
                            anchorColumn = c;
                        } else if (ch != ' ' && !symbols.containsKey(ch)) {
                            throw new IllegalStateException("第 " + (l + 1) + " 层的字符「" + ch + "」没有用 where 定义");
                        }
                    }
                }
            }
            if (anchorLayer < 0) {
                throw new IllegalStateException("原点字符「" + anchor + "」在各层里都没有出现");
            }
            for (int l = 0; l < layers.size(); l++) {
                String[] layer = layers.get(l);
                for (int r = 0; r < rows; r++) {
                    for (int c = 0; c < columns; c++) {
                        char ch = layer[r].charAt(c);
                        Rule rule = ch == ' ' ? null : symbols.get(ch);
                        if (rule != null) {
                            entries.put(new BlockPos(c - anchorColumn, l - anchorLayer, r - anchorRow), rule);
                        }
                    }
                }
            }
        }
    }
}
