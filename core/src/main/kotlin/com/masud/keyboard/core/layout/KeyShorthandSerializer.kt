package com.masud.keyboard.core.layout

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Reads a plain JSON string `"q"` as `{"type": "char", "value": "q"}`; objects pass through. */
object KeyShorthandSerializer : JsonTransformingSerializer<KeyDef>(KeyDef.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonPrimitive && element.isString) {
            buildJsonObject {
                put("type", "char")
                put("value", element.content)
            }
        } else {
            element
        }
}

object KeyListSerializer : KSerializer<List<KeyDef>> by ListSerializer(KeyShorthandSerializer)

object KeyRowsSerializer : KSerializer<List<List<KeyDef>>> by ListSerializer(KeyListSerializer)
