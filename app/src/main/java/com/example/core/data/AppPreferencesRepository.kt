package com.example.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.MachineConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.makerTuneDataStore: DataStore<Preferences> by preferencesDataStore(name = "makertune_prefs")

class AppPreferencesRepository(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val configAdapter = moshi.adapter(MachineConfig::class.java).indent("  ")

    private object Keys {
        val MACHINE_CONFIG_JSON = stringPreferencesKey("machine_config_json")
    }

    val machineConfig: Flow<MachineConfig> = context.makerTuneDataStore.data.map { prefs ->
        val raw = prefs[Keys.MACHINE_CONFIG_JSON]
        if (raw.isNullOrBlank()) {
            MachineConfig()
        } else {
            runCatching { configAdapter.fromJson(raw) }.getOrNull() ?: MachineConfig()
        }
    }

    suspend fun saveMachineConfig(config: MachineConfig) {
        val json = configAdapter.toJson(config)
        context.makerTuneDataStore.edit { prefs ->
            prefs[Keys.MACHINE_CONFIG_JSON] = json
        }
    }

    fun exportConfigJson(config: MachineConfig): String = configAdapter.toJson(config)

    fun parseConfigJson(json: String): Result<MachineConfig> = runCatching {
        configAdapter.fromJson(json) ?: error("ساختار JSON نامعتبر است")
    }
}
