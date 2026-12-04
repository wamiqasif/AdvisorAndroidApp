package com.valueresearch.utils;

import java.util.function.BooleanSupplier;

/**
 * Tracks whether a module that is opened once and then reused by later (dependent) cases is still
 * open, so {@code @BeforeMethod} can pass it to
 * {@link AdvisorAccountSession#prepare(AuthHelper.Account, AuthHelper.LoginMethod, java.util.function.BooleanSupplier)}.
 *
 * <p>The screen is kept only when the module was opened earlier in this driver session AND the module's
 * own visible anchor is present (a positive check supplied by the module's page, typically
 * {@code isModuleScreenVisible()}). There is no generic fallback: when the anchor is absent the screen is
 * not kept. Security prompts and logged-out screens still take priority inside {@code prepare()}; whenever
 * the screen is not kept, {@code prepare()} ends on Hub and {@link #wasKeptByLastPrepare()} is false, so the
 * test re-opens the module from Hub.
 */
public final class ModuleScreenKeeper {
    private final BooleanSupplier screenVisible;
    private boolean opened;
    private boolean keptByLastPrepare;

    public ModuleScreenKeeper(BooleanSupplier screenVisible) {
        this.screenVisible = screenVisible;
    }

    /** Call right before AdvisorAccountSession.prepare(). */
    public void beginPrepare() {
        keptByLastPrepare = false;
    }

    /** Predicate for AdvisorAccountSession.prepare(account, method, predicate). */
    public boolean shouldKeepScreen() {
        keptByLastPrepare = opened && screenVisible.getAsBoolean();
        return keptByLastPrepare;
    }

    /** True when the last prepare() left the app on the already-open module screen. */
    public boolean wasKeptByLastPrepare() {
        return keptByLastPrepare;
    }

    public boolean isOpened() {
        return opened;
    }

    public void markOpened() {
        opened = true;
    }

    /** Call when the session was invalidated/recreated or prepare() ended on Hub. */
    public void markClosed() {
        opened = false;
        keptByLastPrepare = false;
    }
}
