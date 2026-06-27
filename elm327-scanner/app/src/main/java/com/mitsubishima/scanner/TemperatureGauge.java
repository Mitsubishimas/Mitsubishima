package com.mitsubishima.scanner;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class TemperatureGauge extends View {
    private Paint backgroundPaint;
    private Paint gaugePaint;
    private Paint textPaint;
    private Paint indicatorPaint;
    
    private float temperature = 20f;
    private float minTemp = 0f;
    private float maxTemp = 150f;
    private float warningTemp = 95f;
    private float criticalTemp = 110f;

    public TemperatureGauge(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }
    
    private void init() {
        backgroundPaint = new Paint();
        backgroundPaint.setStyle(Paint.Style.STROKE);
        backgroundPaint.setStrokeWidth(20f);
        backgroundPaint.setColor(Color.LTGRAY);
        
        gaugePaint = new Paint();
        gaugePaint.setStyle(Paint.Style.STROKE);
        gaugePaint.setStrokeWidth(20f);
        gaugePaint.setStrokeCap(Paint.Cap.ROUND);
        
        textPaint = new Paint();
        textPaint.setAntiAlias(true);
        textPaint.setTextSize(40f);
        textPaint.setFakeBoldText(true);
        textPaint.setTextAlign(Paint.Align.CENTER);
        
        indicatorPaint = new Paint();
        indicatorPaint.setAntiAlias(true);
        indicatorPaint.setStrokeWidth(4f);
    }
    
    public void setTemperature(float temp) {
        this.temperature = temp;
        invalidate();
    }
    
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        
        int width = getWidth();
        int height = getHeight();
        int centerX = width / 2;
        int centerY = height / 2;
        int radius = Math.min(width, height) / 2 - 40;
        
        // Фоновая дуга
        RectF oval = new RectF(centerX - radius, centerY - radius, 
                               centerX + radius, centerY + radius);
        canvas.drawArc(oval, 135, 270, false, backgroundPaint);
        
        // Определяем цвет в зависимости от температуры
        if (temperature >= criticalTemp) {
            gaugePaint.setColor(Color.RED);
        } else if (temperature >= warningTemp) {
            gaugePaint.setColor(Color.YELLOW);
        } else {
            gaugePaint.setColor(Color.GREEN);
        }
        
        // Дуга текущей температуры
        float sweepAngle = ((temperature - minTemp) / (maxTemp - minTemp)) * 270;
        canvas.drawArc(oval, 135, sweepAngle, false, gaugePaint);
        
        // Отметки зон
        Paint zonePaint = new Paint();
        zonePaint.setStyle(Paint.Style.FILL);
        zonePaint.setTextSize(20f);
        zonePaint.setTextAlign(Paint.Align.CENTER);
        
        // Зелёная зона
        zonePaint.setColor(Color.GREEN);
        float greenAngle = 135 + ((70 - minTemp) / (maxTemp - minTemp)) * 270 / 2;
        float greenX = centerX + (float)(Math.cos(Math.toRadians(greenAngle)) * (radius + 30));
        float greenY = centerY + (float)(Math.sin(Math.toRadians(greenAngle)) * (radius + 30));
        canvas.drawText("70°C", greenX, greenY, zonePaint);
        
        // Жёлтая зона
        zonePaint.setColor(Color.YELLOW);
        float yellowAngle = 135 + ((warningTemp - minTemp) / (maxTemp - minTemp)) * 270 / 2;
        float yellowX = centerX + (float)(Math.cos(Math.toRadians(yellowAngle)) * (radius + 30));
        float yellowY = centerY + (float)(Math.sin(Math.toRadians(yellowAngle)) * (radius + 30));
        canvas.drawText("95°C", yellowX, yellowY, zonePaint);
        
        // Текущее значение в центре
        textPaint.setColor(temperature >= criticalTemp ? Color.RED : 
                          temperature >= warningTemp ? Color.rgb(255, 165, 0) : Color.BLACK);
        canvas.drawText(String.format("%.0f°C", temperature), centerX, centerY + 15, textPaint);
        
        // Подпись
        textPaint.setColor(Color.BLACK);
        textPaint.setTextSize(24f);
        canvas.drawText("Температура масла CVT", centerX, centerY - 50, textPaint);
        
        // Индикатор перегрева
        if (temperature >= criticalTemp) {
            Paint flashPaint = new Paint();
            flashPaint.setColor(Color.RED);
            flashPaint.setStyle(Paint.Style.STROKE);
            flashPaint.setStrokeWidth(8f);
            canvas.drawCircle(centerX, centerY, radius + 10, flashPaint);
            
            textPaint.setColor(Color.RED);
            textPaint.setTextSize(20f);
            canvas.drawText("ПЕРЕГРЕВ!", centerX, centerY + 60, textPaint);
        }
    }
}
