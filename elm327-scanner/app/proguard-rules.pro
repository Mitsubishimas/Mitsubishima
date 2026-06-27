# Сохраняем классы приложения
-keep class com.mitsubishima.scanner.** { *; }

# Сохраняем Bluetooth классы
-keep class android.bluetooth.** { *; }

# Сохраняем данные
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
