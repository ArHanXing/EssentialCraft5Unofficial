package com.flameforge.essentialcraft5.structure;

public enum StructureResult {
    MATCH,
    MISMATCH,
    // 这时别改机器状态；原作 1.12 会顺手把区块加载起来，这里绝不触发加载
    UNKNOWN
}
