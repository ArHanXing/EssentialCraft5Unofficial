package com.flameforge.essentialcraft5.shim.core.bus;

import java.io.Serializable;
import java.util.function.Consumer;

// addListener 不带事件类时靠它认事件类型：目标类型可序列化，javac 就会给 lambda 和方法引用生成 writeReplace，
// 从 SerializedLambda 里读出实例化后的参数类型，用不着去翻隐藏类的常量池。
@FunctionalInterface
public interface ListenerLambda<T> extends Consumer<T>, Serializable {
}
