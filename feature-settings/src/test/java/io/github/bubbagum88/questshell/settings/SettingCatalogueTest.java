package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.bubbagum88.questshell.core.AndroidSettings;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class SettingCatalogueTest {
    @Test
    public void everyAndroidKeyIsOnTheHelpersList() {
        assertTrue(SettingCatalogue.allKeysAllowed());
    }

    @Test
    public void everyChoiceAndSwitchValueIsAcceptedByTheHelperCheck() {
        for (SettingCatalogue.Group g : SettingCatalogue.groups()) {
            for (SettingItem item : g.items) {
                if (item.toggle) {
                    assertNotNull(item.writeCommand(item.onValue()));
                    assertNotNull(item.writeCommand(item.offValue()));
                }
                for (RootOptions.Option o : item.options) {
                    String line = item.writeCommand(o.value);   // throws if the helper would refuse it
                    if (line.startsWith("setting put")) {
                        String[] p = line.split(" ");
                        assertNull(g.id + "/" + o.label, AndroidSettings.check(p[2], p[3], p[4]));
                    }
                }
            }
        }
    }

    @Test
    public void stockIdsAndSectionIdsAreNotRepeated() {
        Set<String> ids = new HashSet<>();
        Set<String> sections = new HashSet<>();
        for (SettingCatalogue.Group g : SettingCatalogue.groups()) {
            assertTrue("section " + g.page + "/" + g.id, sections.add(g.page + "/" + g.id));
            for (SettingItem item : g.items) {
                if (!item.id.isEmpty()) assertTrue(item.id, ids.add(item.id));
            }
        }
    }

    @Test
    public void readsASwitchFromAnAndroidAnswer() {
        SettingItem mono = SettingCatalogue.groups().stream().flatMap(g -> g.items.stream())
                .filter(i -> i.id.equals("accessibility_mono_audio")).findFirst().get();
        assertEquals("setting get system master_mono", mono.readCommand);
        assertTrue(mono.isOn("ok 1"));
        assertFalse(mono.isOn("ok 0"));
        assertFalse(mono.isOn("ok null"));   // never set: its default, off
        assertEquals("setting put system master_mono 1", mono.writeCommand("1"));
    }

    @Test
    public void readsAChoiceAndFallsBackToItsDefault() {
        SettingItem clock = SettingCatalogue.groups().stream().flatMap(g -> g.items.stream())
                .filter(i -> i.id.equals("24_hour_format")).findFirst().get();
        assertEquals(1, clock.selected("ok 24"));
        assertEquals(0, clock.selected("ok null"));   // unset means 12-hour
        assertEquals(-1, clock.selected("ok 7"));
    }

    @Test
    public void helperSwitchesUseTheirOwnCommands() {
        SettingItem wifi = SettingCatalogue.groups().get(0).items.get(0);
        assertEquals("get wifi", wifi.readCommand);
        assertTrue(wifi.isOn("ok on"));
        assertFalse(wifi.isOn("ok off"));
        assertEquals("wifi off", wifi.writeCommand(wifi.offValue()));
    }

    @Test
    public void wirelessDebuggingShowsWhereToConnect() {
        SettingItem adb = SettingCatalogue.groups().stream().flatMap(g -> g.items.stream())
                .filter(x -> x.readCommand.equals("get adbwifi")).findFirst().get();
        assertTrue(adb.isOn("ok on 192.168.1.20 5555"));
        assertEquals("Connect with: adb connect 192.168.1.20:5555", adb.detail("ok on 192.168.1.20 5555"));
        assertTrue(adb.detail("ok on - 5555").startsWith("On, but"));
        assertFalse(adb.isOn("ok off - -"));
        assertEquals("", adb.detail("ok off - -"));
        assertEquals("adbwifi on", adb.writeCommand("on"));
    }

    @Test
    public void languageChoicesAreAllOnTheHelpersList() {
        SettingItem language = SettingCatalogue.groups().stream().flatMap(g -> g.items.stream())
                .filter(x -> x.id.equals("language")).findFirst().get();
        assertEquals("get locale", language.readCommand);
        for (RootOptions.Option o : language.options) {
            assertTrue(o.value, io.github.bubbagum88.questshell.core.Locales.allowed(o.value));
            assertEquals("locale " + o.value, language.writeCommand(o.value));
        }
        assertEquals(0, language.selected("ok en-US"));
        assertEquals(2, language.selected("ok de-DE"));
        assertEquals(0, language.selected("ok -"));   // nothing saved: the default
    }

    @Test
    public void timeZoneChoicesAreAllOnTheHelpersList() {
        SettingItem zone = SettingCatalogue.groups().stream().flatMap(g -> g.items.stream())
                .filter(x -> x.id.equals("time_zone")).findFirst().get();
        assertEquals("get timezone", zone.readCommand);
        for (RootOptions.Option o : zone.options) {
            assertTrue(o.value, io.github.bubbagum88.questshell.core.TimeZones.allowed(o.value));
            assertEquals("timezone " + o.value, zone.writeCommand(o.value));
        }
        assertTrue(zone.selected("ok Asia/Tokyo") >= 0);
        assertEquals(-1, zone.selected("ok Asia/Kathmandu"));
        assertTrue(zone.selected("ok Europe/Paris") >= 0);
    }
}
