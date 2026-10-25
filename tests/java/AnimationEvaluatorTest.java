package com.shorts.downloader;

public final class AnimationEvaluatorTest {
    public static void main(String[] args) {
        testLinearInterpolation();
        testEasingIsBounded();
        testDrawingFrameLookup();
        testVariableDrawingFrameDurations();
        testCharacterParentTransform();
        System.out.println("AnimationEvaluatorTest: all checks passed");
    }

    private static void testLinearInterpolation() {
        AnimationProject.AnimObject object = new AnimationProject.AnimObject();
        object.x = 4f;
        object.keyframes.add(new AnimationProject.Keyframe("x", 0, 10f, "LINEAR"));
        object.keyframes.add(new AnimationProject.Keyframe("x", 1000, 30f, "LINEAR"));
        assertNear(10f, AnimationEvaluator.valueAt(object, "x", 0, object.x), .001f, "first keyframe");
        assertNear(20f, AnimationEvaluator.valueAt(object, "x", 500, object.x), .001f, "linear midpoint");
        assertNear(30f, AnimationEvaluator.valueAt(object, "x", 1500, object.x), .001f, "last keyframe hold");
    }

    private static void testEasingIsBounded() {
        for (String easing : new String[]{"LINEAR", "EASE_IN", "EASE_OUT", "EASE_IN_OUT", "BOUNCE"}) {
            for (int i = 0; i <= 100; i++) {
                float value = AnimationEvaluator.ease(i / 100f, easing);
                if (value < -.001f || value > 1.001f) throw new AssertionError(easing + " out of bounds: " + value);
            }
        }
    }

    private static void testDrawingFrameLookup() {
        AnimationProject project = new AnimationProject("Frames");
        AnimationProject.AnimObject clip = AnimationProject.AnimObject.drawing(720, 1280);
        clip.drawingFrames.clear();
        for (int i = 0; i < 3; i++) { AnimationProject.DrawingFrame f = new AnimationProject.DrawingFrame(); f.durationMs = 100; clip.drawingFrames.add(f); }
        clip.durationMs = 5000;
        project.firstLayer().objects.add(clip);
        assertEquals(0, AnimationEvaluator.at(project, 0).objects.get(0).drawingFrameIndex, "frame 0");
        assertEquals(1, AnimationEvaluator.at(project, 100).objects.get(0).drawingFrameIndex, "frame 1");
        assertEquals(2, AnimationEvaluator.at(project, 250).objects.get(0).drawingFrameIndex, "frame 2");
        assertEquals(0, AnimationEvaluator.at(project, 300).objects.get(0).drawingFrameIndex, "clip loops after last frame");
    }

    private static void testVariableDrawingFrameDurations() {
        AnimationProject.AnimObject clip = AnimationProject.AnimObject.drawing(720, 1280);
        clip.drawingFrames.clear();
        AnimationProject.DrawingFrame first = new AnimationProject.DrawingFrame(); first.durationMs = 50;
        AnimationProject.DrawingFrame second = new AnimationProject.DrawingFrame(); second.durationMs = 150;
        AnimationProject.DrawingFrame third = new AnimationProject.DrawingFrame(); third.durationMs = 300;
        clip.drawingFrames.add(first); clip.drawingFrames.add(second); clip.drawingFrames.add(third);
        assertEquals(0, AnimationEvaluator.drawingFrameIndexAt(clip, 49), "variable duration frame 0");
        assertEquals(1, AnimationEvaluator.drawingFrameIndexAt(clip, 50), "variable duration frame 1");
        assertEquals(1, AnimationEvaluator.drawingFrameIndexAt(clip, 199), "variable duration frame 1 end");
        assertEquals(2, AnimationEvaluator.drawingFrameIndexAt(clip, 200), "variable duration frame 2");
        assertEquals(0, AnimationEvaluator.drawingFrameIndexAt(clip, 500), "variable duration cycle loops");
    }

    private static void testCharacterParentTransform() {
        AnimationProject project = new AnimationProject("Parent");
        AnimationProject.AnimObject parent = new AnimationProject.AnimObject();
        parent.type = "GROUP"; parent.x = 100; parent.y = 50; parent.scaleX = 2; parent.scaleY = 2; parent.rotation = 90;
        AnimationProject.AnimObject child = AnimationProject.AnimObject.shape("RECT", 0xFFFFFFFF);
        child.parentId = parent.id; child.x = 10; child.y = 0;
        project.firstLayer().objects.add(parent); project.firstLayer().objects.add(child);
        AnimationEvaluator.SceneFrame frame = AnimationEvaluator.at(project, 0);
        AnimationEvaluator.EvaluatedObject actual = frame.objects.get(1);
        assertNear(100, actual.x, .01f, "rotated child world x");
        assertNear(70, actual.y, .01f, "rotated child world y");
        assertNear(2, actual.scaleX, .001f, "inherited x scale");
    }

    private static void assertNear(float expected, float actual, float tolerance, String label) {
        if (Math.abs(expected - actual) > tolerance) throw new AssertionError(label + ": expected " + expected + ", got " + actual);
    }
    private static void assertEquals(int expected, int actual, String label) {
        if (expected != actual) throw new AssertionError(label + ": expected " + expected + ", got " + actual);
    }
}
