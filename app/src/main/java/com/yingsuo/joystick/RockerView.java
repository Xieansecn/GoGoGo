package com.yingsuo.joystick;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.yingsuo.gogogo.R;

public class RockerView extends View {
    private Paint outerCirclePaint;
    private Paint innerCirclePaint;
    private Paint innerIconPaint;
    private float innerCenterX;
    private float innerCenterY;
    private float viewCenterX;
    private float viewCenterY;
    private int outerCircleRadius;
    private int innerCircleRadius;

    private Bitmap mRockerBitmap = null;
    private boolean isAuto = false;
    private boolean isClick = false;
    private boolean isRouteMode = false;
    private float mLastRouteBearing = 0f;
    private boolean mLastRouteMoving = false;
    private float mRouteDownX = 0f;
    private float mRouteDownY = 0f;
    private int mTouchSlopSq = 0;

    private RockerViewClickListener mListener;
    private Runnable mRouteTogglePauseListener;
    private final Context mContext;

    private Rect srcRect = null;
    private Rect dstRect = null;

    public RockerView(Context context) {
        super(context);
        mContext = context;
        init();
    }

    public RockerView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mContext = context;
        init();
    }

    private void init() {
        outerCirclePaint = new Paint();
        outerCirclePaint.setColor(ContextCompat.getColor(mContext, R.color.grey));
        outerCirclePaint.setAlpha(180);
        outerCirclePaint.setAntiAlias(true);

        innerCirclePaint = new Paint();
        innerCirclePaint.setColor(ContextCompat.getColor(mContext, R.color.lightgrey));
        innerCirclePaint.setAlpha(180);
        innerCirclePaint.setAntiAlias(true);

        innerIconPaint = new Paint();
        innerIconPaint.setAlpha(200);
        innerIconPaint.setAntiAlias(true);
        innerIconPaint.setFilterBitmap(true);

        int touchSlop = ViewConfiguration.get(mContext).getScaledTouchSlop();
        mTouchSlopSq = touchSlop * touchSlop;

        isAuto = true;
        mRockerBitmap = scaleBitmap(getBitmap(getContext(), R.drawable.ic_lock_close));
        srcRect = new Rect(0, 0, mRockerBitmap.getWidth(), mRockerBitmap.getHeight());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);

        int size = getMeasuredWidth();
        if (size > 0) {
            setMeasuredDimension(size, size);
            if (outerCircleRadius != size / 2) {
                viewCenterX = (float) size / 2;
                viewCenterY = (float) size / 2;
                outerCircleRadius = size / 2;
                innerCircleRadius = size / 5;
                if (isRouteMode) {
                    applyRouteCenterPosition(mLastRouteBearing, mLastRouteMoving);
                } else {
                    innerCenterX = viewCenterX;
                    innerCenterY = viewCenterY;
                }
                updateDstRect();
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        canvas.drawCircle(viewCenterX, viewCenterY, outerCircleRadius, outerCirclePaint);
        canvas.drawCircle(innerCenterX, innerCenterY, innerCircleRadius, innerCirclePaint);
        if (mRockerBitmap != null && srcRect != null && dstRect != null) {
            canvas.drawBitmap(mRockerBitmap, srcRect, dstRect, innerIconPaint);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();


        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (isRouteMode) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    isClick = true;
                    mRouteDownX = event.getX();
                    mRouteDownY = event.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (isClick) {
                        float dx = event.getX() - mRouteDownX;
                        float dy = event.getY() - mRouteDownY;
                        if (dx * dx + dy * dy > mTouchSlopSq) {
                            isClick = false;
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (isClick) {
                        isClick = false;
                        if (mRouteTogglePauseListener != null) {
                            mRouteTogglePauseListener.run();
                        }
                        performClick();
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    isClick = false;
                    break;
            }
            return true;
        }
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (event.getX() < innerCenterX - innerCircleRadius || event.getX() > innerCenterX + innerCircleRadius
                || event.getY() < innerCenterY - innerCircleRadius || event.getY() > innerCenterY + innerCircleRadius)
                {
                    return true;
                }
                isClick = true;
                break;
            case MotionEvent.ACTION_MOVE:
                moveToPosition(event.getX(), event.getY());
                isClick = false;
                break;
            case MotionEvent.ACTION_UP:
                if (isClick) {
                    isClick = false;
                    toggleLockCtrl();
                    invalidate();
                }
                if (!isAuto) {
                    moveToPosition(viewCenterX, viewCenterY);
                }
                performClick();
                break;
        }

        return true;
    }

    private void moveToPosition(float x, float y) {
        float distance = (float) Math.sqrt(Math.pow(x-viewCenterX, 2) + Math.pow(y-viewCenterY, 2));

        if (distance < outerCircleRadius-innerCircleRadius) {
            innerCenterX = x;
            innerCenterY = y;
        } else {
            int innerDistance = outerCircleRadius-innerCircleRadius;
            innerCenterX = (x-viewCenterX)*innerDistance/distance + viewCenterX;
            innerCenterY = (y-viewCenterY)*innerDistance/distance + viewCenterY;
        }

        updateDstRect();

        invalidate();
        double angle = Math.toDegrees(Math.atan2((innerCenterX - viewCenterX), (innerCenterY-viewCenterY))) - 90;
        double r = Math.sqrt(Math.pow(innerCenterX - viewCenterX, 2) + Math.pow(innerCenterY-viewCenterY, 2)) / (outerCircleRadius-innerCircleRadius);
        mListener.clickAngleInfo(true, angle, r);
    }

    private static Bitmap getBitmap(VectorDrawable vectorDrawable) {
        Bitmap bitmap = Bitmap.createBitmap(vectorDrawable.getIntrinsicWidth(),
                vectorDrawable.getIntrinsicHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        vectorDrawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        vectorDrawable.draw(canvas);
        return bitmap;
    }

    private static Bitmap getBitmap(Context context, int drawableId) {
        Drawable drawable = ContextCompat.getDrawable(context, drawableId);
        if (drawable instanceof BitmapDrawable) {
            return BitmapFactory.decodeResource(context.getResources(), drawableId);
        } else if (drawable instanceof VectorDrawable) {
            return getBitmap((VectorDrawable) drawable);
        } else {
            throw new IllegalArgumentException("unsupported drawable type");
        }
    }

    private Bitmap scaleBitmap(Bitmap bitmap) {
        Matrix mMatrix = new Matrix();
        mMatrix.postScale(0.45f,0.45f);
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), mMatrix,true);
    }

    private void updateCenterIcon(int drawableId) {
        Bitmap bitmap = getBitmap(getContext(), drawableId);
        if (mRockerBitmap != null) {
            mRockerBitmap.recycle();
        }
        mRockerBitmap = scaleBitmap(bitmap);
        srcRect = new Rect(0, 0, mRockerBitmap.getWidth(), mRockerBitmap.getHeight());
        updateDstRect();
    }

    private void updateDstRect() {
        if (mRockerBitmap == null || outerCircleRadius <= 0 || innerCircleRadius <= 0) {
            return;
        }
        int halfIcon = Math.round(innerCircleRadius * 0.68f);
        dstRect = new Rect(
                Math.round(innerCenterX - halfIcon),
                Math.round(innerCenterY - halfIcon),
                Math.round(innerCenterX + halfIcon),
                Math.round(innerCenterY + halfIcon));
    }

    public void setRouteMode(boolean enabled) {
        if (this.isRouteMode == enabled) {
            return;
        }
        this.isRouteMode = enabled;
        this.isClick = false;
        this.mLastRouteBearing = 0f;
        this.mLastRouteMoving = false;
        if (outerCircleRadius > 0) {
            innerCenterX = viewCenterX;
            innerCenterY = viewCenterY;
        }
        if (enabled) {
            updateCenterIcon(R.drawable.ic_route_play_blue);
        } else {
            updateCenterIcon(isAuto ? R.drawable.ic_lock_close : R.drawable.ic_lock_open);
        }
        invalidate();
    }

    public void updateRouteDirection(float bearingDegrees, boolean moving) {
        boolean movingChanged = mLastRouteMoving != moving;
        mLastRouteBearing = bearingDegrees;
        mLastRouteMoving = moving;
        if (!isRouteMode) {
            return;
        }
        if (movingChanged) {
            updateCenterIcon(moving ? R.drawable.ic_route_pause_blue : R.drawable.ic_route_play_blue);
        }
        if (outerCircleRadius <= 0) {
            return;
        }
        applyRouteCenterPosition(bearingDegrees, moving);
        updateDstRect();
        invalidate();
    }

    private void applyRouteCenterPosition(float bearingDegrees, boolean moving) {
        if (moving) {
            double rad = Math.toRadians(bearingDegrees);
            float maxOffset = Math.max(0f, outerCircleRadius - innerCircleRadius);
            innerCenterX = viewCenterX + (float) (maxOffset * Math.sin(rad));
            innerCenterY = viewCenterY - (float) (maxOffset * Math.cos(rad));
        } else {
            innerCenterX = viewCenterX;
            innerCenterY = viewCenterY;
        }
    }

    private void toggleLockCtrl() {
        isAuto = !isAuto;
        updateCenterIcon(isAuto ? R.drawable.ic_lock_close : R.drawable.ic_lock_open);
    }

    public void setListener(RockerViewClickListener mListener) {
        this.mListener = mListener;
    }

    public void setRouteTogglePauseListener(Runnable listener) {
        this.mRouteTogglePauseListener = listener;
    }

    public interface RockerViewClickListener {
        void clickAngleInfo(boolean auto, double angle, double r);
    }
}
