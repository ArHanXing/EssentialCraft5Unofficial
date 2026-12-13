package com.flameforge.essentialcraft5.shim.core.scan;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.flameforge.essentialcraft5.shim.api.distmarker.Dist;
import com.flameforge.essentialcraft5.shim.fml.common.EventBusSubscriber;
import com.flameforge.essentialcraft5.shim.fml.common.Mod;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

// 只读类文件找注解，不加载没命中的类；客户端专用的订阅类在服务端就不会被碰到
public final class ModScan {
    public record ModClass(String className, String modId, Set<Dist> dists) {
    }

    public record Subscriber(String className, String modId, Set<Dist> dists, EventBusSubscriber.Bus bus) {
    }

    private static final String MOD = Type.getDescriptor(Mod.class);
    private static final String SUBSCRIBER = Type.getDescriptor(EventBusSubscriber.class);

    private final List<ModClass> mods = new ArrayList<>();
    private final List<Subscriber> subscribers = new ArrayList<>();
    private final List<String> annotated = new ArrayList<>();
    private final Set<String> extraAnnotations;

    private ModScan(Set<String> extraAnnotations) {
        this.extraAnnotations = extraAnnotations;
    }

    // extra 是另外要找的类注解，比如测试登记要的 @GameTestHolder，一趟扫完
    public static ModScan run(String modId, Class<?>... extra) {
        Set<String> descriptors = new LinkedHashSet<>();
        for (Class<?> c : extra) {
            descriptors.add(Type.getDescriptor(c));
        }
        ModScan scan = new ModScan(descriptors);
        for (Path root : roots(modId)) {
            scan.walk(root);
        }
        scan.mods.sort(Comparator.comparing(ModClass::className));
        scan.subscribers.sort(Comparator.comparing(Subscriber::className));
        scan.annotated.sort(null);
        return scan;
    }

    public List<ModClass> mods() {
        return mods;
    }

    public List<Subscriber> subscribers() {
        return subscribers;
    }

    public List<String> annotatedWith(Class<?> annotation) {
        String desc = Type.getDescriptor(annotation);
        return annotated.stream().filter(s -> s.startsWith(desc + " ")).map(s -> s.substring(desc.length() + 1)).toList();
    }

    private static Set<Path> roots(String modId) {
        Set<Path> roots = new LinkedHashSet<>(FabricLoader.getInstance().getModContainer(modId)
                .orElseThrow(() -> new IllegalStateException("找不到模组 " + modId)).getRootPaths());
        try {
            // 开发环境里类目录和资源目录分开，模组容器只报资源那一个
            Path own = Path.of(ModScan.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isDirectory(own)) {
                roots.add(own);
            }
        } catch (URISyntaxException | RuntimeException e) {
            throw new IllegalStateException("找不到转接层所在的类目录", e);
        }
        return roots;
    }

    private void walk(Path root) {
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                try (InputStream in = Files.newInputStream(p)) {
                    visit(new ClassReader(in));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("扫描 " + root + " 失败", e);
        }
    }

    private void visit(ClassReader reader) {
        String className = reader.getClassName().replace('/', '.');
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                if (desc.equals(MOD)) {
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        private String modId;
                        private Set<Dist> dists = EnumSet.allOf(Dist.class);

                        @Override
                        public void visit(String name, Object value) {
                            if ("value".equals(name)) {
                                modId = (String) value;
                            }
                        }

                        @Override
                        public AnnotationVisitor visitArray(String name) {
                            if (!"dist".equals(name)) {
                                return null;
                            }
                            dists = EnumSet.noneOf(Dist.class);
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitEnum(String n, String descriptor, String value) {
                                    dists.add(Dist.valueOf(value));
                                }
                            };
                        }

                        @Override
                        public void visitEnd() {
                            mods.add(new ModClass(className, modId, dists));
                        }
                    };
                }
                if (desc.equals(SUBSCRIBER)) {
                    return new SubscriberVisitor(className);
                }
                if (extraAnnotations.contains(desc)) {
                    annotated.add(desc + " " + className);
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    private final class SubscriberVisitor extends AnnotationVisitor {
        private final String className;
        private String modId = "";
        private Set<Dist> dists = EnumSet.allOf(Dist.class);
        private EventBusSubscriber.Bus bus = EventBusSubscriber.Bus.GAME;

        SubscriberVisitor(String className) {
            super(Opcodes.ASM9);
            this.className = className;
        }

        @Override
        public void visit(String name, Object value) {
            if ("modid".equals(name)) {
                modId = (String) value;
            }
        }

        @Override
        public void visitEnum(String name, String descriptor, String value) {
            if ("bus".equals(name)) {
                bus = EventBusSubscriber.Bus.valueOf(value);
            }
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            if (!"value".equals(name)) {
                return null;
            }
            dists = EnumSet.noneOf(Dist.class);
            return new AnnotationVisitor(Opcodes.ASM9) {
                @Override
                public void visitEnum(String n, String descriptor, String value) {
                    dists.add(Dist.valueOf(value));
                }
            };
        }

        @Override
        public void visitEnd() {
            subscribers.add(new Subscriber(className, modId, dists, bus));
        }
    }
}
