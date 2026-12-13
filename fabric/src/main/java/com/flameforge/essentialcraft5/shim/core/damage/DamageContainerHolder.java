package com.flameforge.essentialcraft5.shim.core.damage;

import java.util.Stack;

import com.flameforge.essentialcraft5.shim.common.damagesource.DamageContainer;

public interface DamageContainerHolder {
    Stack<DamageContainer> ec5$damageContainers();
}
