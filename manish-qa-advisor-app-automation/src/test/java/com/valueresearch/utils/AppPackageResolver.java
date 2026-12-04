package com.valueresearch.utils;

import io.appium.java_client.android.AndroidDriver;

/**
 * Resolves the Android package of the app under test (prod, QA or dev variant) at runtime, so no page or test ever
 * hardcodes "com.valueresearch.advisor". Order: the driver session capability {@code appium:appPackage} (or
 * {@code appPackage}), then config {@code appPackage}. There is no fallback: when neither is set it fails fast.
 */
public final class AppPackageResolver {

    private AppPackageResolver() {
    }

    public static String resolve(AndroidDriver driver) {
        if (driver == null) {
            throw new IllegalArgumentException("AndroidDriver is required to resolve the app package");
        }
        for (String key : new String[]{"appium:appPackage", "appPackage"}) {
            Object capability = driver.getCapabilities().getCapability(key);
            if (capability instanceof String && !((String) capability).trim().isEmpty()) {
                return ((String) capability).trim();
            }
        }
        String configured = ConfigReader.getOptional("appPackage", "");
        if (!configured.isBlank()) {
            return configured.trim();
        }
        throw new IllegalStateException(
                "The app package is not set: neither the driver capability appium:appPackage nor config appPackage has a value");
    }
}
