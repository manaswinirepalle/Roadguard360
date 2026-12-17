package com.roadguard360.app.ui.people;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.roadguard360.app.services.PersonDetectionProcessor;

import java.util.Collections;
import java.util.List;

/** Draws model-provided boxes in PreviewView coordinates; it does not estimate physical risk. */
public final class PersonDetectionOverlayView extends View {

    private static final float ZONE_LEFT = 0.35f;
    private static final float ZONE_RIGHT = 0.65f;

    private final Paint zonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boxBounds = new RectF();
    private final RectF labelBounds = new RectF();
    private List<PersonDetectionProcessor.Detection> detections = Collections.emptyList();
    private int imageWidth;
    private int imageHeight;
    private boolean mirrorHorizontally;

    public PersonDetectionOverlayView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        zonePaint.setColor(Color.argb(18, 245, 158, 11));
        zonePaint.setStyle(Paint.Style.FILL);
        zoneLinePaint.setColor(Color.argb(180, 245, 158, 11));
        zoneLinePaint.setStrokeWidth(getResources().getDisplayMetrics().density * 1.5f);
        zoneLinePaint.setStyle(Paint.Style.STROKE);
        zoneLinePaint.setPathEffect(new android.graphics.DashPathEffect(
                new float[]{getResources().getDisplayMetrics().density * 6f,
                        getResources().getDisplayMetrics().density * 4f}, 0f));
        boxPaint.setColor(Color.rgb(16, 185, 129));
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(getResources().getDisplayMetrics().density * 2f);
        labelBackgroundPaint.setColor(Color.argb(220, 15, 23, 42));
        labelBackgroundPaint.setStyle(Paint.Style.FILL);
        labelPaint.setColor(Color.WHITE);
        labelPaint.setTextSize(getResources().getDisplayMetrics().density * 12f);
        labelPaint.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD));
        setWillNotDraw(false);
    }

    public void setDetections(@Nullable List<PersonDetectionProcessor.Detection> detections,
                              int imageWidth, int imageHeight, boolean mirrorHorizontally) {
        this.detections = detections == null ? Collections.emptyList() : detections;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.mirrorHorizontally = mirrorHorizontally;
        invalidate();
    }

    public void clearDetections() {
        detections = Collections.emptyList();
        imageWidth = 0;
        imageHeight = 0;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (imageWidth <= 0 || imageHeight <= 0 || getWidth() <= 0 || getHeight() <= 0) return;

        float scale = Math.max((float) getWidth() / imageWidth, (float) getHeight() / imageHeight);
        float scaledWidth = imageWidth * scale;
        float scaledHeight = imageHeight * scale;
        float offsetX = (getWidth() - scaledWidth) / 2f;
        float offsetY = (getHeight() - scaledHeight) / 2f;
        float left = offsetX + scaledWidth * ZONE_LEFT;
        float right = offsetX + scaledWidth * ZONE_RIGHT;
        canvas.drawRect(left, 0f, right, getHeight(), zonePaint);
        canvas.drawLine(left, 0f, left, getHeight(), zoneLinePaint);
        canvas.drawLine(right, 0f, right, getHeight(), zoneLinePaint);

        for (PersonDetectionProcessor.Detection detection : detections) {
            if (detection == null) continue;
            float sourceLeft = mirrorHorizontally
                    ? imageWidth - detection.right : detection.left;
            float sourceRight = mirrorHorizontally
                    ? imageWidth - detection.left : detection.right;
            float boxLeft = offsetX + sourceLeft * scale;
            float boxTop = offsetY + detection.top * scale;
            float boxRight = offsetX + sourceRight * scale;
            float boxBottom = offsetY + detection.bottom * scale;
            if (boxRight <= boxLeft || boxBottom <= boxTop) continue;
            boxPaint.setColor(PersonDetectionProcessor.isInCenterAttentionZone(
                    detection, imageWidth, imageHeight)
                    ? Color.rgb(245, 158, 11) : Color.rgb(16, 185, 129));
            boxBounds.set(boxLeft, boxTop, boxRight, boxBottom);
            canvas.drawRoundRect(boxBounds, 6f, 6f, boxPaint);

            String label = "Person " + Math.round(detection.score * 100f) + "%";
            float labelWidth = labelPaint.measureText(label);
            float labelHeight = labelPaint.getTextSize() + 8f;
            float labelLeft = Math.max(0f, Math.min(boxLeft, getWidth() - labelWidth - 12f));
            float labelTop = Math.max(labelHeight, boxTop);
            labelBounds.set(labelLeft, labelTop - labelHeight,
                    labelLeft + labelWidth + 12f, labelTop);
            canvas.drawRoundRect(labelBounds, 4f, 4f, labelBackgroundPaint);
            canvas.drawText(label, labelLeft + 6f, labelTop - 5f, labelPaint);
        }
    }
}
