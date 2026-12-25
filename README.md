# TV Tender Player

TV Tender Player is the TV app for [TV Tender](https://github.com/tvtender/tvtender), the self-hosted manager for IPTV
subscriptions you already pay for. It's a simple live TV player for Android TV and Google TV,
made for people who shouldn't have to touch a settings menu: it gets its channels, groups and guide from
your TV Tender server, and when you change something there, the TV follows.

![The TV guide, with a preview of the channel being watched](docs/guide.webp)

Website: **[tvtender.app/players](https://tvtender.app/players/)** · Questions and ideas: **[r/tvtender](https://www.reddit.com/r/tvtender/)**

> [!NOTE]
> **The app does nothing on its own: it needs a running [TV Tender](https://github.com/tvtender/tvtender) server**
> (0.9.0 or later, 0.9.11 for everything), with **Settings → TV Tender apps** turned on. And you don't need this app to
> use TV Tender: it works with TiviMate, IPTV Smarters and any other Xtream Codes player too.

> [!IMPORTANT]
> **TV Tender does not host, provide, sell or link to any IPTV service, channels, streams or content.**
> This app only plays what your own TV Tender server lists, from a subscription you already have with a
> provider of your choice. It includes no playlists, server addresses or logins. You're responsible for
> making sure your subscriptions and how you use them are legal where you live and allowed by your
> provider's terms.

## What it does

- **Set up with a code.** The app finds TV Tender on the home network (or you type the address) and asks
  for a setup code from the person who runs the server. Nothing else to fill in.
- **Guide first.** Opens on the channel you watched last, with a TV guide for each group, a preview with
  sound, favorites and search.
- **Remote-friendly.** Up/Down change channel, number keys jump straight to one, Left opens the channel
  list, Right goes back to the previous channel, OK shows what's on, and holding OK opens the options.
- **Keeps playing.** Reconnects by itself after a dropped stream or lost internet.
- **Movies & series** from the provider when the server has them turned on, with Continue watching
  (also on the Google TV home screen).
- **Sports**: your teams' games, live scores and the channels showing them.
- **Says when a channel won't play**, so the person who runs TV Tender knows before you call.
- **Your way of watching** (all optional, in Settings → Watching): your own audio and subtitle language,
  a sleep timer, "Still watching?" after a few hours, and matching the TV to the video's frame rate.
- **Opens when the TV turns on** (optional, in Settings).
- **Updates itself.** Settings offers new versions from this repo's releases; the TV asks to confirm.

Video goes straight from the provider to the TV: TV Tender only tells the app where to find it.

## Install

On the TV, install the app [Downloader](https://www.aftvnews.com/downloader/) from the app store, open it and enter
**6976989**. Allow the install when the TV asks.

Or download the `.apk` from the [latest release](https://github.com/tvtender/tvtender-android/releases/latest) and
install it yourself, for example with `adb install`. It runs on Android 7 and later.

Once it's installed, later versions show up in the app's Settings.

## Build

You need JDK 17 and the Android SDK (Android Studio installs both).

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # minified; unsigned unless a signing key is set up
```

The version comes from `tvtenderVersion` in `gradle.properties` (or `-PtvtenderVersion=1.2.3`).

Release builds are signed only with the project's release key, which never lives in this repo. Builds
signed with any other key can't install over the official app (Android refuses), so uninstall it first
if you want to try your own build on a TV that has it.

## Releases

Maintainers: set `tvtenderVersion` in `gradle.properties`, commit, and push a matching tag
(`git tag v0.2.0 && git push origin v0.2.0`). The [release workflow](.github/workflows/release.yml)
builds, signs, checks the signature and publishes the release. A tag like `v0.2.0-rc.1` becomes a
pre-release, which TVs aren't offered as an update.

## License

[GNU Affero General Public License v3.0](LICENSE), the same as the TV Tender server.
