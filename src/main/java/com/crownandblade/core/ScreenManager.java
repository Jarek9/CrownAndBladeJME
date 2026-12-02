package com.crownandblade.core;

import com.jme3.app.Application;
import com.jme3.app.state.AppStateManager;
import com.jme3.app.state.BaseAppState;

/** Owns exactly one active screen state and swaps it between frames. */
public class ScreenManager extends BaseAppState {

    private BaseAppState current;
    private BaseAppState pending;
    private boolean swapRequested;

    public void switchTo(BaseAppState next) {
        pending = next;
        swapRequested = true;
    }

    public BaseAppState current() {
        return current;
    }

    @Override
    public void update(float tpf) {
        if (!swapRequested) return;
        swapRequested = false;

        AppStateManager sm = getStateManager();
        if (current != null) sm.detach(current);
        current = pending;
        pending = null;
        if (current != null) sm.attach(current);
    }

    @Override protected void initialize(Application app) { }
    @Override protected void cleanup(Application app) { }
    @Override protected void onEnable() { }
    @Override protected void onDisable() { }
}