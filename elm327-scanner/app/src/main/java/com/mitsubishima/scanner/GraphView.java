package com.mitsubishima.scanner;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import java.util.LinkedList;

public class GraphView extends View {
    private Paint paint;
    private Paint gridPaint;
    private Paint textPaint;
    private Paint backgroundPaint;
    
    private LinkedList<Float> dataPoints = new LinkedList<>();
    private LinkedList<Float> secondaryData = new LinkedList<>();
    
    private int maxDataPoints = 100;
    private float minValue = 0f;
    private float maxValue = 100f;
    private String label = "";
    private String unit = "";
    private int lineColor = Color.BLUE;
    private int secondaryColor = Color.RED;
    private boolean showSecondary = false;
    
    private float currentValue = 0f;
    private float currentSecondary = 0f;
    
    private boolean showThreshold = false;
    private float thresholdValue = 0f;
    private int thresholdColor = Color.RED;

    public GraphView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }
    
    private void init() {
        paint = new Paint();
        paint.setAntiAlias(true);
        paint.setStrokeWidth(3f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(lineColor);
        
        gridPaint = new Paint();
        gridPaint.setAntiAlias(true);
        gridPaint.setStrokeWidth(1f);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setColor(Color.LTGRAY);
        
        textPaint = new Paint();
        textPaint.setAntiAlias(true);
        textPaint.setTextSize(28f);
        textPaint.setColor(Color.BLACK);
        
        backgroundPaint = new Paint();
        backgroundPaint.setColor(Color.WHITE);
        backgroundPaint.setStyle(Paint.Style.FILL);
    }
    
    public void setConfig(String label, String unit, float minValue, float maxValue, int color) {
        this.label = label;
        this.unit = unit;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.lineColor = color;
        paint.setColor(color);
        invalidate();
    }
    
    public void setThreshold(float value, int color) {
        this.showThreshold = true;
        this.thresholdValue = value;
        this.thresholdColor = color;
    }
    
    public void enableSecondaryLine(int color) {
        this.showSecondary = true;
        this.secondaryColor = color;
    }
    
    public void addDataPoint(float value) {
        currentValue = value;
        dataPoints.addLast(value);
        if (dataPoints.size() > maxDataPoints) {
            dataPoints.removeFirst();
        }
        invalidate();
    }
    
    public void addSecondaryDataPoint(float value) {
        currentSecondary = value;
        secondaryData.addLast(value);
        if (secondaryData.size() > maxDataPoints) {
            secondaryData.removeFirst();
        }
        invalidate();
    }
    
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        
        int width = getWidth();
        int height = getHeight();
        int padding = 60;
        int graphWidth = width - (padding * 2);
        int graphHeight = height - (padding * 2);
        
        // Фон
        canvas.drawRect(0, 0, width, height, backgroundPaint);
        
        // Сетка
        for (int i = 0; i <= 4; i++) {
            float y = padding + (graphHeight * i / 4f);
            canvas.drawLine(padding, y, width - padding, y, gridPaint);
            
            // Подписи значений
            float value = maxValue - ((maxValue - minValue) * i / 4f);
            String text = String.format("%.1f", value);
            canvas.drawText(text, 10, y + 10, textPaint);
        }
        
        // Подпись оси Y
        textPaint.setTextSize(24f);
        canvas.drawText(unit, 10, padding - 10, textPaint);
        
        // Заголовок
        textPaint.setTextSize(32f);
        textPaint.setFakeBoldText(true);
        canvas.drawText(label, width / 2 - (label.length() * 8), 40, textPaint);
        textPaint.setFakeBoldText(false);
        textPaint.setTextSize(28f);
        
        // Текущее значение
        String currentText = String.format("Текущее: %.1f %s", currentValue, unit);
        if (showSecondary) {
            currentText += String.format(" | Второе: %.1f", currentSecondary);
        }
        canvas.drawText(currentText, padding, height - 10, textPaint);
        
        // Пороговая линия
        if (showThreshold) {
            Paint thresholdPaint = new Paint();
            thresholdPaint.setColor(thresholdColor);
            thresholdPaint.setStrokeWidth(2f);
            thresholdPaint.setStyle(Paint.Style.STROKE);
            thresholdPaint.setPathEffect(new android.graphics.DashPathEffect(new float[]{10, 10}, 0));
            
            float thresholdY = padding + graphHeight - 
                ((thresholdValue - minValue) / (maxValue - minValue) * graphHeight);
            canvas.drawLine(padding, thresholdY, width - padding, thresholdY, thresholdPaint);
            
            // Подпись порога
            textPaint.setColor(thresholdColor);
            canvas.drawText("Порог: " + thresholdValue, width - 200, thresholdY - 10, textPaint);
            textPaint.setColor(Color.BLACK);
        }
        
        // График основной линии
        if (dataPoints.size() > 1) {
            paint.setColor(lineColor);
            paint.setStrokeWidth(3f);
            Path path = new Path();
            
            float stepX = (float) graphWidth / (maxDataPoints - 1);
            
            for (int i = 0; i < dataPoints.size(); i++) {
                float x = padding + (i * stepX);
                float value = dataPoints.get(i);
                float y = padding + graphHeight - 
                    ((value - minValue) / (maxValue - minValue) * graphHeight);
                
                if (i == 0) {
                    path.moveTo(x, y);
                } else {
                    path.lineTo(x, y);
                }
                
                // Точка на последнем значении
                if (i == dataPoints.size() - 1) {
                    canvas.drawCircle(x, y, 6, paint);
                }
            }
            
            canvas.drawPath(path, paint);
        }
        
        // График вторичной линии
        if (showSecondary && secondaryData.size() > 1) {
            Paint secondaryPaint = new Paint(paint);
            secondaryPaint.setColor(secondaryColor);
            secondaryPaint.setStrokeWidth(2f);
            
            Path secondaryPath = new Path();
            float stepX = (float) graphWidth / (maxDataPoints - 1);
            
            for (int i = 0; i < secondaryData.size(); i++) {
                float x = padding + (i * stepX);
                float value = secondaryData.get(i);
                float y = padding + graphHeight - 
                    ((value - minValue) / (maxValue - minValue) * graphHeight);
                
                if (i == 0) {
                    secondaryPath.moveTo(x, y);
                } else {
                    secondaryPath.lineTo(x, y);
                }
            }
            
            canvas.drawPath(secondaryPath, secondaryPaint);
        }
    }
    
    public void clearData() {
        dataPoints.clear();
        secondaryData.clear();
        invalidate();
    }
}
