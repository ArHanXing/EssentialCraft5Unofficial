package com.flameforge.essentialcraft5.shim.client.model.geometry;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

@FunctionalInterface
public interface IGeometryLoader<T> {
    T read(JsonObject json, JsonDeserializationContext context) throws JsonParseException;
}
