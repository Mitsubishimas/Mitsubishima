package com.mitsubishima.scanner;

import java.util.HashMap;
import java.util.Map;

public class JatcoCVTPIDs {
    
    // Стандартные OBD2 PID (Mode 01)
    public static final String ENGINE_RPM = "010C";
    public static final String VEHICLE_SPEED = "010D";
    public static final String COOLANT_TEMP = "0105";
    public static final String THROTTLE_POSITION = "0111";
    public static final String ENGINE_LOAD = "0104";
    
    // Специфичные PID для CVT Jatco (Mode 21 - расширенный)
    // Эти PID специфичны для Nissan/Infiniti с вариатором Jatco
    public static final String CVT_FLUID_TEMP = "2182";      // Температура масла CVT
    public static final String CVT_PRIMARY_PRESSURE = "2183"; // Давление первичного шкива
    public static final String CVT_SECONDARY_PRESSURE = "2184"; // Давление вторичного шкива
    public static final String CVT_GEAR_RATIO = "2185";      // Передаточное отношение
    public static final String CVT_STEP_MOTOR = "2186";      // Положение шагового мотора
    public static final String CVT_TORQUE_CONVERTER = "2187"; // Блокировка гидротрансформатора
    public static final String CVT_LINE_PRESSURE = "2188";   // Давление в магистрали
    public static final String CVT_OIL_DEGRADATION = "2189";  // Степень деградации масла (%)
    
    // Специфичные PID для Nissan (Mode 22 - производитель)
    public static final String NISSAN_CVT_TEMP = "221101";    // Альтернативный PID температуры
    public static final String NISSAN_CVT_PRESSURE = "221102"; // Альтернативный PID давления
    public static final String NISSAN_CVT_RATIO = "221103";   // Альтернативный PID передаточного
    public static final String NISSAN_ENGINE_TORQUE = "221104"; // Крутящий момент двигателя
    
    // CVT-specific DTC (коды ошибок вариатора)
    public static final Map<String, String> CVT_DTC_MAP = new HashMap<String, String>() {{
        put("P0705", "Датчик положения селектора");
        put("P0715", "Датчик скорости первичного шкива");
        put("P0720", "Датчик скорости вторичного шкива");
        put("P0725", "Датчик оборотов двигателя");
        put("P0740", "Э/м клапан блокировки гидротрансформатора");
        put("P0745", "Э/м клапан давления");
        put("P0746", "Э/м клапан давления (залипание)");
        put("P0778", "Э/м клапан вторичного давления");
        put("P0840", "Датчик давления вторичного шкива");
        put("P0845", "Датчик давления первичного шкива");
        put("P0868", "Низкое давление в магистрали");
        put("P1701", "Блок управления CVT (внутренняя ошибка)");
        put("P1740", "Блокировка гидротрансформатора");
        put("P1777", "Шаговый мотор (цепь)");
        put("P1778", "Шаговый мотор (функция)");
    }};
    
    public static String decodeDTC(String rawHex) {
        if (rawHex == null || rawHex.length() < 4) return "Нет ошибок";
        
        try {
            // Парсим режим 43 (DTC)
            String dtc = parseDTC(rawHex);
            return CVT_DTC_MAP.getOrDefault(dtc, dtc);
        } catch (Exception e) {
            return "Ошибка декодирования";
        }
    }
    
    private static String parseDTC(String hex) {
        // Упрощённый парсер DTC для демонстрации
        // В реальном приложении нужно полное декодирование
        if (hex.contains("43")) {
            return hex.substring(hex.indexOf("43") + 2).trim();
        }
        return hex;
    }
    
    // Нормальные значения для мониторинга
    public static boolean isNormalTemp(double temp) {
        return temp >= 70 && temp <= 95; // Нормальная температура CVT 70-95°C
    }
    
    public static boolean isCriticalTemp(double temp) {
        return temp > 110; // Критическая температура > 110°C
    }
    
    public static boolean isNormalPressure(double pressure) {
        return pressure > 0.5 && pressure < 5.0; // MPa
    }
    
    public static String getCVTHealth(double degradationPercent) {
        if (degradationPercent < 30) return "Отличное";
        if (degradationPercent < 60) return "Хорошее";
        if (degradationPercent < 80) return "Требует замены";
        return "КРИТИЧЕСКОЕ!";
    }
}
