package org.autojs.autojs.ui.floating;

import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import org.autojs.autojs.core.pref.keys.FloatingKeys;
import org.autojs.autojs.core.pref.keys.MiscStateKeys;
import org.autojs.autojs.runtime.api.ScreenMetrics;
import org.autojs.autojs.ui.enhancedfloaty.FloatyService;
import org.autojs.autojs.ui.enhancedfloaty.FloatyWindow;
import org.autojs.autojs.ui.enhancedfloaty.WindowBridge;
import org.autojs.autojs.ui.floating.gesture.BounceDragGesture;
import org.jetbrains.annotations.NotNull;


public class CircularMenuWindow extends FloatyWindow {


    protected CircularMenuFloaty mFloaty;
    protected CircularActionMenu mCircularActionMenu;
    protected CircularActionView mCircularActionView;
    protected BounceDragGesture mDragGesture;
    protected WindowBridge.DefaultImpl mActionViewWindowBridge;
    protected WindowBridge mMenuWindowBridge;
    protected WindowManager.LayoutParams mActionViewWindowLayoutParams;
    protected WindowManager.LayoutParams mMenuWindowLayoutParams;
    protected CircularActionView.OnClickListener mActionViewOnClickListener;
    protected float mKeepToSideHiddenWidthRadio;
    protected float mActiveAlpha = 1.0F;
    protected float mInactiveAlpha = 0.4F;

    // private OrientationEventListener mOrientationEventListener;

    public CircularMenuWindow(CircularMenuFloaty floaty) {
        mFloaty = floaty;
    }

    @Override
    protected void onCreateWindow(FloatyService service, WindowManager manager) {

        super.onCreateWindow(service, manager);

        mActionViewWindowLayoutParams = createWindowLayoutParams();
        mMenuWindowLayoutParams = createWindowLayoutParams();
        inflateWindowViews(service);
        initWindowBridge();
        initGestures();
        setListeners();
        setInitialState();

        // @Comment by SuperMonster003 on Aug 2, 2023.
        //  ! Seems to be useless.
        //  ! zh-CN: 似乎没有用处.
        //  !
        //  # mOrientationEventListener = new OrientationEventListener(mContext) {
        //  #     @Override
        //  #     public void onOrientationChanged(int orientation) {
        //  #         if (mActionViewWindowBridge.isOrientationChanged(mContext.getResources().getConfiguration().orientation)) {
        //  #             keepToSide();
        //  #         }
        //  #     }
        //  # };
        //  # if (mOrientationEventListener.canDetectOrientation()) {
        //  #     mOrientationEventListener.enable();
        //  # }
    }

    @Override
    protected View onCreateView(FloatyService floatyService) {
        return null;
    }

    @Override
    protected WindowManager.LayoutParams onCreateWindowLayoutParams() {
        return null;
    }

    private void keepToSide() {
        mDragGesture.keepToEdge();
    }

    private void setInitialState() {
        int x = (int) (ScreenMetrics.getDeviceScreenWidth() * FloatingKeys.CIRCULAR_MENU_POSITION_X_PERCENT.get());
        int y = (int) (ScreenMetrics.getDeviceScreenHeight() * FloatingKeys.CIRCULAR_MENU_POSITION_Y_PERCENT.get());
        mActionViewWindowBridge.updatePosition(x, y);
        keepToSide();
    }

    private void initGestures() {
        mDragGesture = new BounceDragGesture(mActionViewWindowBridge, mCircularActionView);
        mDragGesture.setKeepToSideHiddenWidthRadio(mKeepToSideHiddenWidthRadio);
        mDragGesture.setPressedAlpha(mActiveAlpha);
        mDragGesture.setUnpressedAlpha(mInactiveAlpha);
    }

    private void initWindowBridge() {
        mActionViewWindowBridge = new WindowBridge.DefaultImpl(mActionViewWindowLayoutParams, getWindowManager(), mCircularActionView);
        mMenuWindowBridge = new WindowBridge.DefaultImpl(mMenuWindowLayoutParams, getWindowManager(), mCircularActionMenu);
    }

    public void setKeepToSideHiddenWidthRadio(float keepToSideHiddenWidthRadio) {
        mKeepToSideHiddenWidthRadio = keepToSideHiddenWidthRadio;
        if (mDragGesture != null) {
            mDragGesture.setKeepToSideHiddenWidthRadio(mKeepToSideHiddenWidthRadio);
        }
    }

    private WindowManager.LayoutParams createWindowLayoutParams() {
        WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                FloatyWindowManger.getWindowType(),
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        layoutParams.gravity = Gravity.START | Gravity.TOP;
        return layoutParams;
    }

