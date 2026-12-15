package com.example.photoboothstudio.features.editor;

import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.LayoutGeometry;
import com.example.photoboothstudio.models.PhotoWindow;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FrameTemplateValidatorTest {

    @Test
    public void matchesLayout_allMatchesAllThreeLayoutsIncludingStrip3() {
        assertTrue(FrameTemplateValidator.matchesLayout("ALL", LayoutGeometry.LAYOUT_1X1));
        assertTrue(FrameTemplateValidator.matchesLayout("ALL", LayoutGeometry.LAYOUT_2X2));
        assertTrue(FrameTemplateValidator.matchesLayout("ALL", LayoutGeometry.LAYOUT_STRIP3));
        assertTrue(FrameTemplateValidator.matchesLayout("all", LayoutGeometry.LAYOUT_STRIP3));
    }

    @Test
    public void matchesLayout_nullOrEmptyTargetFallsBackToAll() {
        assertTrue(FrameTemplateValidator.matchesLayout(null, LayoutGeometry.LAYOUT_STRIP3));
        assertTrue(FrameTemplateValidator.matchesLayout("", LayoutGeometry.LAYOUT_2X2));
        assertTrue(FrameTemplateValidator.matchesLayout("   ", LayoutGeometry.LAYOUT_1X1));
    }

    @Test
    public void matchesLayout_specificLayoutMatchesOnlyItself() {
        assertTrue(FrameTemplateValidator.matchesLayout("layout_strip3", LayoutGeometry.LAYOUT_STRIP3));
        assertFalse(FrameTemplateValidator.matchesLayout("layout_strip3", LayoutGeometry.LAYOUT_1X1));
        assertFalse(FrameTemplateValidator.matchesLayout("layout_strip3", LayoutGeometry.LAYOUT_2X2));

        assertTrue(FrameTemplateValidator.matchesLayout("layout_2x2", LayoutGeometry.LAYOUT_2X2));
        assertFalse(FrameTemplateValidator.matchesLayout("layout_2x2", LayoutGeometry.LAYOUT_STRIP3));

        assertTrue(FrameTemplateValidator.matchesLayout("layout_1x1", LayoutGeometry.LAYOUT_1X1));
        assertFalse(FrameTemplateValidator.matchesLayout("layout_1x1", LayoutGeometry.LAYOUT_2X2));
    }

    @Test
    public void isValidTargetLayout_checksSupportedValues() {
        assertTrue(FrameTemplateValidator.isValidTargetLayout("ALL"));
        assertTrue(FrameTemplateValidator.isValidTargetLayout("layout_1x1"));
        assertTrue(FrameTemplateValidator.isValidTargetLayout("layout_2x2"));
        assertTrue(FrameTemplateValidator.isValidTargetLayout("layout_strip3"));
        assertTrue(FrameTemplateValidator.isValidTargetLayout(null));
        assertFalse(FrameTemplateValidator.isValidTargetLayout("layout_unknown"));
    }

    @Test
    public void isFullCanvasTemplate_distinguishesLegacyAllFromTemplates() {
        Frame legacyAll = new Frame("f1", "Classic", "frame_classic", false, 0, "Basic", "ALL");
        assertFalse(FrameTemplateValidator.isFullCanvasTemplate(legacyAll));

        Frame strip3Frame = new Frame("f2", "Strip", "https://example.com/s.png", false, 50, "Cute", "layout_strip3");
        assertTrue(FrameTemplateValidator.isFullCanvasTemplate(strip3Frame));

        Frame allWithWindows = new Frame("f3", "Custom", "https://example.com/c.png", false, 50, "Event",
                "ALL", 948, 948, Collections.singletonList(new PhotoWindow(24, 24, 900, 900, 0)));
        assertTrue(FrameTemplateValidator.isFullCanvasTemplate(allWithWindows));
    }
}
