package com.mitsubishima.scanner;

import android.os.Environment;
import android.util.Log;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DataLogger {
    private static final String TAG = "DataLogger";
    private List<String> logEntries = new ArrayList<>();
    private boolean logging = false;
    private File logFile;
    private FileWriter writer;
    
    public void startLogging() {
        try {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
            if (!dir.exists()) dir.mkdirs();
            
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            logFile = new File(dir, "CVT_LOG_" + timestamp + ".csv");
            
            writer = new FileWriter(logFile);
            writer.write("Timestamp,RPM,Speed,Throttle,CoolantTemp,CVTTemp,PrimaryPressure,SecondaryPressure,GearRatio,StepMotor,TCStatus,OilDegradation\n");
            
            logging = true;
            Log.d(TAG, "Логирование начато: " + logFile.getAbsolutePath());
        } catch (IOException e) {
            Log.e(TAG, "Ошибка создания лог-файла: " + e.getMessage());
        }
    }
    
    public void logData(java.util.Map<String, Object> data) {
        if (!logging || writer == null) return;
        
        try {
            String timestamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
            String line = String.format("%s,%.0f,%.0f,%.1f,%.0f,%.0f,%.2f,%.2f,%.2f,%.0f,%s,%.0f\n",
                timestamp,
                data.get("rpm"),
                data.get("speed"),
                data.get("throttle"),
                data.get("coolantTemp"),
                data.get("cvtTemp"),
                data.get("primaryPressure"),
                data.get("secondaryPressure"),
                data.get("gearRatio"),
                data.get("stepMotor"),
                data.get("tcStatus"),
                data.get("oilDegradation")
            );
            
            writer.write(line);
            writer.flush();
        } catch (IOException e) {
            Log.e(TAG, "Ошибка записи: " + e.getMessage());
        }
    }
    
    public void stopLogging() {
        logging = false;
        try {
            if (writer != null) {
                writer.close();
                Log.d(TAG, "Лог сохранён: " + logFile.getAbsolutePath());
            }
        } catch (IOException e) {
            Log.e(TAG, "Ошибка закрытия файла: " + e.getMessage());
        }
    }
    
    public boolean isLogging() {
        return logging;
    }
    
    public File getLogFile() {
        return logFile;
    }
}