    private void setListeners() {
        setOnActionViewClickListener(v -> {
            if (isExpanded()) {
                collapse();
            } else {
                expand();
            }
        });
        if (mActionViewOnClickListener != null) {
            mDragGesture.setOnDraggedViewClickListener(mActionViewOnClickListener);
        }
        mCircularActionMenu.addOnStateChangeListener(new CircularActionMenu.OnStateChangeListenerAdapter() {
            public void onCollapsed(CircularActionMenu menu) {
                mCircularActionView.setAlpha(mInactiveAlpha);
            }

            public void onExpanded(CircularActionMenu menu) {
                mCircularActionView.setAlpha(mActiveAlpha);
            }
        });
    }

    public void setOnActionViewClickListener(View.OnClickListener listener) {
        if (mDragGesture == null) {
            mActionViewOnClickListener = listener;
        } else {
            mDragGesture.setOnDraggedViewClickListener(listener);
        }
    }

    public void setActiveAlpha(float activeAlpha) {
        mActiveAlpha = activeAlpha;
        if (mDragGesture != null) {
            mDragGesture.setPressedAlpha(activeAlpha);
        }
    }

    public void setInactiveAlpha(float inactiveAlpha) {
        mInactiveAlpha = inactiveAlpha;
        if (mDragGesture != null) {
            mDragGesture.setUnpressedAlpha(mInactiveAlpha);
        }
    }

    public void expand() {
        mDragGesture.setEnabled(false);
        setMenuPositionAtActionView();
        if (mActionViewWindowBridge.getX() > mActionViewWindowBridge.getScreenWidth() / 2) {
            mCircularActionMenu.expand(Gravity.START);
        } else {
            mCircularActionMenu.expand(Gravity.END);
        }

    }

    public void collapse() {
        mDragGesture.setEnabled(true);
        setMenuPositionAtActionView();
        mCircularActionMenu.collapse();
        mCircularActionView.setAlpha(mDragGesture.getUnpressedAlpha());
    }

    public boolean isExpanded() {
        return mCircularActionMenu.isExpanded();
    }

    private void setMenuPositionAtActionView() {
        int measuredMenuHeightHalf = mCircularActionMenu.getMeasuredHeight() / 2;
        int measuredViewHeightHalf = mCircularActionView.getMeasuredHeight() / 2;
        int measuredViewWidth = mCircularActionView.getMeasuredWidth();
        int measuredViewWidthHalf = measuredViewWidth / 2;
        int expandedMenuWidth = mCircularActionMenu.getExpandedWidth();
        int bridgeScreenWidthHalf = mActionViewWindowBridge.getScreenWidth() / 2;
        int bridgeY = mActionViewWindowBridge.getY();
        int bridgeX = mActionViewWindowBridge.getX();

        int x = bridgeX > bridgeScreenWidthHalf
                ? bridgeX - expandedMenuWidth + measuredViewWidthHalf
                : bridgeX - expandedMenuWidth + measuredViewWidth;
        int y = bridgeY - measuredMenuHeightHalf + measuredViewHeightHalf;

        if (mCircularActionMenu.isAttachedToWindow()) {
            mMenuWindowBridge.updatePosition(x, y);
        }
    }

    private void inflateWindowViews(FloatyService service) {
        mCircularActionMenu = mFloaty.inflateMenuItems(service, this);
        mCircularActionView = mFloaty.inflateActionView(service, this);
        mCircularActionMenu.setVisibility(View.GONE);
        getWindowManager().addView(mCircularActionMenu, mActionViewWindowLayoutParams);
        getWindowManager().addView(mCircularActionView, mMenuWindowLayoutParams);
    }

    public void onServiceDestroy(FloatyService floatyService) {
        close();
    }

    public void savePosition() {
        if (mActionViewWindowBridge != null) {
            int x = mActionViewWindowBridge.getX();
            FloatingKeys.CIRCULAR_MENU_POSITION_X_PERCENT.set(x / (float) ScreenMetrics.getDeviceScreenWidth(), true);
            int y = mActionViewWindowBridge.getY();
            FloatingKeys.CIRCULAR_MENU_POSITION_Y_PERCENT.set(y / (float) ScreenMetrics.getDeviceScreenHeight(), true);
        }
    }

    public void savePosition(@NotNull Configuration configuration) {
        int orientation = configuration.orientation;
        if (MiscStateKeys.CIRCULAR_MENU_LAST_ORIENTATION.get() != orientation) {
            MiscStateKeys.CIRCULAR_MENU_LAST_ORIENTATION.set(orientation, true);
            savePosition();
        }
    }

    public void close() {
        try {
            // mOrientationEventListener.disable();
            FloatyService.removeWindow(this);
            CircularMenuManager.clearCircularMenu();
            if (mCircularActionMenu.isAttachedToWindow()) {
                getWindowManager().removeView(mCircularActionMenu);
            }
            mCircularActionMenu.removeFromWindow(getWindowManager());
            mCircularActionView.removeFromWindow(getWindowManager());
            if (mCircularActionView.isAttachedToWindow()) {
                getWindowManager().removeView(mCircularActionView);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
