# Consumer proguard rules for :core module
-keep class kotlin.coroutines.jvm.internal.SpillingKt { *; }
-keep class com.dokar.quickjs.** { *; }
-keep class com.tavro.core.sync.supabase.** { *; }
-keepclassmembers class com.tavro.core.sync.supabase.** { *; }
-keep class com.tavro.core.gifts.** { *; }
-keepclassmembers class com.tavro.core.gifts.** { *; }
