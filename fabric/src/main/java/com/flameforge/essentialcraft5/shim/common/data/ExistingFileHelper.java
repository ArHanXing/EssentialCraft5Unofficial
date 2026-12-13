package com.flameforge.essentialcraft5.shim.common.data;

// 注册时仅保存生成回调。Fabric 直接加载资源文件，不执行这些回调。
public final class ExistingFileHelper {
    private ExistingFileHelper() {}

    public static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException("Fabric 使用已生成的资源，无法运行数据生成器");
    }
}
