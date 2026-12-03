# Hynat v0.1

Website-to-Android starter project. Builds a **debug APK** using GitHub Actions.

## Features
- Android WebView for an HTTPS website
- Configurable app name, website URL, and Android application ID
- Hynat JavaScript API: `toast`, `alert`, `vibrate`, `share`, `notify`, `exit`
- Native Android notification permission handling
- Debug APK uploaded as a GitHub Actions artifact

## Build a debug APK

1. Create a public GitHub repository named `Hynat` and upload this project.
2. Open **Actions** → **Build Hynat Debug APK** → **Run workflow**.
3. Enter:
   - Website URL: `https://example.com`
   - App name: `My Website`
   - Package name: `com.example.mywebsite`
4. Run the workflow.
5. Open the completed workflow run and download the `Hynat-debug-apk` artifact.

The workflow builds only debug APKs. It does not create a Play Store-ready signed release.

## Use the JavaScript API

The SDK is injected into the loaded website after its first page load. You can also host `sdk/hynat.js` and include it in your website:

```html
<script src="https://YOUR_HOST/hynat.js"></script>
```

Then call:

```js
Hynat.toast("Hello from Android");
Hynat.alert("Welcome", "Your app is ready");
Hynat.vibrate(200);
Hynat.share("Check this out", "https://example.com");
Hynat.notify("New message", "You received a message");
```

These native functions work only inside the Hynat Android app and only on the configured website origin.

## Package name rules

Use a valid Android application ID such as `com.company.product`.
It must contain at least two dot-separated segments. Each segment must start with a letter and contain only letters, digits, or underscores. Use lowercase reverse-domain naming for best compatibility.

## Security notes

- Only HTTPS website URLs are accepted.
- Native bridge access is restricted to the configured website origin and the main frame.
- Links to other HTTPS origins open in the external browser.
- Do not load untrusted content on the configured origin. Any scripts running on that origin can access the Hynat bridge.
- Do not add passwords, API secrets, or signing keys to the workflow inputs.
- Debug APKs are for testing. For public distribution, add a protected release-signing process.

## Current limitations

This starter does not yet implement camera/file chooser, downloads, remote push notifications, deep links, or a public self-service dashboard. `Hynat.notify()` creates a local notification on the device; it is not a remote push notification.
