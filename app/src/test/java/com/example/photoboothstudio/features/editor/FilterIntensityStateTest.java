package com.example.photoboothstudio.features.editor;

import com.example.photoboothstudio.features.editor.FilterProcessor.FilterType;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Per-filter intensity memory within one editing session (plain JVM). */
public class FilterIntensityStateTest {

    @Test
    public void startsOnNoneWithZeroIntensity() {
        FilterIntensityState state = new FilterIntensityState();
        assertEquals(FilterType.NONE, state.getCurrent());
        assertEquals(0, state.getCurrentIntensity());
    }

    @Test
    public void newlySelectedFilterDefaultsTo100() {
        FilterIntensityState state = new FilterIntensityState();
        state.select(FilterType.SEPIA);
        assertEquals(100, state.getCurrentIntensity());
    }

    @Test
    public void eachFilterKeepsItsOwnIntensityAndIsRestored() {
        FilterIntensityState state = new FilterIntensityState();
        state.select(FilterType.SEPIA);
        state.setCurrentIntensity(37);
        state.select(FilterType.COOL);
        assertEquals(100, state.getCurrentIntensity());
        state.setCurrentIntensity(63);
        state.select(FilterType.NONE);
        assertEquals(0, state.getCurrentIntensity());
        state.select(FilterType.SEPIA);
        assertEquals(37, state.getCurrentIntensity());
        state.select(FilterType.COOL);
        assertEquals(63, state.getCurrentIntensity());
    }

    @Test
    public void noneIgnoresIntensityWritesAndValuesAreClamped() {
        FilterIntensityState state = new FilterIntensityState();
        state.setCurrentIntensity(50);
        assertEquals(0, state.getCurrentIntensity());
        state.select(FilterType.WARM);
        state.setCurrentIntensity(150);
        assertEquals(100, state.getCurrentIntensity());
        state.setCurrentIntensity(-3);
        assertEquals(0, state.getCurrentIntensity());
        state.select(null);
        assertEquals(FilterType.NONE, state.getCurrent());
    }

    @Test
    public void saveAndRestoreRoundTrip() {
        FilterIntensityState state = new FilterIntensityState();
        state.select(FilterType.GRAYSCALE);
        state.setCurrentIntensity(1);
        state.select(FilterType.VINTAGE);
        state.setCurrentIntensity(99);

        FilterIntensityState restored = new FilterIntensityState();
        restored.restore(state.getCurrent().name(), state.toArray());
        assertEquals(FilterType.VINTAGE, restored.getCurrent());
        assertEquals(99, restored.getCurrentIntensity());
        assertEquals(1, restored.getIntensity(FilterType.GRAYSCALE));
        assertEquals(100, restored.getIntensity(FilterType.SEPIA));

        FilterIntensityState tolerant = new FilterIntensityState();
        tolerant.restore("UNKNOWN", new int[]{5});
        assertEquals(FilterType.NONE, tolerant.getCurrent());
    }

    @Test
    public void lerpWithIdentityEndpoints() {
        float[] full = new float[20];
        for (int i = 0; i < 20; i++) full[i] = i;
        float[] zero = FilterProcessor.lerpWithIdentity(full, 0f);
        float[] one = FilterProcessor.lerpWithIdentity(full, 1f);
        float[] clampedHigh = FilterProcessor.lerpWithIdentity(full, 3f);
        for (int i = 0; i < 20; i++) {
            float identity = (i % 6 == 0 && i < 19) ? 1f : 0f; // diagonal of 4x5: 0,6,12,18
            assertEquals(identity, zero[i], 0f);
            assertEquals(full[i], one[i], 1e-6f);
            assertEquals(full[i], clampedHigh[i], 1e-6f);
        }
    }
}
