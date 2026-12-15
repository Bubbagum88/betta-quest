package io.github.bubbagum88.questshell.core.controllertest;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The controller part of the pose daemon's shared file (/dev/q1track/poses).
 * Layout: Monado quest1 driver's quest1_track_shm.h, version 1, little
 * endian, 464 bytes. Controllers start at 144, 144 bytes each, [0] left and
 * [1] right; inside one: connected 8, buttons 12, trigger 16, grip 20,
 * stick x 24, stick y 28. Header: magic 0, version 4, seq 8 (seqlock: odd
 * while the daemon writes), update_ns 16.
 */
public final class TrackState {
    public static final int SIZE = 464;
    public static final int MAGIC = 0x4b525431;
    static final int CONTROLLERS = 144, CONTROLLER_SIZE = 144;

    public static final class Hand {
        public boolean connected;
        public int buttons;
        public float trigger, grip, stickX, stickY;
    }

    public final Hand[] hand = {new Hand(), new Hand()};
    public long updateNs;

    /** Parses one copy. Null when the copy is torn (seq odd or changed), or not this layout. */
    public static TrackState parse(byte[] a, byte[] b) {
        if (a == null || b == null || a.length < SIZE || b.length < SIZE) return null;
        ByteBuffer x = ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer y = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if (x.getInt(0) != MAGIC || x.getInt(4) != 1) return null;
        int seq = x.getInt(8);
        if ((seq & 1) != 0 || y.getInt(8) != seq) return null;  // the daemon was writing
        TrackState s = new TrackState();
        s.updateNs = x.getLong(16);
        for (int i = 0; i < 2; i++) {
            int o = CONTROLLERS + i * CONTROLLER_SIZE;
            Hand h = s.hand[i];
            h.connected = x.getInt(o + 8) != 0;
            h.buttons = x.getInt(o + 12);
            h.trigger = x.getFloat(o + 16);
            h.grip = x.getFloat(o + 20);
            h.stickX = x.getFloat(o + 24);
            h.stickY = x.getFloat(o + 28);
        }
        return s;
    }
}
