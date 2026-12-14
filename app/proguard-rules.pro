# Keep Room entities, DAOs, and generated database implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# Keep Nordic BLE library callbacks and Android BluetoothGatt reflection
-keep class no.nordicsemi.android.ble.** { *; }

# Keep 3D ring OpenGL renderer & mesh classes
-keep class com.luckring.self.ui.device.ring3d.** { *; }

# Keep Kotlin Coroutines & DataStore internals
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
