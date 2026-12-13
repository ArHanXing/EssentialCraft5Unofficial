package com.flameforge.essentialcraft5.shim.forgespi.locating;

import java.nio.file.Path;

public interface IModFile {
    Path findResource(String... pathName);
}
