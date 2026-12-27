# Yunayu Bookkeeping — release R8 / ProGuard

# Hilt
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }

# Room entities / DB
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# WorkManager workers (reflection)
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}

# Glance AppWidget & Quick Settings Tile
-keep class com.expfal.yunayu.app.widget.** { *; }
-keep class com.expfal.yunayu.app.shortcut.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver
-keep class * extends android.service.quicksettings.TileService

# Keep native methods / Parcelable boilerplate if any
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
