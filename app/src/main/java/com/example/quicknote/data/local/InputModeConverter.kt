package com.example.quicknote.data.local

import androidx.room.TypeConverter

class InputModeConverter {
    @TypeConverter
    fun fromInputMode(mode: InputMode): String = mode.name

    @TypeConverter
    fun toInputMode(value: String): InputMode =
        runCatching { InputMode.valueOf(value) }.getOrDefault(InputMode.TYPED)
}
