# Betta system app: install checks. Magisk sources this while flashing.
# Puts Betta in /system/priv-app/Betta (systemless) with its
# privapp-permissions list. Starts in meta mode: Meta's SystemUX is not
# touched until someone chooses betta mode (post-fs-data.sh).
SKIPUNZIP=0
PKG=io.github.bubbagum88.betta

[ "$API" = 29 ] || abort "! Android 10 (API 29) only; this is API $API"
case "$(getprop ro.product.device)" in
  monterey) ;;
  *) abort "! Quest 1 (monterey) only; this is $(getprop ro.product.device)" ;;
esac

# A normal (user) copy of Betta, signed with another key, would be deleted
# with its data at the next boot, and one signed with the same key would hide
# the system copy. Ask for it to be uninstalled first, so neither surprises.
if pm path "$PKG" 2>/dev/null | grep -q '^package:/data/'; then
  abort "! Betta is installed as a normal app. Uninstall it first:
!   adb uninstall $PKG
! (its pins and settings go with it), then flash this again."
fi

for f in system/priv-app/Betta/Betta.apk system/etc/permissions/privapp-permissions-betta.xml; do
  [ -f "$MODPATH/$f" ] || abort "! $f is missing from the zip"
done

set_perm_recursive "$MODPATH/system" 0 0 0755 0644
rm -f "$MODPATH/skip_mount" "$MODPATH/boot_tries" "$MODPATH/tripped" "$MODPATH/mode"

ui_print "- Betta goes in /system/priv-app/Betta at the next boot."
ui_print "- Starts in meta mode: Meta's SystemUX is not changed."
if [ -f "$MODPATH/systemux/SystemUX.apk" ]; then
  ui_print "- Betta's SystemUX build is included. To replace Meta's (root):"
  ui_print "    su -c 'echo betta > /data/adb/modules/betta_system/mode'"
  ui_print "  then reboot."
else
  ui_print "- No Betta SystemUX build in this zip: betta mode is not available."
fi
ui_print "- To turn it off with no UI: adb shell touch /data/local/tmp/betta-safe"
ui_print "  then adb reboot. Remove the file to turn it back on."
ui_print "- It also turns itself off after 2 boots in a row that don't finish."
