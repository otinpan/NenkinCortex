package com.nenkincortex.network

import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import java.io.StringReader

class JsonHealthParser : HealthParser {
    override fun parse(body: String): HealthPayload {
        try {
            JsonReader(StringReader(body)).use { reader ->
                reader.isLenient = false
                var status: String? = null
                var version: String? = null
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "status" -> {
                            require(status == null && reader.peek() == JsonToken.STRING)
                            status = reader.nextString()
                        }
                        "apiVersion" -> {
                            require(version == null && reader.peek() == JsonToken.STRING)
                            version = reader.nextString()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                require(reader.peek() == JsonToken.END_DOCUMENT)
                return HealthPayload(requireNotNull(status), requireNotNull(version))
            }
        } catch (_: IOException) {
            throw IllegalArgumentException("Invalid health response")
        } catch (_: IllegalStateException) {
            throw IllegalArgumentException("Invalid health response")
        }
    }
}
