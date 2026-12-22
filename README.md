# Fit3 Sender

An Android app that shows text or small text files on a Galaxy Fit3. It posts the text
as numbered phone notifications, which Galaxy Wearable forwards to the watch. The watch
is not modified.

Status: builds and is signed with a debug key; not yet tested on a phone or watch.

## Use

1. Install `fit3-sender.apk` on the phone paired with the watch, and allow notifications.
2. In Galaxy Wearable, turn on notifications for "Fit3 Sender". If nothing arrives while
   you are using the phone, check the setting that hides notifications during phone use,
   or lock the phone right after tapping Send.
3. Tap **Send length test**, with characters per notification set to 500. The last
   number you can read on the watch is a good value for that box.
4. Type, paste, open a text file, or share text from another app, then tap
   **Send to watch**.

## Pictures

Tap **Send picture**, or share a picture to the app. It saves a 256 x 402 copy to
`Pictures/Fit3`. To show it on the watch, open Galaxy Wearable, then Watch faces,
Photos, Customise, Background, Gallery, and pick the copy.

The app also attaches the picture to a notification. The Fit3 manual does not mention
pictures in notifications, so expect the watch to show only the text.

## Limits

- Text and pictures only, no other files. Needs Android 10 or newer.
- Files are cut at 20,000 characters.
- The watch may keep only a limited number of notifications, so send short files.

## Build

Needs JDK 17 or newer and the Android SDK (one platform and build-tools):

    .\build.ps1
