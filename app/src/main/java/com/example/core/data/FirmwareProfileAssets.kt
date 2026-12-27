package com.example.core.data

import android.content.Context
import com.example.core.model.FirmwareProfile
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class FirmwareProfileRepository(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val profileAdapter = moshi.adapter(FirmwareProfile::class.java)

    fun loadBuiltInProfiles(): List<FirmwareProfile> {
        val assetDir = "firmware_profiles"
        val files = runCatching { context.assets.list(assetDir)?.toList().orEmpty() }.getOrDefault(emptyList())
        return files
            .filter { it.endsWith(".json") }
            .sorted()
            .mapNotNull { filename ->
                runCatching {
                    context.assets.open("$assetDir/$filename").bufferedReader().use { reader ->
                        profileAdapter.fromJson(reader.readText())
                    }
                }.getOrNull()
            }
            .sortedBy { profile ->
                when (profile.id) {
                    "makerwork" -> 0
                    "marlin" -> 1
                    "makercore" -> 2
                    "reprap" -> 3
                    "smoothieware" -> 4
                    "klipper" -> 5
                    else -> 99
                }
            }
    }

    fun parseCustomProfile(json: String): Result<FirmwareProfile> = runCatching {
        profileAdapter.fromJson(json) ?: error("ساختار پروفایل فرمور نامعتبر است")
    }
}
