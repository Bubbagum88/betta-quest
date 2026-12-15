package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ProcStatsTest {
    @Test
    public void totalTicksSumsTheCpuLine() {
        assertEquals(10 + 20 + 30 + 40, ProcStats.totalTicks("cpu  10 20 30 40"));
        assertEquals(-1, ProcStats.totalTicks("intr 1 2 3"));
    }

    @Test
    public void processTicksSkipsANameWithSpacesAndParens() {
        // pid (name with ) paren) S ppid pgrp session tty tpgid flags minflt cminflt majflt cmajflt utime stime
        String line = "123 (a b) c) S 1 2 3 4 5 6 7 8 9 10 111 222 0 0";
        assertEquals(333, ProcStats.processTicks(line));
    }

    @Test
    public void cpuPercentIsScaledByCoresAndHalved() {
        // 4 cores, process used 10 of 40 total ticks: 4*100*0.25/2 = 50
        assertEquals(50f, ProcStats.cpuPercent(10, 40, 4), 0.001f);
        assertEquals(0f, ProcStats.cpuPercent(5, 0, 4), 0f);
    }

    @Test
    public void readoutIsTwoLines() {
        assertEquals("3.2%\n141MB", ProcStats.readout(3.24f, 141));
    }
}
