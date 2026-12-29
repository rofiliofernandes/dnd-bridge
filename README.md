# DND Bridge

A small Android app that lets chosen WhatsApp contacts reach you while Do Not Disturb is on.

Samsung's Do Not Disturb can allow a whole app, but not single WhatsApp chats. DND Bridge sits in between: it watches WhatsApp notifications and, only while DND is on, sounds its own alert for the people you pick. Do Not Disturb then only has to allow DND Bridge.

## Install

1. Download `DND-Bridge.apk` from the Releases page and open it.
2. Turn on notification access for DND Bridge. If Android says "Restricted setting", open App info, then the three-dot menu, then "Allow restricted settings".
3. In Do not disturb, add DND Bridge under App notifications, and remove WhatsApp.
4. Set its battery use to Unrestricted.
5. Tap "Add a contact" and pick the people who can get through.

## Good to know

- It has no internet permission.
- History is optional and off by default. Messages and calls have separate switches and lists, only for people you add. They stay on the phone and are left out of backups.
- Notification access covers all apps, but the code ignores everything except WhatsApp.
- It only lists people you add. Picking a contact needs no contacts permission.
- Group messages do not get through.
- Alerts play at notification volume. You can switch to alarm volume in the app.
- Needs Android 8 or newer.

## Build

`build.sh` runs on Debian or Ubuntu with `aapt apksigner zipalign dalvik-exchange libandroid-23-java` and a JDK. It makes a new signing key on first run, so uninstall the released app before installing your own build.
