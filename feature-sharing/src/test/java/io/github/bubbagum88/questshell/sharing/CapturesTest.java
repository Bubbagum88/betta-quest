package io.github.bubbagum88.questshell.sharing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CapturesTest {

    @Test public void eachCommandHasItsAction() {
        assertEquals("com.oculus.horizon.TAKE_SCREENSHOT",
                Captures.action(Captures.Command.PHOTO));
        assertEquals("com.oculus.horizon.START_CAPTURE_TO_DISK",
                Captures.action(Captures.Command.START_VIDEO));
        assertEquals("com.oculus.horizon.STOP_CAPTURE_TO_DISK",
                Captures.action(Captures.Command.STOP_VIDEO));
    }

    @Test public void startAndStopAreDifferentActions() {
        assertNotEquals(Captures.action(Captures.Command.START_VIDEO),
                Captures.action(Captures.Command.STOP_VIDEO));
    }

    @Test public void recordLabelFollowsTheState() {
        assertEquals("Record video", Captures.recordLabel(false));
        assertEquals("Stop recording", Captures.recordLabel(true));
    }

    @Test public void theServiceIsHorizons() {
        assertEquals("com.oculus.horizon", Captures.HORIZON_PACKAGE);
        assertTrue(Captures.MEDIA_SERVICE.startsWith(Captures.HORIZON_PACKAGE));
        assertTrue(Captures.MEDIA_SERVICE.endsWith("OVRMediaService"));
    }

    @Test public void stopNamesTheRecordingByUuid() {
        assertEquals("recording_uuid", Captures.EXTRA_RECORDING_UUID);
    }
}
