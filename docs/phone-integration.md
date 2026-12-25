# Phone integration

The [integration workflow](../.github/workflows/phone.yml) tests [ZERAVRIX Phone 2.0.4 at 80f5bad](https://github.com/zeravrix/ZERAVRIX-Phone/tree/80f5badb94577f3c5d6750cd53fb205a3f9930e9) with the current Cataloge RS checkout. The workflow runs in a separate checkout and does not commit to Phone. The patch contains changes to the GPL-licensed Phone project and is distributed under the same license.

## Reproduce

Use a fresh sibling checkout. From the directory containing `Zeravrix-RS-Cataloge` (any sibling folder name works), run the following with Python 3, JDK 17, the JDK 8 toolchain and the Android SDK installed.

```sh
git clone https://github.com/zeravrix/ZERAVRIX-Phone.git phone
git -C phone checkout --detach 80f5badb94577f3c5d6750cd53fb205a3f9930e9
python3 Zeravrix-RS-Cataloge/integration/phone/prepare.py phone
cd phone
../Zeravrix-RS-Cataloge/gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency zeravrix-cataloge-rs
../Zeravrix-RS-Cataloge/gradlew :app:assembleDebug :app:testDebugUnitTest --tests '*CatalogeIntegrationTest'
```

`prepare.py` checks the revision and clean working tree, updates 319 Kotlin consumers and the opt-in, drops the old JitPack parser override, and substitutes the local project while retaining Android's JSON exclusion. The application ID, preference names and separate Mihon runtime stay unchanged. Keep the sibling library pinned to the commit under review.

## Behavior under test

- A list screen reuses its own pagination session. Empty searches and final pages never cause a mirror trial.
- A transient network failure can try each distinct configured mirror once. The trial parser gets a private domain override. Cancellation, a failed trial or a manual host change leaves the chosen preference intact. Access restrictions do not trigger retries.
- Native chapter lists must be nonempty and contain unique image IDs. A skipped or empty image prevents chapter completion. The guard checks written page counts before finalization. It cannot infer images missing from the provider's own markup.

The automated checks cover compilation and unit-level contracts. Verify real device reading, interruption, bookmarks, offline resume, backups and source settings before releasing an app update.
