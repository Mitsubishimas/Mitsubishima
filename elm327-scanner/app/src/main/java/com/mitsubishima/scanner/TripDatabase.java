package com.mitsubishima.scanner;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TripDatabase extends SQLiteOpenHelper {
    private static final String DB_NAME = "cvt_trips.db";
    private static final int DB_VERSION = 1;
    
    private static final String TABLE_TRIPS = "trips";
    private static final String COL_ID = "_id";
    private static final String COL_DATE = "date";
    private static final String COL_DURATION = "duration";
    private static final String COL_MAX_TEMP = "max_temp";
    private static final String COL_AVG_TEMP = "avg_temp";
    private static final String COL_MAX_SPEED = "max_speed";
    private static final String COL_MAX_RPM = "max_rpm";
    private static final String COL_MAX_PRESSURE = "max_pressure";
    private static final String COL_DISTANCE = "distance";
    private static final String COL_WARNINGS = "warnings";
    private static final String COL_OIL_DEGRADATION = "oil_degradation";
    private static final String COL_SUMMARY = "summary";
    
    public TripDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }
    
    @Override
    public void onCreate(SQLiteDatabase db) {
        String createTable = "CREATE TABLE " + TABLE_TRIPS + " (" +
            COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
            COL_DATE + " TEXT, " +
            COL_DURATION + " INTEGER, " +
            COL_MAX_TEMP + " REAL, " +
            COL_AVG_TEMP + " REAL, " +
            COL_MAX_SPEED + " REAL, " +
            COL_MAX_RPM + " REAL, " +
            COL_MAX_PRESSURE + " REAL, " +
            COL_DISTANCE + " REAL, " +
            COL_WARNINGS + " INTEGER, " +
            COL_OIL_DEGRADATION + " REAL, " +
            COL_SUMMARY + " TEXT)";
        
        db.execSQL(createTable);
    }
    
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_TRIPS);
        onCreate(db);
    }
    
    public long saveTrip(DataLogger logger, double distance) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        
        String[] stats = logger.generateSummary().split("\n");
        
        values.put(COL_DATE, new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));
        values.put(COL_DURATION, System.currentTimeMillis());
        values.put(COL_MAX_TEMP, extractValue(stats, "Максимальная:"));
        values.put(COL_AVG_TEMP, extractValue(stats, "Средняя:"));
        values.put(COL_MAX_SPEED, extractValue(stats, "Макс. скорость:"));
        values.put(COL_MAX_RPM, extractValue(stats, "Макс. обороты:"));
        values.put(COL_MAX_PRESSURE, extractValue(stats, "Максимальное:"));
        values.put(COL_DISTANCE, distance);
        values.put(COL_WARNINGS, extractValue(stats, "Предупреждений"));
        values.put(COL_OIL_DEGRADATION, 0);
        values.put(COL_SUMMARY, logger.generateSummary());
        
        return db.insert(TABLE_TRIPS, null, values);
    }
    
    private double extractValue(String[] lines, String key) {
        for (String line : lines) {
            if (line.contains(key)) {
                try {
                    String numStr = line.replaceAll("[^0-9.]", "");
                    if (!numStr.isEmpty()) {
                        return Double.parseDouble(numStr);
                    }
                } catch (NumberFormatException e) {
                    // Игнорируем
                }
            }
        }
        return 0;
    }
    
    public List<TripSummary> getAllTrips() {
        List<TripSummary> trips = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        
        Cursor cursor = db.query(TABLE_TRIPS, null, null, null, null, null, 
                                COL_DATE + " DESC", "50");
        
        while (cursor.moveToNext()) {
            TripSummary trip = new TripSummary();
            trip.id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID));
            trip.date = cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE));
            trip.maxTemp = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_MAX_TEMP));
            trip.avgTemp = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_AVG_TEMP));
            trip.maxSpeed = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_MAX_SPEED));
            trip.maxRPM = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_MAX_RPM));
            trip.maxPressure = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_MAX_PRESSURE));
            trip.distance = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_DISTANCE));
            trip.warnings = cursor.getInt(cursor.getColumnIndexOrThrow(COL_WARNINGS));
            trip.summary = cursor.getString(cursor.getColumnIndexOrThrow(COL_SUMMARY));
            trips.add(trip);
        }
        
        cursor.close();
        return trips;
    }
    
    public void clearHistory() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_TRIPS, null, null);
    }
    
    public static class TripSummary {
        public long id;
        public String date;
        public double maxTemp;
        public double avgTemp;
        public double maxSpeed;
        public double maxRPM;
        public double maxPressure;
        public double distance;
        public int warnings;
        public String summary;
        
        @Override
        public String toString() {
            return String.format(Locale.US,
                "%s | Tmax:%.0f°C | Vmax:%.0fкм/ч | %.1fкм",
                date, maxTemp, maxSpeed, distance);
        }
    }
}
